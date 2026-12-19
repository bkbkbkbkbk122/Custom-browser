<p align="center">
  <img src="docs/logo.svg" width="96" alt="Loxry logo">
</p>

<h1 align="center">Loxry Browser</h1>

<p align="center">
  A fast, private Android browser with <b>two engines</b> — Chromium (like Chrome and Brave) and Gecko (Firefox) —
  built-in ad blocking (Loxry Shield), real Firefox extensions, and a homepage with changing wallpapers.
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest APK</b></a> ·
  <a href="#features">Features</a> ·
  <a href="#building">Build</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

---

## Screenshots

Captured automatically from the real app on an Android 14 emulator by the instrumentation test suite (`BrowserInstrumentedTest.e_screenshotTour`).

| Homepage | Website (Chromium) | Shields panel | Menu (Gecko tab) | Tabs |
|---|---|---|---|---|
| ![](docs/screenshots/01-homepage.png) | ![](docs/screenshots/02-website.png) | ![](docs/screenshots/03-shields.png) | ![](docs/screenshots/04-menu.png) | ![](docs/screenshots/05-tabs.png) |
| **Shield dashboard** | **Browser engine** | **Appearance** | **New tab** | **Private tab** |
| ![](docs/screenshots/06-shield.png) | ![](docs/screenshots/07-engine.png) | ![](docs/screenshots/08-appearance.png) | ![](docs/screenshots/09-new-tab.png) | ![](docs/screenshots/10-private.png) |

## Install

1. Download `Loxry-Browser-v2.0.0.apk` from [Releases](../../releases/latest). It is a universal APK (arm64-v8a, armeabi-v7a, x86_64).
   Smaller per-architecture APKs are attached to the release as well — most phones need `arm64-v8a`.
2. Open the file on your phone and allow installing from your browser/file manager when Android asks.
3. Optional: *Settings › Make Loxry your default browser*.

**Requirements:** Android 10 (API 29) or newer.

## Features

### Two engines
| | Chromium | Gecko |
|---|---|---|
| Engine | Blink via Android System WebView (same as Chrome/Brave) | Mozilla GeckoView 162 (same as Firefox) |
| Loxry Shield (EasyList, EasyPrivacy, custom rules) | ✓ | ✓ |
| Enhanced Tracking Protection | — | ✓ |
| Firefox extensions | — | ✓ |
| DNS over HTTPS, fingerprinting protection | — (Android Private DNS) | ✓ |
| Dark mode for websites | ✓ | via Dark Reader |
| Isolated private tabs | ✓ (WebView profiles) | ✓ |

Pick the default in *Settings › Browser engine*; move any tab with *Use Gecko / Use Chromium*.

### Look & feel
Brave-style layout (address bar + Shields button on top, navigation bar below, hides while scrolling) or a single
floating bar; homepage with full-screen wallpapers, live Shield stats, clock and shortcuts; 8 original wallpapers
that rotate per tab or per day, your own photo, or an optional photo of the day; 6 accent colors; OLED black,
dark and light themes; Material You.

### Browsing
- Engines: see above
- Multiple tabs, **private tabs** with isolated storage, **tab groups**, live page previews in the tab overview
- **Session restore** after closing the app or a crash; **recently closed tabs**
- History, bookmarks with folders, frequently-visited sites and shortcuts on the homepage
- Download manager (saves to `Download/Loxry`, progress notifications, cancel, warnings for risky file types)
- File uploads, camera/microphone/location prompts, website notifications
- Desktop site mode (remembered per site), find in page, Reader view, fullscreen video, picture-in-picture
- Search autocomplete from history/bookmarks; optional search-engine suggestions
- DuckDuckGo, Brave Search, Google, Bing, Startpage or any custom engine (`%s` template)
- QR code scanner, URL sharing, swipe the address bar to switch tabs, pull to refresh
- Long-press menus for links and images (open in new/private tab, copy, share, download image)
- Translate page, Save as PDF / Print, home-screen shortcuts (new tab, private tab, scan QR)
- Android autofill / password manager support (GeckoView's native autofill integration)

### Loxry Shield (ad & tracker blocking)
Two real blocking layers:
1. **Gecko Enhanced Tracking Protection** — trackers, cross-site cookies, cryptominers, fingerprinters, social trackers.
2. **Loxry filter engine** — a built-in WebExtension (`app/src/main/assets/extensions/core`) that downloads
   **EasyList** and **EasyPrivacy**, parses Adblock Plus syntax, blocks network requests with `webRequest` and hides
   leftover ad elements with cosmetic CSS. Supports custom rules, extra list URLs, per-site exceptions and automatic
   updates (every 4 days).

Protection levels: **Standard**, **Aggressive**, **Custom**. The dashboard shows only counts of requests that were
actually blocked on your device. No blocker catches every ad, and Loxry doesn't claim to.

### Extensions
Real Firefox WebExtensions via GeckoView's `WebExtensionController`:
install (from addons.mozilla.org, the recommended list, or signed `.xpi` files in developer mode), remove,
enable/disable, permission review before install, allow-in-private toggle, updates, toolbar actions with badges and
popups, options pages, extension-opened tabs. Recommended: uBlock Origin, Dark Reader, Privacy Badger, SponsorBlock,
Bitwarden. Chrome Web Store extensions are not supported.

### Privacy & security
- HTTPS-Only Mode (all tabs / private tabs / off), DNS over HTTPS (Cloudflare, NextDNS, Quad9, Mullvad, custom)
- Cookie policies, Global Privacy Control, tracking-parameter stripping, fingerprinting resistance, Safe Browsing
- Certificate errors are **never** bypassable; site info sheet shows certificate subject, issuer and expiry
- Biometric/device-credential **app lock** and **private-tab lock**; screenshots blocked in private tabs
- Clear browsing data (granular) and optional *clear on quit*
- No analytics, no telemetry. App data is excluded from cloud backup and device transfer.

### Design
OLED black dark theme, charcoal dark theme, light theme, Material You dynamic color, electric-violet brand
gradient, Inter typography, floating glass address bar (bottom or top), animated splash, adaptive + monochrome
icons, built-in gradient wallpapers or your own photo, onboarding, haptics, edge-to-edge, tablets/foldables
(adaptive tab grid).

## Building

Requirements: JDK 17+ (CI uses 21), Android SDK with platform `android-37.2` (Gradle downloads it automatically when
licenses are accepted).

```bash
git clone https://github.com/bkbkbkbkbk122/Custom-browser.git
cd Custom-browser
./gradlew assembleRelease          # APKs in app/build/outputs/apk/release/
./gradlew testDebugUnitTest        # JVM unit tests
node app/src/test/js/filters.test.js   # filter-engine tests
./gradlew connectedDebugAndroidTest    # end-to-end tests on a device/emulator (needs network)
```

### Release signing
Release builds are signed when these environment variables are set (in CI they come from GitHub Secrets):

| Variable | Secret |
|---|---|
| `LOXRY_KEYSTORE_PATH` | decoded from `LOXRY_KEYSTORE_BASE64` |
| `LOXRY_KEYSTORE_PASSWORD` | `LOXRY_KEYSTORE_PASSWORD` |
| `LOXRY_KEY_ALIAS` | `LOXRY_KEY_ALIAS` |
| `LOXRY_KEY_PASSWORD` | `LOXRY_KEY_PASSWORD` |

Without them, the release build falls back to the debug key. Never commit keystores or passwords.

### CI
- `.github/workflows/android.yml` — Node filter tests, release + debug builds, unit tests, Android lint, APK signature
  verification, then an emulator job that runs the instrumentation tests against real websites, captures screenshots
  and smoke-tests the minified release APK.
- `.github/workflows/release.yml` — on a `v*` tag: builds signed APKs, creates the GitHub release with
  `Loxry-Browser-vX.Y.Z.apk`, per-ABI APKs, `Loxry-Browser-Source.zip` and SHA-256 checksums.

## Architecture

Single Gradle module, organised by layer:

```
com.loxry.browser
├── engine/       GeckoEngine + ChromiumEngine, TabManager (engine-neutral), Tab, prompts, permissions, error pages
├── shield/       ShieldManager + FilterEngine (Kotlin port for Chromium; JS version runs as a Gecko extension)
├── extensions/   ExtensionManager (WebExtensionController)
├── downloads/    DownloadController (MediaStore)
├── data/         Room database + DAOs, DataStore settings
├── search/       Search engines, URL handling, suggestions
└── ui/           Jetpack Compose: browser chrome, tabs, library, Shield, extensions, settings, onboarding, theme
assets/extensions/core/   Loxry Shield filter engine + Reader mode for Gecko (WebExtension, JavaScript)
assets/reader.js          Reader mode for Chromium · assets/wallpapers/  original wallpapers (tools/generate_wallpapers.py)
```

Kotlin · Jetpack Compose · Material 3 (custom design system) · Coroutines/Flow/StateFlow · Room · DataStore · MVVM ·
manual dependency injection (`AppContainer`) · Gradle version catalog.

## Known limitations
See [CHANGELOG.md](CHANGELOG.md#known-limitations).

## License
Loxry's own code: [MIT](LICENSE). Third-party components: see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
Loxry is an independent project and is not affiliated with Mozilla.
