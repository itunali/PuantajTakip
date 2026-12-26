# Google Play Yayınlama Rehberi — Puantaj Takip

Bu belge, derlenen imzalı üretim paketini (`app-release.aab`) **Google Play Console** üzerinden yayınlarken kullanacağınız tüm adımları, mağaza metinlerini ve zorunlu beyanları içerir.

---

## 1. Üretim Çıktıları ve İmza Yedekleme

| Dosya | Açıklama |
|---|---|
| `app/build/outputs/bundle/release/app-release.aab` | **Google Play Console'a yüklenecek imzalı App Bundle** |
| `app/build/outputs/apk/release/app-release.apk` | Doğrudan Android cihazlara test/kurulum için imzalı Release APK |
| `app/build/outputs/mapping/release/mapping.txt` | R8 kod küçültme eşleme dosyası (Play Console çökme raporları için) |
| `upload-keystore.jks` & `keystore.properties` | **ÖNEMLİ:** Güvenli bir yere yedekleyin, git deposuna göndermeyin! |

> **Paket Adı (`applicationId`) Notu:** Varsayılan paket adı `com.puantajtakip.app` olarak ayarlanmıştır. Google Play'de benzersiz bir paket adı isterseniz (ör. `com.sirketiniz.puantajtakip`) `app/build.gradle.kts` içindeki `applicationId` değerini güncelleyip `./gradlew bundleRelease` komutunu yeniden çalıştırabilirsiniz.

---

## 2. Google Play Console Yükleme Adımları

1. [Google Play Console](https://play.google.com/console) hesabınıza giriş yapın.
2. **Uygulama oluştur** → Uygulama adı: **Puantaj Takip**, Varsayılan dil: **Türkçe (Türkiye)**, Tür: **Uygulama**, Ücretsiz/Ücretli seçin.
3. **Test ve Yayınlama → Üretim (Production) → Yeni sürüm oluştur**:
   - Play App Signing onayını verin.
   - `app/build/outputs/bundle/release/app-release.aab` dosyasını yükleyin.
   - Sürüm notları: `İlk sürüm: GPS uydu saati doğrulamalı otomatik ve manuel puantaj takibi, yönetici PIN kilidi, CSV ve PDF aylık e-posta raporlama.`
   - İsteğe bağlı olarak `mapping.txt` dosyasını "Yeniden karmaşıklaştırma (deobfuscation) dosyası" olarak ekleyin.
4. **Uygulama içeriği (App content)** bölümünde aşağıdaki zorunlu formları doldurun:
   - Gizlilik Politikası URL'si
   - Veri Güvenliği (Data Safety)
   - Konum İzinleri — **Arka Plan Konumu Beyanı (Background Location)**
   - Hedef Kitle (18+ / İş aracı) ve Reklamlar (Reklam içermez)
5. **Mağaza girişi** görsellerini (512×512 PNG uygulama ikonu, 1024×500 özellik grafiği, en az 2 telefon ekran görüntüsü) ekleyip incelemeye gönderin.

---

## 3. Hazır Mağaza Metinleri

### Uygulama Adı (maks. 30 karakter)
`Puantaj Takip`

### Kısa Açıklama (maks. 80 karakter)
`GPS ve Wi-Fi ile otomatik puantaj takibi, uydu saati doğrulama ve CSV/PDF rapor.`

### Tam Açıklama
```
Puantaj Takip, çalışanların günlük mesai giriş-çıkışlarını güvenli ve pratik şekilde kaydetmek için geliştirilmiş kurumsal puantaj uygulamasıdır.

ÖNE ÇIKAN ÖZELLİKLER:
• Otomatik Giriş ve Çıkış (Geofence): Sabah kayıtlı işyeri konumuna ulaşıldığında otomatik giriş, akşam konumdan uzaklaşıldığında otomatik çıkış oluşturur ve sessiz bildirim gönderir.
• Telefon Saatinden Bağımsız GPS Uydu Saati: Tarih ve saat bilgisi cihazın sistem saatinden değil doğrudan GPS uydularından okunur; telefon saati değiştirilse bile kayıtlar manipüle edilemez.
• Maksimum 50 m Hassas GPS ve Wi-Fi Doğrulama: GPS yarıçapı (en fazla 50 metre) veya işyeri Wi-Fi ağı (SSID) ile giriş-çıkış doğrulaması yapar.
• Yönetici Kilidi (PIN Koruması): İşyeri adresi, GPS koordinatı, Wi-Fi ağı, otomatik saat aralıkları ve rapor alıcı e-posta adresi yönetici PIN kodu ile kilitlenir; çalışan değişiklik yapamaz.
• Ay Sonu CSV + PDF Raporlama: Her ayın sonunda bildirim gönderir; tek dokunuşla Excel uyumlu CSV ve A4 PDF raporlarını e-posta uygulamanıza ekli olarak hazırlar.
• Gizlilik Odaklı: Tüm kayıtlar yalnızca cihazda saklanır; üçüncü taraf sunuculara veri gönderilmez.
```

---

## 4. Zorunlu "Arka Plan Konumu" Beyanı (`ACCESS_BACKGROUND_LOCATION`)

Google Play, `ACCESS_BACKGROUND_LOCATION` izni için kısa bir gerekçe ve kısa (30–60 sn) bir ekran kaydı videosu ister. Aşağıdaki metni kullanabilirsiniz:

- **Temel İşlev (Core Functionality):**
  > Uygulamanın temel işlevi, çalışanın sabah işyeri geofence alanına (≤50 m) girdiğinde mesai girişini, akşam işyerinden ayrıldığında ise mesai çıkışını uygulama kapalıyken dahi otomatik olarak kaydetmektir. Arka plan konum izni yalnızca Android Geofencing API ile işyeri giriş/çıkış sınırını tespit etmek için kullanılır; konum geçmişi takip edilmez, reklam veya üçüncü taraflarla paylaşılmaz.
- **İngilizce Özet (Play Review ekibi için eklemeniz önerilir):**
  > Core functionality: Automated workplace attendance (time & attendance) tracking. Background location is used strictly with Android GeofencingClient to automatically log morning check-in when entering the employer-configured workplace radius (max 50m) and evening check-out when leaving, even when the app is closed. Location data is processed locally on-device, never tracked continuously for marketing, and never sent to external servers.

---

## 5. Veri Güvenliği (Data Safety) Formu Özeti

- **Uygulama kullanıcı verisi topluyor veya paylaşıyor mu?** → **Hayır** (Tüm puantaj ve ayar verileri yalnızca cihaz içi Room/DataStore veritabanında saklanır. Ay sonu CSV/PDF raporu yalnızca kullanıcının kendi seçtiği e-posta uygulamasına manuel olarak aktarılır.)
- **Reklam / Üçüncü taraf SDK analitiği:** Yok.

---

## 6. Örnek Gizlilik Politikası (Web sitenizde yayınlayıp URL'sini ekleyin)

```
Puantaj Takip Gizlilik Politikası

Puantaj Takip uygulaması, kullanıcı gizliliğine önem verir.

1. Toplanan ve Kullanılan Veriler
- Konum Verisi (Ön Plan ve Arka Plan): Yalnızca işyeri giriş-çıkış alanını (maksimum 50 m yarıçap) doğrulamak, GPS uydu saatini okumak ve otomatik giriş-çıkış kaydı oluşturmak amacıyla cihaz üzerinde anlık olarak işlenir.
- Wi-Fi Ağ Adı (SSID): Yalnızca kullanıcının işyeri Wi-Fi ağına bağlı olup olmadığını doğrulamak için cihaz üzerinde kontrol edilir.
- Puantaj Kayıtları ve Ayarlar: Kullanıcının adı, işyeri adresi ve giriş-çıkış saatleri yalnızca kullanıcının kendi cihazındaki yerel veritabanında saklanır.

2. Veri Paylaşımı
Uygulama hiçbir veriyi harici bir sunucuya otomatik olarak göndermez, satmaz veya üçüncü taraflarla paylaşmaz. Aylık CSV ve PDF raporları yalnızca kullanıcının onayıyla cihazdaki e-posta uygulaması üzerinden kullanıcının belirlediği adrese gönderilir.

3. Veri Silme
Uygulama verileri cihaz ayarlarından veya uygulamanın kaldırılmasıyla tamamen silinebilir.
```
