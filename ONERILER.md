# Bütçem: Geliştirme önerileri

*21 Aralık 2026*

Uygulamanın şu anki hâli: gelir/gider, kategori limitleri, sabit işlemler, ay sonu devri, fiş okuma (telefonda + Gemini),
hatırlatmalar (fatura, kart, borç/alacak), döviz ve il bazlı altın fiyatları, web ↔ Android yedek aktarımı.

Aşağıdaki öneriler **fayda / emek** oranına göre sıralandı. ⭐ = önce yapılmasını önerdiklerim.

---

## 1. Türkiye'ye özel, en çok işe yarayacaklar

| Öneri | Ne işe yarar | Emek |
|---|---|---|
| ⭐ **Taksitli alışveriş** | "12.000 ₺, 6 taksit" girince her aya 2.000 ₺ düşer. Kartla yapılan alışverişlerin çoğu taksitli; şu an tek ayda görünüp o ayı bozuyor. Gelecek aylara ne kadar taksit kaldığı da görünür. | Orta |
| ⭐ **Kredi kartı hesap kesim dönemi** | Kartın kesim ve son ödeme gününü girersin; "bu dönem karta ne harcadım, ekstre ne kadar gelecek" hesaplanır, son ödeme hatırlatması kendiliğinden kurulur. | Orta |
| ⭐ **Birikimlerim (altın / döviz portföyü)** | Şu an sadece borç/alacak döviz-altın olabiliyor. Elindeki çeyrekleri, gram altını, doları ekle; güncel TL değeri ve aldığın fiyata göre kâr/zarar görünsün. | Az |
| **Enflasyona göre karşılaştırma** | "Geçen yıl aynı ay 8.000 ₺ market, bu yıl 11.000 ₺; TÜFE'ye göre gerçek artış %X" gibi. Fiyatların mı yoksa harcamanın mı arttığını ayırır. | Orta |
| **Fişteki ürün fiyat takibi** | Fiş detayları zaten saklanıyor: "Beyaz peynir 6 ayda 180 ₺ → 240 ₺" gibi ürün bazında fiyat geçmişi ve hangi markette daha ucuz olduğu. | Orta |

## 2. Kayıt girmeyi hızlandırmak (en büyük sorun: girmeyi unutmak)

| Öneri | Ne işe yarar | Emek |
|---|---|---|
| ⭐ **Ana ekran widget'ı** (Android) | Ana ekranda "Bu ay kalan: 12.450 ₺" ve tek dokunuşla **+ Harcama / 📷 Fiş** butonları. Uygulamayı açmadan kayıt. | Orta |
| ⭐ **Silince "Geri al"** | Yanlışlıkla silinen işlem için alttaki mesajda 5 sn "Geri al" butonu (şu an onay penceresi var ama geri dönüş yok). | Az |
| **Sesle ekleme** | "Markete 250 lira" de, tutar + kategori dolsun (telefonun ses tanıması, internetsiz). | Az–Orta |
| **Sık kullanılanlar** | En çok girdiğin 4-5 harcama (ör. "Simit 20 ₺", "Otobüs 27 ₺") tek dokunuşla eklenir. | Az |
| **Banka SMS'lerinden öneri** (Android) | Bankanın "kartınızdan 450,00 TL harcama" SMS'i gelince "Eklensin mi?" bildirimi. SMS izni gerektirir; isteğe bağlı olmalı. | Orta–Yüksek |
| **Bildirimden hızlı ekleme** | Akşam 21:00'de "Bugün harcama girdin mi?" bildirimi, içinden doğrudan tutar yazma. | Az |

## 3. Analiz ve raporlar

| Öneri | Ne işe yarar | Emek |
|---|---|---|
| ⭐ **Aylar arası karşılaştırma** | Son 6-12 ayın gelir/gider/tasarruf grafiği, kategori bazında "geçen aya göre +%18". | Az–Orta |
| **Yıllık özet** | Yılın toplamı, en çok harcanan kategori ve ay, ortalama aylık tasarruf. Yıl sonu "karne" ekranı. | Az |
| **Yapay zekâ ile aylık yorum** (Gemini) | Ay sonunda "Bu ay dışarıda yemeğe 3.200 ₺ harcadın, geçen aydan %40 fazla; haftada bir azaltırsan…" gibi kısa, kişisel öneri. Anahtar zaten var. | Az |
| **Bütçeye soru sor** (Gemini) | "Ekimde markete ne kadar harcadım?", "En pahalı fişim hangisi?" gibi sorular. Veriler sadece soru sorulunca, özet hâlinde gönderilir. | Orta |
| **PDF / Excel ay raporu** | Ay sonunda tek tuşla paylaşılabilir rapor (eşle bütçe konuşmak için). | Az |

## 4. Hedefler ve planlama

| Öneri | Ne işe yarar | Emek |
|---|---|---|
| ⭐ **Birden fazla tasarruf hedefi** | "Tatil: Temmuz'a kadar 40.000 ₺", "Acil durum fonu: 3 maaş" gibi tarihli hedefler; ayda ne kadar ayırman gerektiği hesaplanır. | Orta |
| **Borç kapatma planı** | Birden fazla kredi/kart borcunda hangisini önce kapatmanın faizi en çok düşüreceğini gösterir. | Orta |
| **Gelecek ay tahmini** | Sabit işlemler + taksitler + hatırlatmalardan "Ocak'ta en az 28.000 ₺ gider kesin" önizlemesi. | Az (taksitten sonra) |

## 5. Veri güvenliği ve senkronizasyon

| Öneri | Ne işe yarar | Emek |
|---|---|---|
| ⭐ **Otomatik yedek** | Haftada bir yedeğin telefonda bir klasöre (ya da Google Drive'a) kendiliğinden kaydedilmesi. Şu an elle yedek gerekiyor; unutulursa telefon değişiminde veri gidebilir. | Az–Orta |
| **Uygulama kilidi** | Açılışta parmak izi / yüz / PIN. Bütçe kişisel bilgi. | Az |
| **Telefon ↔ bilgisayar otomatik eşitleme** | Google Drive'daki gizli uygulama klasörü üzerinden; sunucu kurmadan. Eşle ortak bütçeye de temel olur. | Yüksek |
| **Gemini anahtarını şifreli saklama** | Android Keystore ile; telefon yedeğinden anahtar okunamaz. | Az |

## 6. Görünüm ve kullanım kolaylığı

- **İlk açılış rehberi**: 3 adım (maaşını gir → kiranı sabit işlem yap → limit koy). Yeni kullanıcı nereden başlayacağını bilir.
- **Android Material You**: telefonun duvar kâğıdına göre renk teması (Android 12+), isteğe bağlı.
- **Kategori düzenleme**: kendi kategorini ekleme, ad/emoji/renk değiştirme (ör. "Evcil hayvan", "Sigara").
- **Kaydırarak işlem**: listede sola kaydır sil, sağa kaydır düzenle.
- **Büyük yazı desteği**: telefonda yazı boyutu büyütülünce kartların taşmaması (özellikle yaşlı kullanıcılar için).
- **Uygulama simgesi ve açılış ekranı**: şu anki basit simge yerine özgün bir tasarım.
- **Web'i internetsiz çalışır hâle getirmek**: bilgisayarda bir kez açtıktan sonra internetsiz de açılsın.

## 7. Teknik altyapı (görünmez ama önemli)

- **Git ile sürüm takibi**: proje şu an git deposu değil. Her değişiklik kaydedilirse bir hata çıktığında geri dönmek kolaylaşır. Önerim: hemen başlatmak.
- **Kendi imza anahtarı**: release APK şu an debug anahtarıyla imzalı. Play Store'a koymak ya da ileride güncellemelerin sorunsuz kurulması için kalıcı bir anahtar oluşturulmalı (kaybedilmemeli!).
- **Veri büyüyünce veritabanı**: yıllarca kullanımda (binlerce işlem + fiş detayları) JSON dosyası yerine SQLite/Room daha hızlı olur. Şimdilik gerek yok; ~5.000 işlemden sonra düşünülebilir.
- **Web ve Android ortak mantık**: fiş çözümleme, devir, hatırlatma hesapları iki yerde ayrı yazılı. Bir yerde düzeltilen hata diğerinde unutulabiliyor. Uzun vadede Kotlin Multiplatform ile tek kod.

---

## Önerdiğim sıra

1. **Taksitli alışveriş** + **kredi kartı dönemi**: Türkiye'de bütçeyi en çok bozan şey.
2. **Otomatik yedek** + **Silince geri al**: veri kaybını önler; az emek.
3. **Ana ekran widget'ı**: kayıt girmeyi unutmayı azaltır.
4. **Birikimlerim** + **aylar arası karşılaştırma**: zaten var olan kur ve veriyle hızlıca eklenir.
5. **Gemini ile aylık yorum**: anahtar hazır, eklemesi kolay.
