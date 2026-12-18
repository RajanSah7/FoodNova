/* Kitchen screen: zero typing. Batches auto-start at their planned time; the cook's
   one action is "Done". Order cards advance by themselves; the one confirm is "On shelf". */
(function () {
  'use strict';
  const { $, el, t, pick, hhmm } = FN;
  let canteenId, board = null, refreshTimer;

  function batchCard(b) {
    const cooking = b.status === 'COOKING';
    const pct = Math.round(100 * b.filled / b.capacity);
    return el('div', { class: 'batch' + (cooking ? ' cooking' : '') + (b.late ? ' late' : '') },
      el('div', { class: 'head' },
        el('span', {}, el('span', { class: 'icon', 'aria-hidden': 'true', text: b.icon }), ' ', pick(b, 'item')),
        el('span', { class: 'mono', text: '× ' + b.filled })),
      el('div', { class: 'fill', title: b.filled + ' / ' + b.capacity }, el('i', { style: 'width:' + pct + '%' })),
      el('div', { class: 'row-between', style: 'margin-top:6px' },
        el('span', { class: 'strong', text: (cooking ? '🔥 ' : '⏱️ ') + hhmm(b.startAt) + ' → ' + hhmm(b.finishAt)
          + (b.late ? ' · ⚠️ ' + t('late') : '') }),
        el('span', { class: 'muted small', text: b.filled + '/' + b.capacity })),
      el('div', { class: 'tokens' }, ...b.tokens.map(tk => el('span', { text: tk }))),
      b.canFinish ? el('button', {
        class: 'btn btn-ok btn-block btn-lg', type: 'button', style: 'margin-top:8px',
        onclick: () => act('/api/kitchen/batches/' + b.id + '/done')
      }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '✅' }), t('done'))
        : null,
      cooking ? null : el('div', { class: 'muted strong', style: 'margin-top:8px', text: '⏭️ ' + t('next') + ' ' + hhmm(b.startAt) }));
  }

  function orderCard(o) {
    const stage = o.stage;
    return el('div', { class: 'order-card' + (stage === 'PACK' ? ' ready' : '') + (o.status === 'DELAYED' ? ' late' : '') },
      el('div', { class: 'row-between' },
        el('span', { class: 'token', text: o.token }),
        el('span', { class: 'token', style: 'font-size:2rem', title: t('shelf'), text: o.shelf })),
      el('div', { class: 'strong', text: (stage === 'PACK' ? '📦 ' : stage === 'COOKING' ? '🔥 ' : stage === 'ON_SHELF' ? '✅ ' : '⏱️ ')
        + t('stage' + stage) + ' · 🕒 ' + hhmm(o.readyAt) + (o.status === 'DELAYED' ? ' · ⚠️ ' + t('late') : '') }),
      el('ul', { class: 'lines' }, ...o.items.map(l => el('li', { style: 'border-color:#444' },
        el('span', { class: 'icon', 'aria-hidden': 'true', text: l.icon }),
        el('span', { class: 'grow', text: l.qty + ' × ' + pick(l, 'name') })))),
      o.paid ? null : el('div', { class: 'badge badge-warn', text: '💵 ' + t('unpaidTakeCash') }),
      stage === 'PACK' ? el('button', {
        class: 'btn btn-primary btn-block btn-lg', type: 'button', style: 'margin-top:8px',
        onclick: () => act('/api/kitchen/orders/' + o.id + '/shelf')
      }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '✅' }), t('onShelf') + ' ' + o.shelf) : null);
  }

  function render() {
    if (!board) return;
    $('#canteen').textContent = '· ' + pick(board, 'canteenName');
    $('#stations').replaceChildren(...board.stations.map(s => el('div', { class: 'station-col' },
      el('h2', {}, el('span', { class: 'icon', 'aria-hidden': 'true', text: t('station' + s.code) }), pick(s, 'name'),
        s.units > 1 ? el('span', { class: 'badge', style: 'color:#fff', text: '× ' + s.units }) : null),
      s.batches.length ? s.batches.map(batchCard) : el('p', { class: 'muted', text: t('nothingToCook') }))));
    const rank = { PACK: 0, COOKING: 1, WAITING: 2, ON_SHELF: 3 };
    const orders = board.orders.slice().sort((a, b) => rank[a.stage] - rank[b.stage] || a.readyAt.localeCompare(b.readyAt));
    $('#orders').replaceChildren(...orders.map(orderCard));
  }

  async function load() {
    try { board = await FN.get('/api/kitchen/board?canteenId=' + canteenId); render(); }
    catch (e) { if (e.code === 'LOGIN_NEEDED' || e.status === 403) FN.logout(); else FN.toast(e.message, true); }
  }
  const soon = () => { clearTimeout(refreshTimer); refreshTimer = setTimeout(load, 300); };

  async function act(path) {
    try { await FN.post(path + '?canteenId=' + canteenId); load(); }
    catch (e) { FN.toast(e.message, true); }
  }

  function start() {
    canteenId = FN.staffCanteen();
    load();
    FN.live(['/topic/kitchen/' + canteenId], soon, (on) => { $('#live').textContent = on ? '🟢 ' + t('live') : '⚪ ' + t('offline'); });
    setInterval(load, 20000);
  }

  document.addEventListener('DOMContentLoaded', () => {
    const tickClock = () => { $('#clock').textContent = new Date().toTimeString().slice(0, 5); };
    tickClock(); setInterval(tickClock, 5000);
    $('#btn-logout').addEventListener('click', FN.logout);
    document.addEventListener('fn:lang', render);
    FN.requireStaff(['KITCHEN', 'ADMIN'], $('#main'), () => {
      $('#main').replaceChildren(
        el('section', { class: 'stations', id: 'stations' }),
        el('h2', { style: 'color:#fff;margin-top:24px' }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '🧾' }), ' ', el('span', { 'data-i18n': 'ordersT', text: t('ordersT') })),
        el('section', { class: 'grid', id: 'orders', style: 'grid-template-columns:repeat(auto-fill,minmax(220px,1fr))' }));
      start();
    });
    FN.registerSW();
  });
})();
