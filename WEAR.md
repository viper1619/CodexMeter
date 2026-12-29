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

### Local network access on Android 17 and later

Antigravity and Home Assistant connect to devices on your Wi-Fi. When prompted in CodexMeter, tap **Allow local network access** and grant **Nearby devices**. Codex sign-in and quota checks work without this permission.

After upgrading, open the Antigravity dashboard or **Settings → Home Assistant** to grant access for an existing pairing. If you denied the prompt, use **Open app settings → Permissions → Nearby devices**. Return to CodexMeter and refresh. Home Assistant retries automatically within five minutes.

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

### Usage pace and early warnings

Install both updated APKs over the previous versions. Existing pairings, account sessions and history carry over. Tap **Refresh** at the bottom of the watch dashboard to request a manual refresh of all active phone accounts. The phone needs to be connected to the watch, and Antigravity also needs its Windows companion. The watch reports failures and retains each provider's latest successful result. A recently queried companion may reuse a reading for up to a minute.

The phone dashboard and watch detail pages show how many percentage points of each allowance you spend per hour (five-hour window) or per day (weekly window). A projection assumes you continue at that pace. The app needs three readings with distinct timestamps in the same reset period. It uses up to two hours of history spanning at least 30 minutes for five-hour limits and up to 24 hours spanning at least six hours for weekly limits. An increase in remaining quota starts a new series. Old data and missing reset times suppress forecasts.

**Settings → Alerts → Early warning** is enabled by default for each provider. For enabled windows, a forecast triggers at most once per reset when depletion is projected at least 15 minutes early for a five-hour limit, or six hours early for a weekly limit. Once remaining usage reaches your caution threshold, the normal percentage alerts take over. A change of pace can move or remove the projection.

## Home Assistant

The optional local integration receives the phone's quota readings directly. The Android app needs a reachable private IPv4 address for the Home Assistant host. The Windows companion continues to supply Antigravity to the phone.

1. Copy the entire [codexmeter folder](home-assistant/custom_components/codexmeter) to `/config/custom_components/codexmeter` in Home Assistant. If using the packaged ZIP, extract it in the Home Assistant configuration directory. Check that `/config/custom_components/codexmeter/manifest.json` exists.
2. Restart Home Assistant. Open **Settings → Devices & services → Add integration → CodexMeter**. Enter the server's LAN IPv4 address. This works with host networking. The integration listens on TCP 38472 on that address. Keep the port private to the LAN.
3. Copy the full private code displayed by Home Assistant and select **Submit**. In the phone app, open **Settings → Home Assistant**, paste the code and tap **Connect**. This pairing is independent of the Windows companion. The phone confirms receipt after an encrypted transfer.
4. Refresh Home on the phone. Look for the **CodexMeter** device in Home Assistant. Each reported window has remaining percentage, hourly burn rate, next reset, projected depletion, last reading and a depletion risk binary sensor. Use the risk sensor's transition from off to on to trigger an automation.

All Home Assistant rates use percentage points per hour. Forecast entities can be unknown while history accumulates or when no depletion is predicted. Readings become unavailable after 30 minutes or at reset. The integration repopulates on the next phone update after a Home Assistant restart. Select **Disconnect** on the phone to stop sending data. Remove and re-add the integration to rotate the pairing key.

### Dashboard, alerts and Grafana

See the [monitoring guide](home-assistant/monitoring/README.md) for the optional sidebar dashboard, two automations and ten Grafana panels. The tested Synology setup used an existing node exporter and a private Docker link between Grafana and Prometheus. After a watch refresh, all three balances matched in Home Assistant and Prometheus. Every Grafana query returned data through the provisioned source.

Open **CodexMeter → Usage remaining** for pace, reset countdowns and forecasts. Home Assistant posts one early warning per window in the notification panel. A confirmed refill replaces it. A moving five-hour deadline alone stays quiet. Phone alerts are independent.

### One-time configuration import for Home Assistant Container

On a host-networked Synology installation, you can register the integration during the installation restart. Copy the integration folder as above. Back up `configuration.yaml`, then add this top-level block using the Home Assistant host's own private IPv4 address.

```yaml
codexmeter:
  host: 192.168.1.42
```

Run `python -m homeassistant --script check_config --config /config` in the Home Assistant container. If it passes, restart that container. Confirm CodexMeter appears in **Settings → Devices & services**, then remove the temporary YAML block and validate again. The integration keeps its registered configuration. Copy the private code from the **Pair CodexMeter** notification into the phone app before dismissing the notification or restarting again. Keep the code out of logs and version control.

## Build and verify

Install Android SDK Platform 37.1 and Build Tools 37.0.0. Make JDK 17 available to Gradle for the build daemon and [Detekt 1.23](https://github.com/detekt/detekt/issues/8714). The Android 17 permission tests require JDK 21 or newer. On Linux and macOS the test runtime is JDK 21. Windows app tests use JDK 25 so Robolectric can replace an existing file during the session import tests. The Android app still targets Java 17 bytecode. On the tested Windows PC, Android Studio supplied JBR 25 and Gradle discovered an installed Temurin 17.

Set JAVA_HOME to the Android Studio JBR 25 and ANDROID_HOME to your Android SDK. Use the included Windows Gradle wrapper. Check that both runtimes appear in the toolchain list.

```powershell
.\gradlew.bat -q javaToolchains
.\gradlew.bat detekt testDebugUnitTest verifyRoborazziDebug assembleDebug :app:compileReleaseKotlin lintDebug
node --test companion/test.mjs
.\scripts\personal-release.ps1
```

The release script creates a dedicated signing key in %LOCALAPPDATA%\CodexMeterSigning on first use. Keep this folder and the Windows account that protects its password for future updates. Release files are under each app's build/outputs/apk/release directory.

For the companion interoperability test, install the phone debug APK and its debug Android test APK on a phone emulator. Run `node companion/emulator-test.mjs emulator-5554` with that emulator's serial. The fixture binds to loopback and uses a one-time key.
