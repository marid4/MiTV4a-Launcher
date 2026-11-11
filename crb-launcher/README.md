# CleanYourTV Launcher Mod  Edisi Jadwal Sholat Kota Cirebon & Match Football

Project ini adalah hasil modifikasi dari [Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) (`com.crb.tv` v3.4) yang telah dilengkapi dengan:

1. ** Jadwal Sholat Kota Cirebon & Ciayumajakuning (Standar Kemenag RI)**
   - Menampilkan 6 waktu sholat harian (**Imsak, Subuh, Dzuhur, Ashar, Maghrib, Isya**) langsung di beranda TV lengkap dengan **hitung mundur (countdown) detik-demi-detik** menuju waktu adzan berikutnya.
   - Menggunakan perhitungan astronomi **Kemenag RI / MABIMS** (Subuh -20, Isya -18, Ashar Syafi'i, Ihtiyat +2 menit) dengan koordinat default **Kota Cirebon (-6.7320, 108.5523, WIB / UTC+7)** sehingga **tetap akurat 100% meskipun TV sedang offline**.
   - Mendukung sinkronisasi otomatis ke **API Aladhan (Method 20 = Kemenag RI)** saat TV terhubung ke Wi-Fi.
   - Klik kartu atau pill ** Sholat Cirebon** untuk melihat jadwal lengkap hari ini (termasuk Terbit & Dhuha), tabel jadwal 14 hari ke depan, serta mengganti wilayah ke **Kota Cirebon, Kabupaten Cirebon (Sumber), Indramayu, Majalengka, atau Kuningan**.
   - Terintegrasi ke dalam **ClockDream Screensaver** (jam & jadwal sholat bergeser tiap menit agar layar TV aman dari burn-in).

2. ** Jadwal Match Football (Live Score & Kick-off WIB)**
   - Menampilkan kartu jadwal pertandingan sepak bola bergilir (ticker otomatis setiap 8 detik) di beranda TV dengan indikator warna kompetisi.
   - Mencakup **BRI Liga 1 Indonesia (`idn.1`), English Premier League (`eng.1`), UEFA Champions League (`uefa.champions`), LaLiga Spanyol (`esp.1`), Serie A Italia (`ita.1`), dan Kualifikasi Timnas Indonesia**.
   - Mendukung sinkronisasi jadwal & live score otomatis dari **Public ESPN Soccer API** serta dilengkapi jadwal bawaan (offline fallback) dalam zona waktu **WIB (UTC+7)**.
   - Klik kartu atau pill ** Match Football** untuk membuka daftar seluruh jadwal pertandingan dan tombol refresh live score.

---

##  Cara Build menjadi APK Menggunakan HP Android

Anda dapat melakukan build project ini menjadi file `.apk` langsung dari HP Android menggunakan **3 metode** berikut (tanpa PC/Laptop):

### Metode 1: Build via GitHub Actions di Browser HP (Paling Mudah & Tanpa Install Aplikasi Berat)
Karena repo ini sudah dilengkapi file `.github/workflows/build-apk.yml`, server GitHub akan meng-compile APK untuk Anda secara gratis:
1. Buka [github.com/new](https://github.com/new) di browser HP (Chrome/Safari) dan buat repository baru (misalnya `cleanyourtv-cirebon-mod`).
2. Upload seluruh isi folder project ini ke repository tersebut (atau push lewat aplikasi Git/Termux di HP).
3. Buka tab **Actions** di repository GitHub Anda dari browser HP, pilih workflow **Build CleanYourTV Cirebon & Football APK**, lalu ketuk **Run workflow**.
4. Tunggu sekitar 12 menit hingga centang hijau  muncul.
5. Scroll ke bagian **Artifacts** di halaman workflow tersebut, lalu unduh **`CleanYourTV-Cirebon-Football-APK.zip`** yang berisi `CleanYourTV-Cirebon-Football-release.apk` dan `CleanYourTV-Cirebon-Football-debug.apk`.

### Metode 2: Build Lokal di HP Menggunakan Aplikasi **Termux**
Jika ingin meng-compile langsung di dalam HP Android Anda:
1. Pasang aplikasi **Termux** (disarankan versi F-Droid / GitHub).
2. Ekstrak file ZIP project ini ke folder Download HP, lalu jalankan perintah berikut di Termux:
   ```bash
   termux-setup-storage
   cp -r ~/storage/downloads/cleanyourtv-cirebon-mod ~/
   cd ~/cleanyourtv-cirebon-mod
   chmod +x build-di-hp-termux.sh
   ./build-di-hp-termux.sh
   ```
3. Script `build-di-hp-termux.sh` akan otomatis menginstal `openjdk-17`, `gradle`, `android-tools`, mengompilasi APK, dan menyalin hasilnya ke `~/storage/downloads/CleanYourTV-Cirebon-Football-release.apk`.

### Metode 3: Build Menggunakan Aplikasi **AndroidIDE** atau **CodeAssist** di HP
1. Buka aplikasi **AndroidIDE** di HP Android Anda.
2. Pilih **Open Existing Project** lalu arahkan ke folder `cleanyourtv-cirebon-mod`.
3. Tekan tombol **Run / Build Release APK** di bagian atas layar. File APK akan tersedia di `launcher/app/build/outputs/apk/release/app-release.apk`.

---

##  Cara Pasang APK dari HP ke Android TV / Google TV (Tanpa Kabel)

1. Di TV Anda, aktifkan **Developer Options**  nyalakan **USB Debugging / Wireless Debugging**, lalu catat alamat IP Wi-Fi TV (contoh: `192.168.1.50`).
2. Dari HP Android, Anda bisa memakai aplikasi **Bugjaeger Mobile ADB**, **Easy Fire Tools**, **Send Files to TV**, atau langsung dari **Termux**:
   ```bash
   adb connect 192.168.1.50:5555
   adb install -r hasil-apk/CleanYourTV-Cirebon-Football-release.apk
   adb shell cmd package set-home-activity --user 0 com.crb.tv/.MainActivity
   adb shell am start -n com.crb.tv/.MainActivity
   ```
