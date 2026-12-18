package com.foodnova.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foodnova.qr.QrSigner;
import com.foodnova.repo.DemandFactRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 3 gate on an in-memory DB: seed loads, a student order and a guest order
 * are both placed over HTTP, each returns a token with a real ready time.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderingApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired QrSigner qr;
    @Autowired DemandFactRepository demand;

    JsonNode call(org.springframework.test.web.servlet.RequestBuilder rb, int expect) throws Exception {
        MvcResult r = mvc.perform(rb).andReturn();
        String body = r.getResponse().getContentAsString();
        assertEquals(expect, r.getResponse().getStatus(), body);
        return body.isEmpty() ? null : json.readTree(body);
    }

    JsonNode firstOpenSlot(long canteenId) throws Exception {
        for (JsonNode s : call(get("/api/canteens/" + canteenId + "/slots"), 200)) {
            if (s.get("open").asBoolean() && s.get("onlineLeft").asInt() > 0) return s;
        }
        throw new AssertionError("no open slot");
    }

    long itemId(long canteenId, String code) throws Exception {
        for (JsonNode m : call(get("/api/canteens/" + canteenId + "/menu"), 200)) {
            if (m.get("code").asText().equals(code)) return m.get("id").asLong();
        }
        throw new AssertionError(code);
    }

    @Test
    void studentAndGuestOrdersGetTokensWithRealReadyTimes() throws Exception {
        JsonNode canteens = call(get("/api/canteens"), 200);
        assertEquals(2, canteens.size());
        long a = canteens.get(0).get("id").asLong();
        long dosa = itemId(a, "dosa"), tea = itemId(a, "tea");
        JsonNode slot = firstOpenSlot(a);

        // Student
        String st = call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"student\",\"password\":\"student123\"}"), 200).get("token").asText();
        String cart = "{\"canteenId\":" + a + ",\"slotId\":" + slot.get("id") + ",\"items\":[{\"menuItemId\":" + dosa
                + ",\"qty\":2},{\"menuItemId\":" + tea + ",\"qty\":1}]}";
        JsonNode so = call(post("/api/orders").header("Authorization", "Bearer " + st)
                .contentType(MediaType.APPLICATION_JSON).content(cart), 200);
        assertTrue(so.get("token").asText().matches("A-\\d{3}"), so.toString());
        LocalDateTime ready = LocalDateTime.parse(so.get("readyAt").asText());
        assertTrue(ready.isAfter(LocalDateTime.now().minusMinutes(1)), "ready time is in the future: " + ready);
        assertNotNull(so.get("shelf").asText());
        assertTrue(so.get("paid").asBoolean());
        assertNull(so.get("queuePosition"), "queue position is never exposed");

        // QR verifies with the public key, carries no personal data
        String payload = so.get("qr").asText();
        var claims = qr.verify(payload).orElseThrow();
        assertEquals(so.get("id").asLong(), claims.orderId());
        assertFalse(new String(java.util.Base64.getUrlDecoder().decode(payload.split("\\.")[1])).contains("Priya"));
        assertTrue(qr.verify(payload.substring(0, payload.length() - 2) + "AA").isEmpty(), "tampered QR rejected");

        // Guest: no account, name + phone only
        JsonNode gs = call(post("/api/guest/session").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Visitor\",\"phone\":\"9000012345\"}"), 200);
        String gt = gs.get("token").asText();
        JsonNode go = call(post("/api/orders").header("Authorization", "Bearer " + gt)
                .contentType(MediaType.APPLICATION_JSON).content(cart), 200);
        assertTrue(go.get("token").asText().matches("AG-\\d{3}"), go.toString());
        assertEquals(so.get("readyAt").asText(), go.get("readyAt").asText(),
                "guest's 2 dosas join the student's open griddle batch: same ready time");

        // Bookmarkable tracking works without auth
        JsonNode tr = call(get("/api/track/" + go.get("trackCode").asText()), 200);
        assertEquals(go.get("token").asText(), tr.get("token").asText());

        // Guest cart cap
        String big = "{\"canteenId\":" + a + ",\"slotId\":" + slot.get("id") + ",\"items\":[{\"menuItemId\":" + tea + ",\"qty\":7}]}";
        assertEquals("CART_TOO_BIG", call(post("/api/orders").header("Authorization", "Bearer " + gt)
                .contentType(MediaType.APPLICATION_JSON).content(big), 400).get("error").asText());

        // Walk-in at the counter enters the same scheduler
        String ct = call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"counter\",\"password\":\"counter123\"}"), 200).get("token").asText();
        JsonNode wo = call(post("/api/counter/orders").header("Authorization", "Bearer " + ct)
                .contentType(MediaType.APPLICATION_JSON).content(cart), 200);
        assertTrue(wo.get("token").asText().matches("AW-\\d{3}"), wo.toString());

        // Order in the running slot starts cooking at once: cancelling is refused
        call(post("/api/orders/" + go.get("id").asLong() + "/cancel").header("Authorization", "Bearer " + gt), 409);

        // Order in a later slot can be cancelled; its forecast rows are removed entirely
        JsonNode slots = call(get("/api/canteens/" + a + "/slots"), 200);
        JsonNode last = slots.get(slots.size() - 1);
        String later = "{\"canteenId\":" + a + ",\"slotId\":" + last.get("id") + ",\"items\":[{\"menuItemId\":" + dosa
                + ",\"qty\":1},{\"menuItemId\":" + tea + ",\"qty\":1}]}";
        JsonNode lo = call(post("/api/orders").header("Authorization", "Bearer " + gt)
                .contentType(MediaType.APPLICATION_JSON).content(later), 200);
        assertTrue(lo.get("canCancel").asBoolean(), lo.toString());
        long before = demand.count();
        JsonNode cancelled = call(post("/api/orders/" + lo.get("id").asLong() + "/cancel")
                .header("Authorization", "Bearer " + gt), 200);
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertEquals(before - 2, demand.count());

        // A student can't cancel someone else's order
        call(post("/api/orders/" + go.get("id").asLong() + "/cancel").header("Authorization", "Bearer " + st), 403);

        // Student sign-up: register number becomes the login; signed in straight away
        JsonNode su = call(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Kavya R\",\"registerNo\":\"23me077\",\"phone\":\"9000011111\",\"password\":\"secret12\"}"), 200);
        assertEquals("STUDENT", su.get("role").asText());
        assertEquals("23ME077", su.get("registerNo").asText());
        JsonNode suOrder = call(post("/api/orders").header("Authorization", "Bearer " + su.get("token").asText())
                .contentType(MediaType.APPLICATION_JSON).content(cart), 200);
        assertTrue(suOrder.get("token").asText().matches("A-\\d{3}"));
        assertEquals("REGISTER_TAKEN", call(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Someone\",\"registerNo\":\"23ME077\",\"phone\":\"9000022222\",\"password\":\"other123\"}"), 409).get("error").asText());
        call(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"registerNo\":\"23ME078\",\"phone\":\"9000033333\",\"password\":\"123\"}"), 400);
        call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"23ME077\",\"password\":\"secret12\"}"), 200);
        call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"21cs047\",\"password\":\"student123\"}"), 200);

        // Anonymous can't order
        call(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(cart), 401);

        // Dry-run pickup estimates per slot
        JsonNode est = call(get("/api/canteens/" + a + "/slots?items=" + dosa + ":2"), 200);
        boolean anyEta = false;
        for (JsonNode s : est) anyEta |= !s.get("estimatedReadyAt").isNull();
        assertTrue(anyEta);
    }
}
