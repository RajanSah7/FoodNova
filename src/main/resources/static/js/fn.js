/* FoodNova shared client: i18n (English / Tamil), API, live updates, helpers.
   One file for every screen so a 3G phone makes a single request. No build step. */
(function () {
  'use strict';

  // ---------------- i18n ----------------
  const T = {
    en: {
      app: 'FoodNova', langBtn: 'தமிழ்',
      whereEat: 'Where are you eating?', changeCanteen: 'Change',
      QUIET: 'Not busy', BUSY: 'Busy', ALMOST_FULL: 'Almost full', FULL: 'Full', CLOSED: 'Closed',
      pickupTime: 'Pickup time', ready: 'Ready', readyAbout: 'Ready', confirm: 'Confirm order',
      yourName: 'Your name', phone: 'Phone number',
      payNow: 'Pay now (test)', payCounter: 'Pay at counter',
      paid: 'Paid', unpaid: 'Pay at counter', total: 'Total', items: 'items',
      yourToken: 'Your token', collectAt: 'Collect at', shelf: 'Shelf',
      readyIn: 'Ready in', min: 'min', readyNow: 'Ready! Collect now',
      PLACED: 'Order received', COOKING: 'Cooking', READY: 'Ready', DELAYED: 'Running late',
      COLLECTED: 'Collected', CANCELLED: 'Cancelled', NO_SHOW: 'Not collected',
      cancel: 'Cancel order', cancelSure: 'Cancel this order?', myOrders: 'My orders', noOrders: 'No orders yet',
      login: 'Student login', loginShort: 'Login', ordersShort: 'Orders', item: 'item', logout: 'Log out', username: 'Username', password: 'Password', signIn: 'Log in',
      soldOut: 'Sold out', low: 'Few left', veg: 'Veg', nonveg: 'Non-veg',
      back: 'Back', showQr: 'Show at the counter', saveLink: 'Save link', copied: 'Link copied',
      newOrder: 'New order', live: 'Live', offline: 'Offline', clear: 'Clear',
      delayedMsg: 'Sorry, your food is running late. It will show here the moment it is ready.',
      itemDone: 'ready', itemCooking: 'cooking', itemWaiting: 'waiting',
      verified: 'Verified', notValid: 'Not valid', alreadyCollected: 'Already collected',
      orderFor: 'Order for', guest: 'Visitor', student: 'Student', walkin: 'Walk-in',
      // errors
      SLOT_FULL: 'That pickup time is full. Pick another.', SOLD_OUT: 'Sorry, sold out.',
      CART_TOO_BIG: 'Visitors can order up to 6 items.', RATE_LIMITED: 'Too many orders. Please wait a little.',
      SLOT_PASSED: 'That time has passed. Pick another.', TOO_LATE_TO_CANCEL: 'Cooking has started, so it can\'t be cancelled.',
      BAD_LOGIN: 'Wrong username or password.', LOGIN_NEEDED: 'Please log in.', NETWORK: 'No connection. Try again.',
      EMPTY_CART: 'Pick some food first.', INVALID: 'Please check the details.', ERROR: 'Something went wrong.',
      BUSY_RETRY: 'Busy right now. Try again.', FORBIDDEN: 'Not allowed.', NOT_FOUND: 'Not found.',
      staffArea: 'Staff', whoAreYou: 'Who are you?', guestRole: 'Guest / visitor', guestWhat: 'Order now, no login', studentRole: 'Student', studentWhat: 'Log in or create an account', home: 'Home', toOrdering: 'Ordering app', kitchenWhat: 'Stations, batches, orders to cook',
      counterWhat: 'Scan QR, hand over, cash walk-in orders', adminWhat: 'Running out, tomorrow, sales, how busy, fairness',
      signup: 'Create student account', newAccount: 'New student? Create account', haveAccount: 'Have an account? Log in',
      registerNo: 'Register number', newPassword: 'Password (6+ letters)', createAccount: 'Create account',
      usernameOrReg: 'Register number or username', welcome: 'Welcome',
      REGISTER_TAKEN: 'This register number already has an account. Log in instead.',
      speak: 'Speak', listening: 'Listening… say e.g. "two dosa one tea"', heard: 'Heard', notUnderstood: 'Didn\'t catch an item. Tap instead.',
      sooner: 'min sooner', switchTo: 'Switch',
      // staff screens
      kitchen: 'Kitchen', counter: 'Counter', admin: 'Admin', staffLogin: 'Staff login', done: 'Done', next: 'Next',
      onShelf: 'On shelf', stageWAITING: 'Waiting', stageCOOKING: 'Cooking', stagePACK: 'Pack now', stageON_SHELF: 'On shelf',
      nothingToCook: 'Nothing to cook right now', late: 'Late', ordersT: 'Orders',
      scan: 'Scan QR', typeToken: 'Token number', walkinEntry: 'Walk-in', shelfT: 'Shelf', handOver: 'Hand over',
      cashPlace: 'Cash received · Place order', nameOptional: 'Name (optional)', find: 'Find',
      override: 'Admin override', reasonPhone: 'Phone dead', reasonQr: 'QR damaged', reasonKnown: 'Known customer',
      VERIFIED: 'Verified', NOT_READY: 'Not ready yet', ALREADY_COLLECTED: 'Already collected', WRONG_CANTEEN: 'Other canteen',
      INVALID_QR: 'Not valid', checkedHere: 'checked on this device', handedOver: 'Handed over', startCamera: 'Start camera',
      queuedOffline: 'Saved. Will sync when online.', unpaidTakeCash: 'Take cash',
      stationcounter: '☕', stationgriddle: '🍳', stationfryer: '🍟', stationpot: '🍲'
    },
    ta: {
      app: 'FoodNova', langBtn: 'English',
      whereEat: 'எங்கே சாப்பிடுகிறீர்கள்?', changeCanteen: 'மாற்று',
      QUIET: 'கூட்டம் இல்லை', BUSY: 'கூட்டம்', ALMOST_FULL: 'கிட்டத்தட்ட நிரம்பியது', FULL: 'நிரம்பியது', CLOSED: 'மூடப்பட்டது',
      pickupTime: 'எடுக்கும் நேரம்', ready: 'தயார்', readyAbout: 'தயார்', confirm: 'ஆர்டரை உறுதிசெய்',
      yourName: 'உங்கள் பெயர்', phone: 'தொலைபேசி எண்',
      payNow: 'இப்போது செலுத்து (சோதனை)', payCounter: 'கவுண்டரில் செலுத்து',
      paid: 'செலுத்தப்பட்டது', unpaid: 'கவுண்டரில் செலுத்தவும்', total: 'மொத்தம்', items: 'பொருட்கள்',
      yourToken: 'உங்கள் டோக்கன்', collectAt: 'பெறும் இடம்', shelf: 'அலமாரி',
      readyIn: 'தயாராக இன்னும்', min: 'நிமி', readyNow: 'தயார்! இப்போது பெறுங்கள்',
      PLACED: 'ஆர்டர் பெறப்பட்டது', COOKING: 'சமைக்கப்படுகிறது', READY: 'தயார்', DELAYED: 'தாமதம்',
      COLLECTED: 'பெறப்பட்டது', CANCELLED: 'ரத்து செய்யப்பட்டது', NO_SHOW: 'பெறப்படவில்லை',
      cancel: 'ஆர்டரை ரத்து செய்', cancelSure: 'இந்த ஆர்டரை ரத்து செய்யவா?', myOrders: 'என் ஆர்டர்கள்', noOrders: 'இன்னும் ஆர்டர் இல்லை',
      login: 'மாணவர் உள்நுழைவு', loginShort: 'உள்நுழை', ordersShort: 'ஆர்டர்கள்', item: 'பொருள்', logout: 'வெளியேறு', username: 'பயனர் பெயர்', password: 'கடவுச்சொல்', signIn: 'உள்நுழை',
      soldOut: 'தீர்ந்துவிட்டது', low: 'சில மட்டுமே', veg: 'சைவம்', nonveg: 'அசைவம்',
      back: 'பின்செல்', showQr: 'கவுண்டரில் காட்டவும்', saveLink: 'இணைப்பைச் சேமி', copied: 'இணைப்பு நகலெடுக்கப்பட்டது',
      newOrder: 'புதிய ஆர்டர்', live: 'நேரலை', offline: 'இணைப்பு இல்லை', clear: 'அழி',
      delayedMsg: 'மன்னிக்கவும், உங்கள் உணவு தாமதமாகிறது. தயாரானதும் இங்கே காட்டுவோம்.',
      itemDone: 'தயார்', itemCooking: 'சமைக்கிறது', itemWaiting: 'காத்திருக்கிறது',
      verified: 'சரிபார்க்கப்பட்டது', notValid: 'செல்லாது', alreadyCollected: 'ஏற்கனவே பெறப்பட்டது',
      orderFor: 'ஆர்டர்', guest: 'விருந்தினர்', student: 'மாணவர்', walkin: 'நேரடி',
      SLOT_FULL: 'அந்த நேரம் நிரம்பியது. வேறு நேரம் தேர்வு செய்யவும்.', SOLD_OUT: 'மன்னிக்கவும், தீர்ந்துவிட்டது.',
      CART_TOO_BIG: 'விருந்தினர்கள் 6 பொருட்கள் வரை ஆர்டர் செய்யலாம்.', RATE_LIMITED: 'அதிக ஆர்டர்கள். சிறிது நேரம் காத்திருக்கவும்.',
      SLOT_PASSED: 'அந்த நேரம் கடந்துவிட்டது. வேறு நேரம் தேர்வு செய்யவும்.', TOO_LATE_TO_CANCEL: 'சமையல் தொடங்கிவிட்டது, ரத்து செய்ய முடியாது.',
      BAD_LOGIN: 'தவறான பயனர் பெயர் அல்லது கடவுச்சொல்.', LOGIN_NEEDED: 'உள்நுழையவும்.', NETWORK: 'இணைப்பு இல்லை. மீண்டும் முயற்சிக்கவும்.',
      EMPTY_CART: 'முதலில் உணவைத் தேர்வு செய்யவும்.', INVALID: 'விவரங்களைச் சரிபார்க்கவும்.', ERROR: 'ஏதோ தவறு நடந்தது.',
      BUSY_RETRY: 'இப்போது பிஸியாக உள்ளது. மீண்டும் முயற்சிக்கவும்.', FORBIDDEN: 'அனுமதி இல்லை.', NOT_FOUND: 'கிடைக்கவில்லை.',
      staffArea: 'பணியாளர்கள்', whoAreYou: 'நீங்கள் யார்?', guestRole: 'விருந்தினர்', guestWhat: 'உள்நுழைவு இல்லாமல் இப்போதே ஆர்டர்', studentRole: 'மாணவர்', studentWhat: 'உள்நுழை அல்லது கணக்கு உருவாக்கு', home: 'முகப்பு', toOrdering: 'ஆர்டர் செயலி', kitchenWhat: 'நிலையங்கள், தொகுப்புகள், சமைக்க வேண்டிய ஆர்டர்கள்',
      counterWhat: 'QR ஸ்கேன், ஒப்படைப்பு, நேரடி பண ஆர்டர்கள்', adminWhat: 'தீரும் நிலை, நாளை, விற்பனை, கூட்டம், நியாயம்',
      signup: 'மாணவர் கணக்கு உருவாக்கு', newAccount: 'புதிய மாணவரா? கணக்கு உருவாக்கு', haveAccount: 'கணக்கு உள்ளதா? உள்நுழை',
      registerNo: 'பதிவு எண்', newPassword: 'கடவுச்சொல் (6+ எழுத்துகள்)', createAccount: 'கணக்கு உருவாக்கு',
      usernameOrReg: 'பதிவு எண் அல்லது பயனர் பெயர்', welcome: 'வரவேற்கிறோம்',
      REGISTER_TAKEN: 'இந்த பதிவு எண்ணுக்கு ஏற்கனவே கணக்கு உள்ளது. உள்நுழையவும்.',
      speak: 'பேசு', listening: 'கேட்கிறது… எ.கா. "இரண்டு தோசை ஒரு டீ"', heard: 'கேட்டது', notUnderstood: 'உணவு புரியவில்லை. தொட்டு தேர்வு செய்யவும்.',
      sooner: 'நிமி முன்னதாக', switchTo: 'மாற்று',
      kitchen: 'சமையலறை', counter: 'கவுண்டர்', admin: 'நிர்வாகம்', staffLogin: 'பணியாளர் உள்நுழைவு', done: 'முடிந்தது', next: 'அடுத்து',
      onShelf: 'அலமாரியில் வை', stageWAITING: 'காத்திருக்கிறது', stageCOOKING: 'சமைக்கிறது', stagePACK: 'இப்போது பேக் செய்', stageON_SHELF: 'அலமாரியில்',
      nothingToCook: 'இப்போது சமைக்க எதுவும் இல்லை', late: 'தாமதம்', ordersT: 'ஆர்டர்கள்',
      scan: 'QR ஸ்கேன்', typeToken: 'டோக்கன் எண்', walkinEntry: 'நேரடி ஆர்டர்', shelfT: 'அலமாரி', handOver: 'ஒப்படை',
      cashPlace: 'பணம் பெறப்பட்டது · ஆர்டர் செய்', nameOptional: 'பெயர் (விருப்பம்)', find: 'தேடு',
      override: 'நிர்வாக மேலெழுதல்', reasonPhone: 'போன் வேலை செய்யவில்லை', reasonQr: 'QR சேதம்', reasonKnown: 'தெரிந்த வாடிக்கையாளர்',
      VERIFIED: 'சரிபார்க்கப்பட்டது', NOT_READY: 'இன்னும் தயாராகவில்லை', ALREADY_COLLECTED: 'ஏற்கனவே பெறப்பட்டது', WRONG_CANTEEN: 'வேறு உணவகம்',
      INVALID_QR: 'செல்லாது', checkedHere: 'இந்த சாதனத்தில் சரிபார்க்கப்பட்டது', handedOver: 'ஒப்படைக்கப்பட்டது', startCamera: 'கேமராவைத் தொடங்கு',
      queuedOffline: 'சேமிக்கப்பட்டது. இணைப்பு வந்ததும் அனுப்பப்படும்.', unpaidTakeCash: 'பணம் பெறவும்',
      stationcounter: '☕', stationgriddle: '🍳', stationfryer: '🍟', stationpot: '🍲'
    }
  };

  const FN = window.FN = {};
  FN.lang = localStorage.getItem('fn_lang') || 'en';
  FN.t = (k) => (T[FN.lang] && T[FN.lang][k]) || T.en[k] || k;
  FN.addStrings = (en, ta) => { Object.assign(T.en, en); Object.assign(T.ta, ta); };
  /** Pick the Tamil or English field of an API object: FN.pick(item, 'name') */
  FN.pick = (o, f) => (FN.lang === 'ta' && o[f + 'Ta']) ? o[f + 'Ta'] : o[f];
  FN.applyI18n = (root) => {
    document.documentElement.lang = FN.lang;
    (root || document).querySelectorAll('[data-i18n]').forEach(el => { el.textContent = FN.t(el.dataset.i18n); });
    (root || document).querySelectorAll('[data-i18n-ph]').forEach(el => { el.placeholder = FN.t(el.dataset.i18nPh); });
    (root || document).querySelectorAll('[data-i18n-label]').forEach(el => { el.setAttribute('aria-label', FN.t(el.dataset.i18nLabel)); });
  };
  FN.toggleLang = () => {
    FN.lang = FN.lang === 'en' ? 'ta' : 'en';
    localStorage.setItem('fn_lang', FN.lang);
    FN.applyI18n();
    document.dispatchEvent(new CustomEvent('fn:lang'));
  };
  /** Wire every [data-lang-toggle] button on the page. */
  FN.bindLangToggle = () => {
    document.querySelectorAll('[data-lang-toggle]').forEach(b => b.addEventListener('click', FN.toggleLang));
  };

  // ---------------- identity ----------------
  FN.auth = {
    get token() { return localStorage.getItem('fn_token'); },
    get role() { return localStorage.getItem('fn_role'); },
    get name() { return localStorage.getItem('fn_name'); },
    get canteenId() { const v = localStorage.getItem('fn_canteen_staff'); return v ? Number(v) : null; },
    save(r) {
      localStorage.setItem('fn_token', r.token);
      localStorage.setItem('fn_role', r.role);
      localStorage.setItem('fn_name', r.name || '');
      if (r.guestId) localStorage.setItem('fn_guest_id', r.guestId);
      if (r.canteenId) localStorage.setItem('fn_canteen_staff', r.canteenId); else localStorage.removeItem('fn_canteen_staff');
    },
    clear() { ['fn_token', 'fn_role', 'fn_name', 'fn_canteen_staff'].forEach(k => localStorage.removeItem(k)); }
  };

  // ---------------- API ----------------
  FN.api = async (method, path, body) => {
    const headers = { 'Accept': 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (FN.auth.token) headers['Authorization'] = 'Bearer ' + FN.auth.token;
    let res;
    try {
      res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    } catch (e) {
      throw Object.assign(new Error(FN.t('NETWORK')), { code: 'NETWORK' });
    }
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) {
      const code = (data && data.error) || 'ERROR';
      throw Object.assign(new Error(FN.t(code) !== code ? FN.t(code) : (data && data.message) || FN.t('ERROR')),
        { code, status: res.status });
    }
    return data;
  };
  FN.get = (p) => FN.api('GET', p);
  FN.post = (p, b) => FN.api('POST', p, b === undefined ? {} : b);
  FN.put = (p, b) => FN.api('PUT', p, b);

  // ---------------- live updates: minimal STOMP over WebSocket ----------------
  /** FN.live(['/topic/x'], msg => ..., state => ...) — reconnects automatically. */
  FN.live = (topics, onMessage, onState) => {
    let ws, stopped = false, delay = 1000;
    const connect = () => {
      const url = (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host + '/ws';
      try { ws = new WebSocket(url); } catch (e) { return retry(); }
      ws.onopen = () => ws.send('CONNECT\naccept-version:1.2\nhost:' + location.host + '\nheart-beat:0,0\n\n\0');
      ws.onmessage = (ev) => {
        String(ev.data).split('\0').forEach(frame => {
          if (!frame.trim()) return;
          const sep = frame.indexOf('\n\n');
          const command = frame.slice(0, frame.indexOf('\n')).trim();
          const bodyText = sep >= 0 ? frame.slice(sep + 2) : '';
          if (command === 'CONNECTED') {
            delay = 1000;
            topics.forEach((t, i) => ws.send('SUBSCRIBE\nid:s' + i + '\ndestination:' + t + '\n\n\0'));
            onState && onState(true);
          } else if (command === 'MESSAGE') {
            try { onMessage(JSON.parse(bodyText)); } catch (e) { onMessage(bodyText); }
          }
        });
      };
      ws.onclose = () => { onState && onState(false); retry(); };
      ws.onerror = () => { try { ws.close(); } catch (e) { /* ignore */ } };
    };
    const retry = () => { if (!stopped) { setTimeout(connect, delay); delay = Math.min(delay * 2, 15000); } };
    connect();
    return { stop() { stopped = true; try { ws.close(); } catch (e) { /* ignore */ } } };
  };

  // ---------------- helpers ----------------
  FN.$ = (s, r) => (r || document).querySelector(s);
  FN.$$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  FN.el = (tag, attrs, ...kids) => {
    const e = document.createElement(tag);
    if (attrs) for (const [k, v] of Object.entries(attrs)) {
      if (v === null || v === undefined || v === false) continue;
      if (k === 'class') e.className = v;
      else if (k === 'text') e.textContent = v;
      else if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
      else if (k === 'dataset') Object.assign(e.dataset, v);
      else e.setAttribute(k, v === true ? '' : v);
    }
    kids.flat().forEach(k => { if (k !== null && k !== undefined && k !== false) e.append(k.nodeType ? k : document.createTextNode(k)); });
    return e;
  };
  /** "2026-12-18T12:57:00" or "12:45:00" -> "12:57" */
  FN.hhmm = (s) => {
    if (!s) return '';
    const m = String(s).match(/(\d{2}):(\d{2})/);
    return m ? m[1] + ':' + m[2] : s;
  };
  FN.parseLocal = (s) => {
    // Server sends local (Asia/Kolkata) ISO without offset; Date() treats it as device-local time.
    return s ? new Date(s) : null;
  };
  FN.minutesUntil = (s) => {
    const d = FN.parseLocal(s);
    return d ? Math.ceil((d.getTime() - Date.now()) / 60000) : null;
  };
  FN.money = (n) => '₹' + Number(n).toFixed(0);
  FN.statusIcon = { PLACED: '🧾', COOKING: '🔥', READY: '✅', DELAYED: '⏳', COLLECTED: '🤝', CANCELLED: '✖️', NO_SHOW: '❔' };
  FN.statusPill = (status) => FN.el('span', { class: 'status-pill', dataset: { status } },
    FN.el('span', { class: 'icon', 'aria-hidden': 'true', text: FN.statusIcon[status] || '•' }), FN.t(status));

  let toastTimer;
  FN.toast = (msg, bad) => {
    let t = FN.$('#fn-toast');
    if (!t) { t = FN.el('div', { id: 'fn-toast', class: 'toast', role: 'status', 'aria-live': 'polite' }); document.body.append(t); }
    t.textContent = msg;
    t.className = 'toast' + (bad ? ' bad' : '');
    t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 3500);
  };

  /**
   * Staff screens: if not logged in with one of `roles`, render a login card into
   * `mount` and call onReady() after login. Admins may pick a canteen via ?canteen=.
   */
  FN.requireStaff = (roles, mount, onReady) => {
    if (FN.auth.token && roles.includes(FN.auth.role)) return onReady();
    const user = FN.el('input', { class: 'input', id: 's-user', autocomplete: 'username', autocapitalize: 'none', required: true });
    const pass = FN.el('input', { class: 'input', id: 's-pass', type: 'password', autocomplete: 'current-password', required: true });
    const form = FN.el('form', { class: 'card stack', style: 'max-width:420px;margin:24px auto;color:#111' },
      FN.el('h1', {}, FN.el('span', { class: 'icon', 'aria-hidden': 'true', text: '🔐' }), ' ', FN.el('span', { 'data-i18n': 'staffLogin', text: FN.t('staffLogin') })),
      FN.el('div', { class: 'field' }, FN.el('label', { class: 'label', for: 's-user', 'data-i18n': 'username', text: FN.t('username') }), user),
      FN.el('div', { class: 'field' }, FN.el('label', { class: 'label', for: 's-pass', 'data-i18n': 'password', text: FN.t('password') }), pass),
      FN.el('button', { class: 'btn btn-primary btn-block', type: 'submit' },
        FN.el('span', { class: 'icon', 'aria-hidden': 'true', text: '➡️' }), FN.el('span', { 'data-i18n': 'signIn', text: FN.t('signIn') })));
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        const r = await FN.post('/api/auth/login', { username: user.value, password: pass.value });
        if (!roles.includes(r.role)) throw Object.assign(new Error(FN.t('FORBIDDEN')), { code: 'FORBIDDEN' });
        FN.auth.save(r);
        form.remove();
        onReady();
      } catch (err) { FN.toast(err.message, true); }
    });
    mount.replaceChildren(form);
  };
  /** Canteen a staff screen works on: the staff member's own, or ?canteen= for admins. */
  FN.staffCanteen = () => FN.auth.canteenId || Number(new URLSearchParams(location.search).get('canteen')) || 1;
  FN.logout = () => { FN.auth.clear(); location.reload(); };

  FN.registerSW = () => {
    if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(() => {});
  };

  document.addEventListener('DOMContentLoaded', () => { FN.applyI18n(); FN.bindLangToggle(); });
})();
