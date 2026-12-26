# Puantaj Takip (Android)

GPS konumuna veya işyeri Wi-Fi ağına (SSID) göre mesai giriş-çıkış takibi yapan, **sabah işyerine gelince otomatik giriş / akşam uzaklaşınca otomatik çıkış** kaydeden, tarih ve saati telefon saatinden değil doğrudan **GPS uydusundan** okuyan ve ay sonunda **Excel uyumlu CSV + A4 PDF** raporunu e-posta uygulamasına hazır şekilde aktaran Native Android (Kotlin + Jetpack Compose) uygulaması.

## Özellikler

- **Sabah Otomatik Giriş & Akşam Otomatik Çıkış (Geofence)**:
  - İşyeri GPS koordinatı ve yarıçapı tanımlandığında Android `GeofencingClient` ile arka planda giriş (`ENTER`) ve çıkış (`EXIT`) olaylarını takip eder.
  - Sabah belirlenen saat aralığında (varsayılan `06:00–13:59`) işyeri alanına girildiğinde otomatik giriş, akşam saat aralığında (varsayılan `15:00–23:59`) işyerinden uzaklaşıldığında otomatik çıkış oluşturur (öğle molası ve 10 dk altı GPS sıçrama korumalı).
  - Otomatik kayıt oluşturulduğunda **sessiz bildirim** (`IMPORTANCE_LOW`, ses/titreşim kapalı) gönderir.
- **Telefon Saatinden Bağımsız GPS Uydu Saati**:
  - Tüm giriş/çıkış tarih ve saatleri doğrudan GNSS NMEA (`$GNRMC`/`$GPRMC`/`$GNZDA`) ve `LocationManager.GPS_PROVIDER` uydu saatinden okunur (`Europe/Istanbul` sabit saat dilimi).
  - Kapalı alanlar için uydu saati, kernel monoton sayacı (`SystemClock.elapsedRealtime`) ve `BOOT_COUNT` ile sabitlenir; telefonun tarih/saat ayarı değiştirilse bile kayıtlar manipüle edilemez ve ana ekranda saat uyumsuzluğu uyarısı gösterilir.
- **Manuel GPS & Wi-Fi Doğrulama**:
  - 4 doğrulama modu: `GPS veya Wi-Fi`, `Sadece GPS`, `Sadece Wi-Fi`, `GPS ve Wi-Fi (İkisi Birden)`.
  - İstenildiğinde **Sabah Giriş Yap** ve **Akşam Çıkış Yap** düğmeleriyle manuel kayıt yapılabilir.
- **Ay Sonu Raporlama (CSV + PDF) ve Bildirim**:
  - Türkçe Excel uyumlu (UTF-8 BOM, `;` ayırıcılı) `.csv` ve çok sayfalı A4 `.pdf` raporlarında `Kayıt Türü` (`Otomatik`/`Manuel`) ve `Saat Kaynağı` (`GPS Uydu Saati`) bilgileri yer alır.
  - Her ayın son günü bildirim gönderir; bildirime dokununca Gmail/Outlook gibi e-posta uygulamasını alıcı, konu, özet ve iki dosya ekiyle hazır açar.

## Derleme

```bash
./gradlew testDebugUnitTest assembleDebug
```

Derlenen debug APK dosyası:
`app/build/outputs/apk/debug/app-debug.apk`
