/* Bütçem – otomatik yedek
   1) Geri yükleme noktaları: her gün ilk açılışta verinin o anki hâli tarayıcının içine (IndexedDB) kaydedilir,
      son 14 gün saklanır. Yanlış silme / yanlış yedek yükleme gibi durumlarda geri dönmek için.
   2) Klasöre otomatik yedek: destekleyen tarayıcılarda (bilgisayarda Chrome / Edge) kullanıcının seçtiği klasöre
      veri değiştikçe günde bir dosya yazılır (aynı gün tekrar yazılırsa üzerine yazar), son 10 gün tutulur.
   Tarayıcı verisi silinirse 1. de silinir; asıl güvence 2. ya da elle indirilen yedek dosyasıdır. */
const Backup = (() => {
  const KEEP_SNAP = 14, KEEP_FILES = 10, FILE_RE = /^butcem-yedek-\d{4}-\d{2}-\d{2}\.json$/;
  const LAST = 'butcem.lastBackup';
  let dbp;

  const db = () => dbp ||= new Promise((ok, no) => {
    const r = indexedDB.open('butcem-yedek', 1);
    r.onupgradeneeded = () => { r.result.createObjectStore('snap'); r.result.createObjectStore('kv'); };
    r.onsuccess = () => ok(r.result);
    r.onerror = () => no(r.error);
  });
  /* fn(store) bir istek döndürür; işlem bitince isteğin sonucu döner */
  async function run(store, mode, fn) {
    const d = await db();
    return new Promise((ok, no) => {
      const t = d.transaction(store, mode), req = fn(t.objectStore(store));
      t.oncomplete = () => ok(req ? req.result : undefined);
      t.onerror = t.onabort = () => no(t.error);
    });
  }

  /* Verinin kısa parmak izi: son yedekten beri değişti mi diye bakmak için */
  function sig(text) {
    let h = 2166136261;
    for (let i = 0; i < text.length; i++) { h ^= text.charCodeAt(i); h = Math.imul(h, 16777619); }
    return text.length + ':' + (h >>> 0).toString(36);
  }

  /* ---------- geri yükleme noktaları ---------- */
  async function snapshot(json, day) {
    if (await run('snap', 'readonly', s => s.getKey(day))) return false; // bugünkü zaten alınmış
    await run('snap', 'readwrite', s => s.put({ day, at: Date.now(), json }, day));
    const keys = (await run('snap', 'readonly', s => s.getAllKeys())).sort();
    if (keys.length > KEEP_SNAP) await run('snap', 'readwrite', s => { keys.slice(0, keys.length - KEEP_SNAP).forEach(k => s.delete(k)); });
    return true;
  }
  const snapshots = async () => (await run('snap', 'readonly', s => s.getAll())).sort((a, b) => b.day.localeCompare(a.day));
  const getSnap = day => run('snap', 'readonly', s => s.get(day));

  /* ---------- klasöre yedek ---------- */
  const folderSupported = 'showDirectoryPicker' in window;
  const folder = () => run('kv', 'readonly', s => s.get('dir')).catch(() => null);
  async function pickFolder() {
    const h = await window.showDirectoryPicker({ id: 'butcem-yedek', mode: 'readwrite', startIn: 'documents' });
    await run('kv', 'readwrite', s => s.put(h, 'dir'));
    return h;
  }
  const forgetFolder = () => run('kv', 'readwrite', s => s.delete('dir'));

  /* ask=true sadece kullanıcı bir butona bastığında (tarayıcı izni ancak o an sorabilir) */
  async function permitted(h, ask) {
    const o = { mode: 'readwrite' };
    if (await h.queryPermission(o) === 'granted') return true;
    return ask && await h.requestPermission(o) === 'granted';
  }

  /* @return 'ok' | 'none' (klasör seçilmemiş) | 'perm' (izin gerekiyor) */
  async function toFolder(json, day, ask, h) {
    h ||= await folder();
    if (!h) return 'none';
    if (!await permitted(h, ask)) return 'perm';
    const fh = await h.getFileHandle(`butcem-yedek-${day}.json`, { create: true });
    const w = await fh.createWritable();
    await w.write(json); await w.close();
    const names = [];
    for await (const [name, e] of h.entries()) if (e.kind === 'file' && FILE_RE.test(name)) names.push(name);
    names.sort().reverse().slice(KEEP_FILES).forEach(n => h.removeEntry(n).catch(() => {}));
    mark('klasor', json);
    return 'ok';
  }

  /* ---------- son yedek bilgisi ---------- */
  function last() { try { return JSON.parse(localStorage.getItem(LAST)) || null; } catch { return null; } }
  function mark(how, json) { localStorage.setItem(LAST, JSON.stringify({ at: Date.now(), how, sig: sig(json) })); }
  const changedSince = json => { const l = last(); return !l || l.sig !== sig(json); };

  return { snapshot, snapshots, getSnap, folderSupported, folder, pickFolder, forgetFolder, toFolder, last, mark, changedSince };
})();
