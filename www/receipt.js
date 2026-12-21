'use strict';
/* ===== Fiş okuma =====
   Fotoğraftaki yazı tarayıcının içinde okunur (Tesseract.js). Fotoğraf hiçbir sunucuya gönderilmez;
   sadece ilk kullanımda okuma motoru ve Türkçe dil dosyası internetten indirilir, sonra önbellekte kalır.
   Çözümleme mantığı Android'deki ReceiptParser.kt ile aynıdır. */
const Receipt = (() => {
  const TESS_URL = 'https://cdn.jsdelivr.net/npm/tesseract.js@5.1.1/dist/tesseract.min.js';
  let workerPromise = null, progressCb = null;

  const AMOUNT = /\*?\s?(\d{1,3}(?:\.\d{3})+|\d+)\s?[,.]\s?(\d{2})(?!\d)/g;
  const DATE = /(\d{1,2})\s?[./-]\s?(\d{1,2})\s?[./-]\s?(\d{4}|\d{2})(?!\d)/g;
  /* Toplam/ödeme satırları için hoşgörülü tutar: "1. 781,98", "1 781,98", "1,781,98", "l.781,98" -> 1781.98 */
  const LOOSE = /(?<![\p{L}\d])((?:[1-9lI|][\dlIOo|]{0,2}(?:\s{0,2}[.,']?\s{0,2}[\dOo]{3})*)|0)\s?[,.]\s?(\d{2})(?!\d)/gu;
  /* "TUTAR" ve okuma hataları: TUTAH, TUTAB, TVTAR, TUT4R */
  const TUTAR = 'T[UV]T[A4][RHB]';
  /* "KDV" ve okuma hataları: KDY, KDU, KOV, K.D.V. */
  const KDV = '(?:K\\.?\\s?D\\.?\\s?[VYU]|K\\.?\\s?[O0]\\.?\\s?V)';
  const KDV_INCLUDED = new RegExp(KDV + "\\.?\\s*['’`]?\\s*(DAHIL|LI\\b)");
  const KDV_WORD = new RegExp('(^|[^A-Z])' + KDV + '(?![A-KM-Z])|T[O0]P\\s*' + KDV);
  /* KDV satırı (KDV tutarı, TOPKDV, KDV hariç…). "KDV DAHİL" toplamdır, KDV satırı sayılmaz */
  const isKdvRow = s => KDV_WORD.test(s) && !KDV_INCLUDED.test(s);
  const CARD = /KART|KREDI|BANKA|VISA|MASTER|BONUS|MAXIMUM|WORLD|AXESS|TEMASSIZ|POS\b/;
  const CASH = /NAKIT/;
  const CHANGE = /PARA\s*UST|USTU/;
  /* Toplam olamayacak satırlar: indirim, puan, kazanç, para üstü, iade */
  const EXCL = /INDIRIM|ISKONTO|USTU|KAZAN|PUAN|MONEY|IADE/;
  const DISCOUNT = /INDIRIM|ISKONTO|KAMPANYA/;
  const notTotal = s => isKdvRow(s) || EXCL.test(s) || CASH.test(s);
  const TOP = /T[O0]P/;
  const HEADER_NOISE = /TARIH|SAAT|FIS|VKN|V\.D|VERGI|TEL|ADRES|MAH\b|MAH\.|CAD|SOK\.|NO:|TCKN|MERSIS|HOSGELDINIZ|BELGE|KASA|ARSIV|FATURA|WWW|\.COM/;
  const ITEM_NOISE = new RegExp('T[O0]PLAM|(^|[^A-Z])T[O0]P([^A-Z]|$)|ARA\\s*T[O0]P|NAKIT|KREDI\\s*KART|BANKA\\s*KART|FIS\\s*N|TARIH|SAAT|KASIYER|ODEME|PARA\\s*UST|' + TUTAR + '|KAZAN|PUAN');
  /* Toplam satırı öncelikleri */
  const P1 = new RegExp('ARA\\s*(T[O0]P|' + TUTAR + ')|MAL\\s*HIZMET');
  const P4 = new RegExp('GENEL\\s*T[O0]P|[O0]DENECEK|T[O0]PLAM\\s*' + TUTAR + '|' + KDV + "\\.?\\s*['’`]?\\s*(DAHIL|LI\\b)");
  const P3 = /T[O0]P[L1I]A[MN]/;
  const P2 = new RegExp('(^|[^A-Z])T[O0]P([^A-Z]|$)|' + TUTAR);
  const COMPANY = new Set(['AS', 'A.S', 'LTD', 'STI', 'TIC', 'SAN', 'VE', 'TICARET', 'SANAYI', 'LIMITED', 'SIRKETI', 'ANONIM', 'MAGAZACILIK', 'PAZARLAMA']);
  const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const BRANDS = [
    ['MIGROS', 'Migros', 'market'], ['A101', 'A101', 'market'], ['BIM', 'BİM', 'market'], ['SOK', 'Şok', 'market'],
    ['CARREFOURSA', 'CarrefourSA', 'market'], ['CARREFOUR', 'CarrefourSA', 'market'], ['MACROCENTER', 'Macrocenter', 'market'], ['METRO', 'Metro', 'market'],
    ['HAKMAR', 'Hakmar', 'market'], ['FILE', 'File', 'market'], ['TARIM KREDI', 'Tarım Kredi', 'market'], ['BIZIM TOPTAN', 'Bizim Toptan', 'market'],
    ['SHELL', 'Shell', 'ulasim'], ['OPET', 'Opet', 'ulasim'], ['PETROL OFISI', 'Petrol Ofisi', 'ulasim'], ['BP', 'BP', 'ulasim'], ['AYTEMIZ', 'Aytemiz', 'ulasim'],
    ['STARBUCKS', 'Starbucks', 'yemek'], ['BURGER KING', 'Burger King', 'yemek'], ['MCDONALD', "McDonald's", 'yemek'],
    ['DOMINO', "Domino's", 'yemek'], ['SIMIT SARAYI', 'Simit Sarayı', 'yemek'],
    ['LC WAIKIKI', 'LC Waikiki', 'giyim'], ['DEFACTO', 'DeFacto', 'giyim'], ['KOTON', 'Koton', 'giyim'], ['BOYNER', 'Boyner', 'giyim'], ['FLO', 'Flo', 'giyim'],
    ['D&R', 'D&R', 'egitim'], ['TOYZZ', 'Toyzz Shop', 'cocuk'],
    ['GRATIS', 'Gratis', 'diger'], ['WATSONS', 'Watsons', 'diger'], ['TEKNOSA', 'Teknosa', 'diger'],
  ].map(([k, name, cat]) => ({ re: new RegExp('(^|[^A-Z0-9])' + esc(k) + '([^A-Z0-9]|$)'), name, cat }));
  const CAT_WORDS = [ // sıra önemli: akaryakıt "MARKET"ten önce
    ['ulasim', /AKARYAKIT|MOTORIN|BENZIN|LPG|OTOPARK|TAKSI|PETROL/],
    ['saglik', /ECZANE|ECZA DEPO|HASTANE|KLINIK|OPTIK/],
    ['yemek', /RESTORAN|RESTAURANT|CAFE|KAFE|KAHVE|BURGER|PIZZA|DONER|KEBAP|LOKANTA|PASTANE|FIRIN|SIMIT|BAKLAVA/],
    ['fatura', /ELEKTRIK|DOGALGAZ|DOGAL GAZ|IGDAS|ENERJISA|SU IDARESI|ISKI|ASKI|TURKCELL|VODAFONE|TELEKOM|SUPERONLINE|INTERNET/],
    ['giyim', /GIYIM|TEKSTIL|AYAKKABI|KONFEKSIYON/],
    ['egitim', /KIRTASIYE|KITAP|YAYIN/],
    ['eglence', /SINEMA|CINEMA|BILET|TIYATRO/],
    ['cocuk', /OYUNCAK|BEBE/],
    ['market', /MARKET|GIDA|BAKKAL|MANAV|KASAP|SARKUTERI/],
  ];

  const p2 = x => String(x).padStart(2, '0');
  const norm = s => s.toLocaleUpperCase('tr').replace(/İ/g, 'I').replace(/Ş/g, 'S').replace(/Ğ/g, 'G')
    .replace(/Ü/g, 'U').replace(/Ö/g, 'O').replace(/Ç/g, 'C');
  const titleWord = w => { const l = w.toLocaleLowerCase('tr'); return l.charAt(0).toLocaleUpperCase('tr') + l.slice(1); };
  const letters = s => (s.match(/\p{L}/gu) || []).length;

  /** Satırdaki para tutarları (tarihler hariç): "*1.234,56" -> 1234.56 */
  const amounts = text => [...text.replace(DATE, ' ').matchAll(AMOUNT)]
    .map(m => parseFloat(m[1].replace(/\./g, '') + '.' + m[2])).filter(v => v > 0 && v < 1e6);
  const looseAmounts = text => [...text.replace(DATE, ' ').matchAll(LOOSE)]
    .map(m => parseFloat(m[1].replace(/[lI|]/g, '1').replace(/[Oo]/g, '0').replace(/\D/g, '') + '.' + m[2]))
    .filter(v => v > 0 && v < 1e6);
  const round2 = v => Math.round(v * 100) / 100;
  const cents = v => Math.round(v * 100);
  /** Okuma baştaki rakam(lar)ı düşürmüş mü? 781,98 ile 1.781,98: sonu aynı, başı eksik. (kuruş cinsinden) */
  const droppedLeadingDigits = (a, b) => a >= 1000 && b > a && String(b).endsWith(String(a));

  function totalPriority(s) {
    if (P1.test(s)) return 1;
    if (P4.test(s)) return 4;
    if (P3.test(s)) return 3;
    if (P2.test(s)) return 2;
    return 0;
  }

  /** Aynı yükseklikteki parçaları soldan sağa birleştirip satır listesi yapar. */
  function groupRows(lines) {
    const ls = lines.filter(l => l.text && l.text.trim())
      .map(l => ({ ...l, cy: (l.top + l.bottom) / 2, h: Math.max(1, l.bottom - l.top) }))
      .sort((a, b) => a.cy - b.cy);
    const rows = [];
    for (const l of ls) {
      const r = rows[rows.length - 1];
      if (r && Math.abs(l.cy - r.cy) < Math.max(l.h, r.h) * 0.6) {
        r.items.push(l); r.cy = (r.cy * (r.items.length - 1) + l.cy) / r.items.length; r.h = Math.max(r.h, l.h);
      } else rows.push({ cy: l.cy, h: l.h, items: [l] });
    }
    return rows.map(r => r.items.sort((a, b) => a.left - b.left).map(i => i.text.trim()).join('  '));
  }

  function cleanMerchant(s) {
    const words = s.split(/\s+/).filter(w => w && !COMPANY.has(norm(w).replace(/^[.,]+|[.,]+$/g, '')));
    const r = words.slice(0, 3).map(titleWord).join(' ').replace(/^[ .,-]+|[ .,-]+$/g, '');
    return letters(r) >= 3 ? r.slice(0, 30) : null;
  }

  /** Satırdan ürün adı: fiyat, KDV oranı (%1, $1, S1), adet/miktar, barkod atılır */
  function cleanItem(row, maxWords = 6, maxLen = 40) {
    const s = row.replace(DATE, ' ').replace(AMOUNT, ' ').replace(/[%$&]\s?\d+/g, ' ').replace(/(^|\s)S\d{1,2}(?=\s|$)/g, ' ').replace(/\*/g, ' ')
      .replace(/\b\d+([.,]\d+)?\s?(X|ADET|AD|KG|GR|LT)\b/gi, ' ').replace(/(^|\s)X(?=\s|$)/gi, ' ')
      .replace(/\b\d+([.,]\d+)?\b/g, ' ').replace(/\s+/g, ' ').replace(/^[ .,:-]+|[ .,:-]+$/g, '');
    if (letters(s) < 2) return null;
    return s.split(' ').slice(0, maxWords).map(titleWord).join(' ').slice(0, maxLen).trim();
  }

  /**
   * Toplam tek bir satıra güvenilerek değil, kanıt oylamasıyla bulunur:
   *  toplam satırları (GENEL TOPLAM/ÖDENECEK/KDV DAHİL 40 > TOPLAM 30 > TUTAR, TOP 20 > ARA TOPLAM 10),
   *  ödeme (kart, nakit − para üstü: 25), ürünlerin toplamı − indirimler (15), aynı tutarın tekrar etmesi (+5);
   *  cezalar: KDV satırları (−30), indirim/puan/kazanç/para üstü (−20), en pahalı üründen küçük tutar (−10).
   * Android'deki ReceiptParser.kt ile aynı mantık.
   */
  function parseRows(rows, today = new Date()) {
    const n = rows.map(norm);
    const lt = rows.map(letters);
    const kdv = n.map(isKdvRow);
    const loose = rows.map(looseAmounts);

    // Tarih: son 3 yıl içindeki ilk geçerli tarih
    const t0 = new Date(today.getFullYear(), today.getMonth(), today.getDate());
    const minD = new Date(t0); minD.setFullYear(minD.getFullYear() - 3);
    const maxD = new Date(t0); maxD.setDate(maxD.getDate() + 1);
    let date = null, dateIdx = -1;
    outer: for (let i = 0; i < rows.length; i++) {
      for (const m of rows[i].matchAll(DATE)) {
        const d = +m[1], mo = +m[2]; let y = +m[3]; if (y < 100) y += 2000;
        const dt = new Date(y, mo - 1, d);
        if (dt.getFullYear() !== y || dt.getMonth() !== mo - 1 || dt.getDate() !== d) continue;
        if (dt > maxD || dt <= minD) continue;
        date = `${y}-${p2(mo)}-${p2(d)}`; dateIdx = i;
        break outer;
      }
    }

    // Mağaza ve kategori
    const head = n.slice(0, 6);
    const brand = BRANDS.find(b => head.some(h => b.re.test(h)));
    let merchantIdx = -1;
    if (brand) merchantIdx = head.findIndex(h => brand.re.test(h));
    else {
      for (let i = 0; i < Math.min(6, rows.length); i++) {
        if (lt[i] >= 3 && !amounts(rows[i]).length && !HEADER_NOISE.test(n[i])) { merchantIdx = i; break; }
      }
    }
    const merchant = brand ? brand.name : (merchantIdx >= 0 ? cleanMerchant(rows[merchantIdx]) : null);
    const cw = CAT_WORDS.find(([, re]) => head.some(h => re.test(h))) || CAT_WORDS.find(([, re]) => n.some(h => re.test(h)));
    const category = brand ? brand.cat : (cw ? cw[0] : null);

    // Toplam satırları (anahtar kelime + tutar). Eğik fotoğrafta tutar komşu satıra kaymış olabilir.
    const kws = [];
    rows.forEach((row, i) => {
      if (notTotal(n[i])) return;
      const p = totalPriority(n[i]);
      if (!p) return;
      let am = loose[i];
      if (!am.length) {
        for (const j of [i + 1, i - 1]) {
          if (j >= 0 && j < rows.length && lt[j] < 3 && !kdv[j] && loose[j].length) { am = loose[j]; break; }
        }
      }
      if (am.length) kws.push({ idx: i, p, v: am[am.length - 1] });
    });

    // Ödeme satırları
    const idx = f => rows.map((_, i) => i).filter(f);
    const cardIdx = idx(i => CARD.test(n[i]) && !EXCL.test(n[i]) && !kdv[i] && loose[i].length);
    const cards = cardIdx.map(i => loose[i][loose[i].length - 1]);
    const cashIdx = idx(i => CASH.test(n[i]) && loose[i].length);
    const cash = cashIdx.length ? Math.max(...cashIdx.map(i => loose[i][loose[i].length - 1])) : null;
    const changes = idx(i => CHANGE.test(n[i]) && loose[i].length).map(i => loose[i][loose[i].length - 1]);
    const change = changes.length ? Math.max(...changes) : null;

    // Ürünler: başlıktan ilk toplam / KDV / ödeme satırına kadar olan fiyatlı satırlar
    const start = Math.max(merchantIdx, dateIdx) + 1;
    const stops = [...kws.map(k => k.idx), ...cardIdx, ...cashIdx, ...idx(i => kdv[i] && loose[i].length)].filter(i => i >= start);
    const end = stops.length ? Math.min(...stops) : rows.length;
    const itemLines = [];
    for (let i = Math.max(0, start); i < end; i++) {
      const am = amounts(rows[i]);
      if (!am.length || DISCOUNT.test(n[i]) || ITEM_NOISE.test(n[i]) || kdv[i]) continue;
      const name = cleanItem(rows[i]);
      if (name) itemLines.push({ name, amount: am[am.length - 1] });
    }
    // İndirimler: "TOPLAM İNDİRİM" satırı varsa o, yoksa tek tek indirim satırları
    const discRows = idx(i => i >= start && DISCOUNT.test(n[i]) && !kdv[i] && amounts(rows[i]).length);
    const totalDisc = discRows.find(i => TOP.test(n[i]));
    const discounts = (totalDisc != null ? [totalDisc] : discRows).map(i => {
      const am = amounts(rows[i]);
      return { name: cleanItem(rows[i], 4, 30) || 'İndirim', amount: -Math.abs(am[am.length - 1]) };
    });
    const itemsNet = round2(itemLines.reduce((s, l) => s + l.amount, 0) + discounts.reduce((s, l) => s + l.amount, 0));
    const maxItem = itemLines.length ? Math.max(...itemLines.map(l => l.amount)) : 0;

    // Kanıt oylaması (anahtar: kuruş)
    const score = new Map(), src = new Map();
    const add = (v, s, from) => {
      if (!(v > 0)) return;
      const k = cents(v);
      score.set(k, (score.get(k) || 0) + s);
      if (!src.has(k)) src.set(k, new Set());
      src.get(k).add(from);
    };
    const penalize = (v, s) => { const k = cents(v); if (score.has(k)) score.set(k, score.get(k) - s); };

    kws.forEach(k => add(k.v, k.p * 10, 'toplam'));
    cards.forEach(v => add(v, 25, 'ödeme'));
    if (cash != null && change != null && cash > change) add(round2(cash - change), 25, 'ödeme');
    if (itemLines.length >= 2 || (itemLines.length && discounts.length)) add(itemsNet, 15, 'ürünler');
    // En büyük iki tutar zayıf aday (toplam satırı hiç okunmadıysa ve alternatif listesi için)
    [...new Set(idx(i => !notTotal(n[i]) && !/PARA/.test(n[i])).flatMap(i => amounts(rows[i])))]
      .sort((a, b) => b - a).slice(0, 2).forEach(v => add(v, 1, 'büyük'));
    // Aynı tutar birden çok satırda geçiyorsa (TOPLAM ve KART gibi)
    const seen = new Map();
    idx(i => !kdv[i]).forEach(i => new Set(loose[i].map(cents)).forEach(k => seen.set(k, (seen.get(k) || 0) + 1)));
    seen.forEach((c, k) => { if (c >= 2 && score.has(k)) score.set(k, score.get(k) + 5); });
    // Cezalar
    idx(i => kdv[i]).flatMap(i => loose[i]).forEach(v => penalize(v, 30));
    idx(i => EXCL.test(n[i])).flatMap(i => loose[i]).forEach(v => penalize(v, 20));
    if (!discounts.length && maxItem > 0) [...score.keys()].forEach(k => { if (k < cents(maxItem)) score.set(k, score.get(k) - 10); });
    // Baştaki rakamı düşmüş okuma (781,98) puanını tam tutara (1.781,98) aktar
    for (const a of [...score.keys()].sort((x, y) => x - y)) {
      const sa = score.get(a);
      if (!(sa > 0)) continue;
      const bs = [...score.keys()].filter(b => b !== a && score.get(b) > 0 && droppedLeadingDigits(a, b));
      if (!bs.length) continue;
      const b = bs.reduce((x, y) => (score.get(y) > score.get(x) ? y : x));
      score.set(b, score.get(b) + sa);
      src.get(a).forEach(s => src.get(b).add(s));
      score.set(a, 0);
    }

    const ranked = [...score.entries()].filter(([, s]) => s > 0).sort((x, y) => y[1] - x[1] || y[0] - x[0]);
    let total, confidence;
    if (!ranked.length) {
      const all = idx(i => !notTotal(n[i]) && !/PARA/.test(n[i])).flatMap(i => amounts(rows[i]));
      total = all.length ? Math.max(...all) : null;
      confidence = 'low';
    } else {
      const [k, s] = ranked[0];
      total = k / 100;
      const kinds = ['toplam', 'ödeme', 'ürünler'].filter(x => src.get(k).has(x));
      confidence = kinds.length >= 2 ? 'high' : s >= 30 ? 'medium' : 'low';
    }
    const alternatives = ranked.map(([k]) => k / 100).filter(v => v !== total).slice(0, 3);

    // KDV ve ödeme şekli
    const vatRows = idx(i => kdv[i] && !/HARIC|MATRAH/.test(n[i]) && loose[i].length);
    const vatRow = vatRows.find(i => TOP.test(n[i])) ?? (vatRows.length === 1 ? vatRows[0] : null);
    const vat = vatRow != null ? loose[vatRow][loose[vatRow].length - 1]
      : (vatRows.length ? Math.max(...vatRows.map(i => loose[i][loose[i].length - 1])) : null);
    const pay = cards.length ? 'Kart' : cash != null ? 'Nakit' : null;

    const items = [...new Set(itemLines.map(l => l.name.split(' ').slice(0, 3).join(' ').slice(0, 22)))].slice(0, 5);
    return { total, date, merchant, category, items, rows, lines: [...itemLines, ...discounts], vat, pay, confidence, alternatives };
  }

  const parse = (lines, today) => parseRows(groupRows(lines), today);

  /** Not alanı için kısa özet: "Migros: Ekmek, Süt, Beyaz Peynir" */
  function noteText(r, maxLen = 60) {
    let s = r.merchant || '';
    if (r.items.length) s += (s ? ': ' : '') + r.items.join(', ');
    return s.length <= maxLen ? s : s.slice(0, maxLen - 1).replace(/[ ,:]+$/, '') + '…';
  }

  /** Harcamaya kaydedilecek fiş detayı (Android ile aynı biçim) */
  const detail = r => ({ merchant: r.merchant || null, items: r.lines, vat: r.vat ?? null, pay: r.pay || null });

  /* ---------- Tesseract ile okuma ---------- */
  const loadScript = src => new Promise((ok, fail) => {
    if (window.Tesseract) return ok();
    const s = document.createElement('script');
    s.src = src; s.onload = ok; s.onerror = () => fail(new Error('Okuma motoru indirilemedi'));
    document.head.appendChild(s);
  });
  function getWorker() {
    if (!workerPromise) {
      workerPromise = loadScript(TESS_URL)
        .then(() => Tesseract.createWorker('tur', 1, { logger: m => progressCb && progressCb(m) }))
        .catch(e => { workerPromise = null; throw e; });
    }
    return workerPromise;
  }
  /** Fotoğrafı okumaya uygun boyuta getirip gri tona çevirir.
   *  Uzun fişlerde yazı küçük kalmasın diye uzun kenar 3200 piksele kadar korunur, dar fotoğraf büyütülür. */
  async function prepare(file) {
    const bmp = await createImageBitmap(file);
    const scale = Math.min(3200 / Math.max(bmp.width, bmp.height), Math.min(2, Math.max(1, 1000 / bmp.width)));
    const c = document.createElement('canvas');
    c.width = Math.round(bmp.width * scale); c.height = Math.round(bmp.height * scale);
    const g = c.getContext('2d');
    g.filter = 'grayscale(1) contrast(1.3)';
    g.drawImage(bmp, 0, 0, c.width, c.height);
    bmp.close?.(); // büyük fotoğrafın belleğini hemen bırak
    return c;
  }
  async function read(file, onProgress) {
    progressCb = onProgress;
    const [worker, img] = await Promise.all([getWorker(), prepare(file)]);
    const { data } = await worker.recognize(img);
    const lines = (data.lines || []).map(l => ({ text: l.text, left: l.bbox.x0, top: l.bbox.y0, right: l.bbox.x1, bottom: l.bbox.y1 }));
    return parse(lines);
  }

  /** Okuma motorunu önceden indirip hazırlar (kullanıcı fotoğraf çekerken) */
  const warm = () => { getWorker().catch(() => {}); };

  return { read, warm, parse, parseRows, noteText, detail, amounts, looseAmounts };
})();
