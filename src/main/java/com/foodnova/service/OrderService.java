package com.foodnova.service;

import com.foodnova.domain.*;
import com.foodnova.qr.QrSigner;
import com.foodnova.repo.*;
import com.foodnova.scheduler.*;
import com.foodnova.security.AuthUser;
import com.foodnova.web.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Places, cancels and lists orders. Students, guests and walk-ins all come
 * through place(): one scheduler, one sequence, one queue.
 */
@Service
public class OrderService {
    public static final int GUEST_MAX_ITEMS = 6;
    public static final int MAX_ITEMS = 20;

    private final CanteenRepository canteens;
    private final SlotRepository slots;
    private final MenuItemRepository menu;
    private final OrderRepository orders;
    private final BatchRepository batches;
    private final StationRepository stations;
    private final UserRepository users;
    private final GuestSessionRepository guests;
    private final DemandFactRepository demand;
    private final OrderEventRepository events;
    private final DailySequenceRepository sequences;
    private final KitchenState kitchen;
    private final QrSigner qr;
    private final RateLimiter limiter;
    private final LiveUpdates live;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final KitchenScheduler scheduler = new KitchenScheduler();
    private final SecureRandom random = new SecureRandom();

    public OrderService(CanteenRepository canteens, SlotRepository slots, MenuItemRepository menu,
                        OrderRepository orders, BatchRepository batches, StationRepository stations,
                        UserRepository users, GuestSessionRepository guests, DemandFactRepository demand,
                        OrderEventRepository events, DailySequenceRepository sequences, KitchenState kitchen,
                        QrSigner qr, RateLimiter limiter, LiveUpdates live, JdbcTemplate jdbc, Clock clock) {
        this.canteens = canteens;
        this.slots = slots;
        this.menu = menu;
        this.orders = orders;
        this.batches = batches;
        this.stations = stations;
        this.users = users;
        this.guests = guests;
        this.demand = demand;
        this.events = events;
        this.sequences = sequences;
        this.kitchen = kitchen;
        this.qr = qr;
        this.limiter = limiter;
        this.live = live;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record LineRequest(Long menuItemId, int qty) {}

    public record PlaceRequest(Long canteenId, Long slotId, List<LineRequest> items, String paymentMethod,
                               String customerName) {}

    @Transactional
    public OrderView place(AuthUser actor, Channel channel, PlaceRequest req, String deviceKey) {
        LocalDateTime now = com.foodnova.scheduler.ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));

        // 1. Validate cart shape and per-channel limits
        if (req.items() == null || req.items().isEmpty()) throw ApiException.bad("EMPTY_CART", "Cart is empty");
        Map<Long, Integer> qtyByItem = new LinkedHashMap<>();
        for (LineRequest l : req.items()) {
            if (l.menuItemId() == null || l.qty() <= 0) throw ApiException.bad("INVALID", "Bad cart line");
            qtyByItem.merge(l.menuItemId(), l.qty(), Integer::sum);
        }
        int totalQty = qtyByItem.values().stream().mapToInt(Integer::intValue).sum();
        if (channel == Channel.GUEST && totalQty > GUEST_MAX_ITEMS)
            throw ApiException.bad("CART_TOO_BIG", "Guests can order up to " + GUEST_MAX_ITEMS + " items");
        if (totalQty > MAX_ITEMS) throw ApiException.bad("CART_TOO_BIG", "Too many items");
        if (channel == Channel.GUEST) {
            if (!limiter.allow("guest-order:" + actor.guestId(), 3, Duration.ofMinutes(30))
                    || !limiter.allow("device-order:" + deviceKey, 6, Duration.ofHours(1)))
                throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                        "Too many orders from this device. Please wait a little.");
        }

        Canteen canteen = canteens.findById(req.canteenId()).orElseThrow(() -> ApiException.notFound("canteen"));
        if (actor.canteenId() != null && channel == Channel.WALKIN && !actor.canteenId().equals(canteen.getId()))
            throw ApiException.forbidden("Counter belongs to another canteen");

        // 2. Serialise placement per canteen+day: lock the sequence row first.
        //    Everything below (slot quota, batches) is then race-free for this canteen.
        Slot slotPeek = slots.findById(req.slotId()).orElseThrow(() -> ApiException.notFound("slot"));
        LocalDate date = slotPeek.getSlotDate();
        jdbc.update("INSERT IGNORE INTO daily_sequence (canteen_id, seq_date, last_seq) VALUES (?, ?, 0)",
                canteen.getId(), java.sql.Date.valueOf(date));
        DailySequence seqRow = sequences.lock(canteen.getId(), date).orElseThrow();

        // 3. Reserve slot capacity respecting the quota split
        Slot slot = slots.lockById(req.slotId()).orElseThrow(() -> ApiException.notFound("slot"));
        if (!slot.getCanteen().getId().equals(canteen.getId())) throw ApiException.bad("WRONG_CANTEEN", "Slot is for another canteen");
        if (!slot.endAt().isAfter(now)) throw ApiException.conflict("SLOT_PASSED", "That pickup time has passed");
        if (channel == Channel.WALKIN) {
            if (!slot.hasWalkinRoom()) throw ApiException.conflict("SLOT_FULL", "That pickup time is full");
            slot.setWalkinBooked(slot.getWalkinBooked() + 1);
        } else {
            if (!slot.hasOnlineRoom()) throw ApiException.conflict("SLOT_FULL", "That pickup time is full");
            slot.setOnlineBooked(slot.getOnlineBooked() + 1);
        }

        // 4. Items: available at this canteen, enough stock; decrement stock
        List<MenuItem> items = menu.lockAll(qtyByItem.keySet());
        if (items.size() != qtyByItem.size()) throw ApiException.bad("UNKNOWN_ITEM", "Item not found");
        Map<Long, MenuItem> itemById = new HashMap<>();
        List<CartLine> lines = new ArrayList<>();
        for (MenuItem m : items) {
            int q = qtyByItem.get(m.getId());
            if (!m.getCanteen().getId().equals(canteen.getId()))
                throw ApiException.bad("WRONG_CANTEEN", m.getName() + " is not sold here");
            if (!m.isAvailable() || m.getStockLeft() < q)
                throw ApiException.conflict("SOLD_OUT", m.getName() + " is sold out");
            m.setStockLeft(m.getStockLeft() - q);
            itemById.put(m.getId(), m);
        }
        for (Long id : qtyByItem.keySet()) {  // keep the customer's cart order
            MenuItem m = itemById.get(id);
            lines.add(new CartLine(m.getId(), m.getStation().getId(), m.getPrepTimeMin(), m.getBatchSize(), qtyByItem.get(id)));
        }

        // 5. Schedule across stations, joining open batches
        Map<Long, StationLoad> loads = kitchen.load(canteen.getId(), date);
        SchedulePlan plan = scheduler.schedule(lines, loads, slot.startAt(), now, canteen.getBufferMin());

        // 6. Sequence, token, shelf
        int seq = seqRow.next();
        Order o = new Order();
        o.setCanteen(canteen);
        o.setSlot(slot);
        o.setOrderDate(date);
        o.setSeqNo(seq);
        o.setTokenNo(channel.token(canteen.getCode(), seq));
        o.setChannel(channel);
        o.setStatus(OrderStatus.PLACED);
        o.setPlacedAt(now);
        o.setPromisedReadyAt(plan.readyAt());
        o.setDisplayedReadyAt(plan.readyAt());
        o.setEstimatedReadyAt(plan.readyAt());
        o.setShelf(canteen.shelfFor(seq));
        o.setTrackCode(newTrackCode());
        switch (channel) {
            case STUDENT -> o.setUser(users.getReferenceById(actor.userId()));
            case GUEST -> o.setGuestSession(guests.findById(actor.guestId())
                    .orElseThrow(() -> ApiException.forbidden("Guest session expired")));
            case WALKIN -> o.setCustomerName(blankToNull(req.customerName()));
        }
        // Payment is a stub: ONLINE_TEST marks paid instantly (test mode); CASH is paid at the counter.
        if (channel == Channel.WALKIN) {
            o.setPaymentMethod(PaymentMethod.CASH);
            o.setPaymentStatus(PaymentStatus.PAID);
        } else if ("CASH".equalsIgnoreCase(req.paymentMethod())) {
            o.setPaymentMethod(PaymentMethod.CASH);
            o.setPaymentStatus(PaymentStatus.UNPAID);
        } else {
            o.setPaymentMethod(PaymentMethod.ONLINE_TEST);
            o.setPaymentStatus(PaymentStatus.PAID);
        }

        // 7. Persist batches (new or joined) and order lines
        BigDecimal total = BigDecimal.ZERO;
        Map<Long, Station> stationById = new HashMap<>();
        stations.findByCanteenIdOrderById(canteen.getId()).forEach(s -> stationById.put(s.getId(), s));
        for (LinePlan lp : plan.lines()) {
            MenuItem m = itemById.get(lp.line().menuItemId());
            for (Allocation a : lp.allocations()) {
                Batch b;
                if (a.joined() && a.existingBatchId() != null) {
                    b = batches.findById(a.existingBatchId()).orElseThrow();
                    b.setFilled(b.getFilled() + a.qty());
                } else {
                    b = new Batch();
                    b.setStation(stationById.get(a.stationId()));
                    b.setUnitNo(a.unitIndex() + 1);
                    b.setMenuItem(m);
                    b.setBatchDate(date);
                    b.setStartAt(a.startAt());
                    b.setFinishAt(a.finishAt());
                    b.setCapacity(a.batchCapacity());
                    b.setFilled(a.qty());
                    b.setStatus(BatchStatus.OPEN);
                }
                b = batches.save(b);
                OrderItem oi = new OrderItem();
                oi.setMenuItem(m);
                oi.setBatch(b);
                oi.setQty(a.qty());
                oi.setUnitPrice(m.getPrice());
                oi.setStartAt(a.startAt());
                oi.setFinishAt(a.finishAt());
                o.addItem(oi);
                total = total.add(m.getPrice().multiply(BigDecimal.valueOf(a.qty())));
            }
        }
        o.setTotalAmount(total);
        o = orders.save(o);

        // 8. Sign QR (needs order id), forecast dataset rows
        String payload = qr.sign(new QrSigner.Claims(o.getId(), o.getTokenNo(), canteen.getId(), slot.getId()));
        o.setQrSignature(QrSigner.signatureOf(payload));
        for (Map.Entry<Long, Integer> e : qtyByItem.entrySet()) {
            demand.save(new DemandFact(o.getId(), canteen.getId(), e.getKey(), date, slot.getStartTime(), channel, e.getValue()));
        }

        // 9. Push to the ordering device and kitchen
        OrderView view = OrderView.of(o, payload, now);
        live.order(o.getTrackCode(), view);
        live.kitchen(canteen.getId(), "placed");
        return view;
    }

    /** Cancel before cooking starts. Releases slot and stock; removes forecast rows entirely. */
    @Transactional
    public OrderView cancel(AuthUser actor, Long orderId) {
        LocalDateTime now = com.foodnova.scheduler.ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));
        Order o = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("order"));
        requireOwner(actor, o);
        sequences.lock(o.getCanteen().getId(), o.getOrderDate());  // same lock as place()
        if (o.getStatus() != OrderStatus.PLACED || o.getItems().stream().anyMatch(i -> !i.getStartAt().isAfter(now)))
            throw ApiException.conflict("TOO_LATE_TO_CANCEL", "Cooking has started, so this order can't be cancelled");

        Slot slot = slots.lockById(o.getSlot().getId()).orElseThrow();
        if (o.getChannel() == Channel.WALKIN) slot.setWalkinBooked(Math.max(0, slot.getWalkinBooked() - 1));
        else slot.setOnlineBooked(Math.max(0, slot.getOnlineBooked() - 1));

        for (OrderItem i : o.getItems()) {
            MenuItem m = i.getMenuItem();
            if (m.getStockDate().equals(o.getOrderDate())) m.setStockLeft(m.getStockLeft() + i.getQty());
            Batch b = i.getBatch();
            if (b != null) {
                b.setFilled(Math.max(0, b.getFilled() - i.getQty()));
                i.setBatch(null);
                if (b.getFilled() == 0 && b.getStatus() == BatchStatus.OPEN) {
                    orders.flush();
                    batches.delete(b);   // frees the station time for others
                }
            }
        }
        o.setStatus(OrderStatus.CANCELLED);
        o.setCancelledAt(now);
        demand.deleteByOrderId(o.getId());   // excluded from forecast, not just flagged
        events.save(new OrderEvent(o.getId(), "CANCELLED", "Cancelled by " + o.getChannel().name().toLowerCase(),
                actorName(actor), now));

        OrderView view = OrderView.of(o, null, now);
        live.order(o.getTrackCode(), view);
        live.kitchen(o.getCanteen().getId(), "cancelled");
        return view;
    }

    @Transactional(readOnly = true)
    public List<OrderView> history(AuthUser actor) {
        LocalDateTime now = com.foodnova.scheduler.ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));
        List<Order> list = actor.isGuest()
                ? orders.findTop20ByGuestSessionIdOrderByPlacedAtDesc(actor.guestId())
                : orders.findTop20ByUserIdOrderByPlacedAtDesc(actor.userId());
        return list.stream().map(o -> OrderView.of(o, payloadIfOpen(o), now)).toList();
    }

    @Transactional(readOnly = true)
    public OrderView track(String trackCode) {
        Order o = orders.findByTrackCode(trackCode).orElseThrow(() -> ApiException.notFound("order"));
        return OrderView.of(o, payloadIfOpen(o), LocalDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public String qrPayload(String trackCode) {
        Order o = orders.findByTrackCode(trackCode).orElseThrow(() -> ApiException.notFound("order"));
        String p = payloadIfOpen(o);
        if (p == null) throw ApiException.conflict("NO_QR", "This order is closed");
        return p;
    }

    /** Re-derive the signed payload (deterministic for Ed25519) for orders still to be collected. */
    String payloadIfOpen(Order o) {
        if (!o.getStatus().isOpen() || o.getQrSignature() == null) return null;
        return qr.sign(new QrSigner.Claims(o.getId(), o.getTokenNo(), o.getCanteen().getId(), o.getSlot().getId()));
    }

    private void requireOwner(AuthUser actor, Order o) {
        boolean ok = actor.isGuest()
                ? o.getGuestSession() != null && o.getGuestSession().getId().equals(actor.guestId())
                : actor.is("STUDENT") ? o.getUser() != null && o.getUser().getId().equals(actor.userId())
                : actor.is("ADMIN") || ((actor.is("COUNTER") || actor.is("KITCHEN"))
                        && o.getCanteen().getId().equals(actor.canteenId()));
        if (!ok) throw ApiException.forbidden("Not your order");
    }

    private String newTrackCode() {
        byte[] b = new byte[12];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    private static String actorName(AuthUser a) {
        return a.isGuest() ? "guest:" + a.guestId() : a.role().toLowerCase() + ":" + a.userId();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
