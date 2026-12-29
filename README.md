# Puantaj Takip (Android)

[![Android CI & Release](https://github.com/itunali/PuantajTakip/actions/workflows/android-ci.yml/badge.svg)](https://github.com/itunali/PuantajTakip/actions/workflows/android-ci.yml)

GPS konumuna veya işyeri Wi-Fi ağına (SSID) göre mesai giriş-çıkış takibi yapan, **sabah işyerine gelince otomatik giriş / akşam uzaklaşınca otomatik çıkış** kaydeden, tarih ve saati telefon saatinden değil doğrudan **GPS uydusundan** okuyan, **ana ekran dönüşümlü widget** ve **24 saat / gece vardiyası** desteği sunan, **Yönetici PIN Kilidi** ile hile önleyen ve ay sonunda **AES-256 şifreli ZIP içinde Excel uyumlu CSV + A4 PDF** raporunu e-posta uygulamasına hazır şekilde aktaran Native Android (Kotlin + Jetpack Compose) uygulaması.

## Özellikler

- **Sabah Otomatik Giriş & Akşam Otomatik Çıkış (Geofence)**:
  - İşyeri GPS koordinatı ve yarıçapı (maks. **100 m**) tanımlandığında Android `GeofencingClient` ve arka plan servisi ile giriş (`ENTER`) ve çıkış (`EXIT`) olaylarını takip eder.
  - **24 saat / gece vardiyası** destekli, kutucuksuz saat aralığı seçici (`00:00–23:59`, 24 saatlik görsel zaman şeridi, `−`/`+` adımlama düğmeleri, 4×6 saat seçici pencere ve `Gündüz`/`Erken`/`Akşam`/`Gece` hızlı vardiya şablonları; öğle molası ve 10 dk altı GPS sıçrama korumalı).
  - Otomatik kayıt oluşturulduğunda **sessiz bildirim** (`IMPORTANCE_LOW`, ses/titreşim kapalı) gönderir.
- **Ana Ekran Dönüşümlü Widget**:
  - Ana ekrana eklenebilen tek düğmeli widget, aktif vardiya durumuna göre **`Sabah Giriş Yap` ↔ `Akşam Çıkış Yap`** şeklinde otomatik dönüşür.
  - GPS/Wi-Fi doğrulamasıyla arka planda kayıt oluşturur ve sessiz bildirim gönderir.
- **Telefon Saatinden Bağımsız GPS Uydu Saati**:
  - Tüm giriş/çıkış tarih ve saatleri doğrudan GNSS NMEA (`$GNRMC`/`$GPRMC`/`$GNZDA`) ve `LocationManager.GPS_PROVIDER` uydu saatinden okunur (`Europe/Istanbul` sabit saat dilimi).
  - Kapalı alanlar için uydu saati, kernel monoton sayacı (`SystemClock.elapsedRealtime`) ve `BOOT_COUNT` ile sabitlenir; telefonun tarih/saat ayarı değiştirilse bile kayıtlar manipüle edilemez.
- **Ayrılmış Sekme Yapısı & Yönetici Kilidi (Hile Önleme)**:
  - 4 sekmeli düzen: **Puantaj**, **Raporlar**, **Ayarlar** (çalışan ayarları) ve **Yönetici** (PIN korumalı ayarlar) birbirinden tamamen ayrıdır.
  - İşyeri adresi, GPS koordinatları, yarıçap (15–100 m), Wi-Fi SSID listesi, doğrulama kuralı, rapor alıcı e-postası ve kayıt silme yetkisi tuzlanmış **SHA-256 PIN** kilidi ile korunur (5 hatalı denemede 30 sn bekleme + sekmeden veya uygulamadan ayrılınca otomatik kilit).
- **Şifreli Ay Sonu Raporlama (AES-256 ZIP: CSV + PDF) ve Bildirim**:
  - Türkçe Excel uyumlu (UTF-8 BOM, `;` ayırıcılı) `.csv` ve çok sayfalı A4 `.pdf` raporlarında `Kayıt Türü` (`Otomatik`/`Manuel`) ve `Saat Kaynağı` (`GPS Uydu Saati`) bilgileri yer alır.
  - Aylık rapor ekleri yönetici PIN'i ile **AES-256 şifreli `.zip`** olarak paketlenir; e-posta alıcısı yalnızca doğru şifreyi girerek dosyaları açabilir.
  - Her ayın son günü bildirim gönderir; bildirime dokununca Gmail/Outlook gibi e-posta uygulamasını alıcı, konu, özet ve şifreli rapor ekiyle hazır açar.

## Yerel Derleme

```bash
# Birim testleri + Debug APK
./gradlew testDebugUnitTest assembleDebug

# İmzalı Production AAB + APK (keystore.properties tanımlıysa)
./gradlew testReleaseUnitTest lintVitalRelease bundleRelease assembleRelease
```

## GitHub Actions CI/CD

[`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) iş akışı:
- `main` dalına yapılan her push/PR'da tüm birim testlerini, Lint kontrolünü, Debug APK ve Release AAB/APK derlemelerini otomatik çalıştırır ve **Actions → Artifacts** altında indirilebilir olarak sunar.
- `v*` etiketi (ör. `git tag v1.0.0 && git push origin v1.0.0`) gönderildiğinde `.aab` ve `.apk` dosyalarını ekli olarak otomatik **GitHub Release** oluşturur.

### İmzalı Release Derlemesi İçin Opsiyonel GitHub Secrets
GitHub deposunda **Settings → Secrets and variables → Actions** altına aşağıdaki 4 secret eklendiğinde CI doğrudan imzalı Google Play `.aab` ve `.apk` üretir (ekli değilse imzasız release derler):

| Secret Adı | Açıklama |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 upload-keystore.jks` çıktısı |
| `KEYSTORE_PASSWORD` | Keystore parolası |
| `KEY_ALIAS` | Anahtar takma adı (örn. `puantaj-upload`) |
| `KEY_PASSWORD` | Anahtar parolası |

Google Play yayınlama adımları için [GOOGLE_PLAY_RELEASE_GUIDE.md](GOOGLE_PLAY_RELEASE_GUIDE.md) dosyasına bakın.
