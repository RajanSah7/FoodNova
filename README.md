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

### One entry page for everyone

Open http://localhost:8080/. The first screen asks **"Who are you?"** and offers five cards:
- 🙋 **Guest**: order straight away, no login.
- 🎓 **Student**: log in or create an account.
- 👩‍🍳 **Kitchen**, 🧑‍💼 **Counter**, 📊 **Admin**: open the staff screens, which ask for their own login.

Tap the 🍛 logo on any screen to return here. A link with a canteen (`/?c=A`) skips this page and opens that canteen's menu directly, as does a returning signed-in student or guest.

### Demo logins

| Role    | Username   | Password     | Notes                     |
|---------|------------|--------------|---------------------------|
| Student | `student`  | `student123` | Register no. 21CS047      |
| Student | `student2` | `student123` |                           |
| Counter | `counter`  | `counter123` | Canteen A (`counterb` → B) |
| Kitchen | `kitchen`  | `kitchen123` | Canteen A (`kitchenb` → B) |
| Admin   | `admin`    | `admin123`   |                           |
| Guest   | —          | —            | No account: name + phone  |

New students can also **sign up** from the app: 👤 Login → 📝 *New student? Create account*.
- They enter name, register number, phone and a password.
- The register number becomes their login, and they're signed in straight away.
- Students can log in with their register number (e.g. `21CS047`) or their username.

Visitors never see this. Their path stays no-account.

## Assumed figures live in one file

Prep times, batch sizes, station units, slot length and capacity, walk-in share,
buffer minutes and shelf count are **assumed values pending measurement**. All of
them are in `seed/foodnova-seed.json`. To use measured figures, edit that file and
reseed. No code change is needed.

## Phases

### Running without Docker (native MySQL)
If Docker images are slow to pull, the same app runs against a native MySQL 8 on port 3307:
```bash
source ~/tools/env.sh                    # JDK 17 + Maven
mvn -DskipTests package
java -jar target/foodnova.jar \
  --spring.datasource.url="jdbc:mysql://127.0.0.1:3307/foodnova?useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
```
Phases 1, 3 and 5 were first gated this way on MySQL 8.0.40; `docker compose up --build` was then verified end to end (MySQL healthy → Flyway → seed → app UP).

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

### Phase 3 — Ordering API ✅
| Method | Path | Who | What |
|---|---|---|---|
| POST | `/api/auth/login` | anyone | `{username,password}` → JWT (student/counter/kitchen/admin) |
| POST | `/api/auth/signup` | anyone | `{name, registerNo, phone, password}` → student account + JWT. One account per register number (`REGISTER_TAKEN`), 5 sign-ups/hour per device |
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

### Phase 4 — Student & guest PWA ✅
- **One stylesheet**, [`css/foodnova.css`](src/main/resources/static/css/foodnova.css), written first and shared by every screen:
  - tokens for colour, spacing, type and radii; `--tap: 48px` declared once
  - the components `.btn .btn-primary .card .badge .input .status-pill`, plus the kitchen, counter and admin pieces
  - no web fonts or framework; one breakpoint at 768px
- **Order in three taps:** item → pickup time → Confirm.
  - Each time chip shows *that cart's* ready time and how busy the slot is.
  - The earliest time with room is preselected.
- **Guests** type only name + phone, inside the same sheet. There is no signup wall, and the cart is capped at 6 items.
- **Tracking page** (`/track.html?code=…`, bookmarkable) shows everything without asking:
  - token, ready time with countdown, canteen, location and shelf
  - paid or not, per-item state, signed QR
  - updates live over STOMP, with polling as a fallback; tells the customer once when ready or late
  - **no queue position**
- **Tamil / English** toggle on every screen, covering every label, persisted in `localStorage`.
- **PWA:** manifest, icons, and a service worker that keeps the shell available offline.
- **Browser gate** ([`tools/browser-check.mjs`](tools/browser-check.mjs)) drives headless Chrome at 360px:
  a guest with no account ordered end to end in **1.4–1.7 s**.

### Phase 5 — Kitchen & counter ✅
- **Kitchen** (`/kitchen.html`, login `kitchen`): a dark screen with zero typing.
  - **Stations side by side**, each batch shows item, fill (e.g. 4/6), planned start → finish, and the tokens riding in it.
  - A batch turns 🔥 Cooking automatically at its planned start. The cook's one action is **✅ Done** on the batch, covering every order in it.
  - If a unit is idle, its next batch can be finished early, so the cook can get ahead.
  - **One card per order** advances by itself: waiting → cooking → *Pack now*. Its single confirm, **✅ On shelf B**, makes the order READY and pushes to the customer.
- **Live re-estimation** (`KitchenService.reproject`, after every action and every 30 s):
  - Overrunning batches push later batches on the same unit back.
  - The displayed time only moves earlier.
  - Once the buffer is used up the order is `DELAYED`: the customer is told once, and a `DELAYED` event is logged.
- **Counter** (`/counter.html`, login `counter`), with four tabs:
  - 📷 **Scan:** html5-qrcode, served locally. The QR is verified **offline in the browser** with WebCrypto Ed25519 and the cached public key. A local collected-once list blocks replay, and hand-overs made offline queue up and sync later.
  - 🔢 **Token number:** an on-screen keypad. The sequence is shared across channels, so the number alone finds the order, with no keyboard typing.
  - 💵 **Walk-in:** tap items, pick a time, take cash. The order enters the same scheduler with an `AW-` token.
  - 🧺 **Shelf:** ready orders, one tap to hand over.
  - **Admin override** (admin login only) with one-tap reasons. Always logged as `ADMIN_OVERRIDE`.
- **Collected-once:** a second collection is refused and logged as `REPLAY_BLOCKED`.
- **Browser gate** ([`tools/kitchen-check.mjs`](tools/kitchen-check.mjs)), on MySQL:
  - kitchen taps Done and On shelf, and the student's page turns READY **live in 152 ms** with no reload
  - the counter verifies the QR offline and rejects a forged one
  - a replayed hand-over is blocked

### Phase 6 — Admin ✅
`/admin.html` (login `admin`). The tabs use plain words, the charts are Chart.js served locally, and an A/B switch picks the canteen.

| Tab | What it shows |
|---|---|
| ⏳ **Running out** | Per item: stock left, sell rate over the last 30 min, **projected sell-out time**. 🚨 *Running out soon* fires while stock remains: sell-out ≤ 30 min away, or before close within an hour. ⚠️ *Will run out before close* otherwise. Refreshes every 15 s. |
| 🔮 **Tomorrow** | Demand forecast = 0.5 × 7-day moving average + 0.5 × same-weekday average (4 weeks), from `demand_fact`. **Cancelled orders are not in that dataset**; the count left out is shown. Includes a suggested make quantity. |
| 💰 **Sales** | Revenue per day (14 days), by channel, by item. |
| 📈 **How busy** | Peak load: usual weekday orders per slot against slot capacity and the walk-in reserve, plus today's bookings split online / walk-in. |
| ⚖️ **Fair to all** | **Students / visitors / walk-ins**: orders, cancelled %, not-collected %, late %, ready time after slot start, average bill. |
| ⏱️ **On time?** | % ready on time, counts of `DELAYED`, `LATE_READY`, `ADMIN_OVERRIDE`, `REPLAY_BLOCKED`, `TOKEN_FALLBACK`, `CANCELLED`, and the latest events. |
| 🍽️ **Menu & prices** | Edit price, stock left, on sale. Prep time and batch size stay in the seed file. |

**⚡ Demo rush** (`POST /api/admin/demo/rush`) fires N real orders, mixing students, visitors and walk-ins, through the real scheduler, so the alerts and charts move live.

`DepletionTest` pins required output #3: 20 portions left, 24 sold in 30 min → **ALERT at 25 min left**, with stock still on the shelf.

Verified on `docker compose up` after a 2 × 60-order rush:
- Masala Dosa went to 🚨 with 39/60 left and a projected sell-out ~55 min away.
- The forecast left out 224 cancelled orders.
- Fairness: students 4.2% cancelled / 2.5% no-show, visitors 8.3% / 9.2%, walk-ins 1.4% / 0%. All three are ready about 9.6–9.8 min after slot start: one queue.

### Phase 7 — Recommendation, voice, load test ✅
**Which canteen, for *your* cart** (`GET /api/canteens/recommend?items=dosa:2,tea:1`).
- For each canteen, the real scheduler dry-runs the cart against that canteen's current station load and finds the earliest pickup.
- In-flight orders are counted because their batches are already in the station load. As people follow the advice, the recommended canteen fills up and the advice moves on, so it doesn't herd everyone to one canteen.
- In the PWA, if another canteen would have your food ready 5+ min sooner, the order sheet shows a one-tap 🔁 Switch that keeps your cart.
- Measured on the Docker stack:
  - before a rush, A and B both offered **10 min**
  - after 287 orders hit A, A's single griddle was booked solid: **A 236 min**, **B 10 min**

**Voice ordering** (🎤, [`js/voice.js`](src/main/resources/static/js/voice.js)), Web Speech API in `ta-IN` or `en-IN`.
- Only the names on today's menu and the quantities 1–6 are understood, in English or Tamil words or digits. Anything else is ignored.
- A JSGF grammar hint is passed where the browser supports it.
- Every match goes through the same cart checks as a tap. Touch always works, and the button is hidden where speech isn't supported.
- Parser examples:
  - "two dosa and one tea" → 2 dosa, 1 tea
  - "இரண்டு தோசை ஒரு டீ" → 2 dosa, 1 tea
  - "I want pizza" → nothing

**Load test** ([`tools/k6/rush.js`](tools/k6/rush.js)): ~300 visitors arrive over 20 minutes, peaking mid-way.
- Each one opens the link, taps food, accepts the preselected earliest pickup time with room, and confirms.
- Run it with:
  ```bash
  docker run --rm -i --network project_default -e BASE=http://app:8080 -e TIME_SCALE=0.1 grafana/k6 run - < tools/k6/rush.js
  ```
  (`TIME_SCALE=0.1` compresses the 20 minutes into 2.)
- Result on a fresh stack: **287 placed, 0 errors, place p95 = 18 ms**.
- The spike was flattened into 11 consecutive 15-minute pickup slots, each capped at its online share (28). **The walk-in reserve (12 per slot) stayed untouched in every slot**: cash customers still get served at peak.
- The promised wait grows honestly: median 84 min, max 237 min. The single griddle is the bottleneck. The system tells people that up front instead of letting them stand in a queue.

### Browser and load checks (no npm needed)
```bash
node tools/browser-check.mjs http://localhost:8080 screenshots   # guest orders end to end at 360px
node tools/kitchen-check.mjs http://localhost:8080 screenshots   # kitchen → student screen live; offline QR verify
node tools/admin-shot.mjs    http://localhost:8080 screenshots   # admin tabs
```

## Deliberately not built

| Not built | Why |
|-----------|-----|
| Live payments | Stubbed test-mode flow only. A payment gateway needs keys and a cloud service, and it does nothing to shorten the queue. |
| OTP pickup | The signed QR plus the collected-once check already stops replay. OTP adds an SMS dependency and a step at the busiest moment. |
| IoT stock sensors | Stock is decremented by orders, and the depletion forecast works from order rate. |
| Constraint solver | A greedy earliest-feasible-start scheduler runs in microseconds and is explainable. |
| Maps API, staffing prediction | Outside the thesis. They need cloud keys. |
| Queue position display | Meaningless once orders cook in parallel: order 12 may be ready before order 5. |
