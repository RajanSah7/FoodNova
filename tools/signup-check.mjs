// Browser check: a new student signs up from the app at 360px and is signed in.
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
const BASE = process.argv[2] || 'http://localhost:8080', OUT = process.argv[3] || 'screenshots';
mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const proc = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', '--remote-debugging-port=9337',
  '--no-first-run', `--user-data-dir=${mkdtempSync(join(tmpdir(), 'fn-'))}`, 'about:blank'], { stdio: 'ignore' });
let target; for (let i = 0; i < 50 && !target; i++) { try { target = (await (await fetch('http://127.0.0.1:9337/json')).json()).find(t => t.type === 'page'); } catch { await sleep(200); } }
const ws = new WebSocket(target.webSocketDebuggerUrl); await new Promise(r => ws.addEventListener('open', r));
let id = 0; const pend = new Map();
ws.addEventListener('message', m => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d.result); pend.delete(d.id); } });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async (e) => (await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true })).result.value;
const shot = async (n) => writeFileSync(join(OUT, n + '.png'), Buffer.from((await send('Page.captureScreenshot', { format: 'png' })).data, 'base64'));
const waitFor = async (e) => { for (let i = 0; i < 60; i++) { if (await ev(e)) return; await sleep(150); } throw new Error('timeout ' + e); };
await send('Page.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 360, height: 780, deviceScaleFactor: 2, mobile: true });
await send('Page.navigate', { url: BASE + '/?c=A' });
await waitFor(`document.querySelectorAll('#menu-grid .item').length > 0`);
await ev(`document.querySelector('#btn-login').click(); true`);
await ev(`document.querySelector('#btn-to-signup').click(); true`);
const reg = 'TEST' + Date.now().toString().slice(-6);
await ev(`(() => { document.querySelector('#su-name').value='Divya M'; document.querySelector('#su-reg').value='${reg}';
  document.querySelector('#su-phone').value='9445566778'; document.querySelector('#su-pass').value='divya123'; return true; })()`);
await shot('signup-form-360');
await ev(`document.querySelector('#signup-form').requestSubmit(); true`);
await waitFor(`localStorage.getItem('fn_role') === 'STUDENT'`);
await sleep(400);
const r = { who: await ev(`document.querySelector('#who').textContent`), onMenu: await ev(`!document.querySelector('#v-menu').hidden`),
  ordersButton: await ev(`!document.querySelector('#btn-orders').hidden`), guestFieldsHidden: await ev(`document.querySelector('#guest-fields').hidden`) };
await shot('signup-done-360');
await ev(`document.querySelector('[data-lang-toggle]').click(); document.querySelector('#btn-login').click(); true`);
console.log(JSON.stringify({ ok: true, registerNo: reg, ...r }, null, 2));
ws.close(); proc.kill();
