package com.foodnova.service;

import com.foodnova.domain.*;
import com.foodnova.qr.QrSigner;
import com.foodnova.repo.OrderEventRepository;
import com.foodnova.repo.OrderRepository;
import com.foodnova.security.AuthUser;
import com.foodnova.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Pickup at the counter. Fallback ladder:
 *   1. scan QR  (signature verified; the counter device can also verify offline)
 *   2. staff type the token number
 *   3. admin override, always logged
 * Collected-once: a second collection of the same order is refused and logged.
 */
@Service
public class CounterService {
    private final OrderRepository orders;
    private final OrderEventRepository events;
    private final OrderService orderService;
    private final QrSigner qr;
    private final LiveUpdates live;
    private final Clock clock;

    public CounterService(OrderRepository orders, OrderEventRepository events, OrderService orderService,
                          QrSigner qr, LiveUpdates live, Clock clock) {
        this.orders = orders;
        this.events = events;
        this.orderService = orderService;
        this.qr = qr;
        this.live = live;
        this.clock = clock;
    }

    /** VERIFIED | NOT_READY | ALREADY_COLLECTED | CANCELLED | WRONG_CANTEEN | INVALID */
    public record Check(String result, OrderView order) {}

    @Transactional(readOnly = true)
    public Check verifyQr(AuthUser staff, String payload) {
        var claims = qr.verify(payload == null ? "" : payload);
        if (claims.isEmpty()) return new Check("INVALID", null);
        Order o = orders.findById(claims.get().orderId()).orElse(null);
        if (o == null || !o.getTokenNo().equals(claims.get().tokenNo())) return new Check("INVALID", null);
        return check(staff, o);
    }

    @Transactional(readOnly = true)
    public Check lookupToken(AuthUser staff, Long canteenId, String token) {
        // The sequence is shared by all channels, so the number alone identifies today's order:
        // staff can tap "47" on a keypad instead of typing "AG-047".
        String t = token == null ? "" : token.trim().toUpperCase();
        Long cid = staffCanteen(staff, canteenId);
        LocalDate today = LocalDate.now(clock);
        String digits = t.replaceAll("[^0-9]", "");
        Order o = digits.isEmpty() ? null
                : orders.findByCanteenIdAndOrderDateAndSeqNo(cid, today, Integer.parseInt(digits)).orElse(null);
        if (o == null) return new Check("INVALID", null);
        return check(staff, o);
    }

    private Check check(AuthUser staff, Order o) {
        LocalDateTime now = LocalDateTime.now(clock);
        OrderView v = OrderView.of(o, null, now);
        if (staff.canteenId() != null && !staff.canteenId().equals(o.getCanteen().getId())) return new Check("WRONG_CANTEEN", v);
        if (!o.getOrderDate().equals(now.toLocalDate())) return new Check("INVALID", v);
        return switch (o.getStatus()) {
            case COLLECTED -> new Check("ALREADY_COLLECTED", v);
            case CANCELLED, NO_SHOW -> new Check("CANCELLED", v);
            case READY -> new Check("VERIFIED", v);
            default -> new Check("NOT_READY", v);
        };
    }

    /**
     * Hand over. via = QR | TOKEN | OVERRIDE. An unpaid (pay-at-counter) order is
     * marked paid here: the cash is taken at handover.
     */
    @Transactional
    public OrderView collect(AuthUser staff, Long orderId, String via, String reason) {
        LocalDateTime now = LocalDateTime.now(clock);
        Order o = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("order"));
        if (staff.canteenId() != null && !staff.canteenId().equals(o.getCanteen().getId()))
            throw ApiException.forbidden("Order belongs to another canteen");
        String actor = staff.role().toLowerCase() + ":" + staff.userId();
        boolean override = "OVERRIDE".equals(via);
        if (override && !staff.is("ADMIN")) throw ApiException.forbidden("Only an admin can override");
        if (override && (reason == null || reason.isBlank())) throw ApiException.bad("INVALID", "A reason is needed");

        if (o.getStatus() == OrderStatus.COLLECTED) {
            events.save(new OrderEvent(o.getId(), "REPLAY_BLOCKED", "Second collection attempt via " + via, actor, now));
            throw ApiException.conflict("ALREADY_COLLECTED", "Already collected at " + o.getCollectedAt().toLocalTime());
        }
        if (!o.getStatus().isOpen()) throw ApiException.conflict("CANCELLED", "Order is not active");
        if (o.getStatus() != OrderStatus.READY && !override)
            throw ApiException.conflict("NOT_READY", "Not ready yet");

        if (o.getStatus() != OrderStatus.READY) o.setReadyAt(now);
        o.setStatus(OrderStatus.COLLECTED);
        o.setCollectedAt(now);
        o.setCollectedVia(override ? "OVERRIDE" : "TOKEN".equals(via) ? "TOKEN" : "QR");
        if (o.getPaymentStatus() == PaymentStatus.UNPAID) o.setPaymentStatus(PaymentStatus.PAID);
        if (override) events.save(new OrderEvent(o.getId(), "ADMIN_OVERRIDE", reason.trim(), actor, now));
        else if ("TOKEN".equals(via)) events.save(new OrderEvent(o.getId(), "TOKEN_FALLBACK", "QR not scanned", actor, now));

        OrderView v = OrderView.of(o, null, now);
        live.order(o.getTrackCode(), v);
        live.kitchen(o.getCanteen().getId(), "collected");
        return v;
    }

    @Transactional(readOnly = true)
    public List<OrderView> readyShelf(AuthUser staff, Long canteenId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return orders.findByCanteenDateStatuses(staffCanteen(staff, canteenId), now.toLocalDate(),
                List.of(OrderStatus.READY)).stream().map(o -> OrderView.of(o, null, now)).toList();
    }

    public static Long staffCanteen(AuthUser staff, Long requested) {
        Long cid = staff.canteenId() != null ? staff.canteenId() : requested;
        if (cid == null) throw ApiException.bad("INVALID", "canteenId needed");
        return cid;
    }
}
