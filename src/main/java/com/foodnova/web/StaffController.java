package com.foodnova.web;

import com.foodnova.security.AuthUser;
import com.foodnova.service.CounterService;
import com.foodnova.service.KitchenService;
import com.foodnova.service.OrderView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Kitchen and counter endpoints. Staff are bound to their canteen by their token; admin passes canteenId. */
@RestController
@RequestMapping("/api")
public class StaffController {
    private final KitchenService kitchen;
    private final CounterService counter;

    public StaffController(KitchenService kitchen, CounterService counter) {
        this.kitchen = kitchen;
        this.counter = counter;
    }

    private static String actor(AuthUser me) {
        return me.role().toLowerCase() + ":" + me.userId();
    }

    // ---- kitchen ----
    @GetMapping("/kitchen/board")
    public KitchenService.Board board(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) Long canteenId) {
        return kitchen.board(CounterService.staffCanteen(me, canteenId));
    }

    @PostMapping("/kitchen/batches/{id}/done")
    public Map<String, String> batchDone(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                         @RequestParam(required = false) Long canteenId) {
        kitchen.batchDone(CounterService.staffCanteen(me, canteenId), id, actor(me));
        return Map.of("ok", "true");
    }

    @PostMapping("/kitchen/orders/{id}/shelf")
    public Map<String, String> onShelf(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                       @RequestParam(required = false) Long canteenId) {
        kitchen.onShelf(CounterService.staffCanteen(me, canteenId), id, actor(me));
        return Map.of("ok", "true");
    }

    // ---- counter ----
    public record VerifyRequest(String payload) {}

    public record CollectRequest(String via, String reason) {}

    @PostMapping("/counter/verify")
    public CounterService.Check verify(@AuthenticationPrincipal AuthUser me, @RequestBody VerifyRequest req) {
        return counter.verifyQr(me, req.payload());
    }

    @GetMapping("/counter/lookup")
    public CounterService.Check lookup(@AuthenticationPrincipal AuthUser me, @RequestParam String token,
                                       @RequestParam(required = false) Long canteenId) {
        return counter.lookupToken(me, canteenId, token);
    }

    @PostMapping("/counter/orders/{id}/collect")
    public OrderView collect(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                             @RequestBody(required = false) CollectRequest req) {
        return counter.collect(me, id, req == null || req.via() == null ? "QR" : req.via(), req == null ? null : req.reason());
    }

    @GetMapping("/counter/shelf")
    public List<OrderView> shelf(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) Long canteenId) {
        return counter.readyShelf(me, canteenId);
    }
}
