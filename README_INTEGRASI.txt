=== RoyTurbo 12C Add-on: Auto-Optimize + Fan Turbo + Quick Pop-Up ===

Isi paket ini:
1. app/src/main/java/com/royvan/royturbo12c/utils/FreeformLauncher.kt
   -> Meluncurkan WhatsApp, TikTok, Instagram, dan Threads dalam mode Pop-Up / Freeform Window.
   -> Prioritas 1 via Shizuku (`am start --windowingMode 5`), Prioritas 2 fallback ActivityOptions.setLaunchBounds().

2. app/src/main/java/com/royvan/royturbo12c/service/GameTurboOverlayService.kt
   -> Foreground Service deteksi game (UsageStatsManager).
   -> Menampilkan animasi overlay "FAN TURBO • OPTIMIZING" saat masuk game.
   -> Menampilkan side handle transparan di sisi kiri layar untuk membuka panel pop-up WhatsApp, TikTok, Instagram, Threads.

3. AndroidManifest_patch.xml
   -> Potongan XML izin & registrasi service untuk digabungkan ke AndroidManifest.xml proyek utama.

Cara pakai di Android Studio / Agent AI:
- Ekstrak folder ini ke root proyek RoyTurbo12C (timpa/gabungkan folder `app/`).
- Gabungkan isi `AndroidManifest_patch.xml` ke `app/src/main/AndroidManifest.xml`.
- Di MainActivity / tombol UI, jalankan service dengan:
    startForegroundService(Intent(context, GameTurboOverlayService::class.java))
- Pastikan di Redmi 12C sudah mengaktifkan:
  1. Izin "Tampilkan di atas aplikasi lain" (Display over other apps)
  2. Izin "Akses penggunaan" (Usage Access)
  3. Opsi Pengembang -> Aktifkan jendela bentuk bebas (Enable freeform windows)
- Build APK dengan `./gradlew assembleDebug`.
