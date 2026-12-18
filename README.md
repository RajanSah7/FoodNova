# FoodNova — Canteen Pre-Order & Queue Management

A campus canteen serves about 3 people a minute. When several hundred arrive in a
20-minute window, a queue forms no matter how they order. An ordering app on its own
just moves that queue from the floor to a phone.

FoodNova **models the kitchen**, not just the counter. It schedules every order across
parallel cooking stations (counter, griddle, fryer, pot), groups identical items into
shared batches, and spreads demand across pickup slots. Students, guests with no
account, and cash customers at the counter all go through the same scheduler and the
same queue.

## Run it

```bash
docker compose up --build
```

- App: http://localhost:8080
- MySQL: `localhost:3307` (user `foodnova` / `foodnova`, database `foodnova`)
- Health: http://localhost:8080/actuator/health

On first boot, Flyway creates the schema and the seed loader fills it from
[`src/main/resources/seed/foodnova-seed.json`](src/main/resources/seed/foodnova-seed.json).

To wipe everything and reseed: `docker compose down -v && docker compose up --build`.

### Demo logins

| Role    | Username   | Password     | Notes                     |
|---------|------------|--------------|---------------------------|
| Student | `student`  | `student123` | Register no. 21CS047      |
| Student | `student2` | `student123` |                           |
| Counter | `counter`  | `counter123` | Canteen A (`counterb` → B) |
| Kitchen | `kitchen`  | `kitchen123` | Canteen A (`kitchenb` → B) |
| Admin   | `admin`    | `admin123`   |                           |
| Guest   | —          | —            | No account: name + phone  |

## Assumed figures live in one file

Prep times, batch sizes, station units, slot length and capacity, walk-in share,
buffer minutes and shelf count are **assumed values pending measurement**. All of
them are in `seed/foodnova-seed.json`. To use measured figures, edit that file and
reseed. No code change is needed.

## Phases

### Phase 1 — Foundation ✅
- Maven project: Java 17, Spring Boot 3.3, Spring Data JPA, Flyway, MySQL 8.
- `docker compose up` starts MySQL 8 and the app. The app waits for the database's health check.
- Flyway `V1__schema.sql` creates these tables: `canteen`, `station` (with parallel `units`),
  `menu_item` (station, `prep_time_min`, `batch_size`, daily stock), `slot` (capacity
  split into online share + `walkin_reserve`), `app_user`, `guest_session`,
  `daily_sequence`, `customer_order`, `order_item`, `batch`, `demand_fact`, `order_event`.
- JPA entities and repositories for all of them. `ddl-auto=validate` checks the entities against the Flyway schema.
- Seed loader: 2 canteens × 4 stations, 15 menu items (12 in canteen B), 7 users, slots
  12:00–14:00 for today and tomorrow, and 28 days of synthetic history covering
  students, guests and walk-ins. The history includes cancellations, no-shows and late-ready events.

Domain decisions made in Phase 1:
- **One token sequence per canteen per day**, shared by all channels:
  `A-047` student, `AW-048` walk-in, `AG-049` guest. The database key stays `order.id`.
- **`demand_fact`** is the forecast dataset. Cancelling an order *deletes* its rows,
  so cancellations never inflate predicted demand.
- **Displayed vs estimated ready time** are separate columns. The displayed time may
  only move earlier (`Order.offerEstimate`).
- **Walk-in reserve**: online orders (students + guests) may use only
  `capacity − walkin_reserve`. Walk-ins use their reserve first, then any unbooked
  online capacity, so a cash customer is never turned away while the slot has room.
- **Shelf** = `A + (seq − 1) mod shelf_count`. Consecutive orders are spread across
  shelves so no single shelf gets crowded.

### Phase 2 — The scheduler ✅
A pure Java service ([`scheduler/KitchenScheduler.java`](src/main/java/com/foodnova/scheduler/KitchenScheduler.java)).
It does no I/O, reads no clock and uses no Spring.

For each cart line it compares two options and takes the earlier finish:
1. **Join** an open batch of the same item on its station. The batch must not have
   started cooking (one-minute grace), must have room, and must not finish before
   the slot opens.
2. **Open a new batch** on the station's earliest-free unit:
   `start = max(unit free, slot start, now)`, `finish = start + prep`.

Quantity beyond a batch's room spills into the next batch. `ready = max(item finishes) + buffer`.
All times are whole minutes ("now" is rounded up).

[`ReadyTimePolicy`](src/main/java/com/foodnova/scheduler/ReadyTimePolicy.java)
enforces the monotone display: `displayed = min(displayed, estimate)`. A later
estimate is kept internally. Once it eats the whole buffer, the order is `DELAYED`.

Tests (`mvn test`):
- `WorkedExampleTest`: the brief's example, verbatim. 2 dosa + 1 tea at 12:34 for
  slot 12:45 → tea 12:45–12:47, dosa 12:47–12:55, ready **12:57**, token **A-047**, shelf **B**.
- `KitchenSchedulerTest`:
  - batching: 3 orders × 2 dosas share one 8-minute batch
  - spill to the next batch
  - parallel units, serial single unit
  - never start before now
  - no joining a batch that is cooking, or one that finishes before the slot opens
- `ReadyTimePolicyTest`: earlier / absorbed by buffer / delayed.
- `DomainRulesTest`: token formats; online orders can't use the walk-in reserve.

### Phase 3 — Ordering API ✅ (verified on H2 by test; MySQL boot below)
| Method | Path | Who | What |
|---|---|---|---|
| POST | `/api/auth/login` | anyone | `{username,password}` → JWT (student/counter/kitchen/admin) |
| POST | `/api/guest/session` | anyone | `{name,phone[,guestId]}` → guest id + JWT. No signup, no OTP |
| GET | `/api/canteens` | public | canteens + how busy right now |
| GET | `/api/canteens/{id}/menu` | public | items, station, stock left, sold out / running low |
| GET | `/api/canteens/{id}/slots?items=12:2,15:1` | public | pickup slots + how busy + **the pickup time that cart would get in each slot** (dry run of the real scheduler) |
| POST | `/api/orders` | student, guest | place order → token, ready time, shelf, paid, signed QR |
| GET | `/api/orders/mine` | student, guest | history |
| POST | `/api/orders/{id}/cancel` | owner | only before cooking starts |
| POST | `/api/counter/orders` | counter | walk-in / cash order into the same scheduler (`AW-` token) |
| GET | `/api/track/{code}` | public | bookmarkable tracking link (guests) |
| GET | `/api/track/{code}/qr.png` | public | ZXing QR image |
| GET | `/api/keys/qr` | public | Ed25519 public key for offline verification at the counter |
| WS | `/ws` (STOMP) | public | `/topic/track/{code}`, `/topic/kitchen/{canteenId}` |

How order placement works:
- **Serialised per canteen per day.** The daily sequence row is locked first (`SELECT … FOR UPDATE`),
  so slot quota, stock and batch joining are race-free.
- **Guests:** cart capped at 6 items. Limited to 3 orders per 30 minutes per guest and 6 per hour per device.
- **Payment is a stub:** `ONLINE_TEST` is marked paid instantly; `CASH` stays unpaid until paid at the counter.
  Walk-ins are paid at entry.
- **QR payload:** `FN1.<base64url {"o":id,"t":"A-047","c":canteen,"s":slot}>.<Ed25519 sig>`.
  It holds no name, phone, register number or amount. The key pair is generated on first boot
  and kept in the `appkeys` volume.
- **Errors are stable codes** (`SLOT_FULL`, `SOLD_OUT`, `CART_TOO_BIG`, `TOO_LATE_TO_CANCEL`,
  `RATE_LIMITED` …) that the UI translates to English or Tamil.
- **Demo mode** (`FOODNOVA_DEMO_OPEN_NOW=true`, on in compose) adds bookable slots from
  now for 3 hours, so the demo works outside 12:00–14:00.

`OrderingApiTest` runs the whole flow through HTTP. It checks:
- seed loads; a student order (`A-…`), a guest order (`AG-…`) and a walk-in (`AW-…`) are placed
- the guest's dosas join the student's open batch (same ready time)
- the QR verifies, and a tampered QR is rejected
- the 7-item guest cart is refused
- cancelling removes the order's `demand_fact` rows
- cross-user cancel is forbidden

## Deliberately not built

| Not built | Why |
|-----------|-----|
| Live payments | Stubbed test-mode flow only. A payment gateway needs keys and a cloud service, and it does nothing to shorten the queue. |
| OTP pickup | The signed QR plus the collected-once check already stops replay. OTP adds an SMS dependency and a step at the busiest moment. |
| IoT stock sensors | Stock is decremented by orders, and the depletion forecast works from order rate. |
| Constraint solver | A greedy earliest-feasible-start scheduler runs in microseconds and is explainable. |
| Maps API, staffing prediction | Outside the thesis. They need cloud keys. |
| Queue position display | Meaningless once orders cook in parallel: order 12 may be ready before order 5. |
