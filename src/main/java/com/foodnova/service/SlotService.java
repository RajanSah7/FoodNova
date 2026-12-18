package com.foodnova.service;

import com.foodnova.domain.Canteen;
import com.foodnova.domain.MenuItem;
import com.foodnova.domain.Slot;
import com.foodnova.repo.CanteenRepository;
import com.foodnova.repo.MenuItemRepository;
import com.foodnova.repo.SlotRepository;
import com.foodnova.scheduler.CartLine;
import com.foodnova.scheduler.KitchenScheduler;
import com.foodnova.scheduler.StationLoad;
import com.foodnova.seed.SeedData;
import com.foodnova.seed.SeedSource;
import com.foodnova.seed.SlotGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

/**
 * Slot availability ("how busy", predicted pickup time) and the daily rollover:
 * create today's and tomorrow's slots and reset daily stock.
 */
@Service
@Order(2)
public class SlotService implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SlotService.class);

    private final CanteenRepository canteens;
    private final SlotRepository slots;
    private final MenuItemRepository menu;
    private final SlotGenerator generator;
    private final SeedSource seed;
    private final KitchenState kitchen;
    private final KitchenScheduler scheduler = new KitchenScheduler();
    private final Clock clock;
    private final boolean openNow;

    public SlotService(CanteenRepository canteens, SlotRepository slots, MenuItemRepository menu,
                       SlotGenerator generator, SeedSource seed, KitchenState kitchen, Clock clock,
                       @Value("${foodnova.demo.open-now:false}") boolean openNow) {
        this.canteens = canteens;
        this.slots = slots;
        this.menu = menu;
        this.generator = generator;
        this.seed = seed;
        this.kitchen = kitchen;
        this.clock = clock;
        this.openNow = openNow;
    }

    public record Recommendation(Long canteenId, String code, String name, String nameTa, String location,
                                 Long slotId, LocalTime slotStart, LocalDateTime readyAt, Integer waitMin,
                                 List<String> missing) {}

    /**
     * Phase 7: for THIS cart (item codes, so it works across canteens), the earliest
     * pickup each canteen can offer right now. Each canteen's station load already
     * holds every in-flight order's batches, so as people follow the advice the
     * recommended canteen fills up and the advice moves on: no herding.
     */
    @Transactional(readOnly = true)
    public List<Recommendation> recommend(Map<String, Integer> cartByCode) {
        LocalDateTime now = com.foodnova.scheduler.ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));
        List<Recommendation> out = new ArrayList<>();
        for (Canteen c : canteens.findAll()) {
            List<CartLine> lines = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            Map<String, MenuItem> byCode = new HashMap<>();
            menu.findByCanteenIdOrderById(c.getId()).forEach(m -> byCode.put(m.getCode(), m));
            cartByCode.forEach((code, q) -> {
                MenuItem m = byCode.get(code);
                if (m == null || !m.isAvailable() || m.getStockLeft() < q) missing.add(code);
                else lines.add(new CartLine(m.getId(), m.getStation().getId(), m.getPrepTimeMin(), m.getBatchSize(), q));
            });
            Slot best = null; LocalDateTime bestReady = null;
            if (missing.isEmpty() && !lines.isEmpty()) {
                Map<Long, StationLoad> loads = kitchen.load(c.getId(), now.toLocalDate());
                for (Slot s : slots.findByCanteenIdAndSlotDateOrderByStartTime(c.getId(), now.toLocalDate())) {
                    if (!s.endAt().isAfter(now) || !s.hasOnlineRoom()) continue;
                    LocalDateTime r = scheduler.schedule(lines, loads, s.startAt(), now, c.getBufferMin()).readyAt();
                    if (bestReady == null || r.isBefore(bestReady)) { best = s; bestReady = r; }
                }
            }
            out.add(new Recommendation(c.getId(), c.getCode(), c.getName(), c.getNameTa(), c.getLocation(),
                    best == null ? null : best.getId(), best == null ? null : best.getStartTime(), bestReady,
                    bestReady == null ? null : (int) java.time.Duration.between(now, bestReady).toMinutes(), missing));
        }
        out.sort(Comparator.comparing((Recommendation r) -> r.waitMin() == null ? Integer.MAX_VALUE : r.waitMin()));
        return out;
    }

    public record SlotView(Long id, LocalDate date, LocalTime start, LocalTime end,
                           String busy, int busyPct, boolean open, int onlineLeft, int walkinLeft,
                           LocalDateTime estimatedReadyAt) {}

    @Override
    public void run(ApplicationArguments args) {
        rollover();
    }

    /** Midnight rollover, plus a 5-minute tick that keeps the demo window rolling. */
    @Scheduled(cron = "0 1 0 * * *", zone = "${foodnova.zone:Asia/Kolkata}")
    public void midnight() {
        rollover();
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
    public void tick() {
        if (openNow) rollover();
    }

    @Transactional
    public void rollover() {
        LocalDate today = LocalDate.now(clock);
        List<SeedData.Window> windows = seed.get().serviceWindows();
        for (Canteen c : canteens.findAll()) {
            generator.ensure(c, today, windows);
            generator.ensure(c, today.plusDays(1), windows);
            if (openNow) addRollingWindow(c, today);
            for (MenuItem m : menu.findByCanteenIdOrderById(c.getId())) {
                if (m.getStockDate().isBefore(today)) {
                    m.setStockLeft(m.getStockStart());
                    m.setStockDate(today);
                }
            }
        }
        log.info("Rollover done for {} (demo open-now={})", today, openNow);
    }

    /** Demo mode: make sure there are bookable slots from now for the next 3 hours. */
    private void addRollingWindow(Canteen c, LocalDate today) {
        LocalTime now = LocalTime.now(clock);
        int step = c.getSlotMinutes();
        int startMin = (now.getHour() * 60 + now.getMinute()) / step * step;
        int endMin = Math.min(startMin + 180, 24 * 60 - step);
        Set<LocalTime> existing = new HashSet<>();
        slots.findByCanteenIdAndSlotDateOrderByStartTime(c.getId(), today).forEach(s -> existing.add(s.getStartTime()));
        List<Slot> add = new ArrayList<>();
        for (int m = startMin; m <= endMin - step; m += step) {
            LocalTime t = LocalTime.of(m / 60, m % 60);
            if (existing.contains(t)) continue;
            Slot s = new Slot();
            s.setCanteen(c);
            s.setSlotDate(today);
            s.setStartTime(t);
            s.setEndTime(t.plusMinutes(step));
            s.setCapacity(c.getSlotCapacity());
            s.setWalkinReserve(SlotGenerator.walkinReserve(c));
            add.add(s);
        }
        slots.saveAll(add);
    }

    /**
     * Slots for a canteen and date. If a cart is supplied (itemId -> qty), each
     * slot also carries the pickup time that cart would get now, via a dry run of
     * the real scheduler against current station load. Nothing is reserved.
     */
    @Transactional(readOnly = true)
    public List<SlotView> list(Long canteenId, LocalDate date, Map<Long, Integer> cart) {
        Canteen c = canteens.findById(canteenId).orElseThrow(() -> com.foodnova.web.ApiException.notFound("canteen"));
        LocalDateTime now = com.foodnova.scheduler.ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));
        List<CartLine> lines = new ArrayList<>();
        if (cart != null && !cart.isEmpty()) {
            for (MenuItem m : menu.findAllById(cart.keySet())) {
                if (!m.getCanteen().getId().equals(canteenId)) continue;
                int q = cart.getOrDefault(m.getId(), 0);
                if (q > 0) lines.add(new CartLine(m.getId(), m.getStation().getId(), m.getPrepTimeMin(), m.getBatchSize(), q));
            }
        }
        Map<Long, StationLoad> loads = lines.isEmpty() ? Map.of() : kitchen.load(canteenId, date);

        List<SlotView> out = new ArrayList<>();
        for (Slot s : slots.findByCanteenIdAndSlotDateOrderByStartTime(canteenId, date)) {
            boolean open = s.endAt().isAfter(now);
            int pct = (int) Math.round(100.0 * s.totalBooked() / s.getCapacity());
            int onlineLeft = Math.max(0, s.onlineCapacity() - s.getOnlineBooked());
            int walkinLeft = Math.max(0, s.getCapacity() - s.totalBooked());
            String busy = !open ? "CLOSED" : onlineLeft == 0 && walkinLeft == 0 ? "FULL"
                    : pct >= 85 ? "ALMOST_FULL" : pct >= 50 ? "BUSY" : "QUIET";
            LocalDateTime eta = null;
            if (open && !lines.isEmpty()) {
                eta = scheduler.schedule(lines, loads, s.startAt(), now, c.getBufferMin()).readyAt();
            }
            out.add(new SlotView(s.getId(), s.getSlotDate(), s.getStartTime(), s.getEndTime(), busy, pct, open,
                    onlineLeft, walkinLeft, eta));
        }
        return out;
    }
}
