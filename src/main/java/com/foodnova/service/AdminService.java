package com.foodnova.service;

import com.foodnova.domain.*;
import com.foodnova.repo.*;
import com.foodnova.scheduler.Depletion;
import com.foodnova.scheduler.ReadyTimePolicy;
import com.foodnova.security.AuthUser;
import com.foodnova.web.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/** Admin: menu, stock depletion, forecast, sales, peak load, fairness, reliability. */
@Service
public class AdminService {
    public static final int RATE_WINDOW_MIN = 30;
    public static final int ALERT_MIN = 30;

    private final MenuItemRepository menu;
    private final SlotRepository slots;
    private final OrderService orderService;
    private final GuestSessionRepository guests;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public AdminService(MenuItemRepository menu, SlotRepository slots, OrderService orderService,
                        GuestSessionRepository guests, UserRepository users, JdbcTemplate jdbc, Clock clock) {
        this.menu = menu;
        this.slots = slots;
        this.orderService = orderService;
        this.guests = guests;
        this.users = users;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---------------- menu ----------------
    public record MenuRow(Long id, String name, String nameTa, String icon, String station, BigDecimal price,
                          boolean available, int stockStart, int stockLeft, int prepMin, int batchSize) {}

    public record MenuUpdate(BigDecimal price, Boolean available, Integer stockLeft, Integer stockStart) {}

    @Transactional(readOnly = true)
    public List<MenuRow> menu(Long canteenId) {
        return menu.findByCanteenIdOrderById(canteenId).stream().map(m -> new MenuRow(m.getId(), m.getName(), m.getNameTa(),
                m.getIcon(), m.getStation().getName(), m.getPrice(), m.isAvailable(), m.getStockStart(), m.getStockLeft(),
                m.getPrepTimeMin(), m.getBatchSize())).toList();
    }

    @Transactional
    public void updateMenu(Long id, MenuUpdate u) {
        MenuItem m = menu.findById(id).orElseThrow(() -> ApiException.notFound("item"));
        if (u.price() != null) {
            if (u.price().signum() <= 0) throw ApiException.bad("INVALID", "Price must be positive");
            m.setPrice(u.price());
        }
        if (u.available() != null) m.setAvailable(u.available());
        if (u.stockStart() != null && u.stockStart() >= 0) m.setStockStart(u.stockStart());
        if (u.stockLeft() != null && u.stockLeft() >= 0) m.setStockLeft(u.stockLeft());
    }

    // ---------------- stock depletion ----------------
    public record StockRow(Long id, String name, String nameTa, String icon, int stockStart, int stockLeft,
                           int soldLast30, double perMinute, Integer minutesLeft, LocalDateTime sellOutAt, String level) {}

    @Transactional(readOnly = true)
    public Map<String, Object> stock(Long canteenId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDateTime serviceEnd = slots.findByCanteenIdAndSlotDateOrderByStartTime(canteenId, today).stream()
                .map(Slot::endAt).max(LocalDateTime::compareTo).orElse(now);
        Map<Long, Integer> recent = new HashMap<>();
        jdbc.query("SELECT oi.menu_item_id, SUM(oi.qty) q FROM order_item oi JOIN customer_order o ON o.id = oi.order_id " +
                        "WHERE o.canteen_id = ? AND o.order_date = ? AND o.status <> 'CANCELLED' AND o.placed_at >= ? GROUP BY oi.menu_item_id",
                rs -> { recent.put(rs.getLong(1), rs.getInt(2)); },
                canteenId, Date.valueOf(today), Timestamp.valueOf(now.minusMinutes(RATE_WINDOW_MIN)));
        List<StockRow> rows = new ArrayList<>();
        for (MenuItem m : menu.findByCanteenIdOrderById(canteenId)) {
            int sold = recent.getOrDefault(m.getId(), 0);
            Depletion.Result r = Depletion.compute(m.getStockLeft(), sold, RATE_WINDOW_MIN, now, serviceEnd, ALERT_MIN);
            rows.add(new StockRow(m.getId(), m.getName(), m.getNameTa(), m.getIcon(), m.getStockStart(), m.getStockLeft(),
                    sold, Math.round(r.perMinute() * 100) / 100.0, r.minutesLeft(), r.sellOutAt(), r.level().name()));
        }
        Map<String, Integer> rank = Map.of("SOLD_OUT", 0, "ALERT", 1, "WARN", 2, "OK", 3);
        rows.sort(Comparator.comparingInt((StockRow x) -> rank.get(x.level()))
                .thenComparing(x -> x.minutesLeft() == null ? Integer.MAX_VALUE : x.minutesLeft()));
        return Map.of("now", now, "serviceEnd", serviceEnd, "windowMin", RATE_WINDOW_MIN, "items", rows);
    }

    // ---------------- forecast (moving average; cancelled orders are not in demand_fact) ----------------
    @Transactional(readOnly = true)
    public Map<String, Object> forecast(Long canteenId) {
        LocalDate today = LocalDate.now(clock);
        LocalDate target = today.plusDays(1);
        LocalDate from = today.minusDays(28);
        Map<Long, Map<LocalDate, Integer>> byItem = new HashMap<>();
        jdbc.query("SELECT menu_item_id, sale_date, SUM(qty) FROM demand_fact WHERE canteen_id = ? AND sale_date >= ? AND sale_date < ? " +
                        "GROUP BY menu_item_id, sale_date",
                rs -> { byItem.computeIfAbsent(rs.getLong(1), k -> new HashMap<>()).put(rs.getDate(2).toLocalDate(), rs.getInt(3)); },
                canteenId, Date.valueOf(from), Date.valueOf(today));
        Integer excluded = jdbc.queryForObject("SELECT COUNT(*) FROM customer_order WHERE canteen_id = ? AND status = 'CANCELLED' AND order_date >= ?",
                Integer.class, canteenId, Date.valueOf(from));

        List<LocalDate> last7 = new ArrayList<>();
        for (int d = 7; d >= 1; d--) last7.add(today.minusDays(d));
        List<Map<String, Object>> items = new ArrayList<>();
        for (MenuItem m : menu.findByCanteenIdOrderById(canteenId)) {
            Map<LocalDate, Integer> series = byItem.getOrDefault(m.getId(), Map.of());
            List<Integer> s7 = last7.stream().map(d -> series.getOrDefault(d, 0)).toList();
            double ma7 = s7.stream().mapToInt(Integer::intValue).average().orElse(0);
            double sameDay = 0; int n = 0;
            for (int w = 1; w <= 4; w++) {
                LocalDate d = target.minusWeeks(w);
                if (!d.isBefore(from) && d.isBefore(today)) { sameDay += series.getOrDefault(d, 0); n++; }
            }
            sameDay = n == 0 ? ma7 : sameDay / n;
            int forecast = (int) Math.round(0.5 * ma7 + 0.5 * sameDay);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", m.getId()); row.put("name", m.getName()); row.put("nameTa", m.getNameTa()); row.put("icon", m.getIcon());
            row.put("last7", s7); row.put("movingAvg7", Math.round(ma7 * 10) / 10.0);
            row.put("sameWeekdayAvg", Math.round(sameDay * 10) / 10.0);
            row.put("forecast", forecast); row.put("stockStart", m.getStockStart());
            row.put("suggestedStock", (int) Math.ceil(forecast * 1.1));
            items.add(row);
        }
        return Map.of("target", target, "days", last7, "items", items, "cancelledExcluded", excluded == null ? 0 : excluded,
                "method", "0.5 × 7-day moving average + 0.5 × same-weekday average (last 4 weeks); cancelled orders removed from the dataset");
    }

    // ---------------- sales ----------------
    @Transactional(readOnly = true)
    public Map<String, Object> sales(Long canteenId, int days) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(days - 1L);
        List<Map<String, Object>> daily = jdbc.queryForList("SELECT order_date AS day, COUNT(*) AS orders, SUM(total_amount) AS revenue " +
                "FROM customer_order WHERE canteen_id = ? AND order_date >= ? AND status NOT IN ('CANCELLED') GROUP BY order_date ORDER BY order_date",
                canteenId, Date.valueOf(from));
        List<Map<String, Object>> byItem = jdbc.queryForList("SELECT m.icon, m.name, m.name_ta AS nameTa, SUM(oi.qty) AS qty, SUM(oi.qty * oi.unit_price) AS revenue " +
                "FROM order_item oi JOIN customer_order o ON o.id = oi.order_id JOIN menu_item m ON m.id = oi.menu_item_id " +
                "WHERE o.canteen_id = ? AND o.order_date >= ? AND o.status <> 'CANCELLED' GROUP BY m.id, m.icon, m.name, m.name_ta ORDER BY revenue DESC",
                canteenId, Date.valueOf(from));
        List<Map<String, Object>> byChannel = jdbc.queryForList("SELECT channel, COUNT(*) AS orders, SUM(total_amount) AS revenue " +
                "FROM customer_order WHERE canteen_id = ? AND order_date >= ? AND status <> 'CANCELLED' GROUP BY channel",
                canteenId, Date.valueOf(from));
        return Map.of("from", from, "to", today, "daily", daily, "byItem", byItem, "byChannel", byChannel);
    }

    // ---------------- peak load ----------------
    @Transactional(readOnly = true)
    public Map<String, Object> peak(Long canteenId) {
        LocalDate today = LocalDate.now(clock);
        List<Map<String, Object>> hist = jdbc.queryForList("SELECT s.start_time AS start, " +
                "COUNT(o.id) / COUNT(DISTINCT s.slot_date) AS avgOrders, MAX(s.capacity) AS capacity, MAX(s.walkin_reserve) AS walkinReserve " +
                "FROM slot s LEFT JOIN customer_order o ON o.slot_id = s.id AND o.status <> 'CANCELLED' " +
                "WHERE s.canteen_id = ? AND s.slot_date < ? AND s.slot_date >= ? AND DAYOFWEEK(s.slot_date) BETWEEN 2 AND 6 " +
                "GROUP BY s.start_time ORDER BY s.start_time", canteenId, Date.valueOf(today), Date.valueOf(today.minusDays(28)));
        List<Map<String, Object>> now = jdbc.queryForList("SELECT start_time AS start, online_booked AS online, walkin_booked AS walkin, capacity " +
                "FROM slot WHERE canteen_id = ? AND slot_date = ? ORDER BY start_time", canteenId, Date.valueOf(today));
        return Map.of("weekdayAverage", hist, "today", now);
    }

    // ---------------- fairness: student / guest / walk-in ----------------
    @Transactional(readOnly = true)
    public Map<String, Object> fairness(Long canteenId, int days) {
        LocalDate from = LocalDate.now(clock).minusDays(days);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT o.channel, COUNT(*) AS orders, " +
                "SUM(o.status = 'CANCELLED') AS cancelled, SUM(o.status = 'NO_SHOW') AS noShow, " +
                "SUM(o.status = 'COLLECTED') AS collected, " +
                "ROUND(100 * SUM(o.status = 'CANCELLED') / COUNT(*), 1) AS cancelRatePct, " +
                "ROUND(100 * SUM(o.status = 'NO_SHOW') / NULLIF(SUM(o.status <> 'CANCELLED'), 0), 1) AS noShowRatePct, " +
                "ROUND(AVG(CASE WHEN o.status <> 'CANCELLED' THEN TIMESTAMPDIFF(MINUTE, s_start.t, o.promised_ready_at) END), 1) AS avgMinAfterSlotStart, " +
                "ROUND(100 * SUM(o.status <> 'CANCELLED' AND o.ready_at > o.promised_ready_at) / NULLIF(SUM(o.status <> 'CANCELLED'), 0), 1) AS lateRatePct, " +
                "ROUND(AVG(o.total_amount), 0) AS avgTicket " +
                "FROM customer_order o JOIN (SELECT id, TIMESTAMP(slot_date, start_time) AS t FROM slot) s_start ON s_start.id = o.slot_id " +
                "WHERE o.canteen_id = ? AND o.order_date >= ? GROUP BY o.channel ORDER BY FIELD(o.channel, 'STUDENT', 'GUEST', 'WALKIN')",
                canteenId, Date.valueOf(from));
        return Map.of("from", from, "days", days, "channels", rows,
                "note", "Same scheduler and same queue for all three. Walk-ins draw on a reserved share of every slot.");
    }

    // ---------------- reliability log ----------------
    @Transactional(readOnly = true)
    public Map<String, Object> reliability(Long canteenId, int days) {
        LocalDateTime from = LocalDate.now(clock).minusDays(days).atStartOfDay();
        List<Map<String, Object>> counts = jdbc.queryForList("SELECT e.type, COUNT(*) AS n FROM order_event e JOIN customer_order o ON o.id = e.order_id " +
                "WHERE o.canteen_id = ? AND e.created_at >= ? GROUP BY e.type ORDER BY n DESC", canteenId, Timestamp.valueOf(from));
        List<Map<String, Object>> recent = jdbc.queryForList("SELECT e.created_at AS at, o.token_no AS token, e.type, e.detail, e.actor " +
                "FROM order_event e JOIN customer_order o ON o.id = e.order_id WHERE o.canteen_id = ? ORDER BY e.id DESC LIMIT 25", canteenId);
        Integer onTime = jdbc.queryForObject("SELECT ROUND(100 * SUM(ready_at <= promised_ready_at) / NULLIF(COUNT(ready_at), 0)) FROM customer_order " +
                "WHERE canteen_id = ? AND order_date >= ? AND ready_at IS NOT NULL", Integer.class, canteenId, Date.valueOf(from.toLocalDate()));
        return Map.of("counts", counts, "recent", recent, "onTimePct", onTime == null ? 0 : onTime);
    }

    // ---------------- demo rush: real orders through the real scheduler ----------------
    public Map<String, Object> rush(AuthUser admin, Long canteenId, int count) {
        Random rnd = new Random();
        List<MenuItem> items = menu.findByCanteenIdOrderById(canteenId).stream().filter(m -> m.isAvailable() && m.getStockLeft() > 0).toList();
        List<String> guestIds = guests.findAll().stream().map(GuestSession::getId).toList();
        List<User> students = users.findAll().stream().filter(u -> u.getRole() == Role.STUDENT).toList();
        LocalDateTime now = ReadyTimePolicy.ceilMinute(LocalDateTime.now(clock));
        List<Slot> open = slots.findByCanteenIdAndSlotDateOrderByStartTime(canteenId, now.toLocalDate()).stream()
                .filter(s -> s.endAt().isAfter(now)).limit(4).toList();
        Map<String, Integer> placed = new TreeMap<>();
        int failed = 0;
        for (int i = 0; i < count && !items.isEmpty() && !open.isEmpty(); i++) {
            double r = rnd.nextDouble();
            Channel ch = r < 0.6 ? Channel.STUDENT : r < 0.8 ? Channel.GUEST : Channel.WALKIN;
            AuthUser actor = switch (ch) {
                case STUDENT -> new AuthUser(students.get(rnd.nextInt(students.size())).getId(), null, "STUDENT", null, "demo");
                case GUEST -> new AuthUser(null, guestIds.get(rnd.nextInt(guestIds.size())), "GUEST", null, "demo");
                case WALKIN -> new AuthUser(admin.userId(), null, "ADMIN", null, "demo");
            };
            // Weighted toward a few popular items so depletion is visible.
            MenuItem m = rnd.nextDouble() < 0.55 ? items.get(rnd.nextInt(Math.min(4, items.size()))) : items.get(rnd.nextInt(items.size()));
            Slot slot = open.get(Math.min(open.size() - 1, (int) Math.floor(Math.abs(rnd.nextGaussian()) * 1.2)));
            try {
                orderService.place(actor, ch, new OrderService.PlaceRequest(canteenId, slot.getId(),
                        List.of(new OrderService.LineRequest(m.getId(), 1 + (rnd.nextDouble() < 0.3 ? 1 : 0))),
                        "ONLINE_TEST", null), "demo-rush-" + i);
                placed.merge(ch.name(), 1, Integer::sum);
            } catch (ApiException e) {
                failed++;
            }
        }
        return Map.of("placed", placed, "refused", failed);
    }
}
