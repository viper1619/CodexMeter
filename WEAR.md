# CodexMeter for Wear OS

Install the matching phone and watch APKs from the same build. The phone requires Android 12 or later and Google Play services. The watch requires Wear OS 3 or later. Open the phone app first, then open CodexMeter on the paired watch. The dashboard selects the most recently refreshed account per provider.

## Connect accounts

* **Codex** — Open Account, add Codex and complete device authorization in your browser. Use your passkey or security key when prompted. If device authorization is unavailable, keep your security settings in place. The watch shows Codex limits. Check ChatGPT Settings → Usage to confirm that your plan shares that allowance.
* **Antigravity** — On Windows use Node.js 24 LTS and the [official Antigravity CLI](https://antigravity.google/docs/getting-started/?app=antigravity&tab=cli). Sign in with agy and verify that `agy usage --json` reports Gemini percentages. The companion checks the project's build/tools/agy.exe first, then PATH.
* Run **companion/Start.cmd** on the PC. If the machine has multiple network adapters, run `companion\Start.cmd 192.168.1.42` with its actual private IPv4 address. Keep the window open. The phone needs to reach the PC on TCP 38471 over your private network. In Account, select Antigravity and paste the full private pairing code. Pair again if the IP changes.
* The pairing code grants read access to Gemini usage. Windows protects the persistent key with DPAPI in %LOCALAPPDATA%\CodexMeter.key. To revoke pairing, close the companion, remove that key and restart. The phone keeps the code in its encrypted session store. Provider credentials never go to the watch.

## On the watch

Tap a provider or swipe for its details. Tap again to return. Add the CodexMeter tile or select a complication in your watch face editor. An unavailable window has no reading. Quotas reported as one Gemini group stay grouped. The phone schedules background refresh about every 15 minutes. Android may defer it. Refresh Home on the phone for a new reading. At 30 minutes the watch labels data stale. Expired percentages disappear pending the next refresh.

Configure per-provider percentages and optional reset notifications under Settings → Alerts. Enable notifications and phone-to-watch notification mirroring. Reset alerts require a refresh confirming a new window.

## Build and verify

Set JAVA_HOME to the Android Studio JBR and ANDROID_HOME to your Android SDK. Use the included Windows Gradle wrapper.

```powershell
.\gradlew.bat :app:assembleDebug :wear:assembleDebug :app:testDebugUnitTest :shared:testDebugUnitTest :app:lintDebug :wear:lintDebug
node --test companion/test.mjs
.\scripts\personal-release.ps1
```

The release script creates a dedicated signing key in %LOCALAPPDATA%\CodexMeterSigning on first use. Keep this folder and the Windows account that protects its password for future updates. Release files are under each app's build/outputs/apk/release directory.

For the companion interoperability test, install the phone debug APK and its debug Android test APK on a phone emulator. Run `node companion/emulator-test.mjs emulator-5554` with that emulator's serial. The fixture binds to loopback and uses a one-time key.
