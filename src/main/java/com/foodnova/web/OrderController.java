package com.foodnova.web;

import com.foodnova.domain.Channel;
import com.foodnova.qr.QrImage;
import com.foodnova.qr.QrSigner;
import com.foodnova.security.AuthUser;
import com.foodnova.service.OrderService;
import com.foodnova.service.OrderView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class OrderController {
    private final OrderService orders;
    private final QrSigner qr;

    public OrderController(OrderService orders, QrSigner qr) {
        this.orders = orders;
        this.qr = qr;
    }

    /** Student or guest places an order. Channel comes from the token, never the client. */
    @PostMapping("/orders")
    public OrderView place(@AuthenticationPrincipal AuthUser me, @RequestBody OrderService.PlaceRequest req,
                           HttpServletRequest http) {
        Channel ch = me.isGuest() ? Channel.GUEST : Channel.STUDENT;
        return orders.place(me, ch, new OrderService.PlaceRequest(req.canteenId(), req.slotId(), req.items(),
                req.paymentMethod(), null), DeviceKey.of(http));
    }

    @GetMapping("/orders/mine")
    public List<OrderView> mine(@AuthenticationPrincipal AuthUser me) {
        return orders.history(me);
    }

    @PostMapping("/orders/{id}/cancel")
    public OrderView cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return orders.cancel(me, id);
    }

    /** Counter staff enter a cash / walk-in order into the same scheduler. */
    @PostMapping("/counter/orders")
    public OrderView walkin(@AuthenticationPrincipal AuthUser me, @RequestBody OrderService.PlaceRequest req,
                            HttpServletRequest http) {
        Long canteenId = me.canteenId() != null ? me.canteenId() : req.canteenId();
        return orders.place(me, Channel.WALKIN, new OrderService.PlaceRequest(canteenId, req.slotId(), req.items(),
                "CASH", req.customerName()), DeviceKey.of(http));
    }

    /** Bookmarkable tracking link: works for guests with no account. */
    @GetMapping("/track/{code}")
    public OrderView track(@PathVariable String code) {
        return orders.track(code);
    }

    @GetMapping(value = "/track/{code}/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrPng(@PathVariable String code) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(QrImage.png(orders.qrPayload(code), 320));
    }

    /** Public key for counter devices to verify QR codes offline. */
    @GetMapping("/keys/qr")
    public Map<String, String> publicKey() {
        return Map.of("alg", "Ed25519", "raw", qr.publicKeyRaw(), "spki", qr.publicKeySpki(), "format", "FN1.<b64url json>.<b64url sig>");
    }
}
