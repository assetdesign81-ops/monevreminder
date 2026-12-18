# MagangHub Reminder (Android)

Aplikasi Android native (**Kotlin + Jetpack Compose**) yang **melacak langsung akun MagangHub Monev Kemnaker** (`https://monev.maganghub.kemnaker.go.id/dashboard`), lengkap dengan **Home Screen Widget Merah/Hijau**, **Kalender Kehadiran per Periode**, **alarm malam otomatis**, dan **cek update otomatis dari GitHub Releases**.

## Fitur Utama

1. **Tracking Akun Langsung (Login WebView SIAPkerja ID)**
   - Mengambil profil (`GET /api/v1/users/me`) dan status absen harian (`GET /api/v1/users/me/home`), termasuk deteksi **tanggal merah** sesuai lokasi magang dan **hari libur** (`off_days`), serta silent refresh sesi (`POST /api/v1/auth/refresh`).
2. **Home Screen Widget Dinamis (Merah vs Hijau)**
   - Menampilkan **Nama Akun**, perusahaan, status absen hari ini, waktu cek terakhir, dan tombol refresh.
   - **MERAH (`✕ BELUM ABSEN`)** jika belum isi → **HIJAU (`✓ SUDAH ABSEN`)** otomatis begitu terdeteksi sudah absen (baik dari HP maupun laptop).
3. **Kalender Kehadiran Interaktif per Periode**
   - Tampilan ringkas 7 hari terakhir yang bisa diperluas menjadi kalender penuh per periode magang lengkap dengan status kehadiran, nama tanggal merah, dan panel detail tanggal.
4. **Alarm Malam Cerdas + Live Check**
   - Default alarm pukul **21:00**, **22:30**, dan **23:30** (bisa diubah).
   - Tepat sebelum alarm berbunyi, aplikasi mengecek API MagangHub dulu—jika kamu sudah absen, widget berubah hijau dan alarm tidak jadi berbunyi.
5. **In-App Auto-Update (GitHub Releases)**
   - Aplikasi otomatis mengecek versi terbaru dari [Releases](https://github.com/assetdesign81-ops/monevreminder/releases/latest) dan menampilkan tombol **Download & Install** langsung dari dalam aplikasi.
