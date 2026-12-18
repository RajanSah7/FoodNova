/* Voice ordering (Web Speech API), Tamil or English. The grammar is restricted to
   menu item names and quantities: anything else is ignored. Touch always works;
   the 🎤 button only appears where the browser supports speech. */
(function () {
  'use strict';
  const { $, t } = FN;
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  const NUM = {
    one: 1, a: 1, an: 1, two: 2, to: 2, too: 2, three: 3, four: 4, for: 4, five: 5, six: 6,
    'ஒன்று': 1, 'ஒரு': 1, 'ஒண்ணு': 1, 'இரண்டு': 2, 'ரெண்டு': 2, 'மூன்று': 3, 'மூணு': 3,
    'நான்கு': 4, 'நாலு': 4, 'ஐந்து': 5, 'அஞ்சு': 5, 'ஆறு': 6
  };

  /** "two dosa and one tea" -> [{item, qty}] using only names on today's menu. */
  function parse(text, menu) {
    const s = ' ' + text.toLowerCase().replace(/[.,!?]/g, ' ') + ' ';
    // Longest names first so "masala dosa" wins over "dosa".
    const names = [];
    menu.forEach(m => {
      [m.name, m.nameTa].forEach(n => {
        if (!n) return;
        const clean = n.toLowerCase().replace(/\s*\(\d+\)\s*/g, '').trim();
        names.push({ m, n: clean });
      });
    });
    names.sort((a, b) => b.n.length - a.n.length);
    const found = [];
    let rest = s;
    for (const { m, n } of names) {
      let idx;
      while ((idx = rest.indexOf(n)) >= 0) {
        const before = rest.slice(0, idx).trim().split(/\s+/).pop() || '';
        const after = rest.slice(idx + n.length).trim().split(/\s+/)[0] || '';
        const q = NUM[before] || parseInt(before, 10) || NUM[after] || parseInt(after, 10) || 1;
        found.push({ m, qty: Math.min(Math.max(q, 1), 6) });
        rest = rest.slice(0, idx) + ' '.repeat(n.length) + rest.slice(idx + n.length);
      }
    }
    return found;
  }

  function listen() {
    const rec = new SR();
    rec.lang = FN.lang === 'ta' ? 'ta-IN' : 'en-IN';
    rec.interimResults = false;
    rec.maxAlternatives = 3;
    const menu = window.FN_order.menu();
    // Hint the recogniser with the allowed vocabulary where supported (most browsers ignore it).
    const GL = window.SpeechGrammarList || window.webkitSpeechGrammarList;
    if (GL) {
      try {
        const words = menu.flatMap(m => [m.name, m.nameTa]).concat(Object.keys(NUM)).map(w => w.replace(/[;|()<>]/g, ''));
        const g = new GL(); g.addFromString('#JSGF V1.0; grammar food; public <w> = ' + words.join(' | ') + ' ;', 1);
        rec.grammars = g;
      } catch (e) { /* optional */ }
    }
    FN.toast('🎤 ' + t('listening'));
    rec.onresult = (ev) => {
      const alts = Array.from(ev.results[0]).map(a => a.transcript);
      let hits = [];
      for (const a of alts) { hits = parse(a, menu); if (hits.length) break; }
      if (!hits.length) return FN.toast('🎤 ' + t('heard') + ': "' + alts[0] + '" — ' + t('notUnderstood'), true);
      hits.forEach(h => window.FN_order.addTimes(h.m, h.qty));
      FN.toast('🎤 ' + hits.map(h => h.qty + ' × ' + FN.pick(h.m, 'name')).join(', '));
    };
    rec.onerror = () => FN.toast(t('notUnderstood'), true);
    rec.start();
  }

  window.FN_voiceParse = parse;   // for tests
  document.addEventListener('DOMContentLoaded', () => {
    if (!SR) return;               // no speech support: touch only, button stays hidden
    $('#btn-voice').hidden = false;
    $('#btn-voice').addEventListener('click', listen);
  });
})();
