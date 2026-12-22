# 💰 Bütçem – Aylık bütçe ve harcama takibi

İki ayrı uygulama, aynı özellikler:

| | Web | Android (native) |
|---|---|---|
| Teknoloji | HTML + CSS + JavaScript (kurulum yok) | Kotlin + Jetpack Compose + Material 3 |
| Nerede çalışır | Her tarayıcı, telefon/tablet/bilgisayar (responsive) | Android 8.0 ve üzeri, telefon + tablet |
| Veri nerede | Tarayıcının içinde (`localStorage`) | Telefonun içinde, uygulamaya özel dosyada |
| İnternet | Sadece kurlar ve ilk fiş okuması için | Sadece kurlar için (izinler: internet, bildirim, yaklaşık konum) |
| Fiş okuma | Tesseract.js, tarayıcının içinde | Google ML Kit, telefonun içinde |
| Hatırlatma | Uygulama açıkken uyarı + takvime aktarma (.ics) | Her sabah telefon bildirimi |
| Döviz kuru | TCMB (`node sunucu.js` ile) ya da Truncgil | TCMB, doğrudan |

## Özellikler

- **Bu ay kalan para**: geçen aydan devreden + gelir − harcama, ilerleme çubuğuyla.
- **Ay sonu devri** ↪️: ay sonunda kalan para (artı ya da eksi) sonraki aya otomatik aktarılır; yeni ay 0'dan başlamaz.
  Kayıt olarak saklanmaz, her seferinde önceki aylardan hesaplanır (geçmiş bir ayı düzeltirsen devir de güncellenir).
  **Bütçe → Ay sonu devri**'nden kapatılabilir ya da "devri bu aydan başlat" ile eski aylar saymaz hâle getirilebilir.
- **Günlük harcama önerisi**: "Ay sonuna kadar günde X ₺ harcayabilirsin" (tasarruf hedefi ayrıldıktan sonra).
- **Ay sonu tahmini**: "Bu hızla gidersen ay sonunda X ₺ harcamış olacaksın."
- **Kategori limitleri**: Market, Fatura, Kira… için aylık limit belirlenir; %80'e gelince ve aşınca uyarı verir.
- **Sabit gelir/giderler**: maaş, kira, faturalar her ay **otomatik** eklenir.
- **Tasarruf hedefi**.
- **Grafikler**: kategori dağılımı (halka grafik) ve günlük harcama çubukları.
- **İşlem listesi**: güne göre gruplu, arama ve kategori filtresi; dokununca düzenle/sil.
- **Ay ay gezinme**: geçmiş ayları incele, gelecek aya plan yap.
- **Yedekleme**: JSON yedek al/yükle, Excel için CSV dışa aktar. **Otomatik yedek** (seçtiğin klasöre) ve
  her gün alınan **geri yükleme noktaları** (son 14 gün).
- **Geri al** ↩️: silme, ödeme, yedek yükleme ve sıfırlamadan sonra alttaki mesajda birkaç saniye "Geri al" çıkar.
  Bu yüzden tek bir işlemi silerken artık onay sorulmaz.
- **Açık / koyu tema**.
- **Fiş okuma** 📷: fişin fotoğrafını çek, toplam tutar, tarih, mağaza, kategori ve ürünler forma dolsun.
- **Akıllı tutar kutusu**: yazarken `45.000` biçiminde görünür, nokta tuşu ondalık virgül olur.
- **Hatırlatmalar** 🔔: fatura, kredi kartı / kredi taksiti, borç, alacak ve diğer (kira, vergi, sigorta…)
  son ödeme tarihleri; tekrar (her hafta / ay / yıl), kaç gün önce hatırlatılacağı, kısmi ödeme.
- **Kurlar** 💱: TCMB döviz kurları, gram / çeyrek / yarım / tam / Cumhuriyet / 22 ayar altın ve gümüş;
  çevirici; döviz ve altın cinsinden borç/alacakların güncel TL karşılığı.

Menü: **Özet · İşlemler · Hatırlat · Kurlar · Bütçe**. Ayarlar sağ üstteki ⚙️ ile açılır.

---

## 💳 Kredi kartı ve taksit

**Kart ekle:** Hatırlat → **💳 Kredi kartını ekle**. Kartın adını, **hesap kesim gününü** ve **son ödeme gününü** gir
(ikisi de ekstrede yazar). İstersen her ay son ödeme gününden önce, ekstre tutarıyla hatırlatılırsın.

**Kartla harcama:** Harcama eklerken "Ödeme" satırından kartı seç. Uygulama son seçtiğin kartı bir sonraki harcamada hazır getirir.

**Taksit:** Harcama formunda **Taksit** kutusundan 2–36 taksit seç ve **toplam tutarı** yaz. Toplam taksitlere bölünür ve her taksit
kendi ayının bütçesine ayrı harcama olarak yazılır (12.000 ₺ / 6 taksit = her ay 2.000 ₺; kuruş farkı son taksite eklenir).
Böylece büyük bir alışveriş tek ayı bozmaz, gelecek aylarda ne kadar taksit kaldığı Özet'te görünür.
- Bir taksiti düzenlersen: **tutar ve tarih** sadece o taksite, **kategori, not ve kart** bütün taksitlere uygulanır.
- Silerken "tüm taksitler" ya da "sadece bu taksit" seçilir.

**Ekstre nasıl hesaplanır?** Dönem = önceki kesimin ertesi günü … bu ayın kesim günü (kesim günü dahil). 31'i olmayan ayda kesim
ayın son günüdür. Son ödeme günü kesim gününden önceyse son ödeme ertesi aydadır. Ekstre tutarı, o dönemde bu kartla girdiğin
harcamaların (taksitler dahil) toplamıdır. Hatırlat ekranındaki **Kartlarım** her kart için şunları gösterir:
kesilmiş son ekstre ve son ödeme tarihi, devam eden dönemin şu ana kadarki tutarı, sonraki dönemlere kalan taksitler.

**Ödeme yaparken:** Kart hatırlatmasında "Ödendi" deyince tutar ekstreden gelir. **Harcamalara ekle** işareti varsayılan olarak
kapalıdır: kartla yaptığın harcamalar zaten bütçende, ödemeyi tekrar harcama yazmak iki kez saydırır.

Kod: web `www/cards.js`, Android `data/Cards.kt` (testler `CardsTest.kt`). İkisi aynı kurallarla çalışır; yedek dosyasında
`cards`, harcamada `card` ve `inst`, hatırlatmada `cardId` alanları tutulur.

---

## 🔔 Hatırlatmalar nasıl çalışır?

**Türler**

| Tür | Örnek | "Ödendi" deyince |
|---|---|---|
| 🧾 Fatura | Elektrik, su, doğalgaz, internet, telefon | İstersen harcamalara eklenir (Fatura kategorisi). Tekrarlıysa son tarih sonraki aya kayar. |
| 💳 Kart / Kredi | Kredi kartı son ödeme, kredi taksiti | Aynı, kategori Borç / Kredi |
| 🔴 Borcum | Ahmet'e 500 $, kardeşe 3 çeyrek | Kısmi ödeme yapılabilir, kalan otomatik düşer; bitince kapanır. İstersen harcama olarak kaydedilir. |
| 🟢 Alacağım | Ayşe'den 10.000 ₺, 10 gr altın | Tahsil ettikçe kalan düşer; istersen gelir olarak kaydedilir. |
| 📅 Diğer | Kira, aidat, MTV, kasko, muayene, abonelik | Tekrarlıysa bir sonraki döneme kayar |

- **Son tarih** faturada zorunlu, borç/alacakta isteğe bağlı. Ayın 31'i gibi günler kısa aylarda ayın son gününe çekilir,
  sonraki ay yine 31'e döner.
- **Hatırlat**: son gün / 1 gün / 3 gün / 1 hafta önce.
- **Gruplar**: ⚠️ Gecikmiş · ⏰ Bugün · 📌 Bu hafta · 🗓️ Daha sonra · 📝 Tarihsiz · Biten.
- **Özet ekranı** yaklaşan ve geciken ödemeleri, borç/alacak toplamını en üstte gösterir.
- **Android**: her sabah ~09:00'da kontrol eder; zamanı gelen ya da geciken varsa bildirim gönderir
  (Android 13+ ilk kullanımda bildirim izni ister). Ayarlar → Bildirimler'den test edebilirsin.
- **Web**: tarayıcı bildirimi sadece sayfa açıkken çalışır. Kaçırmamak için **📅 Takvime aktar**: indirilen `.ics`
  dosyasını açınca Google Takvim / telefon takvimine eklenir, tekrarlı ve önceden uyarılı olarak.

## 💱 Kurlar ve TL karşılığı

- **Döviz**: TCMB (Merkez Bankası) günlük gösterge kurları, `https://www.tcmb.gov.tr/kurlar/today.xml`.
  Android doğrudan alır. Web'de tarayıcılar TCMB'ye doğrudan bağlanamadığı için (CORS) web'i
  `node sunucu.js` ile açarsan kurlar yine TCMB'den gelir; dosyaya çift tıklayarak açarsan Truncgil Finans kullanılır.
  Ekranda hangi kaynağın kullanıldığı her zaman yazar.
- **Altın**: TCMB altın fiyatı yayınlamaz. Gram, çeyrek, yarım, tam, Cumhuriyet, 22 ayar ve gümüş
  Kapalıçarşı fiyatları Truncgil Finans'tan alınır.
- **TL karşılığı**: borçlar **satış**, alacaklar **alış** kuruyla hesaplanır (borcu ödemek için döviz/altın satın alırsın,
  alacağını bozdurursun). Kurlar saatte bir yenilenir, son alınanlar saklanır; internet yokken onlar gösterilir.
- Bilgi amaçlıdır, yatırım tavsiyesi değildir.

### 🏪 İlime / kuyumcuma göre altın fiyatı

**Durum (Kasım 2026):** İl il fiyat veren açık bir kaynak yok. İnternetteki "Ankara / İzmir / Van altın fiyatları"
sayfaları kontrol edildi: hepsi aynı Kapalıçarşı fiyatını gösteriyor (ör. gram 5.964,82 ₺ her ilde aynı).
Ankara Kuyumcular Odası günlük fiyat yayınlamıyor. İl ve ilçe bazında fiyatı sadece İstanbul Kuyumcular Odası'nın
**Zerger App** mobil uygulaması gösteriyor; açık bir web servisi yok.

Kuyumcular fiyatı Kapalıçarşı fiyatına kendi **işçilik ve kârlarını** ekleyerek verir; bu fark ile ve kuyumcuya göre değişir.
Bu yüzden uygulama farkı **senden öğrenir**:

1. **Kurlar → 📍 İlini seç**: listeden seç ya da **📍 Konumumdan bul** (konum cihazdan çıkmaz, en yakın il merkezi cihazda hesaplanır).
2. **🏪 Kuyumcuma göre ayarla**: kuyumcunun (ya da Zerger App'te yakındaki kuyumcunun) o günkü alış/satış fiyatını bir kez gir.
3. Uygulama farkı **yüzde olarak** kaydeder; Kapalıçarşı fiyatı değiştikçe kuyumcunun fiyatını aynı oranla tahmin eder.
   Çeyreği girersen yarım, tam ve Cumhuriyet de; gram altını girersen 22 ayar da aynı oranla ayarlanır.
4. Her il için ayrı ayar tutulur (Ankara'daki ayar İzmir'e geçince uygulanmaz).
5. Ayarlı altınlar sarı çerçeveyle 🏪 işaretli görünür, altında piyasa fiyatı da yazar. Borç/alacakların TL karşılığı ve çevirici de bu fiyatı kullanır.

Ayar formunda her altının **ağırlığı** ve **içindeki saf altının değeri** (işçiliksiz) de yazar — ör. çeyrek: 1,75 gr · 22 ayar
→ 1,60 gr saf altın ≈ 9.514 ₺. Kuyumcunun istediği fiyatla arasındaki fark işçilik ve kârdır.

---

## 📷 Fiş okuma nasıl çalışır?

1. Sağ alttaki **📷** butonuna bas (ya da **+** → **Fiş çek** / **Galeriden**).
2. Fişin fotoğrafını çek: fiş düz, aydınlık ve kadrajı dolduracak şekilde olsun.
3. Uygulama fişi okur ve formu doldurur:
   - **Tutar**: öncelik sırası `GENEL TOPLAM` / `ÖDENECEK TUTAR` / `KDV DAHİL TUTAR` > `TOPLAM` > `TUTAR` / `TOP` > `ARA TOPLAM`.
     KDV tutarı, KDV hariç tutar, nakit ve para üstü sayılmaz. Toplam veya tutar yazmıyorsa en büyük tutarı alır.
     Okuma hataları (`TUTAH`, `l.781,98`, `1 781,98`…) tolere edilir; kart ödemesi, nakit − para üstü ve ürün toplamıyla sağlama yapılır.
   - **Tarih**: fişteki tarih (28.11.2026, 28/11/26…).
   - **Mağaza ve kategori**: Migros, A101, BİM, Şok, Shell, Opet, Starbucks, LC Waikiki… tanınır.
     Tanınmayan fişte kelimelerden tahmin eder (eczane → Sağlık, akaryakıt → Ulaşım, kırtasiye → Eğitim…).
   - **Not**: "Migros: Ekmek, Süt, Beyaz Peynir" gibi mağaza + ilk ürünler.
4. Bilgileri kontrol et, gerekirse düzelt, **Kaydet**'e bas. Otomatik kaydetmez, son söz sende.

**Gizlilik**: Yapay zekâ kapalıyken fotoğraf hiçbir sunucuya gönderilmez. Android'de okuma tamamen telefonda yapılır.
Web'de de tarayıcının içinde yapılır; sadece ilk kullanımda okuma motoru (Tesseract.js) ve Türkçe dil dosyası
internetten bir kez indirilir. Android'de kameranın çektiği geçici fotoğraf okunduktan sonra silinir.

Fiş çözümleme kodu: Android `data/ReceiptParser.kt` (birim testleri `app/src/test/…/ReceiptParserTest.kt`),
web `www/receipt.js`. İkisi aynı mantıkla çalışır.

### 🤖 Yapay zekâ ile fiş okuma (Google Gemini, ücretsiz)

Telefondaki okuyucu bazı fişlerde yanılabilir. Gemini fişin fotoğrafına "bakarak" okur; toplamı, ürünleri,
KDV'yi, ödeme şeklini ve mağazayı çok daha doğru bulur.

**Kurulum (bir kez, 2 dakika):**
1. <https://aistudio.google.com/apikey> adresini aç, Google hesabınla gir.
2. **Create API key** (API anahtarı oluştur) butonuna bas. Proje sorarsa varsayılanı seç.
3. Çıkan anahtarı (`AQ.…` ya da eski biçimde `AIza…` ile başlar) kopyala.
4. Uygulamada **Ayarlar → 🤖 Yapay zekâ ile fiş okuma (Gemini)** kartına yapıştır, **Kaydet**'e bas.
5. **Bağlantıyı dene**'ye bas; "✓ Gemini çalışıyor" görmelisin.

Bunu Android'de ve web'de ayrı ayrı bir kez yapman gerekir (aynı anahtarı kullanabilirsin).

**Nasıl çalışır:** Anahtar girildiyse fiş önce Gemini'ye gönderilir ("🤖 Yapay zekâ okudu" yazar).
İnternet yoksa, kota dolduysa ya da hata olursa otomatik olarak telefondaki okuyucuya geçilir ve sebebi yazılır.
Ürünlerin toplamı fişin toplamını tutuyorsa "Toplam doğrulandı" denir; tutmuyorsa ürün toplamı seçenek olarak sunulur.

**Bilmen gerekenler:**
- Ücretsiz kotada günde çok sayıda fiş okunabilir; kota dolarsa "kota doldu" der, biraz sonra yine çalışır.
- Ücretsiz kullanımda Google gönderilen verileri ürünlerini geliştirmek için kullanabilir. Hassas bilgi içeren
  belgeleri (kimlik, banka dökümü) okutma; normal market fişi için sorun yok.
- Anahtar sadece o cihazda saklanır (Android: uygulama ayarları, web: tarayıcı), **yedek dosyasına girmez**.
  Anahtarı başkasıyla paylaşma; çalınırsa aynı sayfadan silip yenisini oluştur.
- Model seçimi: varsayılan `gemini-3.5-flash-lite` (en hızlı). Bulunamazsa sıradaki modeller otomatik denenir.

Kod: Android `ocr/GeminiClient.kt` + `data/GeminiParse.kt` (testler `GeminiParseTest.kt`), web `www/gemini.js`.

---

## 🗄️ Veriler nasıl saklanıyor? (önerilen yol)

### 1. Günlük kullanım: veriler cihazda kalır
- **Android**: Her değişiklik anında telefonun içinde `butcem.json` dosyasına yazılır
  (`/data/data/com.butcem.app/files/`). Bu klasörü sadece uygulama görebilir.
  Yazma işlemi önce geçici dosyaya yapılıp sonra yerine konduğu için uygulama kapansa bile veri bozulmaz.
  Dosya bir sebeple bozulursa silinmez, `butcem-bozuk-….json` olarak kenara alınır.
- Hatırlatmalar ve ödeme geçmişleri de aynı dosyada / aynı yedekte durur. Kurlar ayrı saklanır (yedeğe girmez,
  her açılışta yenilenir).
- **Web**: Veriler tarayıcının `localStorage` alanında tutulur. **Dikkat:** tarayıcı geçmişini / site verilerini
  silersen bu veriler de silinir. Bu yüzden web sürümünde düzenli yedek al.

### 2. Otomatik yedek
**Geri yükleme noktaları (web + Android, kurulum gerekmez):** her gün ilk açılışta verinin o anki hâli
uygulamanın içine kopyalanır, son 14 gün tutulur. **Ayarlar → Yedekleme → Geri yükleme noktaları**'ndan bir güne
dönebilirsin (hemen ardından "Geri al" ile vazgeçebilirsin). Yanlış silme ya da yanlış yedek yükleme için.
Uygulama silinirse / tarayıcı verisi temizlenirse bunlar da gider. Asıl güvence aşağıdaki klasör yedeğidir.

**Klasöre otomatik yedek:**
- **Android:** **Ayarlar → Yedek klasörü seç** (ör. Belgeler › Bütçem). Uygulamadan her çıktığında, veri değiştiyse
  `butcem-yedek-YYYY-AA-GG.json` dosyası o klasöre yazılır (aynı gün üzerine yazar), son 10 gün tutulur.
  Uygulama silinse de dosyalar telefonda kalır.
- **Web (bilgisayarda Chrome / Edge):** **Ayarlar → Yedek klasörü seç**. OneDrive veya Google Drive klasörünü
  seçersen yedek buluta da gider. Tarayıcı yeniden açıldığında yazma izni isteyebilir; Özet ekranında
  "Şimdi yedekle" çıkar. Firefox, Safari ve telefon tarayıcıları klasöre yazamaz: 7 günden uzun süre yedek
  alınmazsa Özet ekranında hatırlatılır.

**Google hesabına yedek (Android):** telefonun Google yedeklemesi açıksa Android uygulama verisini Google hesabına
da yedekler (günde bir kez, şarjdayken ve Wi-Fi'deyken). Yeni telefona aynı hesapla geçince verilerin geri gelir.
Gemini anahtarı ve yedek klasörü izni bu yedeğe girmez (`res/xml/backup_rules.xml`, `data_extraction_rules.xml`).

Kod: web `www/backup.js`, Android `data/Backups.kt`.

### 3. Elle yedek (en garantisi, ayda bir öneririm)
**Ayarlar → Yedekleme → Yedek kaydet (JSON)**. Dosyayı Google Drive'a, e-postana veya bilgisayara koy.
Geri yüklemek için: **Ayarlar → Yedekten yükle**.

### 4. Web ↔ Android arasında taşıma
İki uygulamanın yedek dosyası **aynı biçimde**. Yani:
- Web'de **Yedek indir** → dosyayı telefona at → Android'de **Yedekten yükle**. Ya da tersi.

### 5. İleride: telefon ve bilgisayar otomatik eşitlensin istersen
Şu an bilinçli olarak sunucu yok (gizlilik + internetsiz çalışma). Otomatik eşitleme istenirse
sonraki adım **Firebase Firestore** veya **Supabase** ile giriş + bulut senkronu eklemek olur.
Veri katmanı (`data/` klasörü) ekranlardan ayrı olduğu için sadece `Repository.kt` değişir, ekranlar aynı kalır.

---

## 📁 Klasör düzeni

```
Butcem/
├── README.md                 ← bu dosya
├── Butcem.apk                ← hazır Android kurulum dosyası (telefona at, kur)
├── sunucu.js                 ← web'i yerelde açar + TCMB kurlarını aktarır (node sunucu.js)
├── www/                      ← WEB uygulaması
│   ├── index.html            ← sayfa iskeleti + alt menü
│   ├── style.css             ← tasarım (mobil öncelikli, responsive, açık/koyu tema)
│   ├── app.js                ← veri, hesaplar, tüm ekranlar ve formlar
│   ├── reminders.js          ← hatırlatma kuralları (durum, tekrar, takvim dosyası)
│   ├── rates.js              ← döviz/altın kurları, kuyumcu ayarı, TL karşılığı
│   ├── iller.js              ← 81 il ve konumdan il bulma
│   ├── receipt.js            ← fiş okuma ve çözümleme
│   └── icon.svg
└── android/                  ← NATIVE ANDROID uygulaması (Android Studio ile aç)
    ├── build.gradle.kts, settings.gradle.kts, gradlew(.bat)
    └── app/src/main/
        ├── AndroidManifest.xml
        ├── res/              ← simge, tema, metinler
        └── java/com/butcem/app/
            ├── MainActivity.kt        ← giriş noktası, tema
            ├── BudgetViewModel.kt     ← ekranlarla veri arasındaki köprü (ekle/sil/güncelle)
            ├── data/                  ← VERİ KATMANI (ekrandan bağımsız)
            │   ├── Model.kt           ← Gelir, Gider, Sabit işlem, Hatırlatma, Kategoriler
            │   ├── Repository.kt      ← dosyaya kaydet / oku
            │   ├── BudgetJson.kt      ← JSON biçimi (web ile uyumlu)
            │   ├── Stats.kt           ← kalan, günlük öneri, ay sonu tahmini hesapları
            │   ├── Reminders.kt       ← hatırlatma kuralları: durum, tekrar, kalan, bildirim zamanı
            │   ├── Rates.kt           ← varlıklar (döviz/altın), TCMB ve altın verisini çözme, kuyumcu ayarı, TL karşılığı
            │   ├── Iller.kt           ← 81 il, en yakın il, Türkçe ekler
            │   ├── CityLocator.kt     ← telefon konumundan il bulma
            │   ├── RatesRepository.kt ← kurları internetten alma ve saklama
            │   ├── ReceiptParser.kt   ← fişten toplam, tarih, mağaza, kategori, ürün çıkarma
            │   └── Fmt.kt             ← para (1.234,50 ₺) ve tarih biçimleri
            ├── notify/
            │   └── Reminders.kt       ← her sabah kontrol eden görev + bildirimler
            ├── ocr/
            │   └── ReceiptScanner.kt  ← ML Kit ile fotoğraftaki yazıyı okuma
            └── ui/                    ← EKRANLAR
                ├── App.kt             ← alt menü (telefon) / yan menü (tablet), + butonu, ⚙️
                ├── SummaryScreen.kt   ← Özet: kalan, yaklaşan ödemeler, öneriler, grafikler
                ├── TransactionsScreen.kt ← İşlemler: arama, filtre, güne göre liste
                ├── RemindersScreen.kt ← Hatırlat: özet kutuları, gruplar, ekleme ve ödeme formları
                ├── RatesScreen.kt     ← Kurlar: altın, döviz, çevirici, borç/alacak TL karşılığı
                ├── BudgetScreen.kt    ← Bütçe: tasarruf hedefi, sabit işlemler, limitler
                ├── SettingsScreen.kt  ← Ayarlar: tema, bildirimler, yedekleme, sıfırlama
                ├── Sheets.kt          ← alttan açılan ekleme/düzenleme formları
                ├── Components.kt      ← ortak parçalar (kart, ilerleme çubuğu, satırlar)
                └── Theme.kt           ← renkler, açık/koyu tema
```

**Neden böyle?** Veri ve hesaplar (`data/`) ekranlardan (`ui/`) ayrı. Bir ekranı değiştirmek veriyi
etkilemez; ileride buluta geçmek istenirse sadece `Repository.kt` değişir.

---

## ▶️ Çalıştırma

### Web
- **Önerilen** (kurlar TCMB'den gelir): bu klasörde bir terminal aç, `node sunucu.js` yaz,
  tarayıcıda `http://localhost:8080` adresini aç.
- **Kurulumsuz**: `www/index.html` dosyasına çift tıkla. Her şey çalışır, döviz kurları Truncgil'den gelir.
- Not: kayıtlar tarayıcıda adrese göre ayrı tutulur (`localhost:8080` ile çift tıklamayla açılan ayrı).
  Birinden diğerine geçerken **Ayarlar → Yedek indir / Yedekten yükle** kullan.

### Android
**En kolayı:** klasördeki `Butcem.apk` dosyasını telefona at (USB, Drive, WhatsApp…) ve aç → *Yükle*.
Telefon "bilinmeyen kaynaklardan yükleme" izni ister, bir kez ver.

Kodu değiştirip yeniden çalıştırmak için:
1. **Android Studio** → *Open* → `android` klasörünü seç.
2. Telefonu USB ile bağla (Geliştirici seçenekleri → USB hata ayıklama açık) veya emülatör başlat.
3. Yeşil ▶ *Run* butonuna bas.

Komut satırından APK üretmek için (`android` klasöründe):
```
gradlew assembleDebug
```
APK: `android/app/build/outputs/apk/debug/app-debug.apk`. Bu dosyayı telefona atıp kurabilirsin
(telefonda "bilinmeyen kaynaklardan yükleme" izni ister).
