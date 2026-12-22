'use strict';
/* ===== Bütçem – Aylık bütçe ve harcama takibi =====
   Tüm veriler cihazda (localStorage) tutulur, internet gerekmez. */

const CATS = [
  { id: 'market',  n: 'Market',       e: '🛒', c: '#22c55e' },
  { id: 'fatura',  n: 'Fatura',       e: '💡', c: '#f59e0b' },
  { id: 'kira',    n: 'Kira / Aidat', e: '🏠', c: '#6366f1' },
  { id: 'ulasim',  n: 'Ulaşım',       e: '🚌', c: '#0ea5e9' },
  { id: 'yemek',   n: 'Yeme-İçme',    e: '🍽️', c: '#ef4444' },
  { id: 'saglik',  n: 'Sağlık',       e: '💊', c: '#ec4899' },
  { id: 'giyim',   n: 'Giyim',        e: '👕', c: '#a855f7' },
  { id: 'eglence', n: 'Eğlence',      e: '🎬', c: '#14b8a6' },
  { id: 'egitim',  n: 'Eğitim',       e: '📚', c: '#84cc16' },
  { id: 'borc',    n: 'Borç / Kredi', e: '💳', c: '#f97316' },
  { id: 'cocuk',   n: 'Çocuk',        e: '🧸', c: '#eab308' },
  { id: 'diger',   n: 'Diğer',        e: '🧾', c: '#64748b' },
];
const CAT = Object.fromEntries(CATS.map(c => [c.id, c]));
const KEY = 'butcem.v1';

/* ---------- yardımcılar ---------- */
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const uid = () => Math.random().toString(36).slice(2, 8) + Date.now().toString(36);
const pad = n => String(n).padStart(2, '0');
const ymd = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const ym = d => ymd(d).slice(0, 7);
const nowM = () => ym(new Date());
const sum = a => a.reduce((t, x) => t + x.amount, 0);
const esc = s => String(s ?? '').replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
const nf0 = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 0 });
const nf2 = new Intl.NumberFormat('tr-TR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
function money(n) {
  const a = Math.abs(n);
  return (n < -0.004 ? '-' : '') + (Math.abs(a - Math.round(a)) < 0.005 ? nf0 : nf2).format(a) + ' ₺';
}
/* Tutar okuma: "45.000", "45.000,50", "45000,5", "12.5" hepsini doğru anlar */
function parseAmt(s) {
  s = String(s || '').trim().replace(/\s|₺|TL/gi, '');
  if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.');
  else if (/^\d{1,3}(\.\d{3})+$/.test(s)) s = s.replace(/\./g, '');   // 45.000 -> 45000
  const n = parseFloat(s.replace(/[^\d.]/g, ''));
  return isFinite(n) ? Math.round(n * 100) / 100 : 0;
}
/* "45000,5" -> "45.000,5" (binlik nokta) */
function groupAmt(raw) {
  const i = raw.indexOf(',');
  const int = i >= 0 ? raw.slice(0, i) : raw, rest = i >= 0 ? raw.slice(i) : '';
  return int.replace(/\B(?=(\d{3})+(?!\d))/g, '.') + rest;
}
const amtStr = n => !n ? '' : groupAmt((Number.isInteger(n) ? String(n) : n.toFixed(2)).replace('.', ','));

/* Tutar kutusu yazarken biçimlenir: 45000 -> 45.000. Nokta tuşu ondalık virgül sayılır. */
function formatMoneyInput(el, e) {
  let v = el.value, caret = el.selectionStart ?? v.length;
  const prev = el.dataset.prev || '';
  const ins = e && typeof e.data === 'string' ? e.data : null;
  const start = ins ? caret - ins.length : -1;
  if (ins && ins.includes('.') && !ins.includes(',') && start >= 0 && v.slice(start, caret) === ins) {
    // Yazılan/yapıştırılan parçadaki nokta: "45.000" ise binlik, "12.5" veya "." ise ondalık virgül
    const seg = /^\d{1,3}(\.\d{3})+$/.test(ins) ? ins.replace(/\./g, '') : ins.replace(/\./g, ',');
    v = v.slice(0, start) + seg + v.slice(caret);
    caret = start + seg.length;
  } else if (!ins && v[caret - 1] === '.' && v.length === prev.length + 1) {
    v = v.slice(0, caret - 1) + ',' + v.slice(caret); // data göndermeyen klavyeler için
  }
  const sig = ch => /[\d,]/.test(ch);
  let before = [...v.slice(0, caret)].filter(sig).length;
  const t = v.replace(/[^\d,]/g, '');
  const i = t.indexOf(',');
  let int = i >= 0 ? t.slice(0, i) : t;
  const dec = i >= 0 ? t.slice(i + 1).replace(/,/g, '').slice(0, 2) : null;
  const trimmed = int.replace(/^0+(?=\d)/, '');
  before = Math.max(0, before - (int.length - trimmed.length));
  int = trimmed.slice(0, 10);
  if (int === '' && dec !== null) { int = '0'; before++; }
  const out = groupAmt(int + (dec !== null ? ',' + dec : ''));
  el.value = el.dataset.prev = out;
  let pos = 0, n = 0;
  while (pos < out.length && n < before) { if (sig(out[pos])) n++; pos++; }
  try { el.setSelectionRange(pos, pos); } catch { /* bazı tarayıcılar desteklemez */ }
}

function amtError(msg) {
  const box = $('.sheet .amt'), err = $('#f-err');
  if (box) { box.classList.remove('err'); void box.offsetWidth; box.classList.add('err'); }
  if (err) err.textContent = msg;
  $('#f-amt')?.focus();
}
const amtBox = val => `<label class="amt"><span class="amt-lbl">Tutar</span>
  <input id="f-amt" class="money" inputmode="decimal" placeholder="0" autocomplete="off" value="${val}"><span class="cur">₺</span></label>
  <div class="ferr" id="f-err"></div>`;
function daysIn(m) { const [y, mo] = m.split('-').map(Number); return new Date(y, mo, 0).getDate(); }
function shiftMonth(m, d) { const [y, mo] = m.split('-').map(Number); return ym(new Date(y, mo - 1 + d, 1)); }
function monthName(m) { const [y, mo] = m.split('-').map(Number); return new Date(y, mo - 1, 1).toLocaleDateString('tr-TR', { month: 'long', year: 'numeric' }); }
function dayLabel(d) {
  const t = ymd(new Date()), y = ymd(new Date(Date.now() - 864e5));
  if (d === t) return 'Bugün';
  if (d === y) return 'Dün';
  const [Y, M, D] = d.split('-').map(Number);
  return new Date(Y, M - 1, D).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', weekday: 'long' });
}

/* ---------- veri ---------- */
/* goldCal: il bazında kuyumcu ayarı { Ankara: { CEYREK: { buy, sell, date } } }, city: seçili il */
/* carryOff: ay sonu devri kapalı mı, carryFrom: devrin hesaplanmaya başladığı ay ("" = tüm geçmiş) */
const DEFAULT = () => ({ incomes: [], expenses: [], limits: {}, recurring: [], applied: {}, goal: 0, theme: 'auto', reminders: [], goldCal: {}, city: '', carryOff: false, carryFrom: '', cards: [] });
function load() {
  try { return Object.assign(DEFAULT(), JSON.parse(localStorage.getItem(KEY) || '{}')); }
  catch { return DEFAULT(); }
}
let S = load();
let saveSeq = 0; // her kayıtta artar: "Geri al" arada başka değişiklik olduysa onu da silmesin diye
let bkT; // otomatik yedek zamanlayıcısı
const persist = () => {
  localStorage.setItem(KEY, JSON.stringify(S)); saveSeq++;
  clearTimeout(bkT); bkT = setTimeout(autoBackup, 2 * 60e3); // değişiklikler biraz sonra yedek klasörüne de yazılır
};

/* Silme vb. işlemlerden sonra birkaç saniye "Geri al" butonu gösterilir.
   before: işlemden önceki veri (JSON.stringify(S)). İşlem bitip ekran çizildikten sonra çağrılmalı. */
let undoState = null;
function undoable(msg, before) {
  undoState = { before, seq: saveSeq };
  toast(msg, { label: 'Geri al', a: 'undo' });
}

let cur = nowM();
let tab = 'ozet';
let filter = { q: '', cat: '' };

/* Sabit (her ay tekrarlayan) işlemleri ilgili aya bir kez işler */
function ensureRecurring(m) {
  if (m > nowM() || S.applied[m]) return;
  S.recurring.filter(r => r.since <= m).forEach(r => addRecurringEntry(r, m));
  S.applied[m] = true;
  persist();
}
/* Uygulama bir ay hiç açılmadıysa o ayın maaş/kira gibi sabit işlemleri de eklenir (yoksa devir eksik hesaplanır) */
function catchUpRecurring() {
  if (!S.recurring.length) return;
  const first = S.recurring.reduce((a, r) => (r.since < a ? r.since : a), nowM());
  for (let m = first; m <= nowM(); m = shiftMonth(m, 1)) ensureRecurring(m);
}
function addRecurringEntry(r, m) {
  const date = `${m}-${pad(Math.min(r.day, daysIn(m)))}`;
  if (r.type === 'inc') S.incomes.push({ id: uid(), date, amount: r.amount, name: r.name, recurId: r.id });
  else S.expenses.push({ id: uid(), date, amount: r.amount, cat: r.cat, note: r.name, recurId: r.id });
}

/** Önceki aylardan devreden bakiye = önceki ayların (gelir − gider) toplamı, yani geçen ayın ay sonu bakiyesi.
   Kayıt olarak saklanmaz, her seferinde hesaplanır: geçmiş bir ay düzeltilirse devir de güncellenir. */
function carryInto(m) {
  if (S.carryOff) return 0;
  const from = S.carryFrom || '';
  const take = x => { const k = x.date.slice(0, 7); return k < m && k >= from; };
  return Math.round((sum(S.incomes.filter(take)) - sum(S.expenses.filter(take))) * 100) / 100;
}

function stats(m) {
  const inc = S.incomes.filter(x => x.date.startsWith(m));
  const exp = S.expenses.filter(x => x.date.startsWith(m));
  const income = sum(inc), spent = sum(exp), dim = daysIn(m);
  const byCat = {};
  exp.forEach(e => byCat[e.cat] = (byCat[e.cat] || 0) + e.amount);
  const daily = Array(dim).fill(0);
  exp.forEach(e => daily[+e.date.slice(8, 10) - 1] += e.amount);
  const isCur = m === nowM(), today = new Date().getDate();
  const daysLeft = isCur ? dim - today + 1 : (m < nowM() ? 0 : dim);
  const carry = carryInto(m);
  const pool = carry + income;            // bu ay kullanılabilecek toplam: devreden + gelir
  const avail = pool - (S.goal || 0) - spent;
  const projected = isCur && today >= 3 ? spent / today * dim : null;
  return { inc, exp, income, spent, byCat, daily, dim, isCur, today, daysLeft, avail, projected, carry, pool, remaining: pool - spent };
}

/* ---------- ekranlar ---------- */
function monthNav() {
  return `<div class="mnav">
    <button class="icon" data-a="prev" aria-label="Önceki ay">‹</button>
    <button class="mname" data-a="thismonth">${monthName(cur)}${cur !== nowM() ? ' <small>↺ bu ay</small>' : ''}</button>
    <button class="icon" data-a="next" aria-label="Sonraki ay">›</button></div>`;
}

function ozet() {
  const st = stats(cur);
  const rem = st.remaining;
  const pct = st.pool > 0 ? st.spent / st.pool * 100 : (st.spent > 0 ? 100 : 0);
  let h = monthNav();

  h += `<section class="card hero ${rem < 0 ? 'neg' : ''}">
    <div class="lbl">${rem < 0 ? 'Bütçe aşıldı' : 'Bu ay kalan'}</div>
    <div class="big">${money(rem)}</div>
    ${st.carry ? `<button class="carry" data-a="tab" data-t="butce">↪️ Geçen aydan devreden <b>${st.carry > 0 ? '+' : ''}${money(st.carry)}</b></button>` : ''}
    <div class="bar"><i style="width:${Math.min(100, pct)}%"></i></div>
    <div class="hero-row">
      <div><small>Gelir</small><b>${money(st.income)}</b></div>
      <div><small>Harcanan</small><b>${money(st.spent)}</b></div>
      <div><small>Kullanım</small><b>%${Math.round(pct)}</b></div>
    </div></section>`;

  // Yaklaşan ödemeler, borç/alacak özeti
  h += upcomingCard();

  // Akıllı öneriler
  const tips = [];
  if (st.income === 0 && st.carry > 0) {
    tips.push(`<div class="tip">Geçen aydan <b>${money(st.carry)}</b> devretti. Bu ayın gelirini (maaş vb.) girmeyi unutma. <button class="link" data-a="addinc">Gelir ekle →</button></div>`);
  } else if (st.income === 0) {
    tips.push(`<div class="tip warn">Bu ay için henüz gelir girmedin. <button class="link" data-a="addinc">Gelir ekle →</button></div>`);
  }
  if (st.daysLeft > 0 && st.pool > 0) {
    if (st.avail > 0) {
      tips.push(`<div class="tip good"><div class="tip-big">${money(st.avail / st.daysLeft)}</div>
        <div>Ay sonuna kadar <b>günlük</b> harcayabileceğin tutar <small>(${st.daysLeft} gün kaldı${st.carry ? ', devreden dahil' : ''}${S.goal ? `, ${money(S.goal)} tasarruf hedefi ayrıldı` : ''})</small></div></div>`);
    } else {
      tips.push(`<div class="tip bad">${S.goal && st.remaining > 0
        ? `Tasarruf hedefine ulaşmak için bu ay artık harcama yapmaman gerekiyor. Hedefin <b>${money(-st.avail)}</b> gerisindesin.`
        : `${st.carry ? 'Bütçeni (gelir + devreden)' : 'Gelirini'} <b>${money(st.spent - st.pool)}</b> aştın. Harcamaları kısmayı düşünmelisin.`}</div>`);
    }
  }
  if (st.projected != null && st.pool > 0) {
    const limit = st.pool - (S.goal || 0);
    const cls = st.projected > limit ? 'warn' : 'good';
    tips.push(`<div class="tip ${cls}">Bu hızla gidersen ay sonunda toplam <b>${money(st.projected)}</b> harcamış olacaksın${st.projected > limit
      ? `, bu da planından <b>${money(st.projected - limit)}</b> fazla.` : `. Planın içindesin 👍`}</div>`);
  }
  const over = CATS.filter(c => S.limits[c.id] > 0 && (st.byCat[c.id] || 0) >= S.limits[c.id] * 0.8);
  over.forEach(c => {
    const s = st.byCat[c.id] || 0, l = S.limits[c.id];
    tips.push(`<div class="tip ${s > l ? 'bad' : 'warn'}">${c.e} <b>${c.n}</b>: limitin ${s > l ? `<b>${money(s - l)}</b> aşıldı` : `%${Math.round(s / l * 100)}'ine ulaştın`} (${money(s)} / ${money(l)})</div>`);
  });
  if (st.isCur) {
    const end = `${cur}-31`, later = S.expenses.filter(e => e.inst && e.date > end);
    if (later.length) {
      const next = later.filter(e => e.date.startsWith(shiftMonth(cur, 1))).reduce((t, e) => t + e.amount, 0);
      tips.push(`<div class="tip">📅 Gelecek aylara kalan taksit: <b>${money(later.reduce((t, e) => t + e.amount, 0))}</b>
        ${next ? `<small>(${monthName(shiftMonth(cur, 1))}: ${money(next)})</small>` : ''}</div>`);
    }
  }
  if (st.isCur) { const b = backupTip(); if (b) tips.push(b); }
  if (tips.length) h += `<section class="tips">${tips.join('')}</section>`;

  // Kategori dağılımı
  const cats = CATS.filter(c => st.byCat[c.id] || S.limits[c.id]).sort((a, b) => (st.byCat[b.id] || 0) - (st.byCat[a.id] || 0));
  if (st.spent > 0) {
    h += `<section class="card"><h2>Harcama dağılımı</h2><div class="donut-wrap">${donut(st)}
      <ul class="legend">${cats.filter(c => st.byCat[c.id]).map(c => `<li><i style="background:${c.c}"></i>${c.e} ${c.n}<b>%${Math.round(st.byCat[c.id] / st.spent * 100)}</b></li>`).join('')}</ul></div></section>`;
  }
  if (cats.length) {
    h += `<section class="card"><h2>Kategoriler <button class="link" data-a="tab" data-t="butce">Limitleri düzenle</button></h2>
      ${cats.map(c => catRow(c, st.byCat[c.id] || 0, S.limits[c.id] || 0)).join('')}</section>`;
  }
  if (st.spent > 0) {
    h += `<section class="card"><h2>Günlük harcamalar</h2>${dailyBars(st)}</section>`;
  }

  const last = sortTx([...st.exp, ...st.inc]).slice(0, 5);
  h += `<section class="card"><h2>Son işlemler ${last.length ? `<button class="link" data-a="tab" data-t="islemler">Tümü</button>` : ''}</h2>
    ${last.length ? last.map(txRow).join('') : `<div class="empty">Henüz işlem yok.<br>Sağ alttaki <b>+</b> ile ilk harcamanı ekle.</div>`}</section>`;
  return h;
}

function catRow(c, s, l) {
  const p = l ? s / l * 100 : 0;
  const cls = l ? (p >= 100 ? 'bad' : p >= 80 ? 'warn' : '') : '';
  return `<div class="crow">
    <div class="ctop"><span>${c.e} ${c.n}</span><span><b>${money(s)}</b>${l ? ` <small>/ ${money(l)}</small>` : ''}</span></div>
    ${l ? `<div class="bar sm ${cls}"><i style="width:${Math.min(100, p)}%;background:${cls ? '' : c.c}"></i></div>
    <small class="muted">${s <= l ? `${money(l - s)} kaldı` : `${money(s - l)} fazla`}</small>` : ''}</div>`;
}

function donut(st) {
  const R = 40, C = 2 * Math.PI * R;
  let acc = 0, segs = '';
  CATS.forEach(c => {
    const v = st.byCat[c.id]; if (!v) return;
    const len = v / st.spent * C;
    segs += `<circle r="${R}" cx="50" cy="50" fill="none" stroke="${c.c}" stroke-width="14"
      stroke-dasharray="${len} ${C - len}" stroke-dashoffset="${-acc}" transform="rotate(-90 50 50)"><title>${c.n}: ${money(v)}</title></circle>`;
    acc += len;
  });
  return `<svg class="donut" viewBox="0 0 100 100">${segs}
    <text x="50" y="47" text-anchor="middle" class="d1">Toplam</text>
    <text x="50" y="60" text-anchor="middle" class="d2">${money(st.spent)}</text></svg>`;
}

function dailyBars(st) {
  const max = Math.max(...st.daily, 1), W = 10, H = 70;
  const bars = st.daily.map((v, i) => {
    const h = v ? Math.max(2, v / max * H) : 0;
    const today = st.isCur && i + 1 === st.today;
    return `<rect x="${i * W + 1.5}" y="${H - h}" width="${W - 3}" height="${h}" rx="2" class="${today ? 'today' : ''}"><title>${i + 1}. gün: ${money(v)}</title></rect>`;
  }).join('');
  const avg = st.spent / (st.isCur ? st.today : st.dim);
  const ay = H - Math.min(H, avg / max * H);
  return `<svg class="bars" viewBox="0 0 ${st.dim * W} ${H + 12}" preserveAspectRatio="none">${bars}
    <line x1="0" x2="${st.dim * W}" y1="${ay}" y2="${ay}" class="avg"/>
    ${[1, 10, 20, st.dim].map(d => `<text x="${(d - 0.5) * W}" y="${H + 10}" text-anchor="middle">${d}</text>`).join('')}</svg>
    <small class="muted">Kesikli çizgi: günlük ortalama ${money(avg)} · En yüksek gün ${money(max)}</small>`;
}

/* Yeni tarih üstte; aynı gündeki işlemlerde son eklenen üstte (kimlik rastgele olduğu için sıra kayıt sırasından alınır) */
function sortTx(list) {
  const pos = new Map();
  S.expenses.forEach((x, i) => pos.set(x, i)); S.incomes.forEach((x, i) => pos.set(x, i));
  return list.sort((a, b) => b.date.localeCompare(a.date) || (pos.get(b) ?? 0) - (pos.get(a) ?? 0));
}
function txRow(t) {
  const isInc = 'name' in t;
  const c = isInc ? { e: '💵', n: 'Gelir', c: '#16a34a' } : (CAT[t.cat] || CAT.diger);
  const title = isInc ? t.name : (t.note || c.n);
  return `<button class="tx" data-a="edit" data-id="${t.id}">
    <span class="ticon" style="background:${c.c}22">${c.e}</span>
    <span class="tmain"><b>${esc(title)}</b><small>${isInc ? 'Gelir' : c.n}${t.recurId ? ' · 🔁 sabit' : ''}${t.receipt ? ' · 🧾 fiş' : ''}${!isInc && cardOf(t.card) ? ' · 💳 ' + esc(cardOf(t.card).name) : ''}${t.inst ? ` · ${t.inst.no}/${t.inst.of} taksit` : ''} · ${dayLabel(t.date)}</small></span>
    <span class="tamt ${isInc ? 'inc' : ''}">${isInc ? '+' : '-'}${money(t.amount)}</span></button>`;
}

function islemler() {
  return monthNav() + `<div class="filters">
      <input id="q" type="search" placeholder="🔍 Ara (not, kategori…)" value="${esc(filter.q)}">
      <select id="fcat"><option value="">Tümü</option><option value="inc" ${filter.cat === 'inc' ? 'selected' : ''}>💵 Gelirler</option>
      ${CATS.map(c => `<option value="${c.id}" ${filter.cat === c.id ? 'selected' : ''}>${c.e} ${c.n}</option>`).join('')}</select>
    </div><div id="list">${txList()}</div>`;
}
function txList() {
  const st = stats(cur);
  const q = filter.q.toLocaleLowerCase('tr');
  let items = [...st.exp, ...st.inc];
  if (filter.cat === 'inc') items = st.inc;
  else if (filter.cat) items = st.exp.filter(e => e.cat === filter.cat);
  if (q) items = items.filter(t => `${t.note || ''} ${t.name || ''} ${(CAT[t.cat] || {}).n || ''} ${t.receipt ? (t.receipt.merchant || '') + ' ' + t.receipt.items.map(l => l.name).join(' ') : ''}`.toLocaleLowerCase('tr').includes(q));
  const hits = q ? items.flatMap(t => (t.receipt?.items || []).filter(l => l.amount > 0 && l.name.toLocaleLowerCase('tr').includes(q))) : [];
  items = sortTx([...items]);
  if (!items.length) return `<div class="card empty">Bu ay için gösterilecek işlem yok.</div>`;
  const groups = {};
  items.forEach(t => (groups[t.date] = groups[t.date] || []).push(t));
  const total = items.reduce((s, t) => s + ('name' in t ? t.amount : -t.amount), 0);
  return (hits.length ? `<div class="tip">🧾 Fişlerde "${esc(filter.q.trim())}": <b>${hits.length} ürün</b> · toplam <b>${money(hits.reduce((t, l) => t + l.amount, 0))}</b></div>` : '') + `<div class="muted sumline">${items.length} işlem · Net ${money(total)}</div>` +
    Object.entries(groups).map(([d, ts]) => {
      const dayExp = ts.filter(t => !('name' in t)).reduce((s, t) => s + t.amount, 0);
      return `<section class="card day"><h3>${dayLabel(d)}${dayExp ? `<span>-${money(dayExp)}</span>` : ''}</h3>${ts.map(txRow).join('')}</section>`;
    }).join('');
}

function butce() {
  const st = stats(cur);
  const totalLimit = CATS.reduce((s, c) => s + (S.limits[c.id] || 0), 0);
  return `
  <section class="card"><h2>🎯 Aylık tasarruf hedefi</h2>
    <p class="muted">Her ay kenara koymak istediğin tutar. Günlük harcama önerisi bu tutar ayrıldıktan sonra hesaplanır.</p>
    <label class="field"><input data-goal class="money" inputmode="decimal" autocomplete="off" placeholder="Örn. 3.000" value="${amtStr(S.goal)}"><span>₺</span></label>
  </section>

  <section class="card"><h2>↪️ Ay sonu devri</h2>
    <p class="muted">Ay sonunda kalan para (artı ya da eksi) sonraki aya devreder ve "Bu ay kalan"a eklenir. Eksi kaldıysa sonraki ayın bütçesinden düşülür.</p>
    <label class="check"><input type="checkbox" data-carry ${S.carryOff ? '' : 'checked'}> Kalan bütçeyi sonraki aya aktar</label>
    ${S.carryOff ? '' : `<div class="hrow"><span>${monthName(cur)} ayına devreden</span><b>${money(st.carry)}</b></div>
      <div class="muted small">${S.carryFrom
        ? `Devir ${monthName(S.carryFrom)} ayından itibaren hesaplanıyor. <button class="link" data-a="carryall">Tüm geçmişi say</button> · `
        : 'Devir tüm geçmiş aylardan hesaplanıyor. '}<button class="link" data-a="carryfrom">Devri ${monthName(cur)} ayından başlat</button></div>`}
  </section>

  <section class="card"><h2>🔁 Sabit gelir ve giderler <button class="link" data-a="addrec">+ Ekle</button></h2>
    <p class="muted">Maaş, kira, faturalar, abonelikler… Her ay otomatik olarak eklenir.</p>
    ${S.recurring.length ? S.recurring.map(r => {
      const c = r.type === 'inc' ? { e: '💵', n: 'Gelir' } : (CAT[r.cat] || CAT.diger);
      return `<div class="rrow"><span class="ticon">${c.e}</span><span class="tmain"><b>${esc(r.name)}</b><small>Her ayın ${r.day}. günü · ${c.n}</small></span>
        <span class="tamt ${r.type === 'inc' ? 'inc' : ''}">${r.type === 'inc' ? '+' : '-'}${money(r.amount)}</span>
        <button class="icon sm" data-a="editrec" data-id="${r.id}" aria-label="Düzenle">✎</button></div>`;
    }).join('') : `<div class="empty">Henüz sabit işlem yok. Örneğin maaşını ve kiranı ekle.</div>`}
    ${S.recurring.length ? `<div class="muted sumline">Aylık sabit gelir ${money(S.recurring.filter(r => r.type === 'inc').reduce((s, r) => s + r.amount, 0))} · sabit gider ${money(S.recurring.filter(r => r.type !== 'inc').reduce((s, r) => s + r.amount, 0))}</div>` : ''}
  </section>

  <section class="card"><h2>📦 Kategori limitleri</h2>
    <p class="muted">Her kategori için aylık en fazla ne kadar harcamak istediğini yaz. %80'e gelince ve aşınca uyarılırsın. Boş bırakırsan limit uygulanmaz.</p>
    ${CATS.map(c => `<div class="lrow"><span>${c.e} ${c.n}<small class="muted">${monthName(cur)}: ${money(st.byCat[c.id] || 0)}</small></span>
      <label class="field sm"><input data-limit="${c.id}" class="money" inputmode="decimal" autocomplete="off" placeholder="—" value="${amtStr(S.limits[c.id])}"><span>₺</span></label></div>`).join('')}
    <div class="muted sumline">Toplam limit: <b>${money(totalLimit)}</b>${st.income ? ` · Bu ayın geliri: <b>${money(st.income)}</b>${totalLimit + (S.goal || 0) > st.income ? ' ⚠️ Limitler ve hedef gelirini aşıyor' : ''}` : ''}</div>
  </section>`;
}

function ayarlar() {
  return `
  <section class="card"><h2>🎨 Görünüm</h2>
    <div class="seg">${[['auto', 'Otomatik'], ['light', 'Açık'], ['dark', 'Koyu']].map(([v, n]) => `<button class="${S.theme === v ? 'on' : ''}" data-a="theme" data-v="${v}">${n}</button>`).join('')}</div>
  </section>
  <section class="card"><h2>🤖 Yapay zekâ ile fiş okuma (Gemini)</h2>
    <p class="muted">Fiş fotoğrafını Google Gemini okur; toplam, ürünler ve KDV çok daha doğru çıkar. Ücretsiz kota kişisel kullanım için yeterli.
      Fotoğraf Google'a gönderilir (ücretsiz katmanda Google verileri ürünlerini geliştirmek için kullanabilir). Anahtar sadece bu cihazda saklanır, yedeğe girmez.</p>
    <ol class="muted small steps">
      <li><a href="https://aistudio.google.com/apikey" target="_blank" rel="noopener">aistudio.google.com/apikey</a> adresine Google hesabınla gir</li>
      <li><b>Create API key</b> (API anahtarı oluştur) ile anahtar oluştur ve kopyala</li>
      <li>Aşağıya yapıştır, <b>Kaydet</b>'e bas, sonra <b>Bağlantıyı dene</b></li></ol>
    <label class="field"><input id="gm-key" type="password" placeholder="API anahtarını yapıştır" autocomplete="off" value="${esc(Gemini.get().key)}"></label>
    <label class="fl">Model<select id="gm-model">${Gemini.MODELS.map(m => `<option ${m === Gemini.get().model ? 'selected' : ''}>${m}</option>`).join('')}</select></label>
    <div class="btns wrap"><button class="btn primary" data-a="gsave">Kaydet</button><button class="btn" data-a="gtest">Bağlantıyı dene</button>
      ${Gemini.has() ? '<button class="btn danger" data-a="gclear">Anahtarı sil</button>' : ''}</div>
    <div class="muted small">${Gemini.has() ? '✓ Açık: fişler önce yapay zekâyla okunur; hata olursa ya da kota dolarsa cihaz içi okumaya geçilir.' : 'Kapalı: fişler cihaz içinde okunuyor.'}</div>
  </section>
  <section class="card"><h2>🔔 Bildirimler</h2>
    <p class="muted">Web sürümü bildirimi sadece sayfa açıkken gösterebilir. Hiç kaçırmamak için Hatırlat ekranından
      <b>takvime aktar</b>: telefonunun takvimi seni zamanında uyarır. Android uygulaması ise her sabah kendisi bildirim gönderir.</p>
    ${!('Notification' in window) ? '' : Notification.permission === 'granted'
      ? '<div class="muted">✓ Tarayıcı bildirimleri açık</div>'
      : Notification.permission === 'denied' ? '<div class="muted">Tarayıcı bildirimleri engellenmiş (tarayıcı ayarlarından açabilirsin).</div>'
      : '<button class="btn" data-a="notifyperm">🔔 Tarayıcı bildirimlerini aç</button>'}
  </section>
  ${backupSection()}
  <section class="card"><h2>🗑️ Sıfırla</h2><button class="btn danger" data-a="reset">Tüm verileri sil</button></section>
  <p class="muted center">Bütçem · ${S.expenses.length} gider, ${S.incomes.length} gelir, ${S.reminders.length} hatırlatma</p>`;
}

const VIEWS = { ozet, islemler, hatirlat, kurlar, butce, ayarlar };
function render() {
  catchUpRecurring();
  ensureRecurring(cur);
  Rates.setCalibration(cityCal());
  $('#view').innerHTML = VIEWS[tab]();
  $$('.tabs button, .gear').forEach(b => b.classList.toggle('on', b.dataset.t === tab));
  $('#fab').hidden = !['ozet', 'islemler', 'hatirlat'].includes(tab);
  $('#fab-scan').hidden = !(tab === 'ozet' || tab === 'islemler');
  if (tab === 'ayarlar') fillSnaps();
  maybeRefreshRates();
}

/* ---------- otomatik yedek (backup.js) ---------- */
const bk = { dir: null, perm: false, busy: false };
const hasData = () => S.expenses.length + S.incomes.length + S.reminders.length > 0;

/* Günün geri yükleme noktasını alır; klasör seçildiyse ve veri değiştiyse klasöre yazar.
   force: kullanıcı "Şimdi yedekle"ye bastı (gerekirse tarayıcı izin sorar) */
async function autoBackup(force) {
  if (bk.busy) return;
  bk.busy = true;
  try {
    const json = JSON.stringify(S), day = ymd(new Date());
    if (hasData()) await Backup.snapshot(json, day).catch(() => {});
    bk.dir = await Backup.folder();
    if (!bk.dir) return;
    if (!force && !Backup.changedSince(json)) return; // son yedekten beri değişiklik yok
    const wasPerm = bk.perm, r = await Backup.toFolder(json, day, !!force);
    bk.perm = r === 'perm';
    if (force) toast(r === 'ok' ? `✓ Yedek "${bk.dir.name}" klasörüne kaydedildi` : 'Klasöre yazma izni verilmedi');
    if ((force || wasPerm !== bk.perm) && !$('.sheet-wrap')) render();
  } catch (e) {
    if (force) toast('Yedek kaydedilemedi: ' + e.message);
  } finally { bk.busy = false; }
}

/* Özet ekranında: 7 günden uzun süredir yedek yoksa (ve otomatik yedek kurulu değilse) hatırlat */
function backupTip() {
  if (S.expenses.length + S.incomes.length < 5) return '';
  if (bk.perm) return `<div class="tip warn">💾 Otomatik yedek klasörüne yazmak için tarayıcı izin istiyor. <button class="link" data-a="bknow">Şimdi yedekle →</button></div>`;
  if (bk.dir || +localStorage.getItem('butcem.bkLater') > Date.now()) return '';
  const l = Backup.last(), days = l ? Math.floor((Date.now() - l.at) / 864e5) : 0;
  if ((l && days < 7) || !Backup.changedSince(JSON.stringify(S))) return '';
  return `<div class="tip warn">💾 ${l ? `Son yedeğin <b>${days} gün</b> önce alındı.` : 'Henüz hiç yedek almadın.'}
    Verilerin sadece bu tarayıcıda; tarayıcı verisi silinirse geri gelmez.
    <div class="btns wrap tipbtns"><button class="btn" data-a="export">⬇️ Yedek indir</button>
    ${Backup.folderSupported ? '<button class="btn" data-a="bkfolder">📁 Otomatik yedek kur</button>' : ''}
    <button class="link" data-a="bklater">Sonra</button></div></div>`;
}

function backupSection() {
  const l = Backup.last();
  const when = l ? `${dayLabel(ymd(new Date(l.at)))} ${new Date(l.at).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })} · ${l.how === 'klasor' ? 'klasöre otomatik' : 'dosya indirildi'}` : 'henüz alınmadı';
  const auto = !Backup.folderSupported
    ? `<p class="small muted">Bu tarayıcı bir klasöre kendiliğinden yazamıyor (bilgisayarda Chrome veya Edge gerekir). 7 günden uzun süre yedek alınmazsa Özet ekranında hatırlatılır. Android uygulaması ise kendisi yedek alır.</p>`
    : bk.dir
      ? `<p class="small">📁 <b>${esc(bk.dir.name)}</b> klasörüne, veri değiştikçe günde bir dosya yazılıyor (son 10 gün tutulur).
          ${bk.perm ? '<br><b>Tarayıcı izin istiyor:</b> "Şimdi yedekle"ye bas.' : ''}</p>
        <div class="btns wrap"><button class="btn" data-a="bknow">Şimdi yedekle</button><button class="btn" data-a="bkfolder">Klasörü değiştir</button><button class="btn" data-a="bkoff">Kapat</button></div>`
      : `<p class="small muted">Bir klasör seç (ör. Belgeler, ya da OneDrive / Google Drive klasörün: böylece yedek buluta da gider). Veri değiştikçe yedek oraya kendiliğinden kaydedilir.</p>
        <button class="btn primary" data-a="bkfolder">📁 Yedek klasörü seç</button>`;
  return `<section class="card"><h2>💾 Yedekleme</h2>
    <p class="muted">Verilerin yalnızca bu cihazda saklanır. Son yedek: <b>${when}</b></p>
    <div class="btns wrap">
      <button class="btn" data-a="export">⬇️ Yedek indir (JSON)</button>
      <button class="btn" data-a="import">⬆️ Yedekten yükle</button>
      <button class="btn" data-a="csv">📄 Excel için CSV</button>
    </div>
    <h3>Otomatik yedek</h3>${auto}
    <h3>Geri yükleme noktaları</h3>
    <p class="small muted">Her gün ilk açılışta verinin o anki hâli bu tarayıcıda saklanır (son 14 gün). Yanlışlıkla bir şey silersen ya da yanlış yedek yüklersen buradan dönebilirsin.</p>
    <div id="snaps" class="small muted">Yükleniyor…</div></section>`;
}

function fillSnaps() {
  Backup.snapshots().then(list => {
    const el = $('#snaps'); if (!el) return;
    if (!list.length) { el.textContent = 'Henüz geri yükleme noktası yok.'; return; }
    el.classList.remove('muted');
    el.innerHTML = list.map(s => {
      let d; try { d = JSON.parse(s.json); } catch { return ''; }
      const t = new Date(s.at).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' });
      return `<div class="hrow snap"><span>${dayLabel(s.day)} · ${t}<small>${(d.expenses || []).length} gider, ${(d.incomes || []).length} gelir, ${(d.reminders || []).length} hatırlatma</small></span>
        <button class="link" data-a="bksnap" data-d="${s.day}">Geri yükle</button></div>`;
    }).join('');
  }).catch(() => { const el = $('#snaps'); if (el) el.textContent = 'Bu tarayıcıda kullanılamıyor.'; });
}

/* ---------- fiş okuma: fotoğraftan tutar, tarih, mağaza, kategori ---------- */
async function scanReceipt(file) {
  const info = $('#f-scaninfo');
  const say = (msg, cls = '') => { if (info) { info.textContent = msg; info.className = 'scan-info ' + cls; } };
  const btns = $$('.scan-btn');
  btns.forEach(b => b.classList.add('busy'));
  say('Okuma motoru hazırlanıyor… (ilk seferde birkaç saniye sürer)');
  try {
    // Önce yapay zekâ (anahtar girildiyse), olmazsa cihaz içi okuma
    let r = null, aiErr = null;
    if (Gemini.has()) {
      say('🤖 Yapay zekâ fişi okuyor…');
      try { r = await Gemini.read(file); } catch (e) { aiErr = e.message; }
    }
    if (!r) {
      if (aiErr) say(`🤖 ${aiErr} Cihaz içi okumaya geçiliyor…`);
      r = await Receipt.read(file, m => {
        if (m.status === 'recognizing text') say(`Fiş okunuyor… %${Math.round((m.progress || 0) * 100)}`);
      });
    }
    if (!info || !document.contains(info)) return; // form bu arada kapatıldı
    A.kind($('.sheet [data-k="exp"]'));
    if (r.total) {
      const el = $('#f-amt');
      el.value = el.dataset.prev = amtStr(r.total);
      $('.sheet .amt').classList.remove('err'); $('#f-err').textContent = '';
    }
    if (r.date) $('#f-date').value = r.date;
    if (r.category) { const c = $(`.sheet [data-c="${r.category}"]`); if (c) A.cat(c); }
    const note = Receipt.noteText(r), noteEl = $('#f-note');
    // Sadece alt kısmı çekilmiş fişte mağaza adı olmaz: önceki notu silme
    if (note && (r.merchant || !noteEl.value.trim())) noteEl.value = note;
    const ocr = $('#f-ocr');
    if (ocr) { ocr.hidden = !r.rows.length; $('pre', ocr).textContent = r.rows.join('\n'); }
    const d = Receipt.detail(r);
    if (d.items.length || d.vat != null || d.pay) { formReceipt = d; receiptCard(true); }
    const alts = r.confidence === 'high' ? [] : r.alternatives;
    $('#f-alts').innerHTML = alts.length ? 'Başka tutar mı? ' + alts.map(v => `<button class="chip" data-a="altamt" data-v="${v}">${money(v)}</button>`).join(' ') : '';
    if (!r.total) say('Toplam bulunamadı. Fişin TOPLAM yazan alt kısmını yakından tekrar çek ya da tutarı elle yaz.', 'warn');
    else if (r.confidence === 'high') say('✓ Toplam doğrulandı: fişin toplamı, ödeme ve ürünler birbirini tutuyor.', 'ok');
    else if (r.confidence === 'medium') say('✓ Fiş okundu. Tutarı fişle bir kez karşılaştır.', 'ok');
    else say('⚠️ Toplamdan emin değilim, en olası tutarı yazdım. Fişe bakıp kontrol et.', 'warn');
    if (r.ai) info.textContent = '🤖 Yapay zekâ okudu · ' + info.textContent.replace(/^✓ /, '');
    else if (aiErr) info.textContent += ` (Yapay zekâ kullanılamadı: ${aiErr})`;
  } catch (e) {
    say('Fiş okunamadı. İnternet bağlantını kontrol et (ilk kullanımda gerekir) ya da daha net bir fotoğraf dene.', 'warn');
  } finally {
    btns.forEach(b => b.classList.remove('busy'));
  }
}

/* ---------- alt pencere (form) ---------- */
function sheet(html) {
  closeSheet();
  const w = document.createElement('div');
  w.className = 'sheet-wrap';
  w.innerHTML = `<div class="sheet-bg" data-a="close"></div><div class="sheet" role="dialog"><div class="grip"></div>${html}</div>`;
  document.body.appendChild(w);
  requestAnimationFrame(() => w.classList.add('open'));
  return $('.sheet', w);
}
function closeSheet() { $$('.sheet-wrap').forEach(w => w.remove()); }

function defDate() { return cur === nowM() ? ymd(new Date()) : `${cur}-01`; }
function kindSeg(kind) {
  return `<div class="seg"><button class="${kind === 'exp' ? 'on' : ''}" data-a="kind" data-k="exp">− Gider</button><button class="${kind === 'inc' ? 'on' : ''}" data-a="kind" data-k="inc">+ Gelir</button></div>`;
}
function catChips(cat, hide) {
  return `<div class="chips ${hide ? 'hide' : ''}">${CATS.map(c => `<button type="button" class="chip ${c.id === cat ? 'on' : ''}" data-a="cat" data-c="${c.id}">${c.e} ${c.n}</button>`).join('')}</div>`;
}

/* ---------- fiş detayı ---------- */
let formReceipt = null; // açık formdaki fiş detayı { merchant, items:[{name,amount}], vat, pay }
function receiptCard(open) {
  const box = $('#f-receipt'); if (!box) return;
  const rc = formReceipt;
  if (!rc || $('.sheet')?.dataset.kind === 'inc') { box.innerHTML = ''; return; }
  const prods = rc.items.filter(l => l.amount > 0), sumAll = rc.items.reduce((t, l) => t + l.amount, 0);
  box.innerHTML = `<details class="rcard" ${open ? 'open' : ''}><summary>🧾 Fiş detayı <span class="muted">${prods.length} ürün${rc.pay ? ' · ' + esc(rc.pay) : ''}</span></summary>
    ${rc.items.map(l => `<div class="hrow"><span>${esc(l.name)}</span><b class="${l.amount < 0 ? 'up' : ''}">${money(l.amount)}</b></div>`).join('') || '<div class="muted">Ürün satırı okunamadı.</div>'}
    ${rc.items.length ? `<div class="hrow total"><span>Ürünler toplamı</span><b>${money(sumAll)}</b></div>` : ''}
    ${rc.vat != null ? `<div class="hrow"><span>Toplam KDV</span><b>${money(rc.vat)}</b></div>` : ''}
    ${rc.merchant ? `<div class="hrow"><span>Mağaza</span><b>${esc(rc.merchant)}</b></div>` : ''}
    <button class="link" data-a="rmreceipt" style="color:var(--bad)">Fiş detayını sil</button></details>`;
}

function txForm(id, kind = 'exp') {
  let ex = null;
  if (id) { ex = S.expenses.find(x => x.id === id); if (ex) kind = 'exp'; else { ex = S.incomes.find(x => x.id === id); kind = 'inc'; } }
  const cat = (ex && ex.cat) || 'market';
  const note = ex ? (ex.note ?? ex.name ?? '') : '';
  const sh = sheet(`<h2>${ex ? 'İşlemi düzenle' : 'Yeni işlem'}</h2>
    ${ex ? '' : `<div class="scan">
      <label class="btn scan-btn">📷 Fiş çek<input type="file" id="f-scan" accept="image/*" capture="environment" hidden></label>
      <label class="btn scan-btn">🖼️ Galeriden<input type="file" id="f-gal" accept="image/*" hidden></label>
    </div><div class="scan-info" id="f-scaninfo">İpucu: fiş düz ve aydınlık olsun. Uzun fişte TOPLAM yazan alt kısmı yakından çekmen yeterli.</div>
    <div class="alts" id="f-alts"></div>
    <details class="ocr" id="f-ocr" hidden><summary>Okunan metni göster</summary><pre></pre></details>`}
    ${kindSeg(kind)}
    ${amtBox(ex ? amtStr(ex.amount) : '')}
    ${catChips(cat, kind === 'inc')}
    ${payRow(ex, kind)}
    <div class="row2"><input type="date" id="f-date" value="${ex ? ex.date : defDate()}">
    <input id="f-note" maxlength="60" placeholder="${kind === 'inc' ? 'Gelir adı (Maaş…)' : 'Not (isteğe bağlı)'}" value="${esc(note)}"></div>
    <div id="f-receipt"></div>
    <div class="btns">${ex ? `<button class="btn danger" data-a="del" data-id="${ex.id}">Sil</button>` : ''}
    <button class="btn primary grow" data-a="save" data-id="${ex ? ex.id : ''}">Kaydet</button></div>`);
  sh.dataset.kind = kind; sh.dataset.cat = cat; sh.dataset.card = ex ? (ex.card || '') : (S.cards.some(c => c.id === lastCard) ? lastCard : '');
  formReceipt = ex && ex.receipt ? ex.receipt : null; receiptCard(false);
  instHint();
  if (!ex) setTimeout(() => $('#f-amt')?.focus(), 80);
}

/* ---------- ödeme şekli (nakit / kredi kartı) ve taksit ---------- */
let lastCard = ''; // son seçilen kart: bir sonraki harcamada hazır gelsin
const INSTS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 18, 24, 36];
const shortD = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d).toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' }); };
const cardOf = id => id ? S.cards.find(c => c.id === id) : undefined;
function payRow(ex, kind) {
  const sel = ex ? (ex.card || '') : (S.cards.some(c => c.id === lastCard) ? lastCard : '');
  const chips = S.cards.length ? `<div class="chips pay" id="f-pay">${[{ id: '', name: 'Nakit / banka kartı', e: '💵' }, ...S.cards.map(c => ({ id: c.id, name: c.name, e: '💳' }))]
    .map(c => `<button type="button" class="chip ${c.id === sel ? 'on' : ''}" data-a="paysel" data-c="${c.id}">${c.e} ${esc(c.name)}</button>`).join('')}</div>` : '';
  let inst;
  if (ex && ex.inst) {
    const grp = S.expenses.filter(e => e.inst && e.inst.id === ex.inst.id).sort((a, b) => a.date.localeCompare(b.date));
    inst = `<div class="tip instinfo">📅 <b>Taksit ${ex.inst.no}/${ex.inst.of}</b> · toplam ${money(ex.inst.total)}<br><small>${grp.length ? `${monthName(grp[0].date.slice(0, 7))} – ${monthName(grp[grp.length - 1].date.slice(0, 7))}. ` : ''}Kategori, not ve kart değişikliği tüm taksitlere uygulanır; tutar ve tarih sadece bu taksite.</small></div>`;
  } else {
    inst = `<label class="fl inst">Taksit<select id="f-inst">${INSTS.map(n => `<option value="${n}">${n === 1 ? 'Tek çekim' : n + ' taksit'}</option>`).join('')}</select></label>
      <div class="muted small" id="f-insthint"></div>`;
  }
  return `<div id="f-paywrap" class="paywrap ${kind === 'inc' ? 'hide' : ''}">${chips}${inst}</div>`;
}
/** "6 × 2.000 ₺ · Aralık 2026 – Mayıs 2027" */
function instHint() {
  const out = $('#f-insthint'), n = +($('#f-inst')?.value || 1); if (!out) return;
  const amount = parseAmt($('#f-amt')?.value), date = $('#f-date')?.value;
  if (n < 2) { out.textContent = ''; return; }
  const parts = amount > 0 ? Cards.split(amount, n) : null;
  out.innerHTML = (parts ? `<b>${n} × ${money(parts[0])}</b>${parts[n - 1] !== parts[0] ? ` (son taksit ${money(parts[n - 1])})` : ''} · ` : 'Toplam tutarı yaz. ')
    + (date ? `${monthName(date.slice(0, 7))} – ${monthName(Cards.addMonths(date, n - 1).slice(0, 7))}. Her taksit kendi ayının bütçesine yazılır.` : '');
}

function recForm(id) {
  const r = S.recurring.find(x => x.id === id);
  const kind = r ? r.type : 'exp', cat = (r && r.cat) || 'kira';
  const sh = sheet(`<h2>${r ? 'Sabit işlemi düzenle' : 'Sabit işlem ekle'}</h2>${kindSeg(kind)}
    <input id="f-note" maxlength="40" placeholder="Ad (Maaş, Kira, İnternet…)" value="${r ? esc(r.name) : ''}">
    ${amtBox(r ? amtStr(r.amount) : '')}
    ${catChips(cat, kind === 'inc')}
    <label class="inline">Her ayın <input id="f-day" type="number" min="1" max="31" value="${r ? r.day : new Date().getDate()}"> . günü</label>
    <div class="btns">${r ? `<button class="btn danger" data-a="delrec" data-id="${r.id}">Sil</button>` : ''}
    <button class="btn primary grow" data-a="saverec" data-id="${r ? r.id : ''}">Kaydet</button></div>`);
  sh.dataset.kind = kind; sh.dataset.cat = cat;
}

/* ---------- işlemler (aksiyonlar) ---------- */
const A = {
  tab: a => { tab = a.dataset.t; render(); scrollTo(0, 0); },
  prev: () => { cur = shiftMonth(cur, -1); render(); },
  next: () => { cur = shiftMonth(cur, 1); render(); },
  thismonth: () => { cur = nowM(); render(); },
  fab: () => tab === 'hatirlat' ? remForm(null) : txForm(null, 'exp'),
  scan: () => { txForm(null, 'exp'); $('#f-scan').click(); },
  addinc: () => txForm(null, 'inc'),
  edit: a => txForm(a.dataset.id),
  close: closeSheet,
  kind: a => {
    const sh = a.closest('.sheet'), k = a.dataset.k;
    sh.dataset.kind = k;
    $$('.seg button', sh).forEach(b => b.classList.toggle('on', b === a));
    $('.chips', sh).classList.toggle('hide', k === 'inc');
    $('#f-paywrap', sh)?.classList.toggle('hide', k === 'inc');
    if (!$('#f-day', sh)) {
      $('#f-note', sh).placeholder = k === 'inc' ? 'Gelir adı (Maaş…)' : 'Not (isteğe bağlı)';
      $('#f-amt', sh).focus(); // Gelir/Gider değişince yazmaya tutardan devam et
    }
  },
  cat: a => {
    const sh = a.closest('.sheet');
    sh.dataset.cat = a.dataset.c;
    $$('.chip', sh).forEach(b => b.classList.toggle('on', b === a));
  },
  save: a => {
    const sh = a.closest('.sheet'), id = a.dataset.id;
    let amount = parseAmt($('#f-amt').value), note = $('#f-note').value.trim();
    const date = $('#f-date').value;
    // Tutar yanlışlıkla not kutusuna yazıldıysa onu tutar olarak al
    if (!(amount > 0) && /^[\d.,\s₺]+$/.test(note) && parseAmt(note) > 0) { amount = parseAmt(note); note = ''; }
    if (!(amount > 0)) return amtError('Lütfen yukarıdaki Tutar kutusuna bir tutar yaz');
    if (!date) return toast('Lütfen tarih seç');
    const old = id && (S.expenses.find(x => x.id === id) || S.incomes.find(x => x.id === id));
    S.expenses = S.expenses.filter(x => x.id !== id);
    S.incomes = S.incomes.filter(x => x.id !== id);
    const base = { id: id || uid(), date, amount };
    if (old && old.recurId) base.recurId = old.recurId;
    const isExp = sh.dataset.kind === 'exp';
    const card = isExp && cardOf(sh.dataset.card) ? sh.dataset.card : '';
    const n = isExp ? +($('#f-inst')?.value || 1) : 1;
    const cat = sh.dataset.cat, rc = formReceipt ? { receipt: formReceipt } : {};
    let msg = id ? 'Güncellendi' : 'Eklendi ✓';
    if (!isExp) S.incomes.push({ ...base, name: note || 'Gelir' });
    else if (old && old.inst) {
      // Taksitin tutarı/tarihi sadece bu taksite; kategori, not ve kart bütün taksitlere
      S.expenses.push({ ...base, cat, note, ...(card ? { card } : {}), inst: old.inst, ...rc });
      S.expenses.forEach(e => { if (e.inst && e.inst.id === old.inst.id) { e.cat = cat; e.note = note; if (card) e.card = card; else delete e.card; } });
    } else if (n > 1) {
      const gid = uid(), parts = Cards.split(amount, n);
      parts.forEach((a, i) => S.expenses.push({ id: i === 0 ? base.id : uid(), date: Cards.addMonths(date, i), amount: a, cat, note,
        ...(card ? { card } : {}), inst: { id: gid, no: i + 1, of: n, total: amount }, ...(i === 0 ? rc : {}) }));
      msg = `${n} taksit eklendi: ayda ${money(parts[0])} ✓`;
    } else S.expenses.push({ ...base, cat, note, ...(card ? { card } : {}), ...rc });
    if (isExp) lastCard = card;
    persist(); closeSheet();
    cur = date.slice(0, 7);
    render(); toast(msg);
  },
  del: a => {
    const e = S.expenses.find(x => x.id === a.dataset.id);
    if (e && e.inst) {
      const cnt = S.expenses.filter(x => x.inst && x.inst.id === e.inst.id).length;
      sheet(`<h2>Taksitli alışveriş</h2>
        <p class="muted">${esc(e.note || (CAT[e.cat] || CAT.diger).n)} · toplam ${money(e.inst.total)} · ${e.inst.of} taksit</p>
        <div class="btns col">
          <button class="btn danger" data-a="delinst" data-id="${e.id}" data-all="1">Tüm taksitleri sil (${cnt})</button>
          <button class="btn" data-a="delinst" data-id="${e.id}">Sadece bu taksiti sil (${e.inst.no}/${e.inst.of})</button>
          <button class="btn" data-a="close">Vazgeç</button></div>`);
      return;
    }
    const before = JSON.stringify(S);
    S.expenses = S.expenses.filter(x => x.id !== a.dataset.id);
    S.incomes = S.incomes.filter(x => x.id !== a.dataset.id);
    persist(); closeSheet(); render(); undoable('Silindi', before);
  },
  delinst: a => {
    const e = S.expenses.find(x => x.id === a.dataset.id); if (!e) return closeSheet();
    const all = !!a.dataset.all, before = JSON.stringify(S);
    S.expenses = S.expenses.filter(x => all ? !(x.inst && x.inst.id === e.inst.id) : x.id !== e.id);
    persist(); closeSheet(); render(); undoable(all ? 'Tüm taksitler silindi' : 'Taksit silindi', before);
  },
  undo: () => {
    hideToast();
    const u = undoState; undoState = null;
    if (!u) return;
    if (u.seq !== saveSeq) return toast('Arada başka bir değişiklik yapıldığı için geri alınamadı');
    S = Object.assign(DEFAULT(), JSON.parse(u.before)); persist(); applyTheme(); render(); toast('Geri alındı ↩️');
  },
  paysel: a => {
    const sh = a.closest('.sheet'); sh.dataset.card = a.dataset.c;
    $$('#f-pay .chip', sh).forEach(b => b.classList.toggle('on', b === a));
  },
  addrec: () => recForm(null),
  editrec: a => recForm(a.dataset.id),
  saverec: a => {
    const sh = a.closest('.sheet'), id = a.dataset.id;
    const name = $('#f-note').value.trim(), amount = parseAmt($('#f-amt').value);
    const day = Math.min(31, Math.max(1, parseInt($('#f-day').value, 10) || 1));
    if (!name) { $('#f-note').focus(); return toast('Lütfen bir ad gir'); }
    if (!(amount > 0)) return amtError('Lütfen Tutar kutusuna bir tutar yaz');
    const data = { name, amount, day, type: sh.dataset.kind, cat: sh.dataset.kind === 'inc' ? null : sh.dataset.cat };
    if (id) {
      Object.assign(S.recurring.find(x => x.id === id), data);
      toast('Güncellendi. Değişiklik bundan sonraki aylara uygulanır.');
    } else {
      const r = { id: uid(), since: nowM(), ...data };
      S.recurring.push(r);
      if (S.applied[nowM()]) addRecurringEntry(r, nowM()); // bu aya da hemen ekle
      toast('Eklendi. Bu aydan itibaren her ay otomatik eklenecek.');
    }
    persist(); closeSheet(); render();
  },
  delrec: a => {
    const before = JSON.stringify(S);
    S.recurring = S.recurring.filter(x => x.id !== a.dataset.id);
    persist(); closeSheet(); render(); undoable('Sabit işlem silindi (geçmiş kayıtlar duruyor)', before);
  },
  theme: a => { S.theme = a.dataset.v; persist(); applyTheme(); render(); },
  export: () => {
    const json = JSON.stringify(S, null, 1);
    download(`butcem-yedek-${ymd(new Date())}.json`, json, 'application/json');
    Backup.mark('dosya', JSON.stringify(S)); render(); toast('Yedek dosyası indirildi ✓ Güvenli bir yerde (bulut, e-posta) saklayabilirsin');
  },
  bkfolder: async () => {
    try { bk.dir = await Backup.pickFolder(); } catch { return; } // kullanıcı vazgeçti
    await autoBackup(true);
  },
  bknow: () => autoBackup(true),
  bkoff: async () => {
    await Backup.forgetFolder(); bk.dir = null; bk.perm = false; render(); toast('Otomatik yedek kapatıldı (klasördeki dosyalar duruyor)');
  },
  bklater: () => { localStorage.setItem('butcem.bkLater', Date.now() + 3 * 864e5); render(); },
  bksnap: async a => {
    const s = await Backup.getSnap(a.dataset.d); if (!s) return;
    if (!confirm(`Veriler ${dayLabel(s.day)} günkü hâline döndürülsün mü? Sonraki değişiklikler gider (hemen ardından "Geri al" ile vazgeçebilirsin).`)) return;
    const before = JSON.stringify(S);
    S = Object.assign(DEFAULT(), JSON.parse(s.json)); persist(); applyTheme(); render(); undoable('Geri yüklendi ✓', before);
  },
  import: () => $('#file').click(),
  csv: () => {
    const rows = [['Tarih', 'Tür', 'Kategori', 'Açıklama', 'Tutar', 'Kart', 'Taksit']];
    [...S.expenses, ...S.incomes].sort((a, b) => a.date.localeCompare(b.date)).forEach(t => {
      const inc = 'name' in t;
      rows.push([t.date, inc ? 'Gelir' : 'Gider', inc ? '' : (CAT[t.cat] || CAT.diger).n, inc ? t.name : (t.note || ''), (inc ? t.amount : -t.amount).toFixed(2).replace('.', ','), cardOf(t.card)?.name || '', t.inst ? `${t.inst.no}/${t.inst.of}` : '']);
    });
    const csv = '﻿' + rows.map(r => r.map(v => `"${String(v).replace(/"/g, '""')}"`).join(';')).join('\r\n');
    download(`butcem-${ymd(new Date())}.csv`, csv, 'text/csv');
  },
  reset: () => {
    if (!confirm('TÜM veriler silinecek. Emin misin?')) return;
    if (!confirm('Önce yedek almak isteyebilirsin. Yine de silinsin mi?')) return;
    const before = JSON.stringify(S);
    S = DEFAULT(); persist(); applyTheme(); render(); undoable('Tüm veriler silindi', before);
  },
};

function download(name, text, type) {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const a = Object.assign(document.createElement('a'), { href: url, download: name });
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}
let toastT;
/* act: { label, a } verilirse mesajın yanında buton çıkar (ör. Geri al) ve mesaj daha uzun kalır */
function toast(msg, act) {
  const t = $('#toast'); t.textContent = msg;
  if (act) {
    const b = Object.assign(document.createElement('button'), { className: 'toast-act', textContent: act.label });
    b.dataset.a = act.a; t.append(b);
  }
  t.classList.toggle('act', !!act); t.classList.add('show');
  clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('show', 'act'), act ? 6000 : 2600);
}
function hideToast() { clearTimeout(toastT); $('#toast').classList.remove('show', 'act'); }
function applyTheme() {
  if (S.theme === 'auto') delete document.documentElement.dataset.theme;
  else document.documentElement.dataset.theme = S.theme;
}

/* =====================================================================
   HATIRLATMALAR: fatura, kart/kredi, borç, alacak, diğer
   ===================================================================== */
let remFilter = 'all';
const byDue = (a, b) => (a.due || '9999').localeCompare(b.due || '9999');
/** TL karşılığı: borç satış, alacak alış kuruyla. Kuru olmayan varlık varsa missing=true */
/** Karta bağlı son ödeme hatırlatmasında ödenecek tutar = o son ödeme tarihli ekstre (kartla girilen harcamalardan) */
function cardDue(r) {
  const c = r.cardId && cardOf(r.cardId);
  return c && r.due ? Cards.statementByDue(c, r.due, S.expenses) : null;
}
const remLeft = r => cardDue(r)?.amount ?? Rem.remaining(r);
function sumTL(list, side) {
  let total = 0, missing = false;
  list.forEach(r => {
    const v = Rates.toTRY(remLeft(r), r.asset || 'TRY', side);
    if (v == null) missing = true; else total += v;
  });
  return { total, missing };
}
const sideOf = r => r.kind === 'receivable' ? 'buy' : 'sell';

function remRow(r) {
  const k = Rem.KINDS[r.kind], st = Rem.status(r), rem = remLeft(r);
  const foreign = r.asset && r.asset !== 'TRY';
  const tl = foreign ? Rates.toTRY(rem, r.asset, sideOf(r)) : null;
  const person = r.person && !r.title.includes(r.person) ? r.person : '';
  const sub = [person, Rem.dueLabel(r), Rem.repeatLabel(r)].filter(Boolean).join(' · ');
  const total = cardDue(r) ? rem : (r.amount || 0), paidPct = Rem.isMoneyKind(r.kind) && total ? Math.min(100, Rem.paid(r) / total * 100) : 0;
  return `<div class="rem st-${st}">
    <button class="rem-main" data-a="editrem" data-id="${r.id}">
      <span class="ticon">${k.e}</span>
      <span class="tmain"><b>${esc(r.title)}</b><small>${esc(sub)}</small>
        ${paidPct > 0 && !r.done ? `<span class="bar sm"><i style="width:${paidPct}%"></i></span><small>%${Math.round(paidPct)} ödendi</small>` : ''}</span>
      <span class="rem-amt">${total ? `<b>${foreign ? Rates.fmtQty(rem, r.asset) : money(rem)}</b>` : ''}${tl != null ? `<small>≈ ${money(tl)}</small>` : ''}</span>
    </button>
    ${r.done ? '' : `<button class="rem-pay" data-a="payrem" data-id="${r.id}" title="${k.pay}" aria-label="${k.pay}">✓<span> ${k.pay}</span></button>`}
  </div>`;
}

function upcomingCard() {
  const open = S.reminders.filter(r => !r.done);
  if (!open.length) return '';
  const urgent = open.filter(r => ['overdue', 'today', 'soon'].includes(Rem.status(r))).sort(byDue).slice(0, 4);
  const debt = sumTL(open.filter(r => r.kind === 'debt'), 'sell'), rec = sumTL(open.filter(r => r.kind === 'receivable'), 'buy');
  if (!urgent.length && !debt.total && !rec.total) return '';
  return `<section class="card"><h2>🔔 Yaklaşan ödemeler <button class="link" data-a="tab" data-t="hatirlat">Tümü</button></h2>
    ${urgent.length ? urgent.map(remRow).join('') : '<div class="muted">Önümüzdeki 7 günde ödeme yok 👍</div>'}
    ${debt.total || rec.total ? `<div class="debtline">
      ${debt.total ? `<button data-a="tab" data-t="kurlar">🔴 Borçlarım <b>${money(debt.total)}</b></button>` : ''}
      ${rec.total ? `<button data-a="tab" data-t="kurlar">🟢 Alacaklarım <b>${money(rec.total)}</b></button>` : ''}</div>` : ''}
  </section>`;
}

function hatirlat() {
  const all = S.reminders, open = all.filter(r => !r.done);
  const monthPays = open.filter(r => !Rem.isMoneyKind(r.kind) && r.due && r.due.slice(0, 7) <= nowM());
  const mp = sumTL(monthPays, 'sell');
  const overdue = open.filter(r => Rem.status(r) === 'overdue');
  const debt = sumTL(open.filter(r => r.kind === 'debt'), 'sell'), rec = sumTL(open.filter(r => r.kind === 'receivable'), 'buy');
  const tile = (icon, label, value, sub, f, cls = '') =>
    `<button class="tile ${cls}" data-a="remfilter" data-f="${f}"><span>${icon} ${label}</span><b>${value}</b><small>${sub}</small></button>`;

  if (!all.length && !S.cards.length) {
    return `<section class="card intro"><h2>🔔 Hatırlatmalar</h2>
      <p class="muted">Faturalarını, kredi kartı son ödeme tarihlerini, borç ve alacaklarını ekle. Zamanı gelince Özet ekranında
        uyarırım; istersen telefonunun takvimine de aktarırım. Borç ve alacaklar TL, döviz veya altın olabilir.</p>
      <div class="chips">${Rem.TEMPLATES.slice(0, 8).map(([k, t]) => `<button class="chip" data-a="remtpl" data-k="${k}" data-t="${esc(t)}">${Rem.KINDS[k].e} ${t}</button>`).join('')}
        <button class="chip" data-a="remtpl" data-k="debt" data-t="">🔴 Borç ekle</button>
        <button class="chip" data-a="remtpl" data-k="receivable" data-t="">🟢 Alacak ekle</button>
        <button class="chip" data-a="addcard">💳 Kredi kartı ekle</button></div>
    </section>`;
  }

  let h = `<div class="tiles">
    ${tile('📆', 'Bu ay ödenecek', money(mp.total), `${monthPays.length} ödeme`, 'pay')}
    ${tile('⚠️', 'Gecikmiş', overdue.length, overdue.length ? 'hemen bak' : 'yok 👍', 'all', overdue.length ? 'bad' : '')}
    ${tile('🔴', 'Borçlarım', money(debt.total), debt.missing ? 'kur bekleniyor' : 'TL karşılığı', 'debt')}
    ${tile('🟢', 'Alacaklarım', money(rec.total), rec.missing ? 'kur bekleniyor' : 'TL karşılığı', 'receivable')}
  </div>`;
  h += cardsCard();
  const F = [['all', 'Tümü'], ['pay', 'Ödemeler'], ['debt', 'Borçlarım'], ['receivable', 'Alacaklarım'], ['done', 'Biten']];
  h += `<div class="seg segs">${F.map(([v, n]) => `<button class="${remFilter === v ? 'on' : ''}" data-a="remfilter" data-f="${v}">${n}</button>`).join('')}</div>`;

  let list = remFilter === 'done' ? all.filter(r => r.done) : open;
  if (remFilter === 'pay') list = list.filter(r => !Rem.isMoneyKind(r.kind));
  else if (remFilter === 'debt' || remFilter === 'receivable') list = list.filter(r => r.kind === remFilter);

  if (!list.length) h += `<section class="card empty">Bu listede kayıt yok.</section>`;
  else if (remFilter === 'done') {
    h += `<section class="card"><h2>Tamamlananlar</h2>${list.sort((a, b) => (b.doneAt || '').localeCompare(a.doneAt || '')).map(remRow).join('')}</section>`;
  } else {
    [['overdue', '⚠️ Gecikmiş'], ['today', '⏰ Bugün'], ['soon', '📌 Bu hafta'], ['later', '🗓️ Daha sonra'], ['open', '📝 Tarihsiz']].forEach(([st, label]) => {
      const items = list.filter(r => Rem.status(r) === st).sort(byDue);
      if (items.length) h += `<section class="card"><h2>${label}<span class="muted">${items.length}</span></h2>${items.map(remRow).join('')}</section>`;
    });
  }
  if (open.some(r => r.due)) {
    h += `<div class="center-btns"><button class="btn" data-a="icsall">📅 Tümünü takvime aktar</button></div>
      <p class="muted center small">Dosyayı açınca telefonunun / Google'ın takvimine eklenir ve zamanında uyarır.</p>`;
  }
  return h;
}

/* ---------- kredi kartları ---------- */
function cardsCard() {
  if (!S.cards.length) return `<section class="card cardadd"><button class="link" data-a="addcard">💳 Kredi kartını ekle</button>
    <span class="muted small">Kesim ve son ödeme gününe göre ekstreni ve taksitlerini hesaplarım.</span></section>`;
  const today = ymd(new Date());
  return `<section class="card"><h2>💳 Kartlarım <button class="link" data-a="addcard">+ Kart</button></h2>${S.cards.map(c => {
    const st = Cards.status(c, S.expenses, today), lastOpen = st.last.due >= today;
    return `<button class="ccard" data-a="editcard" data-id="${c.id}">
      <div class="ctop"><b>💳 ${esc(c.name)}</b><small class="muted">kesim ${c.cut} · son ödeme ${c.due}</small></div>
      ${lastOpen ? `<div class="hrow"><span>Ekstre <small>${shortD(st.last.start)} – ${shortD(st.last.end)}</small></span><b>${money(st.last.amount)}</b></div>
        <small class="muted">Son ödeme: <b>${dayLabel(st.last.due)}</b></small>` : ''}
      <div class="hrow"><span>Bu dönem <small>${shortD(st.cur.start)} – ${shortD(st.cur.end)}</small></span><b>${money(st.cur.amount)}</b></div>
      <small class="muted">Kesim ${dayLabel(st.cur.end)} · son ödeme ${dayLabel(st.cur.due)}</small>
      ${st.future ? `<div class="hrow"><span>Sonraki dönemlere taksit <small>${st.futureCount} alışveriş</small></span><b>${money(st.future)}</b></div>` : ''}
    </button>`;
  }).join('')}
  <p class="muted small">Ekstre, bu kartla girdiğin harcamalardan hesaplanır: harcama eklerken ödeme olarak kartı seç.</p></section>`;
}
const dayOpts = sel => Array.from({ length: 31 }, (_, i) => `<option value="${i + 1}" ${i + 1 === sel ? 'selected' : ''}>${i + 1}</option>`).join('');
function cardForm(id) {
  const c = id ? cardOf(id) : null;
  const hasRem = c ? S.reminders.some(r => r.cardId === c.id) : true;
  sheet(`<h2>${c ? 'Kartı düzenle' : 'Kredi kartı ekle'}</h2>
    <input id="k-name" maxlength="30" placeholder="Kart adı (ör. Bonus, World, Axess)" value="${c ? esc(c.name) : ''}">
    <div class="row2 half"><label class="fl">Hesap kesim günü<select id="k-cut">${dayOpts(c ? c.cut : 10)}</select></label>
      <label class="fl">Son ödeme günü<select id="k-due">${dayOpts(c ? c.due : 20)}</select></label></div>
    <p class="muted small">İkisi de ekstrede yazar. Son ödeme günü genelde kesimden 10 gün sonradır; kesimden önceki bir gün seçersen sonraki ay sayılır.</p>
    <label class="check"><input type="checkbox" id="k-rem" ${hasRem ? 'checked' : ''}> Son ödeme gününden önce hatırlat (ekstre tutarıyla)</label>
    <div class="btns">${c ? `<button class="btn danger" data-a="delcard" data-id="${c.id}">Sil</button>` : ''}
      <button class="btn primary grow" data-a="savecard" data-id="${c ? c.id : ''}">Kaydet</button></div>`);
  if (!c) setTimeout(() => $('#k-name')?.focus(), 80);
}
/** Karta bağlı aylık son ödeme hatırlatmasını kurar / günceller / kaldırır */
function syncCardReminder(c, on) {
  const r = S.reminders.find(x => x.cardId === c.id);
  if (!on) { if (r) S.reminders = S.reminders.filter(x => x !== r); return; }
  const data = { title: `${c.name} son ödeme`, anchor: c.due, due: Cards.nextDue(c, ymd(new Date())), repeat: 'monthly' };
  if (r) Object.assign(r, data, r.done ? { done: false, doneAt: null } : {});
  else S.reminders.push({ id: uid(), created: ymd(new Date()), payments: [], done: false, kind: 'card', person: '', amount: 0, asset: 'TRY',
    before: 3, cat: 'borc', note: '', cardId: c.id, ...data });
}

const opts = (obj, sel) => Object.entries(obj).map(([v, n]) => `<option value="${v}" ${String(v) === String(sel) ? 'selected' : ''}>${n}</option>`).join('');
const assetOpts = sel => Rates.ASSETS.map(a => `<option value="${a.code}" ${a.code === sel ? 'selected' : ''}>${a.code === 'TRY' ? '₺ Türk Lirası' : a.name}</option>`).join('');
const tplChips = kind => Rem.TEMPLATES.filter(([k]) => k === kind).map(([k, t]) => `<button type="button" class="chip" data-a="rtpl" data-t="${esc(t)}">${t}</button>`).join('');

function remForm(id, preset = {}) {
  const r = id ? S.reminders.find(x => x.id === id) : null;
  const kind = r ? r.kind : (preset.kind || 'bill');
  const v = r || { title: preset.title || '', person: '', amount: 0, asset: 'TRY', due: '', before: 3, note: '',
    repeat: ['bill', 'card'].includes(kind) || /Kira|Aidat|Abonelik/.test(preset.title || '') ? 'monthly' : /vergi|sigorta|muayene|MTV/i.test(preset.title || '') ? 'yearly' : 'none',
    cat: /Kira|Aidat/.test(preset.title || '') ? 'kira' : Rem.KINDS[kind].cat };
  const money_ = Rem.isMoneyKind(kind);
  const sh = sheet(`<h2>${r ? 'Hatırlatmayı düzenle' : 'Yeni hatırlatma'}</h2>
    <div class="kinds">${Object.entries(Rem.KINDS).map(([k, x]) => `<button type="button" class="kind ${k === kind ? 'on' : ''}" data-a="rkind" data-k="${k}"><span>${x.e}</span>${x.n}</button>`).join('')}</div>
    <div class="muted small" id="r-hint">${Rem.KINDS[kind].hint}</div>
    ${r ? '' : `<div class="chips tpl" id="r-tpls">${tplChips(kind)}</div>`}
    <input id="r-title" maxlength="50" placeholder="Başlık (ör. Elektrik faturası)" value="${esc(v.title)}">
    <input id="r-person" maxlength="40" class="${money_ ? '' : 'hide'}" placeholder="${kind === 'debt' ? 'Kime borçlusun?' : 'Kimden alacaklısın?'}" value="${esc(v.person || '')}">
    <div class="amtrow">
      <label class="amt"><span class="amt-lbl">Tutar</span>
        <input id="f-amt" class="money" inputmode="decimal" placeholder="${money_ ? '0' : 'bilmiyorsan boş bırak'}" autocomplete="off" value="${amtStr(v.amount)}">
        <span class="cur" id="r-unit">${Rates.ASSET[v.asset || 'TRY'].short}</span></label>
      <select id="r-asset" aria-label="Birim">${assetOpts(v.asset || 'TRY')}</select>
    </div>
    <div class="ferr" id="f-err"></div>
    <div class="muted small" id="r-tl"></div>
    <div class="row2">
      <label class="fl">Son ${money_ ? 'tarih (isteğe bağlı)' : 'ödeme tarihi'}<input type="date" id="r-due" value="${v.due || ''}"></label>
      <label class="fl">Tekrar<select id="r-repeat">${opts(Rem.REPEATS, v.repeat)}</select></label>
    </div>
    <div class="row2">
      <label class="fl">Hatırlat<select id="r-before">${opts(Rem.BEFORE, v.before ?? 3)}</select></label>
      <label class="fl ${kind === 'receivable' ? 'hide' : ''}" id="r-catwrap">Ödeyince kategori<select id="r-cat">${CATS.map(c => `<option value="${c.id}" ${c.id === (v.cat || 'diger') ? 'selected' : ''}>${c.e} ${c.n}</option>`).join('')}</select></label>
    </div>
    <input id="r-note" maxlength="80" placeholder="Not (isteğe bağlı: abone no, IBAN…)" value="${esc(v.note || '')}">
    ${r && r.payments?.length ? `<details class="ocr"><summary>Ödeme geçmişi (${r.payments.length})</summary>
      ${r.payments.slice().reverse().map(p => `<div class="hrow"><span>${dayLabel(p.date)}</span><b>${r.asset && r.asset !== 'TRY' ? Rates.fmtQty(p.amount, r.asset) : money(p.amount)}</b></div>`).join('')}</details>` : ''}
    <div class="btns">
      ${r ? `<button class="btn danger" data-a="delrem" data-id="${r.id}">Sil</button>` : ''}
      ${r && r.due && !r.done ? `<button class="btn" data-a="icsone" data-id="${r.id}" title="Takvime ekle">📅</button>` : ''}
      ${r && r.done ? `<button class="btn" data-a="reopenrem" data-id="${r.id}">Yeniden aç</button>` : ''}
      <button class="btn primary grow" data-a="saverem" data-id="${r ? r.id : ''}">Kaydet</button>
    </div>`);
  sh.dataset.kind = kind;
  remTL();
  if (!r && !v.title) setTimeout(() => $('#r-title')?.focus(), 80);
}

/** Formdaki tutarın TL karşılığını yazar */
function remTL() {
  const out = $('#r-tl'); if (!out) return;
  const asset = $('#r-asset').value, amount = parseAmt($('#f-amt').value);
  $('#r-unit').textContent = Rates.ASSET[asset].short;
  if (asset === 'TRY' || !(amount > 0)) { out.textContent = ''; return; }
  const side = $('.sheet').dataset.kind === 'receivable' ? 'buy' : 'sell';
  const tl = Rates.toTRY(amount, asset, side);
  out.textContent = tl == null ? 'Kur bilgisi yok – Kurlar ekranından güncelle.' : `≈ ${money(tl)} (${side === 'buy' ? 'alış' : 'satış'} kuruyla)`;
}

function payForm(id) {
  const r = S.reminders.find(x => x.id === id); if (!r) return;
  const k = Rem.KINDS[r.kind], st = cardDue(r), rem = st ? st.amount : Rem.remaining(r), foreign = r.asset && r.asset !== 'TRY';
  const bookLabel = r.kind === 'receivable' ? 'Gelir olarak kaydet' : r.kind === 'debt' ? 'Harcama olarak kaydet' : `Harcamalara ekle (${(CAT[r.cat] || CAT.diger).n})`;
  const bookDefault = !Rem.isMoneyKind(r.kind) && !st;
  const sh = sheet(`<h2>${k.e} ${esc(r.title)}</h2>
    <div class="muted">${[r.person, Rem.dueLabel(r)].filter(Boolean).map(esc).join(' · ')}
      ${Rem.isMoneyKind(r.kind) ? `<br>Kalan: <b>${foreign ? Rates.fmtQty(rem, r.asset) : money(rem)}</b>` : ''}</div>
    <label class="amt"><span class="amt-lbl">${r.kind === 'receivable' ? 'Alınan' : 'Ödenen'}</span>
      <input id="f-amt" class="money" inputmode="decimal" placeholder="0" autocomplete="off" value="${amtStr(rem)}">
      <span class="cur">${Rates.ASSET[r.asset || 'TRY'].short}</span></label>
    <div class="ferr" id="f-err"></div>
    <div class="muted small" id="p-tl"></div>
    <label class="fl">Tarih<input type="date" id="p-date" value="${ymd(new Date())}"></label>
    ${st ? `<div class="tip">💳 Ekstre (${shortD(st.start)} – ${shortD(st.end)}): <b>${money(st.amount)}</b><br><small>Bu kartla girdiğin harcamalardan hesaplandı. Bankanın ekstresi farklıysa tutarı düzelt.
      Kartla yaptığın harcamalar zaten bütçende olduğu için ödemeyi ayrıca harcama yazma (iki kez sayılır).</small></div>` : ''}
    <label class="check"><input type="checkbox" id="p-book" ${bookDefault ? 'checked' : ''}> ${bookLabel}</label>
    ${r.repeat !== 'none' && r.due && !Rem.isMoneyKind(r.kind) ? `<div class="muted small">Kaydedince sonraki son tarih: <b>${dayLabel(Rem.nextDue(r))}</b></div>` : ''}
    <div class="btns"><button class="btn primary grow" data-a="dopay" data-id="${r.id}">✓ ${k.pay}</button></div>`);
  sh.dataset.rid = r.id;
  payTL();
}
function payTL() {
  const out = $('#p-tl'), sh = $('.sheet'); if (!out || !sh) return;
  const r = S.reminders.find(x => x.id === sh.dataset.rid);
  if (!r || !r.asset || r.asset === 'TRY') { out.textContent = ''; return; }
  const tl = Rates.toTRY(parseAmt($('#f-amt').value), r.asset, sideOf(r));
  out.textContent = tl == null ? 'Kur bilgisi yok: TL karşılığı hesaplanamıyor.' : `≈ ${money(tl)}`;
}

/** Sayfa açılınca (günde bir kez) yaklaşan/geciken ödemeler için tarayıcı bildirimi */
function notifyDue() {
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  const today = ymd(new Date());
  if (localStorage.getItem('butcem.notified') === today) return;
  const due = S.reminders.filter(Rem.isDueForAlert);
  if (!due.length) return;
  localStorage.setItem('butcem.notified', today);
  new Notification(`Bütçem: ${due.length} hatırlatma`, {
    body: due.slice(0, 5).map(r => `${Rem.KINDS[r.kind].e} ${r.title} – ${Rem.dueLabel(r)}`).join('\n'),
    icon: 'icon.svg', tag: 'butcem-due',
  });
}

/* =====================================================================
   KURLAR: döviz (TCMB) ve altın, çevirici, borç/alacak TL karşılığı
   ===================================================================== */
let conv = { amt: 100, asset: 'USD', dir: 'toTRY' };
let ratesMsg = '';
const rateNum = v => new Intl.NumberFormat('tr-TR', { minimumFractionDigits: 2, maximumFractionDigits: v < 100 ? 4 : 2 }).format(v) + ' ₺';
const chg = c => c == null || !isFinite(c) ? '' : ` <i class="${c >= 0 ? 'up' : 'down'}">${c >= 0 ? '▲' : '▼'} %${Math.abs(c).toFixed(2).replace('.', ',')}</i>`;
const rateTile = (label, r) => r ? `<div class="rtile"><span>${label}</span><b>${rateNum(r.sell)}</b><small>Alış ${rateNum(r.buy)}${chg(r.change)}</small></div>` : '';
/** Altın kutusu: kuyumcu ayarı varsa büyük fiyat kuyumcu tahmini, altında piyasa fiyatı */
function goldTile(code, name) {
  const g = Rates.get()?.gold?.[code]; if (!g) return '';
  const cal = Rates.isCalibrated(code);
  return `<button class="rtile ${cal ? 'cal' : ''}" data-a="goldcal" data-c="${code}">
    <span>${name}${cal ? ' <em>🏪</em>' : ''}</span>
    <b>${rateNum(Rates.price(code, 'sell'))}</b>
    <small>Alış ${rateNum(Rates.price(code, 'buy'))}${chg(g.change)}</small>
    ${cal ? `<small class="mk">Piyasa ${rateNum(g.sell)} / ${rateNum(g.buy)}</small>` : ''}
  </button>`;
}

/** Seçili ilin kuyumcu ayarı */
const cityCal = () => (S.city && S.goldCal[S.city]) || {};
/** Türkçe bulunma eki + "ki": Ankara'daki, İzmir'deki, Sinop'taki, Muş'taki */
function locKi(name) {
  const low = name.toLocaleLowerCase('tr'), vowels = low.match(/[aeıioöuü]/g) || ['a'];
  const back = 'aıou'.includes(vowels[vowels.length - 1]);
  const hard = 'fstkçşhp'.includes(low[low.length - 1]);
  return `${name}'${hard ? 't' : 'd'}${back ? 'a' : 'e'}ki`;
}
const ZERGER = { ios: 'https://apps.apple.com/tr/app/id6479186458', android: 'https://play.google.com/store/search?q=Zerger%20App&c=apps' };

/** İl seçimi: listeden ya da konumdan (konum cihazdan çıkmaz) */
function cityForm(then) {
  const sh = sheet(`<h2>📍 İl seç</h2>
    <p class="muted small">Kuyumcu fiyatları ile göre biraz değişir. İlini seç; o ildeki kuyumcunun fiyatını bir kez girersen
      uygulama o ile özel farkı öğrenir. Her il için ayrı ayar tutulur.</p>
    <button class="btn" data-a="cityloc">📍 Konumumdan bul</button>
    <input id="city-q" type="search" placeholder="🔍 İl ara" autocomplete="off">
    <div class="citylist" id="city-list">${cityButtons('')}</div>`);
  sh.dataset.then = then || '';
}
const cityButtons = q => {
  const n = q.trim().toLocaleLowerCase('tr');
  return Iller.NAMES.filter(x => !n || x.toLocaleLowerCase('tr').includes(n))
    .map(x => `<button class="chip ${x === S.city ? 'on' : ''}" data-a="citysel" data-c="${x}">${x}${S.goldCal[x] ? ' 🏪' : ''}</button>`).join('')
    || '<div class="muted">Bulunamadı</div>';
};
function setCity(name, then) {
  S.city = name; persist(); closeSheet(); render();
  toast(`📍 ${name} seçildi` + (S.goldCal[name] ? ' · kuyumcu ayarı var 🏪' : ''));
  if (then === 'cal') goldCalForm();
}

function goldCalForm(code = 'CEYREK') {
  if (!S.city) return cityForm('cal');
  const options = ['CEYREK', 'YARIM', 'TAM', 'CUMHURIYET', 'GA', 'G22', 'GUMUS'].filter(c => Rates.get()?.gold?.[c]);
  if (!options.includes(code)) code = options[0];
  if (!code) return toast('Altın fiyatı yok: önce kurları güncelle');
  sheet(`<h2>🏪 ${esc(S.city)} kuyumcuna göre ayarla</h2>
    <p class="muted small">${esc(locKi(S.city))} kuyumcunun bugün söylediği fiyatı yaz (ya da Zerger App'te yakındaki kuyumcunun fiyatına bak).
      Uygulama piyasa fiyatıyla arasındaki farkı <b>yüzde olarak</b> öğrenir; fiyatlar değiştikçe kuyumcunun fiyatını aynı oranla tahmin eder.
      Çeyreği girersen yarım, tam ve Cumhuriyet de; gram altını girersen 22 ayar da aynı oranla ayarlanır.</p>
    <label class="fl">Altın<select id="g-code">${options.map(c => `<option value="${c}" ${c === code ? 'selected' : ''}>${Rates.ASSET[c].name}</option>`).join('')}</select></label>
    <div class="ginfo" id="g-info"></div>
    <label class="amt"><span class="amt-lbl">Kuyumcu satıyor<br><small>(sen alırsan)</small></span>
      <input id="g-sell" class="money" inputmode="decimal" placeholder="0" autocomplete="off"><span class="cur">₺</span></label>
    <label class="amt"><span class="amt-lbl">Kuyumcu alıyor<br><small>(sen bozdurursan)</small></span>
      <input id="g-buy" class="money" inputmode="decimal" placeholder="0" autocomplete="off"><span class="cur">₺</span></label>
    <div class="muted small" id="g-diff"></div>
    <div class="btns">
      <button class="btn danger" data-a="cleargoldcal" id="g-clear">Ayarı sil</button>
      <button class="btn primary grow" data-a="savegoldcal">Kaydet</button>
    </div>`);
  goldCalFill();
}
/** Seçili altın için piyasa fiyatı, saf altın değeri ve mevcut ayarı forma yazar */
function goldCalFill() {
  const code = $('#g-code').value, g = Rates.get().gold[code], own = cityCal()[code];
  const pure = Rates.pureValue(code);
  $('#g-info').innerHTML = `<div class="hrow"><span>Piyasa satış (Kapalıçarşı)</span><b>${rateNum(g.sell)}</b></div>
    <div class="hrow"><span>Piyasa alış</span><b>${rateNum(g.buy)}</b></div>
    ${Rates.WEIGHT[code] ? `<div class="hrow"><span>Ağırlık</span><b>${Rates.WEIGHT[code]}</b></div>` : ''}
    ${pure ? `<div class="hrow"><span>İçindeki saf altın (işçiliksiz)</span><b>${nf2.format(Rates.PURE_GR[code])} gr ≈ ${money(pure)}</b></div>` : ''}
    ${own ? `<div class="muted small">Kayıtlı ayar: ${own.date ? dayLabel(own.date) : ''}</div>` : ''}`;
  const val = (side) => own?.[side] != null ? amtStr(Math.round(g[side] * (1 + own[side]))) : '';
  $('#g-sell').value = $('#g-sell').dataset.prev = val('sell');
  $('#g-buy').value = $('#g-buy').dataset.prev = val('buy');
  $('#g-clear').hidden = !own;
  goldCalDiff();
}
function goldCalDiff() {
  const out = $('#g-diff'); if (!out) return;
  const code = $('#g-code').value, g = Rates.get().gold[code];
  const part = (v, m, label) => { if (!(v > 0)) return ''; const p = (v / m - 1) * 100; return `${label}: piyasadan %${Math.abs(p).toFixed(1).replace('.', ',')} ${p >= 0 ? 'yüksek' : 'düşük'}`; };
  out.textContent = [part(parseAmt($('#g-sell').value), g.sell, 'Satış'), part(parseAmt($('#g-buy').value), g.buy, 'Alış')].filter(Boolean).join(' · ');
}

function convOut() {
  const buy = Rates.price(conv.asset, 'buy'), sell = Rates.price(conv.asset, 'sell');
  if (buy == null) return '<div class="muted">Kur bilgisi yok.</div>';
  if (conv.dir === 'toTRY') return `<div><small>Bozdurursan (alış)</small><b>${money(conv.amt * buy)}</b></div><div><small>Satın alırsan (satış)</small><b>${money(conv.amt * sell)}</b></div>`;
  return `<div><small>${money(conv.amt)} ile alınabilecek</small><b>${Rates.fmtQty(conv.amt / sell, conv.asset)}</b></div>`;
}

function holdingsCard() {
  const open = S.reminders.filter(r => !r.done && Rem.isMoneyKind(r.kind));
  const block = (title, kind, side) => {
    const m = {};
    open.filter(r => r.kind === kind).forEach(r => { const c = r.asset || 'TRY'; m[c] = (m[c] || 0) + Rem.remaining(r); });
    const rows = Object.entries(m).filter(([, q]) => q > 0);
    if (!rows.length) return { html: '', tot: 0 };
    let tot = 0;
    const lines = rows.map(([code, q]) => {
      const tl = Rates.toTRY(q, code, side); if (tl != null) tot += tl;
      return `<div class="hrow"><span>${code === 'TRY' ? money(q) : Rates.fmtQty(q, code)}</span><b>${tl == null ? '—' : money(tl)}</b></div>`;
    }).join('');
    return { html: `<h3>${title}</h3>${lines}<div class="hrow total"><span>Toplam</span><b>${money(tot)}</b></div>`, tot };
  };
  const d = block('🔴 Borçlarım', 'debt', 'sell'), r = block('🟢 Alacaklarım', 'receivable', 'buy');
  if (!d.html && !r.html) {
    return `<section class="card"><h2>💼 Borç ve alacaklarım</h2><p class="muted">Dolar, euro veya altın cinsinden borç/alacak eklersen
      TL karşılığını burada güncel kurla görürsün.</p><div class="btns wrap">
      <button class="btn" data-a="remnew" data-k="debt">🔴 Borç ekle</button><button class="btn" data-a="remnew" data-k="receivable">🟢 Alacak ekle</button></div></section>`;
  }
  const net = r.tot - d.tot;
  return `<section class="card"><h2>💼 Borç ve alacaklarımın TL karşılığı</h2>${d.html}${r.html}
    ${d.html && r.html ? `<div class="hrow net ${net < 0 ? 'neg' : 'pos'}"><span>Net durum</span><b>${money(net)}</b></div>` : ''}
    <p class="muted small">Borçlar satış, alacaklar alış kuruyla hesaplanır.${Object.keys(cityCal()).length ? ` Altınlar ${esc(S.city)} kuyumcu ayarlı fiyatla 🏪` : ''}</p>
    <div class="btns wrap"><button class="btn" data-a="remnew" data-k="debt">+ Borç</button><button class="btn" data-a="remnew" data-k="receivable">+ Alacak</button></div></section>`;
}

function kurlar() {
  const d = Rates.get();
  const head = `<section class="card rhead"><div>
      <b>${d ? `Döviz: ${d.fxSource || '—'} · ${d.fxDate || ''}` : 'Kurlar yükleniyor…'}</b>
      <small class="muted">${d && d.goldDate ? `Altın: Kapalıçarşı (Truncgil) · ${d.goldDate.slice(0, 16)}` : ''}${ratesMsg ? ' · ' + ratesMsg : ''}</small>
      <button class="citybtn" data-a="citypick">📍 ${S.city ? esc(S.city) + (S.goldCal[S.city] ? ' · 🏪 kuyumcu ayarlı' : ' · ayar yok') : 'İlini seç'} <span>değiştir</span></button></div>
    <button class="icon" data-a="rrefresh" aria-label="Kurları yenile" title="Yenile">🔄</button></section>`;
  if (!d) return head + `<section class="card empty">İnternetten kurlar alınıyor…</section>`;

  const fx = d.fx || {};
  const golds = [['GA', 'Gram altın'], ['CEYREK', 'Çeyrek'], ['YARIM', 'Yarım'], ['TAM', 'Tam'], ['CUMHURIYET', 'Cumhuriyet'], ['G22', '22 ayar (gr)'], ['HAS', 'Has altın (gr)'], ['GUMUS', 'Gümüş (gr)']];
  const calCodes = Object.keys(cityCal());
  const main = ['USD', 'EUR', 'GBP', 'CHF'];
  const others = Object.entries(fx).filter(([k]) => !main.includes(k)).sort(([a], [b]) => a.localeCompare(b));
  return head + `
  <section class="card"><h2>🥇 Altın <button class="link" data-a="goldcal" data-c="CEYREK">🏪 Kuyumcuma göre ayarla</button></h2>
    <div class="rgrid">${golds.map(([c, n]) => goldTile(c, n)).join('') || '<div class="muted">Altın fiyatı alınamadı.</div>'}</div>
    ${calCodes.length
      ? `<p class="muted small calnote">🏪 <b>${esc(S.city)} kuyumcu ayarlı</b> (${calCodes.map(c => Rates.ASSET[c]?.short || c).join(', ')}): büyük yazan fiyat
          ${esc(locKi(S.city))} kuyumcunun tahmini fiyatıdır, altında piyasa fiyatı yazar. Borç/alacak hesapları da bu fiyatla yapılır.
          <button class="link" data-a="cleargoldcal" data-c="*">Bu ilin ayarını sıfırla</button></p>`
      : `<p class="muted small calnote">Buradaki fiyatlar İstanbul Kapalıçarşı serbest piyasa fiyatıdır; internetteki "il il altın fiyatı" sayfaları da
          aynı fiyatı gösterir. Kuyumcular bunun üzerine kendi işçilik ve kârlarını ekler, bu yüzden fiyat ile ve kuyumcuya göre biraz değişir.
          ${S.city ? `${esc(locKi(S.city))} kuyumcunun fiyatına en yakın sonucu görmek için <b>🏪 Kuyumcuma göre ayarla</b>'ya dokunup fiyatı bir kez gir.`
            : 'Önce <b>📍 ilini seç</b>, sonra kuyumcunun fiyatını bir kez gir.'}</p>`}
    <p class="muted small calnote">İl ve ilçedeki üye kuyumcuların güncel fiyatlarını İstanbul Kuyumcular Odası'nın <b>Zerger App</b> uygulamasında görebilirsin:
      <a href="${ZERGER.android}" target="_blank" rel="noopener">Google Play</a> · <a href="${ZERGER.ios}" target="_blank" rel="noopener">App Store</a></p>
  </section>
  <section class="card"><h2>💵 Döviz</h2><div class="rgrid">${main.map(c => rateTile(`${Rates.ASSET[c]?.short || ''} ${fx[c]?.name || c}`, fx[c])).join('')}</div>
    ${others.length ? `<details class="ocr"><summary>Diğer kurlar (${others.length})</summary>
      ${others.map(([k, v]) => `<div class="hrow"><span>${k} · ${esc(v.name)}</span><b>${rateNum(v.sell)}</b></div>`).join('')}</details>` : ''}
  </section>
  <section class="card"><h2>🧮 Çevirici</h2>
    <div class="conv">
      <label class="field"><input id="c-amt" class="money" inputmode="decimal" autocomplete="off" value="${amtStr(conv.amt)}"><span id="c-unit">${conv.dir === 'toTRY' ? Rates.ASSET[conv.asset].short : '₺'}</span></label>
      <select id="c-asset">${Rates.ASSETS.filter(a => a.code !== 'TRY').map(a => `<option value="${a.code}" ${a.code === conv.asset ? 'selected' : ''}>${a.name}</option>`).join('')}</select>
      <button class="icon sm" data-a="convswap" title="Yönü değiştir" aria-label="Yönü değiştir">⇄</button>
    </div>
    <div class="muted small">${conv.dir === 'toTRY' ? 'Döviz/altın → TL' : 'TL → döviz/altın'}</div>
    <div class="conv-out" id="c-out">${convOut()}</div>
  </section>
  ${holdingsCard()}
  <p class="muted center small">Döviz: TCMB gösterge kurları (döviz alış/satış). Altın: serbest piyasa fiyatları. Bilgi amaçlıdır, yatırım tavsiyesi değildir.</p>`;
}

let ratesBusy = false;
function maybeRefreshRates(force = false) {
  const needs = tab === 'kurlar' || S.reminders.some(r => !r.done && r.asset && r.asset !== 'TRY');
  if (ratesBusy || !(force || (needs && Rates.shouldRefresh()))) return;
  ratesBusy = true;
  Rates.refresh()
    .then(({ errors }) => { ratesMsg = errors.length ? `${errors.join(', ')} alınamadı` : ''; if (force) toast(errors.length ? 'Bazı kurlar alınamadı' : 'Kurlar güncellendi ✓'); })
    .catch(() => { ratesMsg = 'internet yok, son kurlar gösteriliyor'; if (force || !Rates.get()) toast('Kurlar alınamadı. İnternet bağlantını kontrol et.'); })
    .finally(() => { ratesBusy = false; if (!$('.sheet-wrap')) render(); });
}

Object.assign(A, {
  remfilter: a => { remFilter = a.dataset.f || 'all'; render(); },
  addcard: () => cardForm(null),
  editcard: a => cardForm(a.dataset.id),
  savecard: a => {
    const id = a.dataset.id, name = $('#k-name').value.trim(), cut = +$('#k-cut').value, due = +$('#k-due').value;
    if (!name) { $('#k-name').focus(); return toast('Kartına bir ad ver (ör. Bonus)'); }
    let c = id && cardOf(id);
    if (c) Object.assign(c, { name, cut, due }); else { c = { id: uid(), name, cut, due }; S.cards.push(c); }
    syncCardReminder(c, $('#k-rem').checked);
    persist(); closeSheet(); tab = 'hatirlat'; render();
    toast(id ? 'Kart güncellendi' : 'Kart eklendi 💳 Harcama eklerken ödeme olarak seçebilirsin');
  },
  delcard: a => {
    const c = cardOf(a.dataset.id); if (!c) return;
    const before = JSON.stringify(S);
    S.cards = S.cards.filter(x => x !== c);
    S.reminders = S.reminders.filter(r => r.cardId !== c.id);
    S.expenses.forEach(e => { if (e.card === c.id) delete e.card; });
    persist(); closeSheet(); render(); undoable('Kart silindi (harcamalar duruyor)', before);
  },
  remtpl: a => remForm(null, { kind: a.dataset.k, title: a.dataset.t }),
  remnew: a => { tab = 'hatirlat'; render(); remForm(null, { kind: a.dataset.k }); },
  editrem: a => remForm(a.dataset.id),
  payrem: a => payForm(a.dataset.id),
  rkind: a => {
    const sh = a.closest('.sheet'), k = a.dataset.k, isNew = !!$('#r-tpls', sh), mk = Rem.isMoneyKind(k);
    sh.dataset.kind = k;
    $$('.kind', sh).forEach(b => b.classList.toggle('on', b === a));
    $('#r-hint', sh).textContent = Rem.KINDS[k].hint;
    $('#r-person', sh).classList.toggle('hide', !mk);
    $('#r-person', sh).placeholder = k === 'debt' ? 'Kime borçlusun?' : 'Kimden alacaklısın?';
    $('#r-catwrap', sh).classList.toggle('hide', k === 'receivable');
    if (isNew) {
      $('#r-tpls', sh).innerHTML = tplChips(k);
      $('#r-repeat', sh).value = ['bill', 'card'].includes(k) ? 'monthly' : 'none';
      if (Rem.KINDS[k].cat) $('#r-cat', sh).value = Rem.KINDS[k].cat;
    }
    remTL();
  },
  rtpl: a => {
    const t = a.dataset.t; $('#r-title').value = t;
    if (/Kira|Aidat/.test(t)) $('#r-cat').value = 'kira';
    $('#r-repeat').value = /vergi|sigorta|muayene|MTV/i.test(t) ? 'yearly' : 'monthly';
    $('#f-amt').focus();
  },
  saverem: a => {
    const sh = a.closest('.sheet'), id = a.dataset.id, kind = sh.dataset.kind, mk = Rem.isMoneyKind(kind);
    const title = $('#r-title').value.trim() || (mk ? (kind === 'debt' ? 'Borç' : 'Alacak') + ($('#r-person').value.trim() ? ' – ' + $('#r-person').value.trim() : '') : '');
    const amount = parseAmt($('#f-amt').value), due = $('#r-due').value;
    if (!title) { $('#r-title').focus(); return toast('Lütfen bir başlık yaz'); }
    if (mk && !(amount > 0)) return amtError('Borç/alacak için tutar gerekli');
    if (!mk && !due) { $('#r-due').focus(); return toast('Lütfen son ödeme tarihini seç'); }
    const data = {
      kind, title, person: mk ? $('#r-person').value.trim() : '', amount, asset: $('#r-asset').value, due,
      repeat: due ? $('#r-repeat').value : 'none', anchor: due ? +due.slice(8, 10) : null, before: +$('#r-before').value,
      cat: kind === 'receivable' ? null : $('#r-cat').value, note: $('#r-note').value.trim(),
    };
    if (id) {
      const r = S.reminders.find(x => x.id === id); Object.assign(r, data);
      if (mk && r.done && Rem.remaining(r) > 0) { r.done = false; r.doneAt = null; }
    } else S.reminders.push({ id: uid(), created: ymd(new Date()), payments: [], done: false, ...data });
    persist(); closeSheet(); if (tab !== 'kurlar') tab = 'hatirlat'; render();
    toast(id ? 'Güncellendi' : 'Hatırlatma eklendi 🔔');
  },
  delrem: a => {
    const before = JSON.stringify(S);
    S.reminders = S.reminders.filter(x => x.id !== a.dataset.id); persist(); closeSheet(); render(); undoable('Hatırlatma silindi', before);
  },
  reopenrem: a => {
    const r = S.reminders.find(x => x.id === a.dataset.id); r.done = false; r.doneAt = null;
    persist(); closeSheet(); render(); toast('Yeniden açıldı');
  },
  dopay: a => {
    const r = S.reminders.find(x => x.id === a.dataset.id), k = Rem.KINDS[r.kind];
    const amount = parseAmt($('#f-amt').value), date = $('#p-date').value || ymd(new Date()), book = $('#p-book').checked;
    if (Rem.isMoneyKind(r.kind) && !(amount > 0)) return amtError('Lütfen tutar yaz');
    if (book && !(amount > 0)) return amtError('Harcamalara eklemek için tutar yaz (ya da işareti kaldır)');
    const tl = r.asset && r.asset !== 'TRY' ? Rates.toTRY(amount, r.asset, sideOf(r)) : amount;
    if (book && tl == null) return toast('Kur bilgisi yok: önce Kurlar ekranından güncelle');
    const before = JSON.stringify(S);
    r.payments = [...(r.payments || []), { date, amount, due: r.due || null }];
    if (book) {
      const label = r.title + (r.person && !r.title.includes(r.person) ? ` (${r.person})` : '');
      if (r.kind === 'receivable') S.incomes.push({ id: uid(), date, amount: Math.round(tl * 100) / 100, name: label });
      else S.expenses.push({ id: uid(), date, amount: Math.round(tl * 100) / 100, cat: r.cat || k.cat || 'diger', note: label });
    }
    let msg;
    if (Rem.isMoneyKind(r.kind)) {
      if (Rem.remaining(r) <= 0.0001) { r.done = true; r.doneAt = date; msg = r.kind === 'debt' ? 'Borç kapandı 🎉' : 'Alacak tahsil edildi 🎉'; }
      else msg = `Kaydedildi. Kalan: ${r.asset && r.asset !== 'TRY' ? Rates.fmtQty(Rem.remaining(r), r.asset) : money(Rem.remaining(r))}`;
    } else if (r.repeat !== 'none' && r.due) { r.due = Rem.nextDue(r); msg = `Ödendi ✓ Sonraki: ${dayLabel(r.due)}`; }
    else { r.done = true; r.doneAt = date; msg = 'Tamamlandı ✓'; }
    persist(); closeSheet(); render(); undoable(msg + (book ? ' · bütçeye eklendi' : ''), before);
  },
  icsone: a => {
    const r = S.reminders.find(x => x.id === a.dataset.id);
    download(`hatirlatma-${r.title.replace(/[^\p{L}\d]+/gu, '-').toLowerCase()}.ics`, Rem.ics([r]), 'text/calendar');
    toast('Takvim dosyası indirildi: açınca takvimine eklenir');
  },
  icsall: () => { download('butcem-hatirlatmalar.ics', Rem.ics(S.reminders), 'text/calendar'); toast('Takvim dosyası indirildi: açınca takvimine eklenir'); },
  notifyperm: () => Notification.requestPermission().then(p => { render(); if (p === 'granted') { localStorage.removeItem('butcem.notified'); notifyDue(); toast('Bildirimler açıldı ✓'); } }),
  rrefresh: () => { ratesMsg = 'güncelleniyor…'; render(); maybeRefreshRates(true); },
  convswap: () => { conv.dir = conv.dir === 'toTRY' ? 'fromTRY' : 'toTRY'; render(); },
  goldcal: a => goldCalForm(a.dataset.c),
  gsave: () => {
    const key = $('#gm-key').value.replace(/[^A-Za-z0-9_.-]/g, '');
    if (!key) return toast('Önce API anahtarını yapıştır');
    Gemini.save(key, $('#gm-model').value); render(); toast('Kaydedildi. Şimdi "Bağlantıyı dene"ye bas.');
  },
  gtest: async a => {
    if ($('#gm-key').value.trim() && $('#gm-key').value.trim() !== Gemini.get().key) Gemini.save($('#gm-key').value, $('#gm-model').value);
    a.textContent = 'Deneniyor…'; a.disabled = true;
    try { const m = await Gemini.test(); toast(`✓ Gemini çalışıyor (${m})`); }
    catch (e) { toast('✗ ' + e.message); }
    finally { render(); }
  },
  gclear: () => { if (confirm('Gemini anahtarı silinsin mi?')) { Gemini.clear(); render(); toast('Anahtar silindi'); } },
  altamt: a => { const el = $('#f-amt'); el.value = el.dataset.prev = amtStr(+a.dataset.v); },
  rmreceipt: () => { formReceipt = null; receiptCard(false); },
  carryfrom: () => {
    if (!confirm(`Devir ${monthName(cur)} ayından başlatılsın mı? Önceki ayların kalanı artık devretmez (kayıtlar silinmez).`)) return;
    S.carryFrom = cur; persist(); render(); toast('Devir bu aydan başlatıldı');
  },
  carryall: () => { S.carryFrom = ''; persist(); render(); toast('Devir tüm geçmişten hesaplanıyor'); },
  savegoldcal: () => {
    const code = $('#g-code').value, g = Rates.get().gold[code];
    const sell = parseAmt($('#g-sell').value), buy = parseAmt($('#g-buy').value);
    if (!(sell > 0) && !(buy > 0)) return toast('Kuyumcunun en az bir fiyatını yaz');
    const entry = { date: ymd(new Date()) };
    if (sell > 0) entry.sell = sell / g.sell - 1;
    if (buy > 0) entry.buy = buy / g.buy - 1;
    const far = [entry.sell, entry.buy].filter(v => v != null && Math.abs(v) > 0.15);
    if (far.length && !confirm(`Girdiğin fiyat piyasadan %${Math.round(Math.abs(far[0]) * 100)} farklı. Doğru altını seçtiğinden emin misin?`)) return;
    S.goldCal[S.city] = { ...(S.goldCal[S.city] || {}), [code]: entry };
    persist(); closeSheet(); render(); toast(`${S.city} kuyumcu ayarı kaydedildi 🏪`);
  },
  cleargoldcal: a => {
    const code = a.dataset.c || $('#g-code')?.value, cal = S.goldCal[S.city];
    if (!cal) return;
    if (code === '*') { if (!confirm(`${S.city} için kuyumcu ayarları silinsin mi?`)) return; delete S.goldCal[S.city]; }
    else { delete cal[code]; if (!Object.keys(cal).length) delete S.goldCal[S.city]; }
    persist(); closeSheet(); render(); toast('Kuyumcu ayarı silindi');
  },
  citypick: () => cityForm(),
  citysel: a => setCity(a.dataset.c, $('.sheet')?.dataset.then),
  cityloc: a => {
    const then = $('.sheet')?.dataset.then;
    a.textContent = '📍 Konum alınıyor…'; a.disabled = true;
    Iller.fromLocation()
      .then(name => setCity(name, then))
      .catch(e => { a.textContent = '📍 Konumumdan bul'; a.disabled = false; toast(e.message + ' – listeden seçebilirsin'); });
  },
});

/* ---------- olay dinleyiciler ---------- */
document.addEventListener('click', e => {
  const a = e.target.closest('[data-a]');
  if (a && A[a.dataset.a]) { e.preventDefault(); A[a.dataset.a](a, e); }
});
// Fiş butonuna dokunulunca okuma motoru, kullanıcı fotoğraf çekerken arka planda hazırlansın
document.addEventListener('pointerdown', e => {
  if (e.target.closest('.scan-btn, #fab-scan') && !Gemini.has()) Receipt.warm();
});
document.addEventListener('keydown', e => {
  if (e.key === 'Escape') closeSheet();
  if (e.key === 'Enter' && e.target.closest('.sheet') && e.target.tagName === 'INPUT') {
    $('.sheet [data-a="save"], .sheet [data-a="saverec"], .sheet [data-a="saverem"], .sheet [data-a="dopay"], .sheet [data-a="savegoldcal"]')?.click();
  }
});
document.addEventListener('input', e => {
  const t = e.target;
  if (t.id === 'q') { filter.q = t.value; $('#list').innerHTML = txList(); }
  if (t.classList.contains('money')) formatMoneyInput(t, e);
  if (t.id === 'f-amt') { $('.sheet .amt')?.classList.remove('err'); const er = $('#f-err'); if (er) er.textContent = ''; remTL(); payTL(); instHint(); }
  if (t.id === 'c-amt') { conv.amt = parseAmt(t.value); $('#c-out').innerHTML = convOut(); }
  if (t.id === 'g-sell' || t.id === 'g-buy') goldCalDiff();
  if (t.id === 'city-q') $('#city-list').innerHTML = cityButtons(t.value);
});
document.addEventListener('change', e => {
  const t = e.target;
  if ((t.id === 'f-scan' || t.id === 'f-gal') && t.files[0]) { scanReceipt(t.files[0]); t.value = ''; }
  else if (t.id === 'r-asset') remTL();
  else if (t.id === 'f-inst' || t.id === 'f-date') instHint();
  else if (t.id === 'g-code') goldCalFill();
  else if (t.id === 'c-asset') { conv.asset = t.value; $('#c-unit').textContent = conv.dir === 'toTRY' ? Rates.ASSET[conv.asset].short : '₺'; $('#c-out').innerHTML = convOut(); }
  else if (t.id === 'fcat') { filter.cat = t.value; $('#list').innerHTML = txList(); }
  else if (t.dataset.limit) {
    const v = parseAmt(t.value);
    if (v > 0) S.limits[t.dataset.limit] = v; else delete S.limits[t.dataset.limit];
    persist(); render(); toast('Limit kaydedildi');
  } else if ('carry' in t.dataset) {
    S.carryOff = !t.checked; persist(); render(); toast(t.checked ? 'Kalan bütçe sonraki aya aktarılacak ↪️' : 'Ay sonu devri kapatıldı');
  } else if ('goal' in t.dataset) {
    S.goal = parseAmt(t.value); persist(); render(); toast('Hedef kaydedildi');
  } else if (t.id === 'file' && t.files[0]) {
    t.files[0].text().then(txt => {
      const d = JSON.parse(txt);
      if (!Array.isArray(d.expenses) || !Array.isArray(d.incomes)) throw 0;
      if (!confirm('Mevcut verilerin yedektekilerle değiştirilecek. Devam edilsin mi?')) return;
      const before = JSON.stringify(S);
      S = Object.assign(DEFAULT(), d); persist(); applyTheme(); render(); undoable('Yedek yüklendi ✓', before);
    }).catch(() => toast('Geçersiz yedek dosyası')).finally(() => { t.value = ''; });
  }
});
// Gün/ay değiştiğinde (sayfa açık kalırsa) ekranı yenile; bu ayı gösteriyorsan yeni aya geç
let seenMonth = nowM();
document.addEventListener('visibilitychange', () => {
  autoBackup(); // sekme kapanırken / arka plana geçerken son hâli yedekle; dönünce günün geri yükleme noktası
  if (document.hidden) return;
  if (nowM() !== seenMonth) { if (cur === seenMonth) cur = nowM(); seenMonth = nowM(); }
  if (!$('.sheet-wrap')) render();
});

applyTheme();
render();
notifyDue();
autoBackup().then(() => { if (bk.dir && !$('.sheet-wrap')) render(); });
