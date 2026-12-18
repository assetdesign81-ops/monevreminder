# MagangHub Reminder (Android)

Aplikasi Android native (**Kotlin + Jetpack Compose**) yang **melacak langsung akun MagangHub Monev Kemnaker** (`https://monev.maganghub.kemnaker.go.id/dashboard`), lengkap dengan **Home Screen Widget Merah/Hijau**, **Draft Laporan + Auto-Fill**, **Kalender Kehadiran & Baca Laporan Lama**, **Notifikasi Persetujuan Mentor & Pengumuman**, **alarm malam otomatis**, dan **auto-update dari GitHub Releases**.

## Fitur Utama

1. **Tracking Akun Langsung (Login WebView SIAPkerja ID)**
   - Mengambil profil (`GET /api/v1/users/me`), status absen harian (`GET /api/v1/users/me/home`), dan tanggal merah sesuai lokasi magang, serta silent refresh sesi (`POST /api/v1/auth/refresh`).
2. **Home Screen Widget Dinamis (Merah vs Hijau)**
   - Menampilkan **Nama Akun**, perusahaan, status absen hari ini, waktu cek terakhir, dan tombol refresh.
   - **MERAH (`✕ BELUM ABSEN`)** jika belum isi → **HIJAU (`✓ SUDAH ABSEN`)** otomatis begitu terdeteksi sudah absen (baik dari HP maupun laptop).
3. **Draft Laporan Harian + Auto-Fill WebView**
   - Tulis catatan harian di 3 kolom (*Aktivitas, Pembelajaran, Kendala*) lengkap dengan penghitung **min. 100 karakter**, tombol salin, dan **Auto-Fill** langsung ke form laporan MagangHub di WebView.
4. **Kalender Kehadiran per Periode + Baca Laporan Lama**
   - Ringkasan 7 hari terakhir yang bisa diperluas menjadi kalender penuh per periode magang; tap tanggal mana saja untuk melihat status, nama tanggal merah, serta **isi laporan harian yang sudah dikirim**.
5. **Notifikasi Persetujuan Mentor & Pengumuman MagangHub**
   - Notifikasi otomatis saat laporan *Menunggu* berubah jadi **Disetujui** atau **Perlu Revisi**, serta kartu **Pengumuman MagangHub** terbaru.
6. **Alarm Malam Cerdas + Auto-Update Pop-Up**
   - Default alarm pukul **21:00**, **22:30**, dan **23:30** dengan live check API sebelum berbunyi.
   - Pop-up update otomatis muncul saat membuka aplikasi (plus notifikasi background) begitu rilis baru tersedia di [Releases](https://github.com/assetdesign81-ops/monevreminder/releases/latest).
