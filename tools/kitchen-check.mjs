// Phase 5 gate: kitchen advances an order and the student's screen updates live
// (no reload), and the counter verifies the QR offline with the public key only.
// Usage: node tools/kitchen-check.mjs [baseUrl] [outDir]
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const BASE = process.argv[2] || 'http://localhost:8080';
const OUT = process.argv[3] || 'screenshots';
const CHROME = process.env.CHROME || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise(r => setTimeout(r, ms));

async function api(method, path, token, body) {
  const res = await fetch(BASE + path, {
    method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  const text = await res.text();
  if (!res.ok) throw new Error(method + ' ' + path + ' -> ' + res.status + ' ' + text);
  return text ? JSON.parse(text) : null;
}

// --- tiny CDP client ---
async function openChrome(port) {
  const profile = mkdtempSync(join(tmpdir(), 'fn-chrome-'));
  const proc = spawn(CHROME, ['--headless=new', `--remote-debugging-port=${port}`, '--no-first-run',
    `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' });
  let target;
  for (let i = 0; i < 50 && !target; i++) {
    try { target = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t => t.type === 'page'); }
    catch { await sleep(200); }
  }
  const ws = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise(r => ws.addEventListener('open', r));
  let id = 0; const pending = new Map();
  ws.addEventListener('message', (m) => {
    const d = JSON.parse(m.data);
    if (d.id && pending.has(d.id)) { const p = pending.get(d.id); pending.delete(d.id); d.error ? p.rej(new Error(d.error.message)) : p.res(d.result); }
  });
  const send = (method, params = {}) => new Promise((res, rej) => { const i = ++id; pending.set(i, { res, rej }); ws.send(JSON.stringify({ id: i, method, params })); });
  const evaluate = async (expr) => {
    const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
    if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 400));
    return r.result.value;
  };
  const waitFor = async (expr, ms = 15000) => {
    const end = Date.now() + ms;
    while (Date.now() < end) { if (await evaluate(expr)) return; await sleep(150); }
    throw new Error('timeout: ' + expr);
  };
  const shot = async (name) => {
    const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
    writeFileSync(join(OUT, name + '.png'), Buffer.from(r.data, 'base64'));
  };
  await send('Page.enable'); await send('Runtime.enable');
  return { send, evaluate, waitFor, shot, close() { try { ws.close(); } catch { } proc.kill(); } };
}

const student = await openChrome(9334);
const staff = await openChrome(9335);
try {
  // A student order for the running slot
  const st = (await api('POST', '/api/auth/login', null, { username: 'student2', password: 'student123' })).token;
  const slots = await api('GET', '/api/canteens/1/slots');
  const slot = slots.find(s => s.open && s.onlineLeft > 0);
  const menu = await api('GET', '/api/canteens/1/menu');
  const id = (code) => menu.find(m => m.code === code).id;
  const order = await api('POST', '/api/orders', st, { canteenId: 1, slotId: slot.id,
    items: [{ menuItemId: id('parotta'), qty: 2 }, { menuItemId: id('coffee'), qty: 1 }] });

  // Student's phone: tracking page, stays open (no reloads from here on)
  await student.send('Emulation.setDeviceMetricsOverride', { width: 360, height: 780, deviceScaleFactor: 2, mobile: true });
  await student.send('Page.navigate', { url: BASE + '/track.html?code=' + order.trackCode });
  await student.waitFor(`document.querySelector('#token') && document.querySelector('#token').textContent === '${order.token}'`);
  await student.waitFor(`document.querySelector('#live').textContent.includes('🟢')`);
  await student.evaluate(`window.__noReload = true`);   // marker: disappears if the page reloads
  const before = await student.evaluate(`document.querySelector('#status').textContent`);

  // Kitchen screen in another browser
  const kt = await api('POST', '/api/auth/login', null, { username: 'kitchen', password: 'kitchen123' });
  await staff.send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
  await staff.send('Page.navigate', { url: BASE + '/kitchen.html' });
  await staff.evaluate(`localStorage.setItem('fn_token', ${JSON.stringify(kt.token)}); localStorage.setItem('fn_role', 'KITCHEN');
    localStorage.setItem('fn_canteen_staff', '${kt.canteenId}'); location.reload(); true`);
  await staff.waitFor(`document.querySelectorAll('.station-col').length === 4`);
  await staff.waitFor(`[...document.querySelectorAll('.batch .tokens span')].some(s => s.textContent.startsWith('${order.token}'))`);
  await staff.shot('5-kitchen-board');
  const stationsShown = await staff.evaluate(`[...document.querySelectorAll('.station-col h2')].map(h => h.textContent.trim())`);

  // Cook taps "Done" on every batch carrying this order (batches auto-started at their planned time)
  for (let i = 0; i < 10; i++) {
    const clicked = await staff.evaluate(`(() => {
      const b = [...document.querySelectorAll('.batch')].find(x => [...x.querySelectorAll('.tokens span')].some(s => s.textContent.startsWith('${order.token}')));
      if (!b) return false;
      // Our batch waits behind another one on the same unit: the cook finishes that one first.
      const btn = b.querySelector('button') || b.closest('.station-col').querySelector('.batch.cooking button');
      if (btn) btn.click();
      return true; })()`);
    if (!clicked) break;
    await sleep(700);
  }
  // Order card advances by itself to "Pack now"; one confirm: On shelf
  await staff.waitFor(`[...document.querySelectorAll('.order-card')].some(c => c.textContent.includes('${order.token}') && c.querySelector('button'))`);
  await staff.shot('6-kitchen-pack');
  await staff.evaluate(`[...document.querySelectorAll('.order-card')].find(c => c.textContent.includes('${order.token}')).querySelector('button').click()`);

  // Student's screen flips to READY by itself
  const t0 = Date.now();
  await student.waitFor(`document.querySelector('.status-pill') && document.querySelector('.status-pill').dataset.status === 'READY'`, 10000);
  const liveMs = Date.now() - t0;
  const noReload = await student.evaluate(`window.__noReload === true`);
  const banner = await student.evaluate(`document.querySelector('#banner').textContent`);
  await student.shot('7-student-ready');

  // Counter: verify the QR OFFLINE in the browser with the cached public key
  const ct = await api('POST', '/api/auth/login', null, { username: 'counter', password: 'counter123' });
  await staff.send('Page.navigate', { url: BASE + '/counter.html' });
  await staff.evaluate(`localStorage.setItem('fn_token', ${JSON.stringify(ct.token)}); localStorage.setItem('fn_role', 'COUNTER');
    localStorage.setItem('fn_canteen_staff', '${ct.canteenId}'); location.reload(); true`);
  await staff.waitFor(`!!window.FN_counter && !!localStorage.getItem('fn_qr_pub')`);
  const payload = order.qr;
  await staff.send('Network.enable');
  await staff.send('Network.emulateNetworkConditions', { offline: true, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });
  await staff.evaluate(`window.FN_counter.onScan(${JSON.stringify(payload)})`);
  await staff.waitFor(`document.querySelector('#result .result')`);
  const offlineResult = await staff.evaluate(`document.querySelector('#result').textContent`);
  await staff.shot('8-counter-offline-verify');
  const forged = payload.slice(0, -3) + (payload.endsWith('A') ? 'BBB' : 'AAA');
  await staff.evaluate(`window.FN_counter.onScan(${JSON.stringify(forged)})`);
  await sleep(400);
  const forgedResult = await staff.evaluate(`document.querySelector('#result').textContent`);
  await staff.send('Network.emulateNetworkConditions', { offline: false, latency: 0, downloadThroughput: -1, uploadThroughput: -1 });

  // Online: hand over, then a replay is blocked
  const handed = await api('POST', `/api/counter/orders/${order.id}/collect`, ct.token, { via: 'QR' });
  let replay = 'not blocked';
  try { await api('POST', `/api/counter/orders/${order.id}/collect`, ct.token, { via: 'QR' }); }
  catch (e) { replay = e.message.includes('ALREADY_COLLECTED') ? 'blocked' : e.message; }
  await student.waitFor(`document.querySelector('.status-pill').dataset.status === 'COLLECTED'`, 10000);

  console.log(JSON.stringify({ ok: true, token: order.token, stationsShown, statusBefore: before,
    studentScreenTurnedReadyLiveInMs: liveMs, pageWasNotReloaded: noReload, banner,
    counterOfflineVerify: offlineResult.slice(0, 80), forgedQr: forgedResult.slice(0, 40),
    handedOverStatus: handed.status, replay }, null, 2));
} catch (e) {
  console.error('KITCHEN CHECK FAILED:', e.message);
  try { await student.shot('fail-student'); await staff.shot('fail-staff'); } catch { }
  process.exitCode = 1;
} finally {
  student.close(); staff.close();
}
