'use strict';
/* ===== Döviz ve altın kurları =====
   Döviz: TCMB (Merkez Bankası) günlük gösterge kurları. Tarayıcılar TCMB'ye doğrudan bağlanamadığı için (CORS)
   önce yerel sunucunun /tcmb.xml adresi denenir (node sunucu.js), olmazsa Truncgil Finans kullanılır.
   Altın: TCMB altın fiyatı yayınlamaz; Kapalıçarşı fiyatları Truncgil Finans'tan alınır.
   Son alınan kurlar tarayıcıda saklanır, internet yokken onlar gösterilir. */
const Rates = (() => {
  const KEY = 'butcem.rates';
  const TCMB = 'https://www.tcmb.gov.tr/kurlar/today.xml';
  const TRUNCGIL = 'https://finans.truncgil.com/v4/today.json';
  const MAX_AGE = 60 * 60 * 1000; // 1 saat

  /** Borç/alacakta kullanılabilen varlıklar. src: Truncgil'deki adı */
  const ASSETS = [
    { code: 'TRY', name: 'Türk Lirası', short: '₺', kind: 'tl' },
    { code: 'USD', name: 'ABD Doları', short: '$', kind: 'fx' },
    { code: 'EUR', name: 'Euro', short: '€', kind: 'fx' },
    { code: 'GBP', name: 'İngiliz Sterlini', short: '£', kind: 'fx' },
    { code: 'CHF', name: 'İsviçre Frangı', short: 'CHF', kind: 'fx' },
    { code: 'GA', name: 'Gram altın (24 ayar)', short: 'gr altın', kind: 'gold', src: 'GRA' },
    { code: 'G22', name: '22 ayar bilezik (gram)', short: 'gr 22 ayar', kind: 'gold', src: 'YIA' },
    { code: 'CEYREK', name: 'Çeyrek altın', short: 'çeyrek', kind: 'gold', src: 'CEYREKALTIN' },
    { code: 'YARIM', name: 'Yarım altın', short: 'yarım', kind: 'gold', src: 'YARIMALTIN' },
    { code: 'TAM', name: 'Tam altın', short: 'tam altın', kind: 'gold', src: 'TAMALTIN' },
    { code: 'CUMHURIYET', name: 'Cumhuriyet altını', short: 'Cumhuriyet', kind: 'gold', src: 'CUMHURIYETALTINI' },
    { code: 'GUMUS', name: 'Gümüş (gram)', short: 'gr gümüş', kind: 'gold', src: 'GUMUS' },
  ];
  const ASSET = Object.fromEntries(ASSETS.map(a => [a.code, a]));
  const FX_NAMES = {
    USD: 'ABD Doları', EUR: 'Euro', GBP: 'İngiliz Sterlini', CHF: 'İsviçre Frangı', JPY: 'Japon Yeni', SAR: 'Suudi Riyali',
    AUD: 'Avustralya Doları', CAD: 'Kanada Doları', SEK: 'İsveç Kronu', NOK: 'Norveç Kronu', DKK: 'Danimarka Kronu',
    KWD: 'Kuveyt Dinarı', RUB: 'Rus Rublesi', CNY: 'Çin Yuanı', AZN: 'Azerbaycan Manatı', RON: 'Rumen Leyi',
    BGN: 'Bulgar Levası', IRR: 'İran Riyali', PKR: 'Pakistan Rupisi', QAR: 'Katar Riyali', KRW: 'Güney Kore Wonu',
    AED: 'BAE Dirhemi', KZT: 'Kazak Tengesi', XDR: 'Özel Çekme Hakkı',
  };

  /** Kuyumcu ayarında birlikte ayarlanan gruplar: çeyreği ayarlarsan yarım/tam/Cumhuriyet de aynı oranla ayarlanır */
  const GROUP = { CEYREK: 'ziynet', YARIM: 'ziynet', TAM: 'ziynet', CUMHURIYET: 'ziynet', GA: 'gram', G22: 'gram', HAS: 'gram', GUMUS: 'gumus' };
  /** İçindeki saf altın (gram): ziynetler 22 ayar (0,916) */
  const PURE_GR = { GA: 0.995, G22: 0.916, CEYREK: 1.75 * 0.916, YARIM: 3.5 * 0.916, TAM: 7 * 0.916, CUMHURIYET: 7.216 * 0.916 };
  const WEIGHT = { CEYREK: '1,75 gr · 22 ayar', YARIM: '3,50 gr · 22 ayar', TAM: '7,00 gr · 22 ayar', CUMHURIYET: '7,22 gr · 22 ayar', GA: '1 gr · 24 ayar', G22: '1 gr · 22 ayar' };

  let data = (() => { try { return JSON.parse(localStorage.getItem(KEY)); } catch { return null; } })();
  let lastAttempt = 0;
  let cal = {}; // { CEYREK: { buy: -0.01, sell: 0.012, date } } – piyasaya göre oran

  const num = v => typeof v === 'number' ? v : parseFloat(String(v ?? '').replace(/\./g, '').replace(',', '.'));
  const fetchT = (url, ms = 10000) => {
    const c = new AbortController(); const t = setTimeout(() => c.abort(), ms);
    return fetch(url, { signal: c.signal, cache: 'no-store' }).finally(() => clearTimeout(t));
  };

  function parseTcmb(text) {
    const doc = new DOMParser().parseFromString(text, 'application/xml');
    const root = doc.querySelector('Tarih_Date');
    if (!root) throw new Error('TCMB biçimi tanınmadı');
    const fx = {};
    doc.querySelectorAll('Currency').forEach(c => {
      const code = c.getAttribute('CurrencyCode') || c.getAttribute('Kod');
      const unit = num(c.querySelector('Unit')?.textContent) || 1;
      const val = tag => { const v = parseFloat(c.querySelector(tag)?.textContent || ''); return v > 0 ? v / unit : null; };
      const buy = val('ForexBuying'), sell = val('ForexSelling');
      if (code && buy && sell) fx[code] = { name: FX_NAMES[code] || c.querySelector('Isim')?.textContent || code, buy, sell };
    });
    if (!fx.USD) throw new Error('TCMB kuru boş');
    return { fx, fxDate: root.getAttribute('Tarih'), fxSource: 'TCMB' };
  }

  function parseTruncgil(j) {
    const gold = {}, fx = {};
    [...ASSETS.filter(a => a.src).map(a => [a.code, a.src]), ['HAS', 'HAS']].forEach(([code, src]) => {
      const v = j[src]; if (!v) return;
      const buy = num(v.Buying), sell = num(v.Selling);
      if (sell > 0) gold[code] = { buy: buy > 0 ? buy : sell, sell, change: num(v.Change) };
    });
    Object.entries(j).forEach(([k, v]) => {
      if (!v || v.Type !== 'Currency') return;
      const buy = num(v.Buying), sell = num(v.Selling);
      if (buy > 0 && sell > 0) fx[k] = { name: FX_NAMES[k] || k, buy, sell, change: num(v.Change) };
    });
    return { gold, goldDate: j.Update_Date, fxAlt: fx };
  }

  /** Kurları internetten yeniler. Bir kaynak çalışmazsa diğerinin eski verisi korunur. */
  async function refresh() {
    lastAttempt = Date.now();
    const out = {}, errors = [];
    let tg = null;
    try {
      tg = parseTruncgil(await (await fetchT(TRUNCGIL)).json());
      if (Object.keys(tg.gold).length) Object.assign(out, { gold: tg.gold, goldDate: tg.goldDate });
    } catch { errors.push('altın'); }
    for (const url of ['tcmb.xml', TCMB]) {
      try {
        const r = await fetchT(url, 6000);
        if (!r.ok) continue;
        Object.assign(out, parseTcmb(await r.text()));
        break;
      } catch { /* sıradaki kaynağı dene */ }
    }
    if (!out.fx && tg && tg.fxAlt.USD) Object.assign(out, { fx: tg.fxAlt, fxDate: tg.goldDate, fxSource: 'Truncgil' });
    if (!out.fx) errors.push('döviz');
    if (!out.fx && !out.gold) throw new Error('Kurlar alınamadı');
    data = { ...(data || {}), ...out, fetchedAt: Date.now() };
    localStorage.setItem(KEY, JSON.stringify(data));
    return { data, errors };
  }

  const get = () => data;
  const isStale = () => !data || Date.now() - (data.fetchedAt || 0) > MAX_AGE;
  /** Son denemeden beri 1 dakika geçtiyse ve veri eskiyse yenilenmeli */
  const shouldRefresh = () => isStale() && Date.now() - lastAttempt > 60 * 1000;

  const isGold = code => code === 'HAS' || ASSET[code]?.kind === 'gold';
  /** Piyasa (Kapalıçarşı / TCMB) fiyatı, kuyumcu ayarı uygulanmamış */
  function marketPrice(code, side = 'sell') {
    if (!code || code === 'TRY') return 1;
    const r = isGold(code) ? data?.gold?.[code] : data?.fx?.[code];
    return r ? r[side] : null;
  }
  const setCalibration = c => { cal = c || {}; };
  /** Kuyumcu farkı (oran): önce altının kendi ayarı, yoksa aynı gruptaki ayarların ortalaması */
  function offset(code, side) {
    const own = cal[code]?.[side];
    if (own != null) return own;
    const g = GROUP[code]; if (!g) return null;
    const vals = Object.entries(cal).filter(([k, v]) => GROUP[k] === g && v[side] != null).map(([, v]) => v[side]);
    return vals.length ? vals.reduce((s, x) => s + x, 0) / vals.length : null;
  }
  const isCalibrated = code => isGold(code) && (offset(code, 'buy') != null || offset(code, 'sell') != null);
  /** 1 birim varlığın TL değeri (altında kuyumcu ayarı varsa ona göre). side: 'buy' (alış: bozdurursan) | 'sell' (satış: alırsan) */
  function price(code, side = 'sell') {
    const p = marketPrice(code, side);
    if (p == null || !isGold(code)) return p;
    const o = offset(code, side);
    return o == null ? p : p * (1 + o);
  }
  /** İçindeki saf altının değeri (işçiliksiz), has altın satış fiyatıyla */
  const pureValue = code => PURE_GR[code] && data?.gold?.HAS ? PURE_GR[code] * data.gold.HAS.sell : null;
  const toTRY = (amount, code, side) => { const p = price(code, side); return p == null ? null : amount * p; };

  const nf0 = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 0 });
  const nf2 = new Intl.NumberFormat('tr-TR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  /** Miktarı birimiyle yazar: "500 $", "3 çeyrek", "12,50 gr altın", "845,60 ₺" */
  function fmtQty(amount, code) {
    const a = ASSET[code] || ASSET.TRY, v = Math.round((amount || 0) * 100) / 100;
    return `${(Number.isInteger(v) ? nf0 : nf2).format(v)} ${a.short}`;
  }

  return { ASSETS, ASSET, PURE_GR, WEIGHT, get, refresh, isStale, shouldRefresh, price, marketPrice, toTRY, fmtQty,
    setCalibration, offset, isCalibrated, pureValue };
})();
