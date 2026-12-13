# Scan Motor ELM327 (Android)

Aplikasi Android (Kotlin + Jetpack Compose) untuk membaca dan menghapus kode kerusakan (DTC)
lewat adaptor ELM327 (Bluetooth Classic atau Wi-Fi), dengan pilihan merek/model motor.

## Cara build APK
**A. Android Studio (paling mudah)**
1. Buka folder ini lewat *File > Open*. Tunggu Gradle sync selesai (butuh internet, JDK 17 bawaan Android Studio).
2. *Build > Build Bundle(s) / APK(s) > Build APK(s)*.
3. APK ada di `app/build/outputs/apk/debug/app-debug.apk`.

**B. Command line** (jika sudah ada Gradle 8.7 dan Android SDK): `gradle assembleDebug`

**C. GitHub Actions**: upload folder ke repo GitHub, jalankan workflow "Build APK", unduh APK dari Artifacts.

## Fitur
- Koneksi Bluetooth Classic (SPP) / Wi-Fi ke ELM327
- Pilih merek, model, protokol
- Baca kode tersimpan (mode 03) dan pending (mode 07), hapus kode (mode 04)
- Data live OBD2 standar (RPM, kecepatan, suhu, throttle, beban, MAP)
- Terminal perintah manual ELM327 untuk uji coba

## Batasan penting
Motor Honda/Yamaha/Suzuki/Kawasaki/Vespa yang umum di Indonesia banyak memakai konektor dan protokol
diagnosa khusus pabrikan, bukan OBD2 standar. ELM327 biasa hanya dapat membaca motor yang mendukung OBD2
standar (atau lewat kabel adapter khusus). Aplikasi ini belum diuji pada motor sungguhan.
