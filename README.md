# KING VPN

**KING VPN** is a native Android VPN client written in Kotlin and Jetpack Compose with a **Persian (RTL) Liquid Glass** interface, encrypted local configuration storage, and real VPN tunneling powered by **`xray-rust-mobile`**.

## کانفیگ‌های آماده — Telegram Config Channels

اگر کانفیگ خوب می‌خواهید از این دو کانال تلگرامی استفاده کنید:

- [@ConfingV2RaayNG](https://t.me/ConfingV2RaayNG)
- [@v2rayngvpn](https://t.me/v2rayngvpn)

**Looking for good configs?** Use these two Telegram channels: [@ConfingV2RaayNG](https://t.me/ConfingV2RaayNG) and [@v2rayngvpn](https://t.me/v2rayngvpn).

## Key Features

- **Real VPN Engine (`io.github.aimalygin:xray-rust-mobile:0.12.0`, MPL 2.0)**
  - Subclasses `XrayVpnService` (Android `VpnService`) with `foregroundServiceType="specialUse"`.
  - Real TUN interface setup, DNS server injection, optional IPv6 routing (`::/0`), automatic network-change rebinding, startup connectivity probe, and clean teardown.
  - Genuine connection states only: `قطع شده` (Disconnected), `در حال اتصال` (Connecting), `متصل شد` (Connected), `در حال قطع اتصال` (Disconnecting), and `خطای اتصال` (Connection Error).
  - Live download/upload speeds, byte totals, flow counts, and packet counters read directly from `xrayVpnRuntimeSnapshot().tunStats` — zero fabricated speeds, timers, or latencies.

- **Configuration Management & Import**
  - Supported by the embedded `xray-rust-mobile` importer: `VLESS`, `VMess`, `Trojan`, `Shadowsocks (2022)`, `Hysteria 2`, `WireGuard`, `SOCKS5`, and `HTTP`.
  - Import from Clipboard, live QR code scanner (CameraX + ML Kit Barcode Scanning), gallery QR image (zero-permission Android Photo Picker), pasted single/multi-line links, Base64 HTTPS subscription URLs (SSRF-guarded), and validated Manual Entry (`VLESS`, `VMess`, `Trojan`, `Shadowsocks`).
  - SHA-256 fingerprint duplicate detection, search, protocol filters, sorting, rename, delete, and real TCP handshake latency measurement (`ServerLatencyTester`).

- **Security**
  - All server URIs and compiled Xray JSON payloads are encrypted at rest with **Android Keystore AES-256-GCM** (`AndroidKeystoreCryptoManager`).
  - Android cloud backup & device transfer excluded for local databases and preferences (`allowBackup="false"`, `usesCleartextTraffic="false"`).
  - `ConnectionErrorMapper` scrubs UUIDs, share URIs, and keys from error messages before display.
  - No private configurations are uploaded externally.

- **UI & UX**
  - Deep navy / obsidian black / electric blue / cyan **Liquid Glass** theme with 3 selectable variants (`شیشه‌ای تیره`, `مشکی شبانه OLED`, `آبی اقیانوسی`).
  - Fully RTL Persian (`Vazirmatn` + `JetBrains Mono` bundled locally in `res/font/`) with live switch to English LTR.
  - Custom adaptive launcher icon and floating glass bottom navigation (`خانه`, `سرورها`, `آمار`, `تنظیمات`).

## Architecture

```
app/src/main/java/com/example/
├── KingVpnApp.kt & AppContainer.kt   # Application bootstrap & constructor DI
├── MainActivity.kt                   # Edge-to-edge RTL/LTR shell, VPN permission flow, Navigation
├── model/                            # Protocols, connection states, error sanitizer
├── security/CryptoManager.kt         # Android Keystore AES-256-GCM & SHA-256 fingerprinting
├── parser/                           # ConfigParser, CountryFlagHelper, xray-rust compiler bridge
├── data/                             # Room encrypted DB, ServerRepository, DataStore settings
├── vpn/                              # KingVpnService, VpnEngineManager, BootReceiver, LatencyTester
├── util/SpeedFormatter.kt            # Real byte/speed/duration/timestamp formatters
└── ui/                               # Theme, Liquid Glass components, ViewModel, 5 screens
```

## Build & Test Instructions

1. Open the project in Android Studio (JDK 11+, Gradle wrapper included).
2. Ensure internet access to Maven Central / Google Maven to fetch `io.github.aimalygin:xray-rust-mobile:0.12.0` and `com.google.mlkit:barcode-scanning:17.3.0`.
3. Run unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
5. Release APK requires signing credentials (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` environment variables).

## Limitations & Notes

- Only use authorized VPN servers and configurations.
- `KingVpnService` verifies real connectivity using a startup probe; if the target server refuses the handshake or is unreachable, the app reports `خطای اتصال` with the sanitized engine error rather than simulating a connected state.
- `Start on Boot` requires the user to have granted Android VPN permission at least once before reboot.
- Real end-to-end tunnel verification requires a physical Android device or emulator with network access to a live authorized proxy endpoint.
