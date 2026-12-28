# RoyTurbo 12C — Source Pack (Agent Build & Crosscheck Guide)

Native **Java + Android XML** Game Turbo, Zero-Latency Network Tweaker & Floating HUD engineered specifically for **Xiaomi Redmi 12C** (`earth` / MediaTek Helio G85 MT6769Z / Mali-G52 MC2 / 720×1650 @ 60Hz).

- **No Root**
- **No Shizuku**
- **No Bloatware Disabler** (by design; uses safe non-root `killBackgroundProcesses` + optional opt-in `AccessibilityService` Force-Stop Queue supporting English `"Force stop"` and Indonesian `"Paksa berhenti"`)
- **Zero-Latency Local Firewall (`VpnService`)**: Selected games, RoyTurbo itself, optional Google Play Services (`com.google.android.gms`/`gsf`), and optional WhatsApp call `addDisallowedApplication()` so games bypass the VPN directly at kernel speed (0ms proxy overhead), while all other background apps are routed into a local TUN sinkhole and dropped cleanly.

---

## Project Stack
- **Language:** Java 17
- **UI:** Native Android XML + custom Canvas Views (`CyberGaugeView`, `PingGraphView`, `CrosshairOverlayView`, `RadarPulseView`)
- **AGP:** `8.5.2` | **Gradle:** `8.7` | **compileSdk/targetSdk:** `34` | **minSdk:** `26`
- **Dependencies:** AndroidX AppCompat, Material, ConstraintLayout, RecyclerView, Core (zero fragile third-party chart/blur libs)

---

## Build Steps for Agent
> Note: `gradle-wrapper.jar` / `gradlew` binary scripts are intentionally omitted from this source archive so nothing binary is faked.

1. Open `RoyTurbo12C/` in Android Studio **or** run locally with Gradle 8.7+ installed:
   ```bash
   gradle wrapper --gradle-version 8.7
   ./gradlew assembleDebug
   ```
2. Run lint & check compilation warnings:
   ```bash
   ./gradlew lintDebug
   ```
3. Optional **strict Redmi 12C hardware lock**:
   In `app/build.gradle`, flip:
   ```groovy
   buildConfigField "boolean", "STRICT_REDMI_12C_ONLY", "true"
   ```
   Currently set to `"false"` so emulators and non-12C devices run cleanly in **LAB MODE** with a clear banner during testing/crosscheck.

---

## Agent Crosscheck Checklist
1. **Verify `AndroidManifest.xml`:**
   - `FOREGROUND_SERVICE_SPECIAL_USE` + `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" .../>` declared on both `GameFirewallVpnService` and `TurboOverlayService` for Android 14 (API 34).
   - `BIND_VPN_SERVICE` and `BIND_ACCESSIBILITY_SERVICE` properly attached.
2. **Verify `GameFirewallVpnService.java`:**
   - Calls `addDisallowedApplication()` ONLY (never mixes with `addAllowedApplication()`).
   - Properly closes `ParcelFileDescriptor` and interrupts sinkhole thread in `onRevoke()` / `onDestroy()`.
   - Also check Android 14 `ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE` guard.
3. **Verify `TurboOverlayService.java`:**
   - Checks `Settings.canDrawOverlays(this)` before adding any `TYPE_APPLICATION_OVERLAY` window.
   - Stops `Choreographer.FrameCallback` and telemetry `Handler` when collapsed or destroyed.
   - Crosshair window has `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE` so gameplay touches pass straight through.
4. **Verify `ForceStopAccessibilityService.java`:**
   - Completely idle unless `startQueue()` is explicitly triggered by the user.
   - Matches both `"force stop"` / `"ok"` and `"paksa berhenti"` / `"oke"` on MIUI/HyperOS Indonesia builds.
   - Includes a 3.5s per-app safety timeout so the queue never gets stuck.
5. **UI / UX & Runtime Checks on Redmi 12C:**
   - Check status bar/navigation bar edge insets on MIUI/HyperOS 13–14 (720×1650 density).
   - Verify MIUI **Display pop-up windows while running in the background** & **Unrestricted Battery** shortcuts inside the `RIG` tab work cleanly on Redmi 12C.
   - Confirm `android:tint` lint advice (replace with `app:tint` only if lint complains; `minSdk 26` natively supports `android:tint`).

---

## File Map
- `app/src/main/java/com/royturbo/redmi12c/RoyTurboApp.java`
- `app/src/main/java/com/royturbo/redmi12c/core/`
  - `Redmi12CProfile.java` — Redmi 12C (`earth` / MT6769Z) verification, RAM/thermal baselines, MIUI/HyperOS deep links
  - `TurboPrefs.java` — preferences & save/restore state for DND/brightness
  - `DeviceMonitor.java` — RAM, Helio G85 CPU cluster freqs (A55/A75), battery temp, storage, Wi-Fi link speed
  - `NetworkPresets.java` — Cloudflare/Google/Quad9/OpenDNS/AdGuard + real TCP:53 RTT probe
  - `AppScanner.java` — installed app scanner + game classifier
  - `BoosterEngine.java` — RAM sweep, DND, Brightness Lock, Wi-Fi Low-Latency Lock, WakeLock, Restore All
- `app/src/main/java/com/royturbo/redmi12c/service/`
  - `GameFirewallVpnService.java` — zero-latency local sinkhole firewall
  - `TurboOverlayService.java` — floating Game Turbo sidebar + FPS tracker + crosshair
  - `ForceStopAccessibilityService.java` — opt-in force-stop queue (EN + ID)
- `app/src/main/java/com/royturbo/redmi12c/ui/`
  - `MainActivity.java` — 4-tab HUD (`HUD` / `GAMES` / `NET` / `RIG`)
  - `adapter/GameCardAdapter.java`
  - `adapter/AppToggleAdapter.java`
  - `view/CyberGaugeView.java`, `PingGraphView.java`, `CrosshairOverlayView.java`, `RadarPulseView.java`
