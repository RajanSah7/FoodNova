/* Customer app: pick item -> pick pickup time -> confirm. Students and guests share it. */
(function () {
  'use strict';
  const { $, el, t, pick, hhmm, money } = FN;
  const GUEST_MAX = 6;

  const state = {
    canteens: [], canteen: null, menu: [], cart: new Map(), // itemId -> qty
    slots: [], slotId: null, pay: 'ONLINE_TEST', busy: false, slotTimer: null
  };

  const views = ['v-home', 'v-canteen', 'v-menu', 'v-login', 'v-signup', 'v-orders'];
  let lastMain = 'v-canteen';
  function show(id) {
    views.forEach(v => { $('#' + v).hidden = v !== id; });
    if (id === 'v-canteen' || id === 'v-menu') lastMain = id;
    window.scrollTo(0, 0);
  }

  const isStudent = () => FN.auth.role === 'STUDENT';
  const isGuest = () => FN.auth.role === 'GUEST';
  const cartQty = () => Array.from(state.cart.values()).reduce((a, b) => a + b, 0);

  // ---------- header ----------
  function renderHeader() {
    const signedIn = isStudent() || isGuest();
    $('#who').textContent = isStudent() ? FN.auth.name : t('loginShort');
    $('#btn-orders').hidden = !signedIn;
    $('#guest-fields').hidden = isStudent() || (isGuest() && localStorage.getItem('fn_guest_phone'));
    $('#g-name').value = localStorage.getItem('fn_guest_name') || '';
    $('#g-phone').value = localStorage.getItem('fn_guest_phone') || '';
  }

  // ---------- canteens ----------
  async function loadCanteens() {
    state.canteens = await FN.get('/api/canteens');
    const wanted = new URLSearchParams(location.search).get('c') || localStorage.getItem('fn_canteen');
    const found = state.canteens.find(c => String(c.id) === wanted || c.code === wanted);
    if (found) return openCanteen(found);
    renderCanteens();
    show('v-canteen');
  }

  function renderCanteens() {
    const list = $('#canteen-list');
    list.replaceChildren(...state.canteens.map(c => el('button', {
      class: 'card canteen-card', type: 'button', onclick: () => openCanteen(c)
    },
      el('span', { class: 'icon', 'aria-hidden': 'true', text: '🏪' }),
      el('span', { class: 'grow' },
        el('strong', { style: 'font-size:1.25rem;display:block', text: pick(c, 'name') }),
        el('span', { class: 'muted', text: '📍 ' + c.location })),
      el('span', { class: 'badge ' + busyBadge(c.busyNow), text: t(c.busyNow) })
    )));
  }

  const busyBadge = (b) => b === 'QUIET' ? 'badge-ok' : b === 'BUSY' ? 'badge-warn' : b === 'CLOSED' ? 'badge-info' : 'badge-bad';

  async function openCanteen(c) {
    if (state.canteen && state.canteen.id !== c.id) state.cart.clear();
    state.canteen = c;
    localStorage.setItem('fn_canteen', c.id);
    $('#canteen-name').textContent = '🏪 ' + pick(c, 'name');
    show('v-menu');
    state.menu = await FN.get('/api/canteens/' + c.id + '/menu');
    renderMenu();
    renderSheet();
  }

  // ---------- menu ----------
  function renderMenu() {
    $('#menu-grid').replaceChildren(...state.menu.map(m => {
      const q = state.cart.get(m.id) || 0;
      const card = el('div', {
        class: 'item' + (q ? ' in-cart' : '') + (m.soldOut ? ' sold-out' : ''),
        role: 'button', tabindex: '0', 'aria-disabled': m.soldOut ? 'true' : null,
        'aria-label': pick(m, 'name') + ' ' + money(m.price),
        onclick: () => add(m), onkeydown: (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); add(m); } }
      },
        el('span', { class: 'emoji', 'aria-hidden': 'true', text: m.icon }),
        el('span', { class: 'name', text: pick(m, 'name') }),
        el('span', { class: 'price', text: money(m.price) }),
        el('span', { class: 'row', style: 'gap:4px' },
          el('span', { class: 'badge ' + (m.veg ? 'badge-ok' : 'badge-bad'), text: (m.veg ? '🟢 ' : '🔴 ') + t(m.veg ? 'veg' : 'nonveg') }),
          m.soldOut ? el('span', { class: 'badge badge-bad', text: '⛔ ' + t('soldOut') })
            : m.low ? el('span', { class: 'badge badge-warn', text: '⚠️ ' + t('low') }) : null),
        q ? el('span', { class: 'qty', 'aria-label': q + ' ' + t('items'), text: q }) : null,
        q ? el('button', {
          class: 'minus', type: 'button', 'aria-label': '−', text: '−',
          onclick: (e) => { e.stopPropagation(); remove(m); }
        }) : null
      );
      return card;
    }));
  }

  function add(m) {
    if (m.soldOut) return FN.toast(t('soldOut'), true);
    const q = state.cart.get(m.id) || 0;
    if (q + 1 > m.stockLeft) return FN.toast(t('SOLD_OUT'), true);
    if (!isStudent() && cartQty() + 1 > GUEST_MAX) return FN.toast(t('CART_TOO_BIG'), true);
    state.cart.set(m.id, q + 1);
    renderMenu();
    renderSheet();
  }

  function remove(m) {
    const q = (state.cart.get(m.id) || 0) - 1;
    if (q <= 0) state.cart.delete(m.id); else state.cart.set(m.id, q);
    renderMenu();
    renderSheet();
  }

  // ---------- sheet: pickup time + confirm ----------
  function renderSheet() {
    const n = cartQty();
    $('#sheet').hidden = n === 0;
    if (!n) return;
    const total = state.menu.reduce((s, m) => s + (state.cart.get(m.id) || 0) * m.price, 0);
    $('#cart-summary').textContent = '🛒 ' + n + ' ' + t(n === 1 ? 'item' : 'items') + ' · ' + money(total);
    clearTimeout(state.slotTimer);
    state.slotTimer = setTimeout(loadSlots, 250);
  }

  async function loadSlots() {
    if (!state.canteen || !state.cart.size) return;
    const items = Array.from(state.cart.entries()).map(([id, q]) => id + ':' + q).join(',');
    try {
      state.slots = await FN.get('/api/canteens/' + state.canteen.id + '/slots?items=' + items);
    } catch (e) { return FN.toast(e.message, true); }
    const usable = state.slots.filter(s => s.open && s.onlineLeft > 0);
    if (!usable.some(s => s.id === state.slotId)) state.slotId = usable.length ? usable[0].id : null;
    renderChips();
    loadReco();
  }

  /** Another canteen would have THIS cart ready 5+ min sooner? Offer a one-tap switch. */
  async function loadReco() {
    const box = $('#reco');
    box.replaceChildren();
    if (state.canteens.length < 2 || !state.cart.size) return;
    const codes = Array.from(state.cart.entries()).map(([id, q]) => (state.menu.find(m => m.id === id) || {}).code + ':' + q).join(',');
    let recos;
    try { recos = await FN.get('/api/canteens/recommend?items=' + encodeURIComponent(codes)); } catch (e) { return; }
    const mine = recos.find(r => r.canteenId === state.canteen.id);
    const best = recos.find(r => r.waitMin !== null);
    if (!best || !mine || best.canteenId === mine.canteenId || mine.waitMin === null || mine.waitMin - best.waitMin < 5) return;
    box.append(el('div', { class: 'banner banner-ok row-between', style: 'margin-bottom:8px' },
      el('span', { text: '🏪 ' + pick(best, 'name') + ' · ✅ ' + hhmm(best.readyAt) + ' (' + (mine.waitMin - best.waitMin) + ' ' + t('sooner') + ')' }),
      el('button', { class: 'btn btn-sm', type: 'button', onclick: () => switchCanteen(best.canteenId) },
        el('span', { class: 'icon', 'aria-hidden': 'true', text: '🔁' }), t('switchTo'))));
  }

  /** Move the cart to another canteen by item code. */
  async function switchCanteen(id) {
    const byCode = new Map(Array.from(state.cart.entries()).map(([mid, q]) => [(state.menu.find(m => m.id === mid) || {}).code, q]));
    const c = state.canteens.find(x => x.id === id);
    state.cart.clear();
    await openCanteen(c);
    state.menu.forEach(m => { if (byCode.has(m.code)) state.cart.set(m.id, byCode.get(m.code)); });
    renderMenu(); renderSheet();
  }

  function renderChips() {
    const chips = state.slots.filter(s => s.open).map(s => {
      const full = s.onlineLeft <= 0;
      return el('button', {
        class: 'chip', type: 'button', disabled: full,
        'aria-pressed': String(s.id === state.slotId),
        onclick: () => { state.slotId = s.id; renderChips(); }
      },
        el('span', { class: 't', text: hhmm(s.start) }),
        el('span', { class: 's', text: s.estimatedReadyAt ? '✅ ' + t('readyAbout') + ' ' + hhmm(s.estimatedReadyAt) : '' }),
        el('span', { class: 's busy-' + s.busy, text: t(s.busy) }));
    });
    $('#slot-chips').replaceChildren(...chips);
    $('#btn-confirm').disabled = !state.slotId;
  }

  function setPay(p) {
    state.pay = p;
    $('#pay-online').setAttribute('aria-pressed', String(p === 'ONLINE_TEST'));
    $('#pay-cash').setAttribute('aria-pressed', String(p === 'CASH'));
  }

  async function ensureIdentity() {
    if (isStudent()) return;
    const name = $('#g-name').value.trim();
    const phone = $('#g-phone').value.trim();
    if (!name || !/^[0-9+ ]{6,15}$/.test(phone)) {
      $('#guest-fields').hidden = false;
      (!name ? $('#g-name') : $('#g-phone')).focus();
      throw Object.assign(new Error(t('INVALID')), { code: 'INVALID' });
    }
    if (isGuest() && localStorage.getItem('fn_guest_phone') === phone && localStorage.getItem('fn_guest_name') === name) return;
    const r = await FN.post('/api/guest/session', { name, phone, guestId: localStorage.getItem('fn_guest_id') });
    FN.auth.save(r);
    localStorage.setItem('fn_guest_name', name);
    localStorage.setItem('fn_guest_phone', phone);
  }

  async function confirm() {
    if (state.busy || !state.slotId) return;
    state.busy = true;
    $('#btn-confirm').disabled = true;
    try {
      await ensureIdentity();
      const order = await FN.post('/api/orders', {
        canteenId: state.canteen.id, slotId: state.slotId, paymentMethod: state.pay,
        items: Array.from(state.cart.entries()).map(([menuItemId, qty]) => ({ menuItemId, qty }))
      });
      state.cart.clear();
      location.href = '/track.html?code=' + encodeURIComponent(order.trackCode);
    } catch (e) {
      FN.toast(e.message, true);
      if (e.code === 'SLOT_FULL' || e.code === 'SLOT_PASSED' || e.code === 'SOLD_OUT') {
        state.menu = await FN.get('/api/canteens/' + state.canteen.id + '/menu');
        renderMenu();
        loadSlots();
      }
      if (e.code === 'LOGIN_NEEDED') { FN.auth.clear(); renderHeader(); }
    } finally {
      state.busy = false;
      $('#btn-confirm').disabled = !state.slotId;
    }
  }

  // ---------- login / orders ----------
  async function login(ev) {
    ev.preventDefault();
    try {
      const r = await FN.post('/api/auth/login', { username: $('#l-user').value, password: $('#l-pass').value });
      if (r.role !== 'STUDENT') {
        FN.auth.save(r);
        location.href = r.role === 'KITCHEN' ? '/kitchen.html' : r.role === 'COUNTER' ? '/counter.html' : '/admin.html';
        return;
      }
      FN.auth.save(r);
      renderHeader();
      show(lastMain);
      if (state.canteen) renderSheet();
    } catch (e) { FN.toast(e.message, true); }
  }

  async function signup(ev) {
    ev.preventDefault();
    try {
      const r = await FN.post('/api/auth/signup', {
        name: $('#su-name').value, registerNo: $('#su-reg').value, phone: $('#su-phone').value, password: $('#su-pass').value
      });
      FN.auth.save(r);
      renderHeader();
      FN.toast('🎉 ' + t('welcome') + ', ' + r.name);
      show(lastMain);
      if (state.canteen) renderSheet();
    } catch (e) {
      FN.toast(e.message, true);
      if (e.code === 'REGISTER_TAKEN') { $('#l-user').value = $('#su-reg').value; show('v-login'); }
    }
  }

  async function showOrders() {
    show('v-orders');
    const list = $('#orders-list');
    list.replaceChildren();
    try {
      const orders = await FN.get('/api/orders/mine');
      if (!orders.length) return list.append(el('p', { class: 'muted', text: t('noOrders') }));
      list.append(...orders.map(o => el('a', {
        class: 'card row-between', href: '/track.html?code=' + o.trackCode, style: 'text-decoration:none;color:inherit'
      },
        el('span', {}, el('span', { class: 'token', style: 'font-size:1.75rem', text: o.token }),
          el('span', { class: 'muted', style: 'display:block', text: '🏪 ' + pick(o, 'canteenName') + ' · 🕒 ' + hhmm(o.readyAt) })),
        FN.statusPill(o.status))));
    } catch (e) { FN.toast(e.message, true); }
  }

  // Used by voice.js: add N of an item, through the same checks as a tap.
  window.FN_order = {
    menu: () => state.menu,
    addTimes: (m, n) => { for (let i = 0; i < n; i++) add(m); }
  };

  // ---------- wiring ----------
  document.addEventListener('DOMContentLoaded', () => {
    renderHeader();
    $('#btn-change').addEventListener('click', () => { renderCanteens(); show('v-canteen'); });
    $('#btn-clear').addEventListener('click', () => { state.cart.clear(); renderMenu(); renderSheet(); });
    $('#btn-confirm').addEventListener('click', confirm);
    $('#pay-online').addEventListener('click', () => setPay('ONLINE_TEST'));
    $('#pay-cash').addEventListener('click', () => setPay('CASH'));
    $('#btn-orders').addEventListener('click', showOrders);
    $('#btn-login').addEventListener('click', () => {
      if (isStudent()) { FN.auth.clear(); renderHeader(); FN.toast(t('logout')); return; }
      show('v-login');
    });
    $('#login-form').addEventListener('submit', login);
    $('#signup-form').addEventListener('submit', signup);
    $('#btn-to-signup').addEventListener('click', () => show('v-signup'));
    $('#btn-to-login').addEventListener('click', () => show('v-login'));
    FN.$$('[data-back]').forEach(b => b.addEventListener('click', () => show(lastMain)));
    document.addEventListener('fn:lang', () => {
      renderHeader();
      if (state.canteens.length) renderCanteens();
      if (state.canteen) { $('#canteen-name').textContent = '🏪 ' + pick(state.canteen, 'name'); renderMenu(); renderSheet(); }
    });
    $('#btn-home').addEventListener('click', () => show('v-home'));
    $('#home-guest').addEventListener('click', () => { renderCanteens(); show('v-canteen'); });
    $('#home-student').addEventListener('click', () => (isStudent() ? (renderCanteens(), show('v-canteen')) : show('v-login')));
    const direct = new URLSearchParams(location.search).has('c') || isStudent() || isGuest();
    loadCanteens().then(() => { if (!direct) show('v-home'); }).catch(e => FN.toast(e.message, true));
    FN.registerSW();
  });
})();
