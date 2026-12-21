'use strict';
/* ===== Hatırlatmalar: fatura, kart/kredi, borç, alacak, diğer =====
   Bir hatırlatma: { id, kind, title, person, amount, asset, due, repeat, anchor, before, cat, note, payments[], done, doneAt }
   - Fatura/kart/diğer: "Ödendi" deyince harcamalara eklenebilir; tekrarlıysa son tarih bir sonraki döneme kayar.
   - Borç/alacak: TL, döviz veya altın olabilir; parça parça ödenebilir, kalan otomatik hesaplanır. */
const Rem = (() => {
  const KINDS = {
    bill: { n: 'Fatura', e: '🧾', cat: 'fatura', pay: 'Ödendi', hint: 'Elektrik, su, doğalgaz, internet, telefon faturaları' },
    card: { n: 'Kart / Kredi', e: '💳', cat: 'borc', pay: 'Ödendi', hint: 'Kredi kartı son ödeme tarihi, kredi taksiti' },
    debt: { n: 'Borcum', e: '🔴', cat: 'borc', pay: 'Öde', hint: 'Birine olan borcun: TL, döviz veya altın' },
    receivable: { n: 'Alacağım', e: '🟢', cat: null, pay: 'Tahsil et', hint: 'Birinden alacağın: TL, döviz veya altın' },
    other: { n: 'Diğer', e: '📅', cat: 'diger', pay: 'Tamam', hint: 'Kira, aidat, vergi, sigorta, muayene, abonelik…' },
  };
  const TEMPLATES = [
    ['bill', 'Elektrik faturası'], ['bill', 'Su faturası'], ['bill', 'Doğalgaz faturası'], ['bill', 'İnternet faturası'],
    ['bill', 'Telefon faturası'], ['card', 'Kredi kartı son ödeme'], ['card', 'Kredi taksiti'], ['other', 'Kira'],
    ['other', 'Aidat'], ['other', 'MTV (araç vergisi)'], ['other', 'Kasko / sigorta'], ['other', 'Araç muayenesi'],
    ['other', 'Emlak vergisi'], ['other', 'Abonelik (Netflix, Spotify…)'],
  ];
  const REPEATS = { none: 'Tekrarlamaz', weekly: 'Her hafta', monthly: 'Her ay', yearly: 'Her yıl' };
  const BEFORE = { 0: 'Son gün', 1: '1 gün önce', 3: '3 gün önce', 7: '1 hafta önce' };

  const p2 = x => String(x).padStart(2, '0');
  const round2 = v => Math.round(v * 100) / 100;
  const parseD = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  const fmtD = d => `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
  const todayD = () => { const t = new Date(); return new Date(t.getFullYear(), t.getMonth(), t.getDate()); };

  const isMoneyKind = k => k === 'debt' || k === 'receivable';
  const paid = r => (r.payments || []).reduce((s, p) => s + p.amount, 0);
  /** Borç/alacakta kalan miktar; faturada beklenen tutar */
  const remaining = r => isMoneyKind(r.kind) ? Math.max(0, round2((r.amount || 0) - paid(r))) : (r.amount || 0);
  const daysLeft = r => r.due ? Math.round((parseD(r.due) - todayD()) / 864e5) : null;

  /** overdue (gecikmiş) | today | soon (7 gün içinde) | later | open (tarihsiz) | done */
  function status(r) {
    if (r.done) return 'done';
    const d = daysLeft(r);
    if (d == null) return 'open';
    if (d < 0) return 'overdue';
    if (d === 0) return 'today';
    return d <= 7 ? 'soon' : 'later';
  }
  /** Bugün bildirim/uyarı gösterilmeli mi? (gecikmiş ya da "kaç gün önce" süresine girmiş) */
  const isDueForAlert = r => !r.done && r.due != null && r.due !== '' && daysLeft(r) <= (r.before ?? 3);

  /** Tekrarlayan hatırlatmanın bir sonraki son tarihi (ayın 31'i gibi günler kısa aylarda son güne çekilir) */
  function nextDue(r) {
    const d = parseD(r.due);
    if (r.repeat === 'weekly') { d.setDate(d.getDate() + 7); return fmtD(d); }
    if (r.repeat === 'monthly' || r.repeat === 'yearly') {
      const day = r.anchor || d.getDate();
      const y = d.getFullYear() + (r.repeat === 'yearly' ? 1 : 0);
      const m = d.getMonth() + (r.repeat === 'monthly' ? 1 : 0);
      const dim = new Date(y, m + 1, 0).getDate();
      return fmtD(new Date(y, m, Math.min(day, dim)));
    }
    return r.due;
  }

  const longDate = s => parseD(s).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', year: 'numeric' });
  function dueLabel(r) {
    if (r.done) return r.doneAt ? 'Tamamlandı · ' + longDate(r.doneAt) : 'Tamamlandı';
    const d = daysLeft(r);
    if (d == null) return 'Son tarih yok';
    if (d < 0) return `${-d} gün gecikti`;
    if (d === 0) return 'Bugün son gün';
    if (d === 1) return 'Yarın son gün';
    return `${d} gün kaldı · ${parseD(r.due).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long' })}`;
  }
  function repeatLabel(r) {
    if (!r.due || r.repeat === 'none') return '';
    const d = parseD(r.due);
    if (r.repeat === 'weekly') return 'Her ' + d.toLocaleDateString('tr-TR', { weekday: 'long' });
    if (r.repeat === 'monthly') return `Her ayın ${r.anchor || d.getDate()}. günü`;
    return 'Her yıl ' + d.toLocaleDateString('tr-TR', { day: 'numeric', month: 'long' });
  }

  /** Takvim dosyası (.ics): Google Takvim / telefon takvimi zamanında uyarır */
  function ics(list) {
    const esc = s => String(s || '').replace(/[\\;,]/g, m => '\\' + m).replace(/\n/g, '\\n');
    const stamp = new Date().toISOString().replace(/[-:]/g, '').replace(/\.\d+/, '');
    const out = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Butcem//Hatirlatmalar//TR', 'CALSCALE:GREGORIAN'];
    list.filter(r => r.due && !r.done).forEach(r => {
      const rule = { weekly: 'FREQ=WEEKLY', monthly: 'FREQ=MONTHLY', yearly: 'FREQ=YEARLY' }[r.repeat];
      const amount = r.amount ? ' – ' + Rates.fmtQty(remaining(r), r.asset) : '';
      out.push('BEGIN:VEVENT', `UID:${r.id}@butcem`, `DTSTAMP:${stamp}`, `DTSTART:${r.due.replace(/-/g, '')}T090000`, 'DURATION:PT30M',
        `SUMMARY:${esc(KINDS[r.kind].e + ' ' + r.title + amount)}`);
      const desc = [r.person, r.note].filter(Boolean).join(' · ');
      if (desc) out.push(`DESCRIPTION:${esc(desc)}`);
      if (rule) out.push(`RRULE:${rule}`);
      out.push('BEGIN:VALARM', 'ACTION:DISPLAY', `DESCRIPTION:${esc(r.title)}`, 'TRIGGER:PT0M', 'END:VALARM');
      if (r.before > 0) out.push('BEGIN:VALARM', 'ACTION:DISPLAY', `DESCRIPTION:${esc(r.title)}`, `TRIGGER:-P${r.before}D`, 'END:VALARM');
      out.push('END:VEVENT');
    });
    out.push('END:VCALENDAR');
    return out.join('\r\n');
  }

  return { KINDS, TEMPLATES, REPEATS, BEFORE, isMoneyKind, paid, remaining, daysLeft, status, isDueForAlert, nextDue, dueLabel, repeatLabel, ics };
})();
