package com.foodnova.seed;

import com.foodnova.domain.*;
import com.foodnova.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/**
 * Loads canteens, stations, menu, users and slots from the seed file into an
 * empty database, then synthesises past orders (students, guests, walk-ins)
 * so the forecast, peak-load and fairness reports have something to show.
 */
@Component
@Order(1)
public class SeedLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);

    private final SeedSource source;
    private final CanteenRepository canteens;
    private final StationRepository stations;
    private final MenuItemRepository menu;
    private final UserRepository users;
    private final SlotRepository slots;
    private final SlotGenerator slotGenerator;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public SeedLoader(SeedSource source, CanteenRepository canteens, StationRepository stations,
                      MenuItemRepository menu, UserRepository users, SlotRepository slots,
                      SlotGenerator slotGenerator, JdbcTemplate jdbc, Clock clock) {
        this.source = source;
        this.canteens = canteens;
        this.stations = stations;
        this.menu = menu;
        this.users = users;
        this.slots = slots;
        this.slotGenerator = slotGenerator;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (canteens.count() > 0) {
            log.info("Seed: database already populated, skipping");
            return;
        }
        SeedData seed = source.get();
        LocalDate today = LocalDate.now(clock);
        Map<String, SeedData.ItemSeed> itemSeeds = new HashMap<>();
        seed.items().forEach(i -> itemSeeds.put(i.code(), i));

        Map<String, Canteen> canteenByCode = new LinkedHashMap<>();
        Map<String, List<MenuItem>> menuByCanteen = new HashMap<>();

        for (SeedData.CanteenSeed cs : seed.canteens()) {
            Canteen c = new Canteen();
            c.setCode(cs.code());
            c.setName(cs.name());
            c.setNameTa(cs.nameTa());
            c.setLocation(cs.location());
            c.setBufferMin(cs.bufferMin());
            c.setShelfCount(cs.shelfCount());
            c.setSlotMinutes(cs.slotMinutes());
            c.setSlotCapacity(cs.slotCapacity());
            c.setWalkinSharePct(cs.walkinSharePct());
            c = canteens.save(c);
            canteenByCode.put(c.getCode(), c);

            Map<String, Station> stationByCode = new HashMap<>();
            for (SeedData.StationSeed ss : cs.stations()) {
                Station s = new Station();
                s.setCanteen(c);
                s.setCode(ss.code());
                s.setName(ss.name());
                s.setNameTa(ss.nameTa());
                s.setUnits(ss.units());
                stationByCode.put(ss.code(), stations.save(s));
            }

            List<MenuItem> items = new ArrayList<>();
            for (String code : cs.items()) {
                SeedData.ItemSeed is = Objects.requireNonNull(itemSeeds.get(code), "Unknown item " + code);
                Station st = Objects.requireNonNull(stationByCode.get(is.station()),
                        "Canteen " + cs.code() + " has no station " + is.station());
                MenuItem m = new MenuItem();
                m.setCanteen(c);
                m.setStation(st);
                m.setCode(is.code());
                m.setName(is.name());
                m.setNameTa(is.nameTa());
                m.setIcon(is.icon());
                m.setPrice(BigDecimal.valueOf(is.price()));
                m.setPrepTimeMin(is.prepMin());
                m.setBatchSize(is.batchSize());
                m.setVeg(is.veg());
                m.setAvailable(true);
                m.setStockStart(is.stock());
                m.setStockLeft(is.stock());
                m.setStockDate(today);
                items.add(menu.save(m));
            }
            menuByCanteen.put(c.getCode(), items);

            slotGenerator.ensure(c, today, seed.serviceWindows());
            slotGenerator.ensure(c, today.plusDays(1), seed.serviceWindows());
        }

        BCryptPasswordEncoder enc = new BCryptPasswordEncoder();
        List<User> students = new ArrayList<>();
        for (SeedData.UserSeed us : seed.users()) {
            User u = new User();
            u.setUsername(us.username());
            u.setPasswordHash(enc.encode(us.password()));
            u.setRole(Role.valueOf(us.role()));
            u.setDisplayName(us.displayName());
            u.setRegisterNo(us.registerNo());
            u.setPhone(us.phone());
            if (us.canteen() != null) u.setCanteen(canteenByCode.get(us.canteen()));
            u = users.save(u);
            if (u.getRole() == Role.STUDENT) students.add(u);
        }

        int orders = new HistoryWriter(seed, itemSeeds, canteenByCode, menuByCanteen, students, today)
                .write();
        log.info("Seed: {} canteens, {} menu items, {} users, {} historical orders loaded",
                canteenByCode.size(), menuByCanteen.values().stream().mapToInt(List::size).sum(),
                seed.users().size(), orders);
    }

    /** Generates past orders with JDBC batch inserts (thousands of rows; JPA would be slow). */
    private class HistoryWriter {
        private final SeedData seed;
        private final SeedData.History h;
        private final Map<String, SeedData.ItemSeed> itemSeeds;
        private final Map<String, Canteen> canteenByCode;
        private final Map<String, List<MenuItem>> menuByCanteen;
        private final List<User> students;
        private final LocalDate today;
        private final Random rnd;

        private final List<Object[]> slotRows = new ArrayList<>();
        private final List<Object[]> guestRows = new ArrayList<>();
        private final List<Object[]> orderRows = new ArrayList<>();
        private final List<Object[]> itemRows = new ArrayList<>();
        private final List<Object[]> factRows = new ArrayList<>();
        private final List<Object[]> eventRows = new ArrayList<>();
        private final List<Object[]> seqRows = new ArrayList<>();
        private final List<String> guestIds = new ArrayList<>();

        private long slotId, orderId, itemId;

        HistoryWriter(SeedData seed, Map<String, SeedData.ItemSeed> itemSeeds, Map<String, Canteen> canteenByCode,
                      Map<String, List<MenuItem>> menuByCanteen, List<User> students, LocalDate today) {
            this.seed = seed;
            this.h = seed.history();
            this.itemSeeds = itemSeeds;
            this.canteenByCode = canteenByCode;
            this.menuByCanteen = menuByCanteen;
            this.students = students;
            this.today = today;
            this.rnd = new Random(h.seed());
        }

        int write() {
            if (h == null || h.days() <= 0) return 0;
            slotId = nextId("slot");
            orderId = 1;
            itemId = 1;
            LocalDateTime created = today.minusDays(h.days() + 1L).atTime(9, 0);
            for (int g = 0; g < 80; g++) {
                String id = UUID.nameUUIDFromBytes(("guest-" + g).getBytes()).toString();
                guestIds.add(id);
                guestRows.add(new Object[]{id, "Visitor " + (g + 1), "90000" + String.format("%05d", g),
                        null, ts(created), ts(created)});
            }

            for (int d = h.days(); d >= 1; d--) {
                LocalDate date = today.minusDays(d);
                boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
                for (Canteen c : canteenByCode.values()) {
                    writeDay(c, date, weekend);
                }
            }

            jdbc.batchUpdate("INSERT INTO slot (id, canteen_id, slot_date, start_time, end_time, capacity, " +
                    "walkin_reserve, online_booked, walkin_booked, version) VALUES (?,?,?,?,?,?,?,?,?,0)", slotRows);
            jdbc.batchUpdate("INSERT INTO guest_session (id, name, phone, device_hash, created_at, last_seen_at) " +
                    "VALUES (?,?,?,?,?,?)", guestRows);
            jdbc.batchUpdate("INSERT INTO daily_sequence (canteen_id, seq_date, last_seq) VALUES (?,?,?)", seqRows);
            jdbc.batchUpdate("INSERT INTO customer_order (id, canteen_id, slot_id, order_date, seq_no, token_no, " +
                    "channel, user_id, guest_session_id, customer_name, status, placed_at, promised_ready_at, " +
                    "displayed_ready_at, estimated_ready_at, ready_at, collected_at, cancelled_at, shelf, " +
                    "total_amount, payment_status, payment_method, track_code, qr_signature, delay_notified, " +
                    "collected_via, version) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,NULL,?,?,0)",
                    orderRows);
            jdbc.batchUpdate("INSERT INTO order_item (id, order_id, menu_item_id, batch_id, qty, unit_price, " +
                    "start_at, finish_at) VALUES (?,?,?,NULL,?,?,?,?)", itemRows);
            jdbc.batchUpdate("INSERT INTO demand_fact (order_id, canteen_id, menu_item_id, sale_date, slot_start, " +
                    "channel, qty) VALUES (?,?,?,?,?,?,?)", factRows);
            jdbc.batchUpdate("INSERT INTO order_event (order_id, type, detail, actor, created_at) " +
                    "VALUES (?,?,?,?,?)", eventRows);
            return orderRows.size();
        }

        private long nextId(String table) {
            Long max = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM " + table, Long.class);
            return (max == null ? 0 : max) + 1;
        }

        private void writeDay(Canteen c, LocalDate date, boolean weekend) {
            List<Slot> daySlots = slotGenerator.build(c, date, seed.serviceWindows());
            long[] ids = new long[daySlots.size()];
            int[] online = new int[daySlots.size()];
            int[] walkin = new int[daySlots.size()];
            for (int i = 0; i < daySlots.size(); i++) ids[i] = slotId++;

            int base = h.weekdayOrdersPerCanteen().getOrDefault(c.getCode(), 100);
            double factor = (weekend ? h.weekendFactor() : 1.0) * (0.9 + rnd.nextDouble() * 0.2);
            int count = (int) Math.round(base * factor);
            List<MenuItem> items = menuByCanteen.get(c.getCode());
            int seq = 0;

            // Place orders in time order so token numbers rise through the day.
            List<int[]> plan = new ArrayList<>(); // [slotIndex, minuteOffsetWithinSlot]
            for (int n = 0; n < count; n++) {
                plan.add(new int[]{pickIndex(h.slotWeights(), daySlots.size()), rnd.nextInt(c.getSlotMinutes())});
            }
            plan.sort(Comparator.<int[]>comparingInt(p -> p[0]).thenComparingInt(p -> p[1]));

            for (int[] p : plan) {
                int si = p[0];
                Slot slot = daySlots.get(si);
                Channel ch = pickChannel();
                boolean cancelled = rnd.nextDouble() < h.cancelRate().getOrDefault(ch.name(), 0.0);
                boolean noShow = !cancelled && rnd.nextDouble() < h.noShowRate().getOrDefault(ch.name(), 0.0);

                // Skip if the slot's share is full, as the live system would.
                if (!cancelled) {
                    if (ch == Channel.WALKIN ? online[si] + walkin[si] >= slot.getCapacity()
                            : online[si] >= slot.getCapacity() - slot.getWalkinReserve()) continue;
                    if (ch == Channel.WALKIN) walkin[si]++; else online[si]++;
                }

                seq++;
                long oid = orderId++;
                LocalDateTime slotStart = slot.startAt();
                LocalDateTime placed = ch == Channel.WALKIN
                        ? slotStart.plusMinutes(p[1])
                        : slotStart.minusMinutes(5 + rnd.nextInt(90));
                LocalDateTime promised = slotStart.plusMinutes(4 + rnd.nextInt(11));
                boolean late = rnd.nextDouble() < h.lateReadyRate();
                LocalDateTime ready = late ? promised.plusMinutes(3 + rnd.nextInt(8)) : promised.minusMinutes(rnd.nextInt(3));

                BigDecimal total = BigDecimal.ZERO;
                int lines = 1 + (rnd.nextDouble() < 0.45 ? 1 : 0) + (rnd.nextDouble() < 0.15 ? 1 : 0);
                Set<Long> used = new HashSet<>();
                for (int l = 0; l < lines; l++) {
                    MenuItem m = pickItem(items);
                    if (!used.add(m.getId())) continue;
                    int qty = rnd.nextDouble() < 0.75 ? 1 : 2;
                    total = total.add(m.getPrice().multiply(BigDecimal.valueOf(qty)));
                    LocalDateTime finish = ready.minusMinutes(c.getBufferMin());
                    itemRows.add(new Object[]{itemId++, oid, m.getId(), qty, m.getPrice(),
                            ts(finish.minusMinutes(m.getPrepTimeMin())), ts(finish)});
                    if (!cancelled) {
                        factRows.add(new Object[]{oid, c.getId(), m.getId(), Date.valueOf(date),
                                Time.valueOf(slot.getStartTime()), ch.name(), qty});
                    }
                }

                OrderStatus status = cancelled ? OrderStatus.CANCELLED : noShow ? OrderStatus.NO_SHOW : OrderStatus.COLLECTED;
                LocalDateTime collected = status == OrderStatus.COLLECTED ? ready.plusMinutes(1 + rnd.nextInt(10)) : null;
                LocalDateTime cancelledAt = cancelled ? placed.plusMinutes(2 + rnd.nextInt(20)) : null;
                Long userId = ch == Channel.STUDENT && !students.isEmpty() ? students.get(rnd.nextInt(students.size())).getId() : null;
                String guestId = ch == Channel.GUEST ? guestIds.get(rnd.nextInt(guestIds.size())) : null;
                PaymentMethod pm = ch == Channel.WALKIN ? PaymentMethod.CASH : PaymentMethod.ONLINE_TEST;

                orderRows.add(new Object[]{oid, c.getId(), ids[si], Date.valueOf(date), seq,
                        ch.token(c.getCode(), seq), ch.name(), userId, guestId, null, status.name(),
                        ts(placed), ts(promised), ts(promised), ts(late ? ready : promised),
                        cancelled ? null : ts(ready), ts(collected), ts(cancelledAt), c.shelfFor(seq),
                        total, PaymentStatus.PAID.name(), pm.name(), randomHex(), late && !cancelled,
                        collected != null ? (rnd.nextDouble() < 0.9 ? "QR" : "TOKEN") : null});

                if (late && !cancelled) {
                    eventRows.add(new Object[]{oid, "DELAYED",
                            "Ready " + Duration.between(promised, ready).toMinutes() + " min after promised time",
                            "system", ts(promised)});
                }
            }

            for (int i = 0; i < daySlots.size(); i++) {
                Slot s = daySlots.get(i);
                slotRows.add(new Object[]{ids[i], c.getId(), Date.valueOf(date), Time.valueOf(s.getStartTime()),
                        Time.valueOf(s.getEndTime()), s.getCapacity(), s.getWalkinReserve(), online[i], walkin[i]});
            }
            seqRows.add(new Object[]{c.getId(), Date.valueOf(date), seq});
        }

        private Channel pickChannel() {
            double r = rnd.nextDouble(), acc = 0;
            for (Channel ch : Channel.values()) {
                acc += h.channelMix().getOrDefault(ch.name(), 0.0);
                if (r < acc) return ch;
            }
            return Channel.STUDENT;
        }

        private MenuItem pickItem(List<MenuItem> items) {
            int total = items.stream().mapToInt(m -> itemSeeds.get(m.getCode()).popularity()).sum();
            int r = rnd.nextInt(total);
            for (MenuItem m : items) {
                r -= itemSeeds.get(m.getCode()).popularity();
                if (r < 0) return m;
            }
            return items.get(0);
        }

        private int pickIndex(List<Double> weights, int n) {
            double total = 0;
            for (int i = 0; i < n; i++) total += i < weights.size() ? weights.get(i) : 0.05;
            double r = rnd.nextDouble() * total;
            for (int i = 0; i < n; i++) {
                r -= i < weights.size() ? weights.get(i) : 0.05;
                if (r < 0) return i;
            }
            return n - 1;
        }

        private String randomHex() {
            byte[] b = new byte[12];
            rnd.nextBytes(b);
            return HexFormat.of().formatHex(b);
        }

        private Timestamp ts(LocalDateTime t) {
            return t == null ? null : Timestamp.valueOf(t);
        }
    }
}
