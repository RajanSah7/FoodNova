/* Admin: stock running out, demand forecast, sales, how busy, fairness, reliability, menu. */
(function () {
  'use strict';
  const { $, el, t, pick, hhmm, money } = FN;
  FN.addStrings({
    tStock: 'Running out', tForecast: 'Tomorrow', tSales: 'Sales', tPeak: 'How busy', tFair: 'Fair to all',
    tReliable: 'On time?', tMenu: 'Menu & prices', left: 'left', soldOutAt: 'Sells out', perMin: 'per min',
    lvlALERT: 'Running out soon', lvlWARN: 'Will run out before close', lvlOK: 'Enough', lvlSOLD_OUT: 'Sold out',
    rush: 'Demo rush: 40 orders', last7: 'Last 7 days', forecastT: 'Forecast', avg7: '7-day average', sameDay: 'Same weekday',
    suggest: 'Make', stockToday: 'Made today', cancelledOut: 'cancelled orders left out of the forecast',
    revenue: 'Revenue', ordersN: 'Orders', avgOrders: 'Usual orders (weekdays)', capacity: 'Room', todayBooked: 'Booked today',
    walkinRoom: 'Kept for walk-in', chStudent: 'Students', chGuest: 'Visitors', chWalkin: 'Walk-in (cash)',
    cancelPct: 'Cancelled %', noShowPct: 'Not collected %', latePct: 'Late %', waitAfter: 'Ready (min after slot start)',
    avgTicket: 'Average bill', onTime: 'Ready on time', save: 'Save', price: 'Price', inStock: 'On sale', saved: 'Saved',
    ev: 'What happened', when: 'When'
  }, {
    tStock: 'தீரும் நிலை', tForecast: 'நாளை', tSales: 'விற்பனை', tPeak: 'கூட்ட நேரம்', tFair: 'அனைவருக்கும் நியாயம்',
    tReliable: 'நேரத்தில்?', tMenu: 'மெனு & விலை', left: 'மீதம்', soldOutAt: 'தீரும் நேரம்', perMin: 'நிமிடத்திற்கு',
    lvlALERT: 'விரைவில் தீரும்', lvlWARN: 'மூடும் முன் தீரும்', lvlOK: 'போதுமானது', lvlSOLD_OUT: 'தீர்ந்துவிட்டது',
    rush: 'டெமோ கூட்டம்: 40 ஆர்டர்கள்', last7: 'கடந்த 7 நாட்கள்', forecastT: 'கணிப்பு', avg7: '7 நாள் சராசரி', sameDay: 'அதே கிழமை',
    suggest: 'தயாரிக்க', stockToday: 'இன்று தயாரித்தது', cancelledOut: 'ரத்து செய்யப்பட்ட ஆர்டர்கள் கணிப்பில் சேர்க்கப்படவில்லை',
    revenue: 'வருவாய்', ordersN: 'ஆர்டர்கள்', avgOrders: 'வழக்கமான ஆர்டர்கள் (வார நாட்கள்)', capacity: 'இடம்', todayBooked: 'இன்று பதிவு',
    walkinRoom: 'நேரடி வாடிக்கையாளருக்கு', chStudent: 'மாணவர்கள்', chGuest: 'விருந்தினர்கள்', chWalkin: 'நேரடி (பணம்)',
    cancelPct: 'ரத்து %', noShowPct: 'பெறப்படாதது %', latePct: 'தாமதம் %', waitAfter: 'தயார் (நேரம் தொடங்கி நிமி)',
    avgTicket: 'சராசரி பில்', onTime: 'நேரத்தில் தயார்', save: 'சேமி', price: 'விலை', inStock: 'விற்பனையில்', saved: 'சேமிக்கப்பட்டது',
    ev: 'நடந்தது', when: 'எப்போது'
  });

  const TABS = [['stock', '⏳', 'tStock'], ['forecast', '🔮', 'tForecast'], ['sales', '💰', 'tSales'], ['peak', '📈', 'tPeak'],
    ['fair', '⚖️', 'tFair'], ['reliable', '⏱️', 'tReliable'], ['menu', '🍽️', 'tMenu']];
  let canteenId = Number(localStorage.getItem('fn_admin_canteen') || 1), current = 'stock', charts = [], timer;
  const chName = (c) => t(c === 'STUDENT' ? 'chStudent' : c === 'GUEST' ? 'chGuest' : 'chWalkin');
  const COLORS = { STUDENT: '#0b4fb3', GUEST: '#b4400b', WALKIN: '#136b2f' };

  function chart(canvas, cfg) {
    if (!window.Chart) return;
    Chart.defaults.font.size = 14; Chart.defaults.color = '#111';
    charts.push(new Chart(canvas, Object.assign({ options: {} }, cfg, {
      options: Object.assign({ responsive: true, maintainAspectRatio: false, animation: false,
        plugins: { legend: { position: 'bottom' } } }, cfg.options || {})
    })));
  }
  const box = () => { const c = el('canvas'); return [el('div', { class: 'card chart-box' }, c), c]; };

  // ---- panels ----
  async function stock() {
    const d = await FN.get('/api/admin/stock?canteenId=' + canteenId);
    const badge = { ALERT: 'badge-bad', SOLD_OUT: 'badge-bad', WARN: 'badge-warn', OK: 'badge-ok' };
    const icon = { ALERT: '🚨', SOLD_OUT: '⛔', WARN: '⚠️', OK: '✅' };
    return [
      el('div', { class: 'row-between' },
        el('span', { class: 'muted strong', text: '🕒 ' + hhmm(d.now) + ' → ' + hhmm(d.serviceEnd) }),
        el('button', { class: 'btn btn-primary', type: 'button', onclick: rush }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '⚡' }), t('rush'))),
      el('div', { class: 'grid', style: 'grid-template-columns:repeat(auto-fill,minmax(260px,1fr))' }, ...d.items.map(i => {
        const pct = i.stockStart ? Math.round(100 * i.stockLeft / i.stockStart) : 0;
        return el('div', { class: 'card stack' },
          el('div', { class: 'row-between' }, el('strong', { style: 'font-size:1.25rem', text: i.icon + ' ' + pick(i, 'name') }),
            el('span', { class: 'badge ' + badge[i.level], text: icon[i.level] + ' ' + t('lvl' + i.level) })),
          el('div', { class: 'meter' + (i.level === 'OK' ? '' : i.level === 'WARN' ? ' warn' : ' bad') }, el('i', { style: 'width:' + pct + '%' })),
          el('div', { class: 'row-between' },
            el('span', { class: 'stat', text: i.stockLeft }), el('span', { class: 'muted strong', text: t('left') + ' / ' + i.stockStart })),
          el('div', { class: 'strong', text: i.sellOutAt ? '⏳ ' + t('soldOutAt') + ' ~' + hhmm(i.sellOutAt) + ' (' + i.minutesLeft + ' ' + t('min') + ')' : ' ' }),
          el('div', { class: 'muted small', text: i.perMinute + ' ' + t('perMin') }));
      }))];
  }

  async function rush() {
    try { const r = await FN.post('/api/admin/demo/rush?canteenId=' + canteenId + '&orders=40'); FN.toast('⚡ ' + JSON.stringify(r.placed)); show(current); }
    catch (e) { FN.toast(e.message, true); }
  }

  async function forecast() {
    const d = await FN.get('/api/admin/forecast?canteenId=' + canteenId);
    const [b1, c1] = box();
    const out = [
      el('div', { class: 'banner banner-ok', text: '🔮 ' + t('forecastT') + ' ' + d.target + ' · ' + d.cancelledExcluded + ' ' + t('cancelledOut') }),
      b1,
      el('div', { class: 'card table-wrap' }, el('table', { class: 'table' },
        el('thead', {}, el('tr', {}, ...['', t('avg7'), t('sameDay'), t('forecastT'), t('stockToday'), t('suggest')].map((h, i) => el('th', { class: i ? 'num' : '', text: h })))),
        el('tbody', {}, ...d.items.map(i => el('tr', {},
          el('td', { class: 'strong', text: i.icon + ' ' + pick(i, 'name') }), el('td', { class: 'num', text: i.movingAvg7 }),
          el('td', { class: 'num', text: i.sameWeekdayAvg }), el('td', { class: 'num strong', text: i.forecast }),
          el('td', { class: 'num', text: i.stockStart }), el('td', { class: 'num strong', text: i.suggestedStock }))))))];
    setTimeout(() => chart(c1, { type: 'bar', data: { labels: d.items.map(i => pick(i, 'name')), datasets: [
      { label: t('forecastT'), data: d.items.map(i => i.forecast), backgroundColor: '#b4400b' },
      { label: t('stockToday'), data: d.items.map(i => i.stockStart), backgroundColor: '#8c8c8c' }] } }));
    return out;
  }

  async function sales() {
    const d = await FN.get('/api/admin/sales?canteenId=' + canteenId + '&days=14');
    const [b1, c1] = box(); const [b2, c2] = box();
    setTimeout(() => {
      chart(c1, { type: 'bar', data: { labels: d.daily.map(x => String(x.day).slice(5)), datasets: [{ label: t('revenue') + ' ₹', data: d.daily.map(x => Number(x.revenue)), backgroundColor: '#b4400b' }] } });
      chart(c2, { type: 'doughnut', data: { labels: d.byChannel.map(x => chName(x.channel)), datasets: [{ data: d.byChannel.map(x => Number(x.revenue)), backgroundColor: d.byChannel.map(x => COLORS[x.channel]) }] } });
    });
    return [el('div', { class: 'grid-2' }, b1, b2),
      el('div', { class: 'card table-wrap' }, el('table', { class: 'table' },
        el('thead', {}, el('tr', {}, el('th', { text: '' }), el('th', { class: 'num', text: t('ordersN') }), el('th', { class: 'num', text: t('revenue') }))),
        el('tbody', {}, ...d.byItem.map(i => el('tr', {}, el('td', { class: 'strong', text: i.icon + ' ' + pick(i, 'name') }),
          el('td', { class: 'num', text: i.qty }), el('td', { class: 'num', text: money(i.revenue) }))))))];
  }

  async function peak() {
    const d = await FN.get('/api/admin/peak?canteenId=' + canteenId);
    const [b1, c1] = box(); const [b2, c2] = box();
    setTimeout(() => {
      chart(c1, { type: 'bar', data: { labels: d.weekdayAverage.map(x => hhmm(x.start)), datasets: [
        { label: t('avgOrders'), data: d.weekdayAverage.map(x => Number(x.avgOrders)), backgroundColor: '#b4400b' },
        { type: 'line', label: t('capacity'), data: d.weekdayAverage.map(x => x.capacity), borderColor: '#111', borderWidth: 3, pointRadius: 0 },
        { type: 'line', label: t('walkinRoom'), data: d.weekdayAverage.map(x => x.walkinReserve), borderColor: '#136b2f', borderDash: [6, 4], borderWidth: 3, pointRadius: 0 }] } });
      chart(c2, { type: 'bar', data: { labels: d.today.map(x => hhmm(x.start)), datasets: [
        { label: t('chStudent') + ' + ' + t('chGuest'), data: d.today.map(x => x.online), backgroundColor: '#0b4fb3', stack: 's' },
        { label: t('chWalkin'), data: d.today.map(x => x.walkin), backgroundColor: '#136b2f', stack: 's' }] },
        options: { scales: { x: { stacked: true }, y: { stacked: true } } } });
    });
    return [el('h2', { text: '📈 ' + t('avgOrders') }), b1, el('h2', { text: '📅 ' + t('todayBooked') }), b2];
  }

  async function fair() {
    const d = await FN.get('/api/admin/fairness?canteenId=' + canteenId + '&days=28');
    const cols = [['orders', 'ordersN'], ['cancelRatePct', 'cancelPct'], ['noShowRatePct', 'noShowPct'], ['lateRatePct', 'latePct'], ['avgMinAfterSlotStart', 'waitAfter'], ['avgTicket', 'avgTicket']];
    const [b1, c1] = box();
    setTimeout(() => chart(c1, { type: 'bar', data: { labels: [t('cancelPct'), t('noShowPct'), t('latePct')],
      datasets: d.channels.map(c => ({ label: chName(c.channel), backgroundColor: COLORS[c.channel],
        data: [Number(c.cancelRatePct), Number(c.noShowRatePct || 0), Number(c.lateRatePct || 0)] })) } }));
    return [el('div', { class: 'grid', style: 'grid-template-columns:repeat(auto-fit,minmax(220px,1fr))' }, ...d.channels.map(c => el('div', { class: 'card stack', style: 'border-color:' + COLORS[c.channel] },
        el('strong', { style: 'font-size:1.25rem', text: (c.channel === 'STUDENT' ? '🎓 ' : c.channel === 'GUEST' ? '🧳 ' : '💵 ') + chName(c.channel) }),
        ...cols.map(([k, label]) => el('div', { class: 'row-between' }, el('span', { class: 'muted', text: t(label) }), el('strong', { text: c[k] === null ? '—' : String(c[k]) })))))),
      b1];
  }

  async function reliable() {
    const d = await FN.get('/api/admin/reliability?canteenId=' + canteenId + '&days=28');
    return [el('div', { class: 'card card-hero' }, el('div', { class: 'stat', text: d.onTimePct + '%' }), el('div', { class: 'strong', text: '⏱️ ' + t('onTime') })),
      el('div', { class: 'row' }, ...d.counts.map(c => el('span', { class: 'badge badge-info', text: c.type + ' · ' + c.n }))),
      el('div', { class: 'card table-wrap' }, el('table', { class: 'table' },
        el('thead', {}, el('tr', {}, el('th', { text: t('when') }), el('th', { text: '#' }), el('th', { text: t('ev') }))),
        el('tbody', {}, ...d.recent.map(r => el('tr', {}, el('td', { text: String(r.at).replace('T', ' ').slice(5, 16) }),
          el('td', { class: 'mono strong', text: r.token }), el('td', { text: r.type + ' — ' + (r.detail || '') }))))))];
  }

  async function menuPanel() {
    const rows = await FN.get('/api/admin/menu?canteenId=' + canteenId);
    return [el('div', { class: 'card table-wrap' }, el('table', { class: 'table' },
      el('thead', {}, el('tr', {}, el('th', { text: '' }), el('th', { text: t('price') + ' ₹' }), el('th', { text: t('left') }), el('th', { text: t('inStock') }), el('th', { text: '' }))),
      el('tbody', {}, ...rows.map(r => {
        const price = el('input', { class: 'input', type: 'number', min: '1', step: '1', value: r.price, style: 'max-width:110px', 'aria-label': t('price') });
        const left = el('input', { class: 'input', type: 'number', min: '0', step: '1', value: r.stockLeft, style: 'max-width:110px', 'aria-label': t('left') });
        const avail = el('input', { type: 'checkbox', checked: r.available, style: 'width:28px;height:28px', 'aria-label': t('inStock') });
        return el('tr', {}, el('td', { class: 'strong', text: r.icon + ' ' + pick(r, 'name') + ' · ' + r.station + ' · ' + r.prepMin + 'm/×' + r.batchSize }),
          el('td', {}, price), el('td', {}, left), el('td', {}, avail),
          el('td', {}, el('button', { class: 'btn btn-sm btn-primary', type: 'button', onclick: async () => {
            try { await FN.put('/api/admin/menu/' + r.id, { price: Number(price.value), stockLeft: Number(left.value), available: avail.checked }); FN.toast('✔ ' + t('saved')); }
            catch (e) { FN.toast(e.message, true); }
          } }, el('span', { class: 'icon', 'aria-hidden': 'true', text: '💾' }), t('save'))));
      }))))];
  }

  const PANELS = { stock, forecast, sales, peak, fair, reliable, menu: menuPanel };

  async function show(name) {
    current = name;
    FN.$$('#tabs .btn').forEach(b => b.setAttribute('aria-selected', String(b.dataset.tab === name)));
    charts.forEach(c => c.destroy()); charts = [];
    try { $('#panel').replaceChildren(...await PANELS[name]()); }
    catch (e) { if (e.code === 'LOGIN_NEEDED' || e.status === 403) FN.logout(); else FN.toast(e.message, true); }
    clearTimeout(timer);
    if (name === 'stock') timer = setTimeout(() => show('stock'), 15000);   // live countdown
  }

  async function start() {
    $('#tabs').replaceChildren(...TABS.map(([k, i, label]) => el('button', { class: 'btn', role: 'tab', 'data-tab': k, type: 'button', onclick: () => show(k) },
      el('span', { class: 'icon', 'aria-hidden': 'true', text: i }), t(label))));
    const cs = await FN.get('/api/canteens');
    const renderC = () => $('#canteens').replaceChildren(...cs.map(c => el('button', { type: 'button', 'aria-pressed': String(c.id === canteenId),
      onclick: () => { canteenId = c.id; localStorage.setItem('fn_admin_canteen', c.id); renderC(); show(current); } }, '🏪 ' + c.code)));
    renderC();
    show(current);
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('#btn-logout').addEventListener('click', FN.logout);
    document.addEventListener('fn:lang', () => { if (FN.auth.role === 'ADMIN') start(); });
    FN.requireStaff(['ADMIN'], $('#panel'), start);
    FN.registerSW();
  });
})();
