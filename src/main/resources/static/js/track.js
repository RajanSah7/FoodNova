/* Live order tracking. Bookmarkable: /track.html?code=<trackCode>. */
(function () {
  'use strict';
  const { $, el, t, pick, hhmm, money } = FN;
  const code = new URLSearchParams(location.search).get('code');
  let order = null;

  function itemState(line) {
    if (['READY', 'COLLECTED'].includes(order.status)) return 'itemDone';
    const now = Date.now();
    if (FN.parseLocal(line.finishAt).getTime() <= now) return 'itemDone';
    if (FN.parseLocal(line.startAt).getTime() <= now) return 'itemCooking';
    return 'itemWaiting';
  }
  const stateIcon = { itemDone: '✅', itemCooking: '🔥', itemWaiting: '⏱️' };

  function render() {
    if (!order) return;
    $('#track').hidden = false;
    document.title = order.token + ' — FoodNova';
    $('#status').replaceChildren(FN.statusPill(order.status));
    $('#token').textContent = order.token;
    $('#ready-time').textContent = hhmm(order.readyAt);
    $('#where').textContent = '🏪 ' + pick(order, 'canteenName') + ' · ' + order.canteenLocation;
    $('#shelf').textContent = order.shelf;
    $('#paid').replaceChildren(el('span', {
      class: 'badge ' + (order.paid ? 'badge-ok' : 'badge-warn'),
      text: (order.paid ? '✔ ' : '💵 ') + t(order.paid ? 'paid' : 'unpaid')
    }));
    $('#total').textContent = money(order.total);
    const ch = order.channel === 'GUEST' ? 'guest' : order.channel === 'WALKIN' ? 'walkin' : 'student';
    $('#who').textContent = (order.customerName ? order.customerName + ' · ' : '') + t(ch);

    $('#lines').replaceChildren(...order.items.map(l => {
      const st = itemState(l);
      return el('li', {},
        el('span', { class: 'icon', 'aria-hidden': 'true', text: l.icon }),
        el('span', { class: 'grow strong', text: l.qty + ' × ' + pick(l, 'name') }),
        el('span', { class: 'badge ' + (st === 'itemDone' ? 'badge-ok' : st === 'itemCooking' ? 'badge-warn' : 'badge-info'),
          text: stateIcon[st] + ' ' + t(st) }));
    }));

    const open = ['PLACED', 'COOKING', 'READY', 'DELAYED'].includes(order.status);
    $('#qr-box').hidden = !open || !order.qr;
    if (open && order.qr && !$('#qr').src) $('#qr').src = '/api/track/' + encodeURIComponent(code) + '/qr.png';
    $('#btn-cancel').hidden = !order.canCancel;

    const banner = $('#banner');
    banner.replaceChildren();
    if (order.status === 'READY') banner.append(el('div', { class: 'banner banner-ok', text: '✅ ' + t('readyNow') + ' — ' + t('shelf') + ' ' + order.shelf }));
    if (order.status === 'DELAYED') banner.append(el('div', { class: 'banner banner-bad', text: '⏳ ' + t('delayedMsg') }));
    tick();
    notifyOnce();
  }

  function tick() {
    if (!order) return;
    const cd = $('#countdown');
    if (order.status === 'READY') { cd.textContent = '✅ ' + t('readyNow'); return; }
    if (!['PLACED', 'COOKING', 'DELAYED'].includes(order.status)) { cd.textContent = ''; return; }
    const m = FN.minutesUntil(order.readyAt);
    cd.textContent = m > 0 ? t('readyIn') + ' ' + m + ' ' + t('min') : (order.status === 'DELAYED' ? '' : '…');
  }

  // Tell the customer once (not on every refresh) when it's ready or running late.
  function notifyOnce() {
    const key = 'fn_seen_' + order.id + '_' + order.status;
    if (!['READY', 'DELAYED'].includes(order.status) || localStorage.getItem(key)) return;
    localStorage.setItem(key, '1');
    if (navigator.vibrate) navigator.vibrate(order.status === 'READY' ? [200, 100, 200] : [400]);
    FN.toast(order.status === 'READY' ? t('readyNow') : t('delayedMsg'), order.status === 'DELAYED');
  }

  async function load() {
    try {
      order = await FN.get('/api/track/' + encodeURIComponent(code));
      render();
    } catch (e) { FN.toast(e.message, true); }
  }

  async function cancel() {
    if (!window.confirm(t('cancelSure'))) return;
    try {
      order = await FN.post('/api/orders/' + order.id + '/cancel');
      render();
    } catch (e) { FN.toast(e.message, true); }
  }

  async function save() {
    const url = location.href;
    try {
      if (navigator.share) await navigator.share({ title: 'FoodNova ' + order.token, url });
      else { await navigator.clipboard.writeText(url); FN.toast(t('copied')); }
    } catch (e) { /* user dismissed */ }
  }

  function setLive(on) {
    const b = $('#live');
    b.textContent = on ? '🟢 ' + t('live') : '⚪ ' + t('offline');
  }

  document.addEventListener('DOMContentLoaded', () => {
    if (!code) { location.href = '/'; return; }
    $('#btn-cancel').addEventListener('click', cancel);
    $('#btn-save').addEventListener('click', save);
    document.addEventListener('fn:lang', render);
    setLive(false);
    load();
    FN.live(['/topic/track/' + code], (msg) => {
      if (msg && msg.token) { order = Object.assign({}, msg, { qr: msg.qr || (order && order.qr) }); render(); }
    }, setLive);
    setInterval(tick, 15000);
    setInterval(load, 30000);   // safety net if the socket drops on 3G
    FN.registerSW();
  });
})();
