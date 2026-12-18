package com.foodnova.service;

import com.foodnova.domain.*;
import com.foodnova.repo.*;
import com.foodnova.scheduler.ReadyTimePolicy;
import com.foodnova.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Kitchen flow and live re-estimation.
 *
 * Batches go OPEN -> COOKING automatically at their planned start. The cook's
 * one confirm action is "Done" on a batch, which covers every order in it.
 * When all of an order's food is cooked, its card asks for one more confirm,
 * "On shelf", which makes the order READY and tells the customer.
 *
 * reproject() runs after every kitchen action and every 30 s:
 *  - an overrunning batch pushes later batches on the same unit back;
 *  - each open order's estimate is recomputed;
 *  - the displayed time only moves earlier (ReadyTimePolicy);
 *  - once the buffer is used up the order is DELAYED, the customer is told
 *    once, and the event is logged for the reliability report.
 */
@Service
public class KitchenService {
    private static final Logger log = LoggerFactory.getLogger(KitchenService.class);
    private static final List<OrderStatus> ACTIVE = List.of(OrderStatus.PLACED, OrderStatus.COOKING, OrderStatus.DELAYED);

    private final CanteenRepository canteens;
    private final StationRepository stations;
    private final BatchRepository batches;
    private final OrderItemRepository orderItems;
    private final OrderRepository orders;
    private final OrderEventRepository events;
    private final OrderService orderService;
    private final LiveUpdates live;
    private final Clock clock;

    public KitchenService(CanteenRepository canteens, StationRepository stations, BatchRepository batches,
                          OrderItemRepository orderItems, OrderRepository orders, OrderEventRepository events,
                          OrderService orderService, LiveUpdates live, Clock clock) {
        this.canteens = canteens;
        this.stations = stations;
        this.batches = batches;
        this.orderItems = orderItems;
        this.orders = orders;
        this.events = events;
        this.orderService = orderService;
        this.live = live;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- views

    /** canFinish: cooking now, or the next batch on a unit that is idle (the cook may get ahead). */
    public record BatchView(Long id, Long menuItemId, String item, String itemTa, String icon, int unit,
                            LocalDateTime startAt, LocalDateTime finishAt, int filled, int capacity,
                            String status, boolean late, boolean canFinish, List<String> tokens) {}

    public record StationView(Long id, String code, String name, String nameTa, int units, List<BatchView> batches) {}

    public record OrderCard(Long id, String token, String channel, String status, String stage, String shelf,
                            LocalDateTime readyAt, boolean paid, List<OrderView.Line> items, int itemsDone, int itemsTotal) {}

    public record Board(Long canteenId, String canteenName, String canteenNameTa, LocalDateTime now,
                        List<StationView> stations, List<OrderCard> orders) {}

    @Transactional(readOnly = true)
    public Board board(Long canteenId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        Canteen c = canteens.findById(canteenId).orElseThrow(() -> ApiException.notFound("canteen"));

        List<StationView> sv = new ArrayList<>();
        for (Station st : stations.findByCanteenIdOrderById(canteenId)) {
            List<BatchView> bv = new ArrayList<>();
            List<Batch> live = batches.findByStationIdAndBatchDateAndStatusInOrderByStartAt(st.getId(), today,
                    List.of(BatchStatus.OPEN, BatchStatus.COOKING));
            Set<Integer> busyUnits = new HashSet<>();
            live.stream().filter(b -> b.getStatus() == BatchStatus.COOKING).forEach(b -> busyUnits.add(b.getUnitNo()));
            Set<Integer> nextOffered = new HashSet<>();
            for (Batch b : live) {
                if (b.getFilled() == 0) continue;
                boolean canFinish = b.getStatus() == BatchStatus.COOKING
                        || (!busyUnits.contains(b.getUnitNo()) && nextOffered.add(b.getUnitNo()));
                List<String> tokens = orderItems.findByBatchId(b.getId()).stream()
                        .map(oi -> oi.getOrder().getTokenNo() + (oi.getQty() > 1 ? "×" + oi.getQty() : ""))
                        .distinct().toList();
                bv.add(new BatchView(b.getId(), b.getMenuItem().getId(), b.getMenuItem().getName(), b.getMenuItem().getNameTa(),
                        b.getMenuItem().getIcon(), b.getUnitNo(), b.getStartAt(), b.getFinishAt(), b.getFilled(),
                        b.getCapacity(), b.getStatus().name(), b.getFinishAt().isBefore(now), canFinish, tokens));
            }
            sv.add(new StationView(st.getId(), st.getCode(), st.getName(), st.getNameTa(), st.getUnits(), bv));
        }

        List<OrderCard> cards = new ArrayList<>();
        for (Order o : orders.findByCanteenDateStatuses(canteenId, today,
                List.of(OrderStatus.PLACED, OrderStatus.COOKING, OrderStatus.DELAYED, OrderStatus.READY))) {
            int total = o.getItems().size();
            int done = (int) o.getItems().stream().filter(this::itemDone).count();
            String stage = o.getStatus() == OrderStatus.READY ? "ON_SHELF"
                    : done == total ? "PACK" : o.getStatus() == OrderStatus.PLACED ? "WAITING" : "COOKING";
            cards.add(new OrderCard(o.getId(), o.getTokenNo(), o.getChannel().name(), o.getStatus().name(), stage,
                    o.getShelf(), o.getDisplayedReadyAt(), o.getPaymentStatus() == PaymentStatus.PAID,
                    OrderView.of(o, null, now).items(), done, total));
        }
        return new Board(c.getId(), c.getName(), c.getNameTa(), now, sv, cards);
    }

    private boolean itemDone(OrderItem i) {
        return i.getBatch() != null && i.getBatch().getStatus() == BatchStatus.DONE;
    }

    // ---------------------------------------------------------------- actions

    /** The cook's one confirm: this batch is cooked. */
    @Transactional
    public void batchDone(Long canteenId, Long batchId, String actor) {
        LocalDateTime now = LocalDateTime.now(clock);
        Batch b = batches.findById(batchId).orElseThrow(() -> ApiException.notFound("batch"));
        if (!b.getStation().getCanteen().getId().equals(canteenId)) throw ApiException.forbidden("Other canteen");
        if (b.getStatus() == BatchStatus.DONE) return;
        if (b.getStatus() == BatchStatus.OPEN) b.setStartAt(min(b.getStartAt(), now));
        b.setStatus(BatchStatus.DONE);
        b.setFinishAt(now);        // actual finish: may be earlier or later than planned
        for (OrderItem oi : orderItems.findByBatchId(b.getId())) oi.setFinishAt(now);
        reproject(canteenId);
    }

    /** Order card confirm: packed and on the shelf. Customer is told it's ready. */
    @Transactional
    public void onShelf(Long canteenId, Long orderId, String actor) {
        LocalDateTime now = LocalDateTime.now(clock);
        Order o = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("order"));
        if (!o.getCanteen().getId().equals(canteenId)) throw ApiException.forbidden("Other canteen");
        if (!ACTIVE.contains(o.getStatus())) return;
        // Anything still marked cooking for this order is evidently done.
        for (OrderItem oi : o.getItems()) {
            Batch b = oi.getBatch();
            if (b != null && b.getStatus() != BatchStatus.DONE) {
                b.setStatus(BatchStatus.DONE);
                b.setFinishAt(min(b.getFinishAt(), now));
            }
        }
        boolean wasDelayed = o.getStatus() == OrderStatus.DELAYED;
        o.setStatus(OrderStatus.READY);
        o.setReadyAt(now);
        if (now.isBefore(o.getDisplayedReadyAt())) o.setDisplayedReadyAt(now);  // earlier is allowed
        if (now.isAfter(o.getPromisedReadyAt()) && !wasDelayed) {
            events.save(new OrderEvent(o.getId(), "LATE_READY",
                    "Ready " + Duration.between(o.getPromisedReadyAt(), now).toMinutes() + " min after promised", actor, now));
        }
        push(o, now);
        reproject(canteenId);
    }

    // ---------------------------------------------------------------- re-estimation

    @Scheduled(fixedDelay = 30_000, initialDelay = 20_000)
    @Transactional
    public void tick() {
        for (Canteen c : canteens.findAll()) reproject(c.getId());
    }

    /** Re-time today's unfinished batches against reality and update every open order. */
    @Transactional
    public void reproject(Long canteenId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        Canteen canteen = canteens.findById(canteenId).orElseThrow();
        Set<Long> touchedOrders = new HashSet<>();

        for (Station st : stations.findByCanteenIdOrderById(canteenId)) {
            List<Batch> list = batches.findByStationIdAndBatchDateOrderByStartAt(st.getId(), today);
            Map<Integer, LocalDateTime> unitFree = new HashMap<>();
            for (Batch b : list) {
                if (b.getFilled() == 0 && b.getStatus() == BatchStatus.OPEN) continue;
                int unit = b.getUnitNo();
                LocalDateTime free = unitFree.get(unit);
                int prep = b.getMenuItem().getPrepTimeMin();
                if (b.getStatus() == BatchStatus.OPEN) {
                    LocalDateTime start = free != null && free.isAfter(b.getStartAt()) ? free : b.getStartAt();
                    if (!start.equals(b.getStartAt())) {
                        b.setStartAt(start);
                        b.setFinishAt(start.plusMinutes(prep));
                        retimeItems(b, touchedOrders);
                    }
                    if (!b.getStartAt().isAfter(now)) b.setStatus(BatchStatus.COOKING);   // auto-advance
                } else if (b.getStatus() == BatchStatus.COOKING && b.getFinishAt().isBefore(now)) {
                    // Overrunning: not confirmed done yet. Assume it finishes now; it pushes the next batch.
                    b.setFinishAt(ReadyTimePolicy.ceilMinute(now));
                    retimeItems(b, touchedOrders);
                }
                LocalDateTime end = b.getFinishAt();
                if (free == null || end.isAfter(free)) unitFree.put(unit, end);
            }
        }

        for (Order o : orders.findByCanteenDateStatuses(canteenId, today, ACTIVE)) {
            LocalDateTime lastFinish = o.getItems().stream().map(OrderItem::getFinishAt)
                    .max(LocalDateTime::compareTo).orElse(now);
            LocalDateTime estimate = lastFinish.plusMinutes(canteen.getBufferMin());
            boolean anyCooking = o.getItems().stream().anyMatch(i -> i.getBatch() != null && i.getBatch().getStatus() != BatchStatus.OPEN);
            boolean changed = false;

            if (o.getStatus() == OrderStatus.PLACED && anyCooking) { o.setStatus(OrderStatus.COOKING); changed = true; }

            ReadyTimePolicy.Decision d = ReadyTimePolicy.apply(o.getDisplayedReadyAt(), estimate, canteen.getBufferMin());
            if (!d.displayed().equals(o.getDisplayedReadyAt())) changed = true;
            o.setDisplayedReadyAt(d.displayed());
            o.setEstimatedReadyAt(d.estimated());

            // Reality broke past the buffer: either the estimate says so, or the shown time has passed unready.
            boolean late = d.outcome() == ReadyTimePolicy.Outcome.DELAYED || now.isAfter(o.getDisplayedReadyAt());
            if (late && o.getStatus() != OrderStatus.DELAYED) {
                o.setStatus(OrderStatus.DELAYED);
                changed = true;
                if (!o.isDelayNotified()) {
                    o.setDelayNotified(true);
                    events.save(new OrderEvent(o.getId(), "DELAYED", "Shown " + o.getDisplayedReadyAt().toLocalTime()
                            + ", now expected " + d.estimated().toLocalTime(), "system", now));
                }
            }
            if (changed || touchedOrders.contains(o.getId())) push(o, now);
        }
        live.kitchen(canteenId, "reproject");
    }

    private void retimeItems(Batch b, Set<Long> touched) {
        for (OrderItem oi : orderItems.findByBatchId(b.getId())) {
            oi.setStartAt(b.getStartAt());
            oi.setFinishAt(b.getFinishAt());
            touched.add(oi.getOrder().getId());
        }
    }

    private void push(Order o, LocalDateTime now) {
        live.order(o.getTrackCode(), OrderView.of(o, orderService.payloadIfOpen(o), now));
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }
}
