<div align="center">

[<img src="resources/icon.png" width="128"/>](https://github.com/AlexandroSSB/hydra-android-port)

# Hydra Android Port

**Unofficial Android handheld port of [Hydra Launcher](https://github.com/hydralauncher/hydra) (Rust v5.0.4 + Kotlin / Jetpack Compose), built for controller-first gaming on Android handhelds and paired with [DroidDeck Hydra](https://github.com/AlexandroSSB/droiddeck-hydra).**

</div>

> [!WARNING]
> **Work in Progress (WIP):** This project is under active development and has **only been tested on an AYN Thor**. Other Android handhelds and phones may experience layout, controller, or compatibility issues.

> [!IMPORTANT]
> **Requires Companion App:** To launch PC games, run 1-tap repack `setup.exe` installers with full gamepad control, tune per-game Proton/FEX settings, and sync Proton-prefix saves & achievements, install the companion fork **[DroidDeck Hydra (`AlexandroSSB/droiddeck-hydra`)](https://github.com/AlexandroSSB/droiddeck-hydra)**. That fork is built exclusively to work in pair with Hydra Android Port and installs side-by-side (`com.droiddeck.hydra`) without replacing official DroidDeck.

---

## Screenshots

<p align="center">
  <img src="docs/android-home.png" alt="Hydra Android Port — Home &amp; Catalogue" width="100%" />
</p>

<p align="center">
  <img src="docs/android-details.png" alt="Hydra Android Port — Game Details" width="100%" />
</p>

---

## Features

- **Controller-First Handheld UI (Zero Touchscreen Needed):** Full deterministic gamepad navigation (`D-Pad` / analog stick, `LB`/`RB` tabs, `LT`/`RT` filters & sections, `R-Stick` scroll, `A`/`B`/`X`/`Y` actions) plus full touchscreen support.
- **Rust Core v5.0.4 via JNI (`crates/hydra-android`):** Native LevelDB storage, pure-Rust BitTorrent engine (`librqbit`), Debrid providers (TorBox, Real-Debrid, AllDebrid, etc.), direct downloads, background foreground service, and archive extraction (`.zip`, `.7z`, `.rar`).
- **Catalogue, Library & Social Parity:** Full Hydra catalogue with filters, NSFW toggle, ProtonDB / Steam Deck / HLTB / PC specs / ExoPlayer trailers, Hydra Cloud sign-in, friends, profiles, reviews, collections, SteamGridDB artwork, and 30+ languages matching desktop Hydra.
- **1-Tap Repack Setup & Smart Game Launching (via [DroidDeck Hydra](https://github.com/AlexandroSSB/droiddeck-hydra)):**
  - Pre-fills `hydra-install.inf` (`/DIR=`, `/LANG=`, skips hanging web DirectX/VC++ tasks) with automatic **Guided (Controller Wizard)** mode for FitGirl/DODI repacks and **Unattended Silent** mode for clean Inno/GOG/NSIS/MSI installers (1-press toggle).
  - Pre-flight `.bin` missing-part check & built-in MD5 verifier, pre-install folder diffing, automatic `.exe` binding, and Post-Install Completion / Recovery cards.
  - Per-game **DroidDeck & Compat** tab in Game Options (live Proton version, FEX preset, Sync backend, resolution, MangoApp HUD, NoSteam direct launch, DirectController, launch options, and environment presets).
  - Automatic `.hydra.json` + HD artwork (`cover.jpg`, `header.jpg`, `hero.jpg`, `logo.png`) export and auto-registration into DroidDeck / Steam UI.
  - Automatic playtime tracking (`ACTION_DROIDDECK_SESSION_ENDED`), Android Home Screen shortcuts, scoped Proton-prefix `.zip` save backup/restore, **Hydra Cloud Saves v2** (`crates/hydra-cloud-save`), and local emulator achievement scanning.

---

## Companion Fork Setup

1. Install **Hydra Android Port** (this repo, branch `android-fork`).
2. Install **[DroidDeck Hydra](https://github.com/AlexandroSSB/droiddeck-hydra)** (`com.droiddeck.hydra`, branch `hydra-bridge`) — installs side-by-side alongside official DroidDeck (`com.droiddeck.launcher`).
3. Open **DroidDeck Hydra** once to finish its Linux runtime / Proton setup.
4. Grant **All Files Access** to Hydra Android Port, add your download sources (`library.hydra.wiki/sources` supported in-app), and start downloading & playing.

---

## Building from Source

Requires **Android SDK (API 35)**, **Android NDK r28+**, **Java 17**, and **Rust (`aarch64-linux-android` target)**.

```bash
# 1. Configure NDK paths for Cargo (copy and replace <ANDROID_NDK_HOME>)
cp .cargo/config.toml.android.example .cargo/config.toml

# 2. Build the native Rust JNI library for arm64-v8a
cargo build --release -p hydra-android --target aarch64-linux-android
mkdir -p android/app/src/main/jniLibs/arm64-v8a
cp target/aarch64-linux-android/release/libhydra_android.so \
   android/app/src/main/jniLibs/arm64-v8a/libhydra_android.so

# 3. Build the Android APK
cd android
./gradlew :app:assembleRelease
```

---

## Upstream & License

Forked from [hydralauncher/hydra](https://github.com/hydralauncher/hydra). All credit for Hydra Launcher's core, API, and desktop client belongs to the upstream Hydra team and contributors.

Licensed under the [Apache License 2.0 with the Commons Clause](LICENSE) (same as upstream). See [NOTICE](NOTICE) for third-party component licenses.
