# MuseHolder

Aplikasi Android untuk mengelola **banyak akun Muse** dalam satu tempat —
terinspirasi aplikasi "MuseHolder" di postingan Facebook Fikri Geleng.
Satu aplikasi, banyak agent: tambah akun, pindah akun, lihat inbox dan
tugas tiap agent, dan chat dengan agent akun itu.

> **Bukan aplikasi resmi Meta / Muse.** Proyek ini tidak berafiliasi
> dengan Meta. Pakai dengan risiko sendiri — Muse tidak menyediakan API
> publik untuk aplikasi pihak ketiga, jadi bagian API di sini bersifat
> *best-effort* (lihat "Status & yang belum diuji").

## Fitur

- **Manajemen akun** — tambah, hapus, dan pindah akun Muse. Tiap akun
  menyimpan nama tampilan + cookie sesi.
- **Dashboard** — daftar akun dengan status (Aktif / Tersimpan),
  preview obrolan terakhir, dan hitungan tugas tiap agent.
- **Chat per akun** — kirim pesan ke agent Muse akun itu lewat client
  API berbasis cookie (pola MusangAPI).
- **WebView fallback** — kalau API gagal, buka Muse web asli di dalam
  aplikasi, sudah login dengan cookie akun itu.
- **Riwayat chat lokal** — obrolan tersimpan sebagai file JSON di
  penyimpanan internal aplikasi (privat, tidak diunggah ke mana pun).

## Keamanan cookie

Cookie sesi = kata sandi akun. Siapa pun yang punya cookie itu bisa
bertindak sebagai akun tersebut. Karena itu:

- Cookie **dimasukkan sendiri oleh pengguna** di layar "Tambah Akun"
  (ada kolom input di dalam aplikasi). Aplikasi tidak pernah meminta
  cookie lewat chat, file, atau cara lain.
- Cookie disimpan **terenkripsi di HP** pakai `EncryptedSharedPreferences`
  (AES-256, kunci di Android Keystore). `android:allowBackup="false"`
  supaya cookie tidak ikut ke backup cloud.
- Cookie **tidak pernah ditampilkan** lagi setelah disimpan (kolomnya
  bertipe password) dan **tidak pernah di-log**.
- Cookie **hanya dikirim ke server Muse sendiri** (`https://muse.ai`),
  lewat HTTPS. Aplikasi tidak pernah mengirim cookie ke server lain.

Jangan bagikan cookie kamu ke siapa pun, termasuk ke chat AI.

## Cara pakai

1. Install APK (lihat "Cara build" di bawah) dan buka MuseHolder.
2. Tekan **+** / "Tambah Akun".
3. Isi **Nama tampilan** (misalnya "Akun Utama").
4. Isi **Cookie sesi Muse**:
   - Buka `muse.ai` di browser HP (mode desktop) dan login ke akun
     Muse yang mau ditambah.
   - Buka alat developer browser → Application/Storage → Cookies →
     `muse.ai`.
   - Salin nilai cookie sesi, lalu tempel di kolom ini.
5. Tekan **Simpan Akun**. Akun muncul di dashboard.
6. Tekan **Chat** untuk ngobrol dengan agent akun itu. Kalau API
   gagal, tekan **Buka Web** untuk lanjut di Muse web asli (sudah login).

## Cara build (gratis)

### Opsi 1 — GitHub Actions (tanpa install apa pun)

1. Buat repo baru di GitHub (misalnya `museholder`), lalu push semua
   file proyek ini ke repo itu.
2. Buka tab **Actions** di repo — workflow `Build debug APK` jalan
   otomatis tiap push.
3. Kalau sudah hijau, unduh artifact **`museholder-debug-apk`**,
   install APK-nya di HP.

### Opsi 2 — Android Studio

1. Buka Android Studio → **Open** → pilih folder proyek ini.
2. Biarkan Gradle sync selesai (butuh internet untuk unduh dependency).
3. Pilih perangkat/emulator, lalu **Run ▶** (atau `Build → Build
   APK(s)` untuk APK debug).

Persyaratan: Android Studio Hedgehog (2023.1.1) atau lebih baru, JDK 17,
`minSdk 26` (Android 8.0+).

> **Catatan:** `gradle/wrapper/gradle-wrapper.jar` sengaja tidak ada di
> repo ini (file biner). Untuk Android Studio, hasilkan ulang dengan
> menjalankan `gradle wrapper` sekali di folder proyek (butuh Gradle
> terpasang), atau unduh jar-nya dari distribusi Gradle dan taruh di
> `gradle/wrapper/`. GitHub Actions tidak butuh file ini karena memakai
> Gradle yang dipasang langsung.

## Status & yang belum diuji

Jujur saja — proyek ini **dibuat lengkap, tapi belum pernah di-build
dan belum pernah diuji di HP**. Yang sudah ada:

- Struktur proyek Android lengkap (Gradle, manifest, tema, ikon).
- Layar dashboard, tambah akun, chat, dan WebView.
- Penyimpanan akun terenkripsi dan riwayat chat lokal.
- Client API berbasis cookie + workflow GitHub Actions.

Yang **masih harus diuji di HP**:

- **Build pertama** — lewat GitHub Actions atau Android Studio. Kalau
  ada error dependency/versi, sesuaikan versi di `app/build.gradle.kts`.
- **Login cookie** — apakah cookie sesi yang disalin dari browser
  benar-benar membuat WebView dan API login sebagai akun itu.
- **Endpoint API** — path di `MuseApiConfig` (`SEND_MESSAGE_PATH`,
  `CONVERSATIONS_PATH`) adalah **placeholder best-effort** mengikuti
  pola MusangAPI. Endpoint asli Muse tidak didokumentasikan dan bisa
  berubah. Cara memastikan: buka `muse.ai` di browser, pantau request
  jaringan saat mengirim pesan chat, lalu sesuaikan path + bentuk
  request di `app/src/main/java/com/museholder/app/data/MuseApiConfig.kt`.
  Sampai endpoint itu terverifikasi, **WebView adalah jalur yang bisa
  diandalkan**, dan chat API akan menampilkan pesan error yang jelas
  kalau gagal.

## Struktur proyek

```
museholder/
├── README.md
├── .gitignore
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradle/wrapper/
│   ├── gradle-wrapper.jar
│   └── gradle-wrapper.properties
├── .github/workflows/build.yml     # Build APK debug gratis
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/museholder/app/
        │   ├── MainActivity.kt
        │   ├── MuseHolderApp.kt
        │   ├── data/
        │   │   ├── Account.kt            # Model akun + chat
        │   │   ├── AccountStore.kt       # Akun di EncryptedSharedPreferences
        │   │   ├── MuseApiConfig.kt      # Endpoint API (mudah diubah)
        │   │   ├── MuseApiClient.kt      # Client API berbasis cookie (OkHttp)
        │   │   └── ChatRepository.kt     # Riwayat chat lokal + kirim pesan
        │   ├── viewmodel/
        │   │   ├── DashboardViewModel.kt
        │   │   └── ChatViewModel.kt
        │   └── ui/
        │       ├── AppNav.kt             # Navigasi (dashboard/chat/web)
        │       ├── DashboardScreen.kt
        │       ├── AddAccountScreen.kt
        │       ├── ChatScreen.kt
        │       ├── WebViewScreen.kt
        │       └── theme/Theme.kt
        └── res/
            ├── values/ (strings, themes, colors)
            ├── drawable/ic_launcher_foreground.xml
            └── mipmap-anydpi-v26/ (ikon adaptif)
```

## Teknologi

Kotlin, Jetpack Compose (Material 3), Navigation Compose, OkHttp,
`androidx.security:security-crypto` (EncryptedSharedPreferences),
Gradle 8.5, Android Gradle Plugin 8.3.2, `minSdk 26`, `targetSdk 34`.
