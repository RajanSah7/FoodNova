// Browser check: the entry page lets every kind of user reach their screen at 360px.
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
const BASE = process.argv[2] || 'http://localhost:8080', OUT = process.argv[3] || 'screenshots';
mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const proc = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', ['--headless=new', '--remote-debugging-port=9338',
  '--no-first-run', `--user-data-dir=${mkdtempSync(join(tmpdir(), 'fn-'))}`, 'about:blank'], { stdio: 'ignore' });
let target; for (let i = 0; i < 50 && !target; i++) { try { target = (await (await fetch('http://127.0.0.1:9338/json')).json()).find(t => t.type === 'page'); } catch { await sleep(200); } }
const ws = new WebSocket(target.webSocketDebuggerUrl); await new Promise(r => ws.addEventListener('open', r));
let id = 0; const pend = new Map();
ws.addEventListener('message', m => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d.result); pend.delete(d.id); } });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async (e) => (await send('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true })).result.value;
const shot = async (n) => writeFileSync(join(OUT, n + '.png'), Buffer.from((await send('Page.captureScreenshot', { format: 'png' })).data, 'base64'));
const waitFor = async (e) => { for (let i = 0; i < 60; i++) { if (await ev(e)) return; await sleep(150); } throw new Error('timeout ' + e); };
await send('Page.enable');
await send('Emulation.setDeviceMetricsOverride', { width: 360, height: 780, deviceScaleFactor: 2, mobile: true });
await send('Page.navigate', { url: BASE + '/' });
await waitFor(`!document.querySelector('#v-home').hidden`);
const r = {};
r.fitsWidth = await ev(`document.documentElement.scrollWidth <= 360`);
r.cards = await ev(`document.querySelectorAll('#v-home .canteen-card').length`);
r.links = await ev(`[...document.querySelectorAll('#v-home a')].map(a => a.getAttribute('href')).join(' ')`);
await shot('home-360');
await ev(`document.querySelector('[data-lang-toggle]').click(); true`); await sleep(300);
r.fitsWidthTa = await ev(`document.documentElement.scrollWidth <= 360`);
await shot('home-360-ta');
await ev(`document.querySelector('[data-lang-toggle]').click(); true`);
await ev(`document.querySelector('#home-guest').click(); true`);
await waitFor(`!document.querySelector('#v-canteen').hidden && document.querySelectorAll('#canteen-list .canteen-card').length > 0`);
r.guestToCanteens = true;
await ev(`document.querySelector('#btn-home').click(); document.querySelector('#home-student').click(); true`);
r.studentToLogin = await ev(`!document.querySelector('#v-login').hidden`);
console.log(JSON.stringify(r));
proc.kill(); process.exit(r.fitsWidth && r.fitsWidthTa && r.cards === 5 && r.studentToLogin ? 0 : 1);
