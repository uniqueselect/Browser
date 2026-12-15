# Browser

[![Release](https://img.shields.io/github/v/release/uniqueselect/Browser?color=818CF8&style=flat-square)](https://github.com/uniqueselect/Browser/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%2B%20(API%2019%E2%80%9337)-818CF8?style=flat-square)](https://developer.android.com)
[![Privacy](https://img.shields.io/badge/Shield-Ad%20%26%20DNS%20Filter-1f2937?style=flat-square)](https://github.com/uniqueselect/Browser)
[![Developer](https://img.shields.io/badge/By-Unique%20Select-111827?style=flat-square)](https://github.com/uniqueselect/Browser)

Fast, private, one-glance Android Web Browser by **Unique Select** (`com.uniqueselect.browser`). Zero-scroll dashboard, thumb-reachable bottom controls, separate Private tabs, hardware Kelvin Blue Light Filter, Custom DNS, and `#RRGGBB` HEX theming.

> [!TIP]
> **Branch & Release Organization**
> * **`main`**: Project overview (`README.md` only).
> * **`1.3`**: Full `v1.3` source, standalone build script, and signed APK under `releases/v1.3/`.
> * **Download**: [Unique-Select-Browser-v1.3.apk](https://github.com/uniqueselect/Browser/releases/download/v1.3/Unique-Select-Browser-v1.3.apk) · [Source ZIP](https://github.com/uniqueselect/Browser/releases/download/v1.3/Unique-Select-Browser-v1.3-source.zip)

> [!WARNING]
> **Not tested on physical hardware — use at your own risk.**
> Built and verified using Android SDK 37 tooling (`aapt2`, `d8`, `zipalign`, `apksigner`). Always review permissions and verify checksums before installing.

## Key Capabilities

* **One-Glance Thumb UI**: Zero page scroll across Home Speed Dial (clean by default), Tabs, and Shield & Options; bottom-anchored omnibox with Standard/Private mode switch, navigation bar, and Tools sheet.
* **Separate Standard & Private Tabs**: Dedicated `Tabs` and `Private` sections; private tabs keep zero browsing history and isolated storage.
* **Search & Time-Grouped History**: Google default with custom `%s` search engine support; History grouped by Today, Yesterday, Week, Month, and Year with exact timestamps and per-item `×` deletion.
* **Privacy Shield & Custom DNS**: Built-in ad/tracker blocker, HTTPS-Only auto-upgrade, and custom DNS-over-HTTPS (Cloudflare, AdGuard, Quad9, Google, or custom DoH URL / DNS IP) with live lookup test.
* **True Night Page & Kelvin Blue Filter**: Pure-black web dark mode (`invert(1)` + smart dark-site detection) and hardware GPU `ColorMatrixColorFilter` Blue Light Filter (`10%–85%` · `5800K–1600K`) preserving true blacks.
* **Custom HEX Accent**: Electric Indigo (`#818CF8`) default with live `#RRGGBB` theming across both dashboard and native webpage controls.

## Specs & Build

| Item | Details |
| :--- | :--- |
| **Compatibility** | `minSdkVersion 19` (Android 4.4 KitKat) → `targetSdkVersion 37` (Android 17+) |
| **Package / Version** | `com.uniqueselect.browser` · `v1.3` (`versionCode 4`) |
| **Standalone Build (`1.3`)** | `bash tools/build-apk.sh` (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`) |
