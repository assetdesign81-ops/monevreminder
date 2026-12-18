# MagangHub Reminder (Android)

Aplikasi Android native (**Kotlin + Jetpack Compose**) yang **melacak langsung akun MagangHub Monev Kemnaker** (`https://monev.maganghub.kemnaker.go.id/dashboard`), lengkap dengan **Home Screen Widget Merah/Hijau**, **alarm malam otomatis**, dan **cek update otomatis dari GitHub Releases**.

## Fitur Utama

1. **Tracking Akun Langsung (Login WebView SIAPkerja ID)**
   - Mengambil profil (`GET /api/v1/users/me`) dan status absen harian (`GET /api/v1/users/me/home`), termasuk deteksi **tanggal merah** (`is_holiday`) dan **hari libur** (`off_days`), serta silent refresh sesi (`POST /api/v1/auth/refresh`).
2. **Home Screen Widget Dinamis (Merah vs Hijau)**
   - Menampilkan **Nama Akun**, perusahaan, status absen hari ini, waktu cek terakhir, dan tombol refresh.
   - **MERAH (`✕ BELUM ABSEN`)** jika belum isi → **HIJAU (`✓ SUDAH ABSEN`)** otomatis begitu terdeteksi sudah absen (baik dari HP maupun laptop).
3. **Alarm Malam Cerdas + Live Check**
   - Default alarm pukul **21:00**, **22:30**, dan **23:30** (bisa diubah).
   - Tepat sebelum alarm berbunyi, aplikasi mengecek API MagangHub dulu—jika kamu sudah absen, widget berubah hijau dan alarm tidak jadi berbunyi.
4. **In-App Auto-Update (GitHub Releases)**
   - Aplikasi otomatis mengecek versi terbaru dari `https://github.com/assetdesign81-ops/monevreminder/releases/latest` dan menampilkan tombol **Download & Install** langsung dari dalam aplikasi.

## Cara Mengaktifkan Signed Release APK (Agar Lebih Bersih dari Play Protect)

Agar GitHub Actions membangun **Release APK** (`debuggable=false`, optimasi R8/ProGuard, dan signature tetap di setiap update sehingga bisa update menimpa tanpa uninstall), tambahkan 4 **Repository Secrets** di GitHub (`Settings > Secrets and variables > Actions > New repository secret`):

| Secret Name | Isi |
|---|---|
| `KEYSTORE_BASE64` | Isi file keystore (`.jks` atau `.p12`) dalam format Base64 |
| `KEYSTORE_PASSWORD` | Password keystore |
| `KEY_ALIAS` | Alias key (contoh: `maganghub`) |
| `KEY_PASSWORD` | Password key (sama dengan `KEYSTORE_PASSWORD` untuk `.p12`) |

### Cara buat keystore `.p12` di Windows PowerShell (tanpa perlu install JDK):

```powershell
$pass = "GantiPasswordKuatDisini123!"
$sec = ConvertTo-SecureString $pass -AsPlainText -Force
$cert = New-SelfSignedCertificate -Type Custom -Subject "CN=MagangHub Reminder" -FriendlyName "maganghub" -KeyAlgorithm RSA -KeyLength 2048 -HashAlgorithm SHA256 -NotAfter (Get-Date).AddYears(25) -CertStoreLocation "Cert:\CurrentUser\My"
Export-PfxCertificate -Cert $cert -FilePath "$env:USERPROFILE\maganghub-release.p12" -Password $sec
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\maganghub-release.p12")) | Set-Clipboard
```

Hasil Base64 otomatis tersalin ke clipboard → tinggal paste ke secret `KEYSTORE_BASE64`, lalu isi `KEYSTORE_PASSWORD` & `KEY_PASSWORD` dengan `$pass` dan `KEY_ALIAS` dengan `maganghub`. Simpan file `maganghub-release.p12` di tempat aman (jangan di-commit ke Git).
