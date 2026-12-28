# RoyTurbo 12C (Redmi 12C Performance & RAM Optimizer)

Aplikasi Android native berbasis **Kotlin + Jetpack Compose** yang dirancang khusus untuk **Xiaomi Redmi 12C (MediaTek Helio G85 / MT6768, RAM 3GB/4GB, penyimpanan eMMC 5.1)**.

## Fitur Utama
1. **Telemetri Perangkat Real-Time**: Memantau penggunaan RAM, suhu baterai, kapasitas sisa penyimpanan, dan deteksi chipset Helio G85 (`mt6768`).
2. **One-Tap RAM & Cache Boost**: Membersihkan proses latar belakang standar serta memangkas cache aplikasi sistem (`pm trim-caches`).
3. **3 Profil Performa**:
   - **Hemat & Harian**: Mengembalikan skala animasi ke `1.0x` dan mode hemat standar.
   - **Turbo Helio G85**: Skala animasi `0.5x`, trim cache global, dan kompilasi ART `speed-profile`.
   - **Gaming MLBB / PUBG**: Mode Turbo + menghentikan aplikasi sosial media berat di latar belakang sebelum bermain.
4. **Kontrol Joyose & PowerKeeper (via Shizuku)**: Menonaktifkan sementara `com.xiaomi.joyose` dan `com.miui.powerkeeper` tanpa akses root untuk mencegah *thermal throttling* / pembatasan FPS agresif.
5. **App Force-Stop Manager**: Daftar aplikasi pengguna terinstal untuk dihentikan secara cepat sebelum sesi gaming.

## Cara Build APK
1. Ekstrak `RoyTurbo12C.zip` dan buka folder `RoyTurbo12C` di **Android Studio** (Jellyfish / Koala atau versi lebih baru) dengan **JDK 17**.
2. Tunggu proses Gradle Sync selesai.
3. Pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. Untuk mengaktifkan fitur lanjutan di Redmi 12C tanpa root, instal aplikasi **Shizuku** dan aktifkan melalui *Wireless Debugging*.
