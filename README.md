# NEXUS Connect for Android

Native Android companion for **NEXUS Engine**: a customizable multi-touch game controller plus a library browser and verified transfer queue for the PC receiver.

- **App name / application id:** NEXUS Connect (`com.nexus.connect`; debug builds use `com.nexus.connect.debug`)
- **Version:** 1.0.0 (versionCode 1)
- **Min / target / compile SDK:** 26 / 35 / 35
- **Stack:** Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01), Android `View` + raw `MotionEvent` for the controller surface, coroutines/StateFlow, OkHttp 4.12, platform `javax.crypto` AES-256-GCM, `SharedPreferences` + `org.json`. Icons are `material-icons-core` plus 15 local Material-path vector icons in `ui/NexusIcons.kt` — the large `material-icons-extended` artifact is not used, which keeps builds fast and the APK small.
- **Branding:** key icon (white key on a dark cyan-glow plate), deliberately distinct from NEXUS Engine's check-engine mark.

## Downloadable builds

Release and debug APKs are copied to the repository-level `dist/` folder:

| File | Build | Size | Signing |
| --- | --- | --- | --- |
| `dist/NEXUS-Connect.apk` | release | 7,179,647 bytes (7.2 MB) | APK Signature Scheme v2 with the local development keystore |
| `dist/NEXUS-Connect-debug.apk` | debug | 9,695,213 bytes (9.7 MB) | APK Signature Scheme v2 with the Android debug keystore |

SHA-256 checksums:

- `NEXUS-Connect.apk`: `3dc208e82b53ce5eec6964988333f88cad82cc4f12d565f430a19ac1dcd7f796`
- `NEXUS-Connect-debug.apk`: `bdc8522eb3d632e033027766732ac52969f47dbcb4f0174be81d47e835fd9b55`

The release keystore lives at `android/keystore/nexus-connect.jks` with alias `nexusconnect` and the development password `nexusconnect` (also the default `NEXUS_KEYSTORE_PASSWORD` in `gradle.properties`). **Replace this development key with your own private keystore before distributing updates**, and never publish the keystore or password.

## Build on this machine

The Android toolchain was provisioned on `D:` to avoid filling the nearly full `C:` drive:

- JDK 21: `D:\AndroidDev\jdk21\jdk-21.0.13.1+2`
- Android SDK (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`): `D:\AndroidDev\android-sdk`
- Gradle 8.9: `D:\AndroidDev\gradle\gradle-8.9` (the project also ships a Gradle 8.9 wrapper)
- Gradle cache / dependency home: `D:\AndroidDev\gradle-home`

From `cmd.exe`:

```bat
set JAVA_HOME=D:\AndroidDev\jdk21\jdk-21.0.13.1+2
set ANDROID_HOME=D:\AndroidDev\android-sdk
set GRADLE_USER_HOME=D:\AndroidDev\gradle-home
cd /d D:\NEXUS_Engine\android

gradlew.bat testDebugUnitTest
gradlew.bat assembleDebug
gradlew.bat assembleRelease
```

On another computer install JDK 17+ and Android SDK Platform 35 + Build-Tools 35.0.0, point `JAVA_HOME` / `ANDROID_HOME` at them (or edit `local.properties`), then run the same Gradle tasks. Gradle 8.9 downloads the Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and Compose/OkHttp dependencies from `google()` and `mavenCentral()` on the first build.

Build outputs:

- Debug: `android/app/build/outputs/apk/debug/app-debug.apk`
- Release: `android/app/build/outputs/apk/release/app-release.apk`

## Testing status

### Verified here

- **28 JVM unit tests pass** (`testDebugUnitTest`):
  - `ProtocolTest` (5): wire-format golden vector against Python's `struct.pack`, NIST AES-256-GCM vectors, seal/open round trip, tag/AAD tamper rejection, ACK decoding and flag bits.
  - `ControllerEngineTest` (8): multi-pointer button counting, canonical remapping, stick dead zones, radial clamping, sensitivity, analog/digital trigger sensitivity, D-pad diagonals and opposing-direction cancellation, pointer ownership, reset.
  - `RgbAndThemeTest` (10): RGB off/static/cycle/breathing/reactive behavior, disabled lighting schedules no animation, HSV round trips, seven NEXUS Engine system themes, custom theme JSON round trip, controller config and RGB JSON round trips and sanitisation of invalid values.
  - `ProfilesAndAddressTest` (5): adaptive profile resolution order (game → console default → fallback), platform alias detection, per-console default layouts, PlayStation/Xbox/Nintendo labels, manual address parsing.
- Debug and signed release APKs build (`:app:assembleDebug :app:assembleRelease`, `BUILD SUCCESSFUL`). `apksigner verify --verbose --print-certs` passes for both: `Verifies`, APK Signature Scheme v2 = true, built with the expected debug/release certificates (the release signer DN is `CN=NEXUS Connect, OU=NEXUS, O=NEXUS, L=Local, ST=Local, C=US`, certificate SHA-256 `3f5c5499…eb58`).
- `aapt2 dump badging` / `dump permissions` on the release APK confirm: package `com.nexus.connect`, versionName `1.0.0`, versionCode `1`, minSdk `26`, targetSdk/compileSdk `35`, label `NEXUS Connect`, launchable activity `com.nexus.connect.MainActivity`, and exactly the five permissions listed below (plus AndroidX's auto-generated `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, a signature-level self permission, not a user-granted permission). The debug APK is `com.nexus.connect.debug` / `1.0.0-debug`.
- The Python receiver, encrypted UDP control, pairing, resumable uploads, range downloads, native-core network input and existing PWA tests were run separately (see `docs/FEATURES.md`).

### Not verified here

- **No on-device or emulator UI run was possible on this PC**: hardware virtualization is disabled, so the Android Emulator cannot boot, and no physical Android device is attached. The Compose screens and custom canvas view compile and their logic/engine/protocol layers are unit-tested, but touch feel, on-device layout at every screen size, haptics and real Wi-Fi latency were not exercised on hardware. `adb install -r dist\NEXUS-Connect.apk` on a phone (Android 8.0+) is the remaining manual check.
- No instrumented (`androidTest`) tests are included.

## Project layout

```text
android/
  settings.gradle.kts, build.gradle.kts, gradle.properties, local.properties
  gradle/wrapper/                    Gradle 8.9 wrapper
  keystore/nexus-connect.jks         local development signing key (replace for production)
  app/build.gradle.kts
  app/src/main/AndroidManifest.xml
  app/src/main/res/                  key-icon adaptive launcher art, dark theme, network config
  app/src/main/java/com/nexus/connect/
    AppContainer.kt, MainActivity.kt Application + manual DI
    shared_protocol/                 AES-GCM packet codec, PadButton bits, PadState, AckPacket
    networking/                      NexusApi (OkHttp), UdpControlClient, DiscoveryClient
    connection/                      ConnectionManager: pair, sliding tokens, retry, re-key, logs
    controller/                      models/layouts/mapping, ControllerInputEngine, repository,
                                     ControllerCanvasView (touch + rendering)
    input/                           InputTransmitter (8 ms input tick, 180 ms heartbeats)
    themes/                          built-in themes + custom ThemeRepository
    rgb/                             RGB engine + RgbRepository
    profiles/                        adaptive GameProfile repository + pure resolver
    library/                         remote catalog + SAF local document index
    transfers/                       resumable uploads, ranged downloads, pause/resume/cancel, SHA-256
    performance/                     1 s telemetry polling
    settings/                        repositories, JSON serialization
    ui/                              Compose screens: Controller, Library, Connection, Performance,
                                     Settings, theme editor, colour picker
    ui/NexusIcons.kt                 15 local Material-path vector icons (no extended icon artifact)
  app/src/test/java/com/nexus/connect/   JVM unit tests
```

## Architecture notes

- **Controller rendering and input are decoupled from Compose recomposition.** `ControllerCanvasView` receives raw `MotionEvent`s, maps each pointer id to a button, D-pad or stick, and calls `ControllerInputEngine`. The engine emits a canonical `PadState` (17 digital bits, four 16-bit stick axes, two 16-bit triggers). `InputTransmitter` flushes changes within an 8 ms tick and sends heartbeats every 180 ms. Compose only hosts the view and overlays the collapsible info panel.
- **One canonical input format for three layouts.** All PlayStation / Xbox / Nintendo visuals map through `ButtonSlot → CanonicalButton → PadButton bit`; remapping edits that target bit. The d-pad and analog sticks always emit the canonical axes/d-pad bits. L2/R2 send both the mapped digital bit and analog trigger values when left mapped to canonical L2/R2.
- **Adaptive profiles own the settings.** Controller, RGB and theme choices are written immediately into the active profile. When NEXUS Engine reports a game, `ProfileRepository.onGameChanged` applies an exact-title profile, otherwise the console default, otherwise `Controller Default`. Built-in console defaults are created on demand and can be edited or replaced.
- **Wire protocol** is protocol v2, shared with `nexus_core/connect.py`; see `docs/PROTOCOL.md` for every byte layout and endpoint.
- **RGB efficiency:** RGB is optional. `Off` and `Static` schedule no animation frames. `Cycle`/`Breathing` use one `withFrameNanos` ticker only while the Controller screen is visible and RGB is enabled. `Reactive` changes only when input state changes. Turning RGB off removes the ticker.
- **Transfers** hash phone documents while indexing and upload in 1 MiB `Content-Range` chunks, resuming from authoritative server offsets after `409`. Downloads request 1 MiB `Range` chunks into `Android/data/com.nexus.connect/files/Download/NexusDownloads/` (or the `.debug` package), resume from the bytes on disk, and verify the full SHA-256 before completion. No storage permission is needed because downloads stay in app-specific storage and uploads use the Storage Access Framework.
- **Security:** PIN pairing is rate limited server-side; each device gets a sliding 1-hour bearer token; `/api/session` re-keys; UDP controller datagrams are AES-256-GCM encrypted/authenticated with a random 96-bit nonce and the `"NC01"+sessionId` AAD. The app never opens an unauthenticated control endpoint, and manual Disconnect sends an authenticated BYE before closing the socket.

## Permissions

| Permission | Why |
| --- | --- |
| `INTERNET` | Pairing, authenticated HTTP API, encrypted UDP controller channel, transfers. |
| `ACCESS_NETWORK_STATE` | Wi-Fi connectivity awareness / reconnection. |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Acquire a multicast lock only while scanning the LAN for `NEXUS_CONNECT_DISCOVER` broadcasts. |
| `VIBRATE` | Optional button haptics. |

No storage, location, camera, microphone, contacts or background-service permissions are requested. Cleartext LAN HTTP is allowed through `res/xml/network_security_config.xml` because the receiver is a trusted-LAN HTTP service; never port-forward it to the internet.

## Using the app

1. Start **NEXUS Connect** receiver in NEXUS Engine on the PC. It shows an address, UDP/discovery ports and a 6-digit PIN.
2. Open the Android app → **Connection**. Either tap **Scan LAN** and **Use** the discovered receiver, or enter the PC's IP, port `8765` and the PIN. Tap **Pair**.
3. Switch to **Controller**. The bottom-left indicator changes to **Controller linked** once encrypted UDP ACKs arrive. Launch an NES/GB/GBA game in NEXUS CORE to control it directly; external emulators use the PC-keyboard fallback unless ViGEmBus is installed (see `docs/INTEGRATION.md`).
4. Use **Edit layout** to drag the D-pad, face cluster, sticks, centre buttons or shoulders; offsets are saved to the active profile. **Library** browses remote games, queues PC entries, sends phone-picked files and manages transfers. **Performance** shows only measured values. **Settings** edits themes, RGB, mapping, analog tuning and profiles.
5. **Disconnect safely** sends BYE so the receiver releases all inputs. **Forget this server** removes the saved token on the phone.

## Legal

NEXUS Connect bundles no ROMs, BIOS files, keys or firmware. Only add homebrew, public-domain material or files you legally own. You are responsible for complying with local law.
