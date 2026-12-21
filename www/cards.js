'use strict';
/* ===== Kredi kartı dönemi ve taksit hesapları (Android'deki data/Cards.kt ile aynı) =====
   Kart: { id, name, cut (hesap kesim günü 1-31), due (son ödeme günü 1-31) }
   Harcama kartla yapıldıysa: expense.card = kart id. Taksitliyse her taksit ayrı bir harcamadır:
   expense.inst = { id (grup), no (kaçıncı), of (kaç taksit), total (toplam tutar) }
   Ekstre dönemi: bir önceki kesimin ertesi günü … bu ayın kesim günü. Son ödeme günü kesimden önceyse ertesi ay. */
const Cards = (() => {
  const p2 = x => String(x).padStart(2, '0');
  const dim = (y, m) => new Date(y, m, 0).getDate();               // m: 1-12
  const norm = (y, m) => { const t = y * 12 + (m - 1); return [Math.floor(t / 12), (t % 12 + 12) % 12 + 1]; };
  const fmt = (y, m, d) => `${y}-${p2(m)}-${p2(d)}`;
  const parts = s => s.split('-').map(Number);
  const addDay = (s, n) => { const [y, m, d] = parts(s); const t = new Date(y, m - 1, d + n); return fmt(t.getFullYear(), t.getMonth() + 1, t.getDate()); };

  /** y/m ayındaki hesap kesim tarihi (31'i olmayan ayda son gün) */
  const cutDate = (c, y, m) => { [y, m] = norm(y, m); return fmt(y, m, Math.min(c.cut, dim(y, m))); };
  /** y/m ayında kesilen ekstrenin son ödeme tarihi */
  const dueDate = (c, y, m) => { [y, m] = norm(y, m + (c.due > c.cut ? 0 : 1)); return fmt(y, m, Math.min(c.due, dim(y, m))); };
  /** y/m ayında kesilen ekstrenin dönemi */
  const period = (c, y, m) => { [y, m] = norm(y, m); return { y, m, start: addDay(cutDate(c, y, m - 1), 1), end: cutDate(c, y, m), due: dueDate(c, y, m) }; };
  /** Tarihin düştüğü ekstre dönemi */
  const periodAt = (c, s) => { const [y, m] = parts(s); return s <= cutDate(c, y, m) ? period(c, y, m) : period(c, y, m + 1); };

  const round2 = v => Math.round(v * 100) / 100;
  const total = (c, expenses, a, b) => round2(expenses.filter(e => e.card === c.id && e.date >= a && e.date <= b).reduce((t, e) => t + e.amount, 0));

  /** Kartın durumu: kesilmiş son ekstre, devam eden dönem, sonraki dönemlere kalan taksitler */
  function status(c, expenses, today) {
    const cur = periodAt(c, today), last = period(c, cur.y, cur.m - 1);
    const later = expenses.filter(e => e.card === c.id && e.date > cur.end);
    return {
      last: { ...last, amount: total(c, expenses, last.start, last.end) },
      cur: { ...cur, amount: total(c, expenses, cur.start, cur.end) },
      future: round2(later.reduce((t, e) => t + e.amount, 0)),
      futureCount: new Set(later.map(e => e.inst?.id || e.id)).size,
    };
  }
  /** Son ödeme tarihi verilen ekstre (hatırlatmada ödenecek tutar için) */
  function statementByDue(c, due, expenses) {
    const [y, m] = parts(due);
    for (const k of [0, -1, -2]) {
      const p = period(c, y, m + k);
      if (p.due === due) return { ...p, amount: total(c, expenses, p.start, p.end) };
    }
    return null;
  }
  /** Bugünden sonraki ilk son ödeme tarihi (kesilmiş ekstre henüz ödenmediyse onun tarihi) */
  const nextDue = (c, today) => { const cur = periodAt(c, today), last = period(c, cur.y, cur.m - 1); return last.due >= today ? last.due : cur.due; };

  /** Toplamı n taksite böler; kuruş farkı son taksite eklenir */
  function split(totalAmount, n) {
    const each = Math.floor(totalAmount / n * 100) / 100;
    const a = Array(n).fill(each);
    a[n - 1] = round2(totalAmount - each * (n - 1));
    return a;
  }
  /** Tarihe k ay ekler (ayın 31'i kısa ayda son güne çekilir) */
  const addMonths = (s, k) => { const [y, m, d] = parts(s); const [Y, M] = norm(y, m + k); return fmt(Y, M, Math.min(d, dim(Y, M))); };

  return { cutDate, dueDate, period, periodAt, status, statementByDue, nextDue, split, addMonths };
})();
if (typeof module !== 'undefined') module.exports = Cards;
