'use strict';
/* ===== Yapay zekâ ile fiş okuma (Google Gemini) =====
   Fiş fotoğrafı Gemini'ye gönderilir, toplam / tarih / mağaza / ürünler / KDV / ödeme JSON olarak döner.
   API anahtarı sadece bu tarayıcıda saklanır (yedeğe girmez). Anahtar: https://aistudio.google.com/apikey
   İki istek biçimi denenir: generateContent (klasik) ve Interactions (yeni). Android'deki GeminiClient.kt ile aynı. */
const Gemini = (() => {
  const KEY = 'butcem.gemini';
  const BASE = 'https://generativelanguage.googleapis.com/v1beta';
  const MODELS = ['gemini-3.5-flash-lite', 'gemini-4-hydrogen', 'gemini-3.8-flash', 'gemini-flash-latest'];
  const CATS = 'market, fatura, kira, ulasim, yemek, saglik, giyim, eglence, egitim, borc, cocuk, diger';

  const PROMPT = `Bu bir Türkiye'den alışveriş fişi, yazar kasa fişi, e-arşiv fatura ya da adisyon fotoğrafı.
Fişten bilgileri çıkar ve SADECE şu biçimde JSON döndür (açıklama yazma):
{"total": number|null, "date": "YYYY-MM-DD"|null, "merchant": string|null, "category": string|null,
 "items": [{"name": string, "amount": number}], "vat": number|null, "pay": "Kart"|"Nakit"|null}
Kurallar:
- total: müşterinin ÖDEDİĞİ toplam (GENEL TOPLAM, ÖDENECEK TUTAR, KDV DAHİL TOPLAM, TOPLAM, TUTAR). KDV tutarını (TOPKDV, TOPLAM KDV), ara toplamı, verilen nakit parayı ya da para üstünü ASLA total yazma.
- Tutarlar Türkçe yazılır: "1.234,56" = 1234.56. Sayıları nokta ondalıklı number olarak yaz.
- items: her ürün satırı; name kısa ve düzgün Türkçe (ör. "Beyaz Peynir"), amount o satırın TL tutarı. İndirimleri negatif amount ile ekle. Adet/kg bilgisini ada yazma.
- vat: fişteki toplam KDV tutarı. pay: kartla ödendiyse "Kart", nakitse "Nakit".
- merchant: mağaza/marka adı (ör. "BİM", "Migros", "Shell"); şirket eklerini (A.Ş., LTD. ŞTİ.) yazma.
- category şunlardan biri: ${CATS}.
- Okunamayan alanı null bırak, tahmin uydurma.`;

  const load = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } };
  let cfg = load();
  const get = () => ({ key: cfg.key || '', model: cfg.model || MODELS[0] });
  const has = () => !!cfg.key;
  const save = (key, model) => { cfg = { key: String(key || '').replace(/[^A-Za-z0-9_.-]/g, ''), model: model || MODELS[0] }; localStorage.setItem(KEY, JSON.stringify(cfg)); };
  const clear = () => { cfg = {}; localStorage.removeItem(KEY); };

  /** Fotoğrafı uzun kenarı en fazla 1600 px JPEG'e çevirir (hızlı gönderim, yeterli okunurluk) */
  async function toJpegBase64(file) {
    const bmp = await createImageBitmap(file);
    const scale = Math.min(1, 1600 / Math.max(bmp.width, bmp.height));
    const c = document.createElement('canvas');
    c.width = Math.round(bmp.width * scale); c.height = Math.round(bmp.height * scale);
    c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height);
    bmp.close?.(); // büyük fotoğrafın belleğini hemen bırak
    return c.toDataURL('image/jpeg', 0.85).split(',')[1];
  }

  class GeminiError extends Error { constructor(msg, status, tryNext) { super(msg); this.status = status; this.tryNext = tryNext; } }

  async function post(url, body, key, extraHeaders = {}) {
    const ctrl = new AbortController(); const t = setTimeout(() => ctrl.abort(), 45000);
    try {
      const r = await fetch(url, { method: 'POST', signal: ctrl.signal,
        headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key, ...extraHeaders }, body: JSON.stringify(body) });
      const j = await r.json().catch(() => ({}));
      if (r.ok) return j;
      const m = (j.error && j.error.message) || '';
      if (r.status === 400 && /api key/i.test(m)) throw new GeminiError('API anahtarı geçersiz. Ayarlar’dan kontrol et.', 400, false);
      if (r.status === 401 || r.status === 403) throw new GeminiError("API anahtarı reddedildi. Eksik kopyalanmış olabilir: AI Studio'da anahtarın yanındaki kopyala simgesiyle tekrar kopyala ya da yeni anahtar oluştur.", r.status, false);
      if (r.status === 429) throw new GeminiError('Ücretsiz kullanım kotası doldu. Biraz sonra tekrar dene.', 429, false);
      // model bulunamadı / bu biçim desteklenmiyor: sıradakini dene
      throw new GeminiError(m || `Gemini hatası (${r.status})`, r.status, r.status === 404 || r.status === 400 || r.status === 405);
    } catch (e) {
      if (e instanceof GeminiError) throw e;
      throw new GeminiError(e.name === 'AbortError' ? 'Gemini yanıt vermedi (zaman aşımı).' : 'İnternet bağlantısı yok ya da Gemini’ye ulaşılamadı.', 0, false);
    } finally { clearTimeout(t); }
  }

  /** Yanıttan modelin yazdığı metni bulur (generateContent ve Interactions biçimleri) */
  function responseText(j) {
    if (typeof j.output_text === 'string') return j.output_text;
    const parts = j.candidates?.[0]?.content?.parts;
    if (parts) return parts.map(p => p.text || '').join('');
    let found = null;
    (function walk(o) {
      if (found || !o || typeof o !== 'object') return;
      for (const [k, v] of Object.entries(o)) {
        if (typeof v === 'string' && (k === 'text' || k === 'output_text') && v.includes('{')) { found = v; return; }
        walk(v);
      }
    })(j);
    return found || '';
  }

  /** Modelin yazdığı JSON'u okur (```json ... ``` sarılı da olabilir) */
  function parseJson(text) {
    const s = text.replace(/```(?:json)?/gi, '').trim();
    const a = s.indexOf('{'), b = s.lastIndexOf('}');
    if (a < 0 || b < a) throw new GeminiError('Gemini fişi okuyamadı.', 0, false);
    return JSON.parse(s.slice(a, b + 1));
  }

  async function ask(parts, key, model) {
    // 1) klasik generateContent
    try {
      const j = await post(`${BASE}/models/${encodeURIComponent(model)}:generateContent`, {
        contents: [{ role: 'user', parts: parts.map(p => p.text != null ? { text: p.text } : { inline_data: { mime_type: p.mime, data: p.data } }) }],
        generationConfig: { responseMimeType: 'application/json', temperature: 0 },
      }, key);
      return responseText(j);
    } catch (e) { if (!e.tryNext) throw e; }
    // 2) yeni Interactions biçimi
    const j = await post(`${BASE}/interactions`, {
      model,
      input: parts.map(p => p.text != null ? { type: 'text', text: p.text } : { type: 'image', data: p.data, mime_type: p.mime }),
      response_format: { type: 'text', mime_type: 'application/json' },
    }, key, { 'Api-Revision': '2026-05-20' });
    return responseText(j);
  }

  /** Model listesini sırayla dener: seçili model, sonra diğerleri */
  async function askAny(parts) {
    const { key, model } = get();
    if (!key) throw new GeminiError('Önce Ayarlar’dan Gemini API anahtarını gir.', 0, false);
    let last;
    for (const m of [model, ...MODELS.filter(x => x !== model)]) {
      try { return { text: await ask(parts, key, m), model: m }; } catch (e) { last = e; if (!e.tryNext) throw e; }
    }
    throw last;
  }

  /** Gemini'nin JSON'unu uygulamanın fiş sonucu biçimine çevirir ve sağlama yapar */
  function normalize(o) {
    const num = v => { const n = typeof v === 'number' ? v : parseFloat(String(v ?? '').replace(/\./g, '').replace(',', '.')); return isFinite(n) ? Math.round(n * 100) / 100 : null; };
    const lines = (Array.isArray(o.items) ? o.items : []).map(i => ({ name: String(i.name || '').trim().slice(0, 40), amount: num(i.amount) }))
      .filter(l => l.name && l.amount != null && l.amount !== 0);
    const total = num(o.total);
    const sum = Math.round(lines.reduce((t, l) => t + l.amount, 0) * 100) / 100;
    const date = /^\d{4}-\d{2}-\d{2}$/.test(o.date || '') ? o.date : null;
    const cat = String(o.category || '').toLowerCase();
    // sağlama: ürünlerin toplamı toplamı tutuyorsa doğrulanmış say
    const confidence = total == null ? 'low' : (lines.length && Math.abs(sum - total) < 0.05 ? 'high' : 'medium');
    const items = [...new Set(lines.filter(l => l.amount > 0).map(l => l.name.split(' ').slice(0, 3).join(' ').slice(0, 22)))].slice(0, 5);
    return {
      total, date, merchant: o.merchant ? String(o.merchant).slice(0, 30) : null,
      category: CATS.split(', ').includes(cat) ? cat : null,
      items, lines, vat: num(o.vat), pay: o.pay === 'Kart' || o.pay === 'Nakit' ? o.pay : null,
      confidence, alternatives: total != null && lines.length && Math.abs(sum - total) >= 0.05 && sum > 0 ? [sum] : [], rows: [], ai: true,
    };
  }

  async function read(file) {
    const data = await toJpegBase64(file);
    const { text, model } = await askAny([{ text: PROMPT }, { mime: 'image/jpeg', data }]);
    const r = normalize(parseJson(text));
    r.model = model;
    return r;
  }

  /** Ayarlardaki "Bağlantıyı dene" */
  async function test() {
    const { text, model } = await askAny([{ text: 'Sadece {"ok": true} JSON döndür.' }]);
    parseJson(text);
    return model;
  }

  return { MODELS, get, has, save, clear, read, test, normalize, parseJson, responseText };
})();
