// Drives headless Chrome over the DevTools protocol (no npm packages) to prove
// the guest path works in a real browser: open link -> tap item -> confirm -> tracking page.
// Usage: node tools/browser-check.mjs [baseUrl] [outDir]
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const BASE = process.argv[2] || 'http://localhost:8080';
const OUT = process.argv[3] || 'screenshots';
const CHROME = process.env.CHROME || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
mkdirSync(OUT, { recursive: true });

const profile = mkdtempSync(join(tmpdir(), 'fn-chrome-'));
const chrome = spawn(CHROME, ['--headless=new', '--remote-debugging-port=9333', '--no-first-run',
  '--no-default-browser-check', `--user-data-dir=${profile}`, '--window-size=360,800', 'about:blank'],
  { stdio: 'ignore' });

const sleep = (ms) => new Promise(r => setTimeout(r, ms));
let ws, id = 0;
const pending = new Map();
const send = (method, params = {}) => new Promise((res, rej) => {
  const i = ++id;
  pending.set(i, { res, rej });
  ws.send(JSON.stringify({ id: i, method, params }));
});
const evaluate = async (expr) => {
  const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
  if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails));
  return r.result.value;
};
const waitFor = async (expr, ms = 10000) => {
  const end = Date.now() + ms;
  while (Date.now() < end) { if (await evaluate(expr)) return true; await sleep(150); }
  throw new Error('timeout waiting for: ' + expr);
};
const shot = async (name) => {
  const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
  writeFileSync(join(OUT, name + '.png'), Buffer.from(r.data, 'base64'));
};

try {
  let target;
  for (let i = 0; i < 50 && !target; i++) {
    try {
      const list = await (await fetch('http://127.0.0.1:9333/json')).json();
      target = list.find(t => t.type === 'page');
    } catch { await sleep(200); }
  }
  ws = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise(r => ws.addEventListener('open', r));
  ws.addEventListener('message', (m) => {
    const d = JSON.parse(m.data);
    if (d.id && pending.has(d.id)) { const p = pending.get(d.id); pending.delete(d.id); d.error ? p.rej(new Error(d.error.message)) : p.res(d.result); }
  });
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Emulation.setDeviceMetricsOverride', { width: 360, height: 780, deviceScaleFactor: 2, mobile: true });

  const t0 = Date.now();
  await send('Page.navigate', { url: BASE + '/?c=A' });
  await waitFor(`document.querySelectorAll('#menu-grid .item').length > 0`);
  await shot('1-menu-360');

  // Tap 1: Dosa
  await evaluate(`[...document.querySelectorAll('#menu-grid .item')].find(e => e.textContent.includes('Dosa')).click()`);
  await waitFor(`document.querySelectorAll('#slot-chips .chip[aria-pressed="true"]').length === 1`);
  // Guest types name + phone (typing, not taps)
  await evaluate(`(() => { const n = document.querySelector('#g-name'), p = document.querySelector('#g-phone');
    n.value = 'Meena'; p.value = '9123456780'; return true; })()`);
  await shot('2-sheet-360');
  await send('Emulation.setDeviceMetricsOverride', { width: 360, height: 780, deviceScaleFactor: 2, mobile: true });
  { const r = await send('Page.captureScreenshot', { format: 'png' }); writeFileSync(join(OUT, '2b-sheet-viewport.png'), Buffer.from(r.data, 'base64')); }
  const etaShown = await evaluate(`document.querySelector('#slot-chips .chip[aria-pressed="true"]').textContent`);

  // Tap 2 would be a different time; the earliest is preselected. Tap 3: confirm
  await evaluate(`document.querySelector('#btn-confirm').click()`);
  await waitFor(`location.pathname === '/track.html' && document.querySelector('#token') && document.querySelector('#token').textContent.length > 0`, 15000);
  await sleep(500);
  const seconds = ((Date.now() - t0) / 1000).toFixed(1);
  const result = await evaluate(`({ token: document.querySelector('#token').textContent,
    ready: document.querySelector('#ready-time').textContent, shelf: document.querySelector('#shelf').textContent,
    countdown: document.querySelector('#countdown').textContent, paid: document.querySelector('#paid').textContent,
    qr: document.querySelector('#qr').naturalWidth, url: location.href,
    hasQueuePosition: /position|in line/i.test(document.body.innerText) })`);
  await shot('3-track-360');

  // Language toggle on the tracking screen, persisted
  await evaluate(`document.querySelector('[data-lang-toggle]').click()`);
  await sleep(300);
  const tamil = await evaluate(`document.querySelector('[data-i18n="yourToken"]').textContent`);
  await shot('4-track-tamil-360');

  console.log(JSON.stringify({ ok: true, seconds, etaShown, ...result, tamil }, null, 2));
} catch (e) {
  console.error('BROWSER CHECK FAILED:', e.message);
  try { await shot('failure'); } catch { /* ignore */ }
  process.exitCode = 1;
} finally {
  try { ws && ws.close(); } catch { /* ignore */ }
  chrome.kill();
}
