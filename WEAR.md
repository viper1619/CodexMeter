# CodexMeter for Wear OS

Install the matching phone and watch APKs from the same build. The phone requires Android 12 or later and Google Play services. The watch requires Wear OS 3 or later. Open the phone app first, then open CodexMeter on the paired watch. The dashboard selects the most recently refreshed account per provider.

## Tested setup on Pixel Watch 5

This setup used a Windows PC, an Android phone and a Pixel Watch 5. Codex sign-in succeeded with Advanced Account Security enabled. Antigravity pairing succeeded by copying the complete code from the Windows companion into the phone.

### Install the two APKs

1. Install the phone APK on Android. Use the watch APK signed with the same key. See [Build and verify](#build-and-verify) for local builds.
2. On the watch, open **Developer options → Wireless debugging → Pair new device**. Connect the PC and watch to the same Wi-Fi.
3. From Android SDK Platform Tools, run `adb pair WATCH_IP:PAIRING_PORT` and enter the temporary code when prompted. Replace the placeholders with the values on the pairing screen.
4. Run `adb devices -l`. The watch connected automatically in this setup. If it is missing, run `adb connect WATCH_IP:DEBUG_PORT` using the address on the main Wireless debugging screen. The pairing and connection ports can differ.
5. Run `adb -s WATCH_SERIAL install -r "path/to/wear-release.apk"` using the serial from the device list and the actual APK path. Open CodexMeter on the watch. You can turn off wireless debugging after installation.

### Connect Codex

1. On the phone, open **Accounts → Add account → Codex** and follow the browser prompt.
2. If Continue is disabled and OpenAI asks you to enable device code sign-in, open **ChatGPT on the web → Settings → Security**. Enable **Device code sign-in for Codex, Excel, PowerPoint, and Word**. Leave Advanced Account Security enabled.
3. Return to CodexMeter and start a fresh Codex sign-in. Approve the code you just requested in your browser. The app initiates this flow, so you can skip the terminal command mentioned on the error page.
4. Refresh the phone dashboard. Check ChatGPT **Settings → Usage** to confirm whether your plan shares the Codex allowance. A weekly-only account should show one weekly reading.

See [OpenAI's device-code instructions](https://learn.chatgpt.com/docs/auth) for personal and managed accounts.

### Pair Antigravity

1. On Windows, use Node.js 24 LTS and the [official Antigravity CLI](https://antigravity.google/docs/getting-started/?app=antigravity&tab=cli). The companion checks `build\tools\agy.exe` first, then PATH. Sign in through the CLI.
2. Run [`agy usage --json`](https://antigravity.google/docs/cli/commands/usage/) or `.\build\tools\agy.exe usage --json` from the project folder. Check for Gemini percentages. The tested account returned five-hour and weekly limits for one shared Gemini group.
3. Connect the phone and PC to the same private Wi-Fi. Run `companion\Start.cmd` and keep its window open. If it selects the wrong adapter, use `ipconfig` to find the Wi-Fi IPv4 address and run `companion\Start.cmd 192.168.1.42`, substituting that address.
4. On the phone, open **Accounts → Add account → Antigravity**. Paste the **entire line** in the format `PC_IP:PRIVATE_KEY`, including the colon. Tap **Verify and Save**. The six-digit watch pairing code is only for ADB.
5. Refresh Home and compare the readings with the CLI. If verification fails, check that the PC is awake, the companion is running and the phone can reach the PC on TCP 38471. Pair again if the PC address changes. Codex refresh works independently of this PC connection.

Keep the pairing code private. It grants read access to Gemini usage. Windows protects the persistent key with DPAPI in `%LOCALAPPDATA%\CodexMeter.key`. To revoke pairing, close the companion, remove that key and restart. The phone keeps the code in its encrypted session store. Only quota readings and timestamps go to the watch.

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
