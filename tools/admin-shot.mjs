// Screenshots of the admin tabs (headless Chrome, no npm). Usage: node tools/admin-shot.mjs [baseUrl] [outDir]
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
const BASE = process.argv[2] || 'http://localhost:8080', OUT = process.argv[3] || 'screenshots';
mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const proc = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', '--remote-debugging-port=9336',
  '--no-first-run', `--user-data-dir=${mkdtempSync(join(tmpdir(), 'fn-'))}`, 'about:blank'], { stdio: 'ignore' });
let target; for (let i = 0; i < 50 && !target; i++) { try { target = (await (await fetch('http://127.0.0.1:9336/json')).json()).find(t => t.type === 'page'); } catch { await sleep(200); } }
const ws = new WebSocket(target.webSocketDebuggerUrl); await new Promise(r => ws.addEventListener('open', r));
let id = 0; const pend = new Map();
ws.addEventListener('message', m => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d.result); pend.delete(d.id); } });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async (e) => (await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true })).result.value;
await send('Page.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
const tok = (await (await fetch(BASE + '/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username: 'admin', password: 'admin123' }) })).json()).token;
await send('Page.navigate', { url: BASE + '/admin.html' }); await sleep(800);
await ev(`localStorage.setItem('fn_token', ${JSON.stringify(tok)}); localStorage.setItem('fn_role','ADMIN'); location.reload(); true`);
for (const tab of ['stock', 'fair', 'peak', 'forecast']) {
  await sleep(1500);
  await ev(`document.querySelector('[data-tab="${tab}"]').click(); true`);
  await sleep(1500);
  const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
  writeFileSync(join(OUT, 'admin-' + tab + '.png'), Buffer.from(r.data, 'base64'));
}
console.log('ok'); ws.close(); proc.kill();
