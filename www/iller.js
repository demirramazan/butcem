'use strict';
/* ===== Türkiye'nin 81 ili ve il merkezlerinin koordinatları =====
   "Konumumdan bul": konum cihazdan çıkmaz, en yakın il merkezi burada hesaplanır. */
const Iller = (() => {
  const LIST = [
    ['Adana', 37.00, 35.32], ['Adıyaman', 37.76, 38.28], ['Afyonkarahisar', 38.76, 30.54], ['Ağrı', 39.72, 43.05],
    ['Aksaray', 38.37, 34.03], ['Amasya', 40.65, 35.83], ['Ankara', 39.93, 32.86], ['Antalya', 36.89, 30.71],
    ['Ardahan', 41.11, 42.70], ['Artvin', 41.18, 41.82], ['Aydın', 37.85, 27.84], ['Balıkesir', 39.65, 27.88],
    ['Bartın', 41.63, 32.34], ['Batman', 37.89, 41.13], ['Bayburt', 40.26, 40.23], ['Bilecik', 40.14, 29.98],
    ['Bingöl', 38.88, 40.50], ['Bitlis', 38.40, 42.11], ['Bolu', 40.74, 31.61], ['Burdur', 37.72, 30.29],
    ['Bursa', 40.19, 29.06], ['Çanakkale', 40.15, 26.41], ['Çankırı', 40.60, 33.62], ['Çorum', 40.55, 34.95],
    ['Denizli', 37.78, 29.09], ['Diyarbakır', 37.91, 40.24], ['Düzce', 40.84, 31.16], ['Edirne', 41.68, 26.56],
    ['Elazığ', 38.68, 39.22], ['Erzincan', 39.75, 39.49], ['Erzurum', 39.90, 41.27], ['Eskişehir', 39.78, 30.52],
    ['Gaziantep', 37.07, 37.38], ['Giresun', 40.91, 38.39], ['Gümüşhane', 40.46, 39.48], ['Hakkari', 37.58, 43.74],
    ['Hatay', 36.20, 36.16], ['Iğdır', 39.92, 44.04], ['Isparta', 37.76, 30.55], ['İstanbul', 41.01, 28.98],
    ['İzmir', 38.42, 27.14], ['Kahramanmaraş', 37.58, 36.94], ['Karabük', 41.20, 32.62], ['Karaman', 37.18, 33.22],
    ['Kars', 40.60, 43.10], ['Kastamonu', 41.38, 33.78], ['Kayseri', 38.72, 35.49], ['Kilis', 36.72, 37.12],
    ['Kırıkkale', 39.85, 33.51], ['Kırklareli', 41.73, 27.22], ['Kırşehir', 39.15, 34.16], ['Kocaeli', 40.77, 29.92],
    ['Konya', 37.87, 32.49], ['Kütahya', 39.42, 29.98], ['Malatya', 38.35, 38.31], ['Manisa', 38.61, 27.43],
    ['Mardin', 37.31, 40.74], ['Mersin', 36.81, 34.64], ['Muğla', 37.22, 28.36], ['Muş', 38.75, 41.51],
    ['Nevşehir', 38.62, 34.71], ['Niğde', 37.97, 34.68], ['Ordu', 40.98, 37.88], ['Osmaniye', 37.07, 36.25],
    ['Rize', 41.02, 40.52], ['Sakarya', 40.76, 30.40], ['Samsun', 41.29, 36.33], ['Siirt', 37.93, 41.94],
    ['Sinop', 42.03, 35.15], ['Sivas', 39.75, 37.02], ['Şanlıurfa', 37.17, 38.79], ['Şırnak', 37.52, 42.46],
    ['Tekirdağ', 40.98, 27.51], ['Tokat', 40.31, 36.55], ['Trabzon', 41.00, 39.72], ['Tunceli', 39.11, 39.55],
    ['Uşak', 38.68, 29.41], ['Van', 38.50, 43.38], ['Yalova', 40.65, 29.27], ['Yozgat', 39.82, 34.81],
    ['Zonguldak', 41.45, 31.79],
  ];
  const NAMES = LIST.map(x => x[0]);

  /** En yakın il merkezi (km olarak mesafe ile) */
  function nearest(lat, lon) {
    const rad = d => d * Math.PI / 180;
    let best = null;
    for (const [name, la, lo] of LIST) {
      const dLat = rad(la - lat), dLon = rad(lo - lon);
      const a = Math.sin(dLat / 2) ** 2 + Math.cos(rad(lat)) * Math.cos(rad(la)) * Math.sin(dLon / 2) ** 2;
      const km = 6371 * 2 * Math.asin(Math.sqrt(a));
      if (!best || km < best.km) best = { name, km };
    }
    return best;
  }

  /** Tarayıcı konumundan il bulur. Konum hiçbir yere gönderilmez. */
  function fromLocation() {
    return new Promise((ok, fail) => {
      if (!navigator.geolocation) return fail(new Error('Bu tarayıcı konum desteklemiyor'));
      navigator.geolocation.getCurrentPosition(
        p => {
          const n = nearest(p.coords.latitude, p.coords.longitude);
          if (n.km > 250) fail(new Error('Türkiye dışında görünüyorsun'));
          else ok(n.name);
        },
        e => fail(new Error(e.code === 1 ? 'Konum izni verilmedi' : 'Konum alınamadı')),
        { enableHighAccuracy: false, timeout: 10000, maximumAge: 10 * 60 * 1000 },
      );
    });
  }

  return { LIST, NAMES, nearest, fromLocation };
})();
