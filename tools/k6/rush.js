// k6 load test: 300 people arrive at canteen A within 20 minutes.
// Each is a visitor with no account who opens the link, taps one or two items,
// accepts the preselected (earliest) pickup time with room, and confirms —
// exactly what the PWA does. Proves the slot quota flattens the spike: orders
// spread across pickup times instead of piling onto one counter queue.
//
//   docker run --rm -i --network project_default -e BASE=http://app:8080 grafana/k6 run - < tools/k6/rush.js
//   TIME_SCALE=0.1 compresses 20 min into 2 min (same 300 arrivals).
import http from 'k6/http';
import { check } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const BASE = __ENV.BASE || 'http://localhost:8080';
const SCALE = Number(__ENV.TIME_SCALE || '1');
const CANTEEN = Number(__ENV.CANTEEN || '1');
const MINUTES = 20 * SCALE;

export const options = {
  scenarios: {
    lunch_rush: {
      executor: 'ramping-arrival-rate',
      startRate: 0, timeUnit: '1m', preAllocatedVUs: 50, maxVUs: 200,
      // ~300 arrivals (area under the ramp = 302) peaking mid-way, like a lunch bell
      stages: [
        { duration: `${MINUTES * 0.25}m`, target: 11 / SCALE },
        { duration: `${MINUTES * 0.25}m`, target: 26 / SCALE },
        { duration: `${MINUTES * 0.25}m`, target: 21 / SCALE },
        { duration: `${MINUTES * 0.25}m`, target: 5 / SCALE },
      ],
    },
  },
  thresholds: { 'http_req_duration{name:place}': ['p(95)<1500'], 'checks': ['rate>0.95'] },
};

const placed = new Counter('orders_placed');
const full = new Counter('orders_refused_full');
const waitMin = new Trend('promised_wait_min');
const H = { 'Content-Type': 'application/json' };

export function setup() {
  const menu = http.get(`${BASE}/api/canteens/${CANTEEN}/menu`).json().filter(m => !m.soldOut);
  return { menu };
}

export default function (data) {
  const ua = { 'User-Agent': `k6-phone-${__VU}-${__ITER}-${Date.now()}` };   // each arrival is its own phone
  const g = http.post(`${BASE}/api/guest/session`, JSON.stringify({ name: `Rush ${__VU}-${__ITER}`, phone: `9${String(Math.floor(Math.random() * 1e9)).padStart(9, '0')}` }),
    { headers: Object.assign({}, H, ua), tags: { name: 'session' } });
  if (!check(g, { 'guest session': r => r.status === 200 })) return;
  const auth = Object.assign({ Authorization: `Bearer ${g.json('token')}` }, H, ua);

  const pick = data.menu[Math.floor(Math.pow(Math.random(), 1.6) * data.menu.length)];
  const lines = [{ menuItemId: pick.id, qty: Math.random() < 0.3 ? 2 : 1 }];
  if (Math.random() < 0.35) {
    const drink = data.menu.find(m => m.station === 'counter');
    if (drink && drink.id !== pick.id) lines.push({ menuItemId: drink.id, qty: 1 });
  }
  const items = lines.map(l => `${l.menuItemId}:${l.qty}`).join(',');
  const slots = http.get(`${BASE}/api/canteens/${CANTEEN}/slots?items=${items}`, { tags: { name: 'slots' } }).json();
  const slot = slots.find(s => s.open && s.onlineLeft > 0);        // the PWA preselects this one
  if (!slot) { full.add(1); return; }

  const o = http.post(`${BASE}/api/orders`, JSON.stringify({ canteenId: CANTEEN, slotId: slot.id, items: lines, paymentMethod: 'ONLINE_TEST' }),
    { headers: auth, tags: { name: 'place' } });
  if (o.status === 409) { full.add(1); check(o, { 'placed or politely refused': () => true }); return; }
  if (check(o, { 'placed or politely refused': r => r.status === 200 })) {
    placed.add(1);
    const b = o.json();
    waitMin.add((Date.parse(b.readyAt) - Date.parse(b.placedAt)) / 60000);
  }
}

export function teardown() {
  const slots = http.get(`${BASE}/api/canteens/${CANTEEN}/slots`).json().filter(s => s.open || s.busyPct > 0);
  console.log('\n  Pickup time   online  walk-in-room  how busy');
  for (const s of slots) {
    const online = (s.busyPct * 40 / 100) | 0;
    console.log(`  ${s.start.slice(0, 5)}         ${String(online).padStart(3)}     ${String(s.walkinLeft).padStart(3)}        ${'#'.repeat(Math.round(s.busyPct / 5))} ${s.busyPct}% ${s.busy}`);
  }
}
