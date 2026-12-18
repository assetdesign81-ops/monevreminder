# MagangHub Reminder (Android)

Aplikasi Android native (**Kotlin + Jetpack Compose**) yang **melacak langsung akun MagangHub Monev Kemnaker** (`https://monev.maganghub.kemnaker.go.id/dashboard`), lengkap dengan **Home Screen Widget Merah/Hijau** dan **alarm malam otomatis** sampai kamu benar-benar mengisi absen harian.

## Cara Kerja & Fitur Utama

1. **Login Langsung via WebView SIAPkerja ID (Tanpa Simpan Password)**
   - Tekan **Login Akun MagangHub** di aplikasi → login seperti biasa di halaman resmi SIAPkerja ID.
   - Aplikasi otomatis mengambil profilmu (`GET /api/v1/users/me`) dan status absen harian (`GET /api/v1/users/me/home`), termasuk deteksi **tanggal merah** (`is_holiday`) dan **hari libur posisi** (`off_days`), serta silent refresh sesi (`POST /api/v1/auth/refresh`).

2. **Home Screen Widget Dinamis (Merah vs Hijau)**
   - Menampilkan **Nama Akun sesuai MagangHub**, perusahaan, status absen hari ini, waktu sinkronisasi terakhir, dan tombol refresh cepat.
   - **MERAH (`✕ BELUM ABSEN`)** jika hari ini kamu belum mengisi laporan harian.
   - **HIJAU (`✓ SUDAH ABSEN`)** otomatis begitu kamu sudah mengisi absen (baik lewat HP maupun lewat laptop/PC!).
   - **TEAL (`TANGGAL MERAH / HARI LIBUR`)** saat hari libur/akhir pekan.
   - Bisa dipasang langsung lewat tombol **"Pasang Widget ke Layar Utama"** di dalam aplikasi.

3. **Alarm Malam Otomatis + Live Check Sebelum Berbunyi**
   - Default aktif setiap hari kerja pada pukul **21:00 (Utama)**, **22:30 (Susulan)**, dan **23:30 (Mendesak)** sebelum deadline **23:59 WIB** (bisa ditambah/ubah/hapus).
   - Sinkronisasi otomatis di background setiap **30 menit** via `WorkManager`.
   - **Tepat sebelum alarm berbunyi**, aplikasi mengecek langsung ke API MagangHub—jika kamu sudah absen (misal dari laptop), widget langsung berubah **hijau** dan alarm **tidak jadi berbunyi**.

## Cara Build & Install `.apk` ke HP Android

### Opsi 1 — Tanpa Install Android Studio (via GitHub Actions)

1. Push isi folder `maganghub-reminder-android` ke repository GitHub (branch `main`).
2. Buka tab **Actions** → workflow **Build MagangHub Reminder APK** akan otomatis menjalankan unit test dan menghasilkan `app-debug.apk`.
3. Unduh artifact **`maganghub-reminder-debug-apk`**, ekstrak, lalu install `app-debug.apk` di HP Android-mu.

### Opsi 2 — Build Lokal via Android Studio

1. Buka folder `maganghub-reminder-android` di **Android Studio** (Android SDK API 35, JDK 17).
2. Tunggu Gradle Sync selesai, lalu klik **Run** atau **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Tips Setelah Install di HP

1. Buka aplikasi → klik **Login Akun MagangHub** dan masuk dengan akun SIAPkerja ID-mu.
2. Izinkan **Notifikasi** (Android 13+) dan **Alarm & Pengingat** (Android 12+).
3. Klik **Pasang Widget ke Layar Utama** untuk menaruh widget merah/hijau di Home Screen.
4. Atur optimasi baterai aplikasi **MagangHub Reminder** ke **Tidak Dibatasi / Unrestricted** agar background sync & alarm malam selalu akurat.
