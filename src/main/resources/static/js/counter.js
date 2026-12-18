/* Counter: pickup (scan QR -> type token -> admin override) and walk-in cash orders. */
(function () {
  'use strict';
  const { $, $$, el, t, pick, hhmm, money } = FN;
  let canteenId, scanner = null, lastScan = '', typed = '';
  const walk = { menu: [], cart: new Map(), slots: [], slotId: null };

  // ---------------- offline verification ----------------
  const b64u = (s) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((s.length + 3) % 4)), c => c.charCodeAt(0));
  async function publicKey() {
    let raw = localStorage.getItem('fn_qr_pub');
    try {
      const k = await FN.get('/api/keys/qr');
      raw = k.raw; localStorage.setItem('fn_qr_pub', raw);
    } catch (e) { /* offline: use the cached key */ }
    return raw;
  }
  /** Verifies an FN1 payload with the cached Ed25519 PUBLIC key, no network. null = can't check here. */
  async function verifyLocally(payload) {
    const raw = localStorage.getItem('fn_qr_pub');
    const parts = String(payload).trim().split('.');
    if (parts.length !== 3 || parts[0] !== 'FN1') return { ok: false };
    if (!raw || !crypto.subtle) return null;
    try {
      const key = await crypto.subtle.importKey('raw', b64u(raw), { name: 'Ed25519' }, false, ['verify']);
      const ok = await crypto.subtle.verify({ name: 'Ed25519' }, key, b64u(parts[2]), new TextEncoder().encode(parts[0] + '.' + parts[1]));
      return { ok, claims: ok ? JSON.parse(new TextDecoder().decode(b64u(parts[1]))) : null };
    } catch (e) { return null; }   // browser without Ed25519 support
  }
  const collectedHere = () => new Set(JSON.parse(localStorage.getItem('fn_collected') || '[]'));
  const markCollectedHere = (id) => { const s = collectedHere(); s.add(id); localStorage.setItem('fn_collected', JSON.stringify([...s].slice(-500))); };
  const outbox = () => JSON.parse(localStorage.getItem('fn_outbox') || '[]');
  async function flushOutbox() {
    const q = outbox(); const keep = [];
    for (const job of q) {
      try { await FN.post('/api/counter/orders/' + job.id + '/collect', { via: job.via }); }
      catch (e) { if (e.code === 'NETWORK') keep.push(job); }
    }
    localStorage.setItem('fn_outbox', JSON.stringify(keep));
  }

  // ---------------- result card ----------------
  function showResult(kind, order, opts) {
    opts = opts || {};
    const ok = kind === 'VERIFIED';
    const box = el('div', { class: 'card result stack ' + (ok ? 'ok' : 'bad') },
      el('div', { class: 'row-between' },
        el('strong', { style: 'font-size:1.5rem', text: (ok ? '✅ ' : '⛔ ') + t(kind === 'INVALID' ? 'INVALID_QR' : kind) }),
        opts.offline ? el('span', { class: 'badge badge-info', text: '📴 ' + t('checkedHere') }) : null),
      order ? el('div', { class: 'row-between' },
        el('span', { class: 'token', text: order.token }),
        el('span', { class: 'center' }, el('div', { class: 'small strong', text: t('shelf') }), el('span', { class: 'token', style: 'font-size:2.5rem', text: order.shelf }))) : null,
      order && order.items ? el('ul', { class: 'lines' }, ...order.items.map(l => el('li', {},
        el('span', { class: 'icon', 'aria-hidden': 'true', text: l.icon }), el('span', { class: 'grow strong', text: l.qty + ' × ' + pick(l, 'name') })))) : null,
      order && order.paid === false ? el('div', { class: 'banner banner-warn', text: '💵 ' + t('unpaidTakeCash') + ' ' + money(order.total) }) : null,
      ok && order ? el('button', { class: 'btn btn-ok btn-lg btn-block', type: 'button', onclick: () => handOver(order, opts.via || 'QR') },
        el('span', { class: 'icon', 'aria-hidden': 'true', text: '🤝' }), t('handOver')) : null,
      kind === 'NOT_READY' && order && FN.auth.role === 'ADMIN' ? overrideButtons(order) : null);
    $('#result').replaceChildren(box);
    if (navigator.vibrate) navigator.vibrate(ok ? 80 : [200, 80, 200]);
  }

  function overrideButtons(order) {
    return el('div', { class: 'stack' }, el('strong', { text: '🛡️ ' + t('override') }),
      el('div', { class: 'row' }, ...['reasonPhone', 'reasonQr', 'reasonKnown'].map(r => el('button', {
        class: 'btn btn-bad', type: 'button', onclick: () => handOver(order, 'OVERRIDE', t(r))
      }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '⚠️' }), t(r)))));
  }

  async function handOver(order, via, reason) {
    try {
      await FN.post('/api/counter/orders/' + order.id + '/collect', { via, reason });
      markCollectedHere(order.id);
      $('#result').replaceChildren(el('div', { class: 'card result ok' }, el('strong', { style: 'font-size:1.5rem', text: '🤝 ' + t('handedOver') + ' · ' + order.token })));
      loadShelf();
    } catch (e) {
      if (e.code === 'NETWORK' && via === 'QR') {
        const q = outbox(); q.push({ id: order.id, via }); localStorage.setItem('fn_outbox', JSON.stringify(q));
        markCollectedHere(order.id);
        $('#result').replaceChildren(el('div', { class: 'card result ok' }, el('strong', { text: '📴 ' + t('queuedOffline') + ' · ' + order.token })));
      } else FN.toast(e.message, true);
    }
  }

  // ---------------- 1. scan ----------------
  async function onScan(text) {
    if (text === lastScan) return;
    lastScan = text; setTimeout(() => { lastScan = ''; }, 3000);
    const local = await verifyLocally(text);
    if (local && !local.ok) return showResult('INVALID');
    if (local && collectedHere().has(local.claims.o)) return showResult('ALREADY_COLLECTED', { token: local.claims.t, shelf: '' });
    try {
      const r = await FN.post('/api/counter/verify', { payload: text });
      showResult(r.result, r.order, { via: 'QR' });
    } catch (e) {
      if (e.code === 'NETWORK' && local && local.ok) {
        // Offline: signature is genuine and this device hasn't handed it over. Hand over, sync later.
        showResult('VERIFIED', { id: local.claims.o, token: local.claims.t, shelf: '?' }, { offline: true, via: 'QR' });
      } else FN.toast(e.message, true);
    }
  }

  function startCamera() {
    if (!window.Html5Qrcode) return FN.toast(t('ERROR'), true);
    if (scanner) return;
    scanner = new Html5Qrcode('reader');
    scanner.start({ facingMode: 'environment' }, { fps: 10, qrbox: 240 }, onScan, () => {})
      .catch(err => { scanner = null; FN.toast(String(err), true); });
  }

  // ---------------- 2. token keypad (no keyboard) ----------------
  function renderKeypad() {
    const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '⌫', '0', '🔍'];
    $('#keypad').replaceChildren(...keys.map(k => el('button', {
      class: 'btn btn-lg' + (k === '🔍' ? ' btn-primary' : ''), type: 'button', 'aria-label': k === '🔍' ? t('find') : k === '⌫' ? 'delete' : k,
      onclick: () => {
        if (k === '⌫') typed = typed.slice(0, -1);
        else if (k === '🔍') return lookup();
        else if (typed.length < 4) typed += k;
        $('#typed').textContent = typed || '—';
      }
    }, k === '🔍' ? [el('span', { class: 'icon', 'aria-hidden': 'true', text: '🔍' }), t('find')] : k)));
  }
  async function lookup() {
    if (!typed) return;
    try {
      const r = await FN.get('/api/counter/lookup?token=' + typed + '&canteenId=' + canteenId);
      showResult(r.result, r.order, { via: 'TOKEN' });
      typed = ''; $('#typed').textContent = '—';
    } catch (e) { FN.toast(e.message, true); }
  }

  // ---------------- 3. walk-in (same scheduler, AW- token) ----------------
  async function loadWalkin() {
    walk.menu = await FN.get('/api/canteens/' + canteenId + '/menu');
    renderWalkin();
    loadWalkSlots();
  }
  function renderWalkin() {
    $('#w-menu').replaceChildren(...walk.menu.map(m => {
      const q = walk.cart.get(m.id) || 0;
      return el('div', {
        class: 'item' + (q ? ' in-cart' : '') + (m.soldOut ? ' sold-out' : ''), role: 'button', tabindex: '0',
        onclick: () => { if (m.soldOut || q + 1 > m.stockLeft) return; walk.cart.set(m.id, q + 1); renderWalkin(); loadWalkSlots(); }
      },
        el('span', { class: 'emoji', 'aria-hidden': 'true', text: m.icon }), el('span', { class: 'name', text: pick(m, 'name') }),
        el('span', { class: 'price', text: money(m.price) }),
        m.soldOut ? el('span', { class: 'badge badge-bad', text: '⛔ ' + t('soldOut') }) : null,
        q ? el('span', { class: 'qty', text: q }) : null,
        q ? el('button', { class: 'minus', type: 'button', text: '−', onclick: (e) => {
          e.stopPropagation(); if (q <= 1) walk.cart.delete(m.id); else walk.cart.set(m.id, q - 1); renderWalkin(); loadWalkSlots();
        } }) : null);
    }));
    const total = walk.menu.reduce((s, m) => s + (walk.cart.get(m.id) || 0) * m.price, 0);
    $('#w-total').textContent = total ? '· ' + money(total) : '';
  }
  async function loadWalkSlots() {
    const items = [...walk.cart.entries()].map(([i, q]) => i + ':' + q).join(',');
    walk.slots = await FN.get('/api/canteens/' + canteenId + '/slots' + (items ? '?items=' + items : ''));
    const usable = walk.slots.filter(s => s.open && s.walkinLeft > 0);
    if (!usable.some(s => s.id === walk.slotId)) walk.slotId = usable.length ? usable[0].id : null;
    $('#w-slots').replaceChildren(...walk.slots.filter(s => s.open).map(s => el('button', {
      class: 'chip', type: 'button', disabled: s.walkinLeft <= 0, 'aria-pressed': String(s.id === walk.slotId),
      onclick: () => { walk.slotId = s.id; loadWalkSlots(); }
    }, el('span', { class: 't', text: hhmm(s.start) }),
      el('span', { class: 's', text: s.estimatedReadyAt ? '✅ ' + hhmm(s.estimatedReadyAt) : '' }),
      el('span', { class: 's busy-' + s.busy, text: t(s.busy) }))));
  }
  async function placeWalkin() {
    if (!walk.cart.size) return FN.toast(t('EMPTY_CART'), true);
    try {
      const o = await FN.post('/api/counter/orders', {
        canteenId, slotId: walk.slotId, customerName: $('#w-name').value,
        items: [...walk.cart.entries()].map(([menuItemId, qty]) => ({ menuItemId, qty }))
      });
      walk.cart.clear(); $('#w-name').value = '';
      $('#result').replaceChildren(el('div', { class: 'card card-hero result ok stack' },
        el('div', { class: 'muted strong', text: t('yourToken') }), el('div', { class: 'token', text: o.token }),
        el('div', { class: 'big-time', text: '🕒 ' + hhmm(o.readyAt) }),
        el('div', { class: 'strong', text: '📍 ' + t('shelf') + ' ' + o.shelf + ' · ' + money(o.total) + ' ✔ ' + t('paid') })));
      loadWalkin();
    } catch (e) { FN.toast(e.message, true); loadWalkin(); }
  }

  // ---------------- 4. shelf ----------------
  async function loadShelf() {
    try {
      const list = await FN.get('/api/counter/shelf?canteenId=' + canteenId);
      $('#shelf-list').replaceChildren(...list.map(o => el('div', { class: 'card row-between' },
        el('span', {}, el('span', { class: 'token', style: 'font-size:2rem', text: o.token }),
          el('span', { class: 'strong', style: 'display:block', text: '📍 ' + t('shelf') + ' ' + o.shelf + (o.paid ? '' : ' · 💵 ' + money(o.total)) })),
        el('button', { class: 'btn btn-ok', type: 'button', onclick: () => handOver(o, 'TOKEN') },
          el('span', { class: 'icon', 'aria-hidden': 'true', text: '🤝' }), t('handOver')))));
    } catch (e) { /* offline */ }
  }

  function tab(name) {
    $$('[data-tab]').forEach(b => b.setAttribute('aria-selected', String(b.dataset.tab === name)));
    $$('[data-panel]').forEach(p => { p.hidden = p.dataset.panel !== name; });
    $('#result').replaceChildren();
    if (name === 'walkin') loadWalkin().catch(e => FN.toast(e.message, true));
    if (name === 'shelf') loadShelf();
  }

  function setNet() {
    $('#net').textContent = navigator.onLine ? '🟢 ' + t('live') : '📴 ' + t('offline');
    if (navigator.onLine) flushOutbox();
  }

  document.addEventListener('DOMContentLoaded', () => {
    const shell = $('#main').cloneNode(true);
    $('#btn-logout').addEventListener('click', FN.logout);
    FN.requireStaff(['COUNTER', 'ADMIN'], $('#main'), () => {
      $('#main').replaceWith(shell);
      FN.applyI18n();
      canteenId = FN.staffCanteen();
      $$('[data-tab]').forEach(b => b.addEventListener('click', () => tab(b.dataset.tab)));
      $('#btn-camera').addEventListener('click', startCamera);
      $('#w-place').addEventListener('click', placeWalkin);
      renderKeypad();
      publicKey();
      setNet();
      window.addEventListener('online', setNet);
      window.addEventListener('offline', setNet);
      FN.live(['/topic/kitchen/' + canteenId], () => { if (!$('[data-panel="shelf"]').hidden) loadShelf(); });
      window.FN_counter = { onScan };   // used by tools/browser-check (simulated scan)
    });
    document.addEventListener('fn:lang', () => { renderKeypad(); if (walk.menu.length) renderWalkin(); });
    FN.registerSW();
  });
})();
