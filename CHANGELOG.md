# Changelog

## [2.0.0] - 2026-12-19

Loxry 2 is a redesign with two engines.

### Added
- **Two engines, switchable:** Chromium (Blink, via Android System WebView — the engine behind Chrome and Brave)
  and Gecko (Firefox). Choose the default in *Settings › Browser engine*, convert open tabs, or move a single tab
  with *Use Gecko / Use Chromium* in the menu or the tab overview. Chromium is the new default.
- Chromium engine features: Loxry Shield blocking (EasyList/EasyPrivacy evaluated in Kotlin inside
  `shouldInterceptRequest`, plus element hiding), isolated private tabs using WebView profiles (falls back to Gecko
  when the device's WebView is too old), HTTPS-Only upgrades, certificate errors never bypassable, downloads with
  cookies, file uploads, camera/microphone/location prompts, JS dialogs, pop-up blocking, fullscreen video,
  find in page, desktop mode, Reader view, favicons, dark mode for websites.
- **Brave-style layout:** address bar on top with a Shields button and live block count, navigation bar below
  (back, forward, new tab, tabs, menu), bars hide while scrolling. The single floating bar stays available.
- **New homepage:** full-screen wallpapers behind transparent bars, live Shield statistics, clock and greeting,
  search box, shortcuts with site icons, wallpaper shuffle and credit.
- **Eight original wallpapers** (Aurora, Nebula, Dunes, Mountains, Liquid, Deep sea, Ember, Glacier) that change
  with every new tab, once a day, or stay fixed; your own photo; optional Photo of the day from Bing.
- **Accent colors:** Electric violet, Ember, Ocean, Mint, Rose, Gold.
- **Shields panel** per site with a big on/off switch, per-page counts and protection level.
- Translate page (Google Translate), Save as PDF / Print, home-screen app shortcuts (new tab, private tab, scan QR),
  engine badges in the tab overview.
- Tests: Kotlin filter-engine tests; emulator tests for both engines (real sites, engine switching, Shield blocking
  in each engine, private history isolation, tab persistence).

### Changed
- Version 2.0.0 (versionCode 2). Tabs remember their engine (database migration 1 → 2).

## [1.0.0] - 2026-12-19

First release of Loxry Browser.

### Added
- GeckoView 162 engine with multiple tabs, private tabs (isolated storage), tab groups, live tab previews,
  session restore, recently closed tabs and background-tab suspension.
- History, bookmarks with folders, homepage shortcuts and frequently visited sites.
- Download manager with MediaStore storage, progress notifications, cancellation and risky-file warnings.
- File uploads, camera/microphone/location/notification permission prompts, per-site permission management.
- Desktop mode (remembered per site), find in page, Reader view, fullscreen video, picture-in-picture.
- Search with DuckDuckGo, Brave Search, Google, Bing, Startpage or a custom engine; local and optional remote suggestions.
- QR scanner, sharing, swipe-to-switch tabs, pull to refresh, link/image context menus.
- Loxry Shield: Gecko Enhanced Tracking Protection plus a built-in EasyList/EasyPrivacy filter engine
  (network + cosmetic filtering), Standard/Aggressive/Custom levels, custom rules, extra lists, per-site
  exceptions, automatic updates and a statistics dashboard with real counts.
- Firefox WebExtension support: install, remove, enable/disable, permission review, private-mode toggle, updates,
  toolbar actions and popups, options pages; developer mode with signed .xpi install and remote debugging.
- HTTPS-Only Mode, DNS over HTTPS, cookie policies, Global Privacy Control, tracking-parameter stripping,
  fingerprinting resistance, Safe Browsing, app lock and private-tab lock, screenshot blocking in private tabs,
  granular data clearing and clear-on-quit.
- OLED/dark/light themes, dynamic color, glass floating address bar (top or bottom), wallpapers, animated splash,
  adaptive and monochrome icons, onboarding, haptics.
- CI: Node filter tests, JVM unit tests, Android lint, emulator instrumentation tests on real websites,
  automatic screenshots, release workflow with checksums.

### Known limitations (1.0.0)
- Website translation was not included in 1.0.0 (added in 2.0.0 via Google Translate).
- **Pull to refresh** decides from the page's scroll position; on pages with their own inner scrolling (e.g. maps)
  it can trigger when you didn't intend it. It can be turned off in *Settings › Tab management*.
- **Favicons** aren't shown; sites get generated monogram tiles.
- **Extension compatibility** depends on GeckoView: Firefox add-ons marked for Android generally work; desktop-only
  APIs and Chrome Web Store extensions do not. uBlock Origin, Dark Reader, Privacy Badger, SponsorBlock and
  Bitwarden are offered from addons.mozilla.org, and installing one exercises the real install path, but each
  add-on's behaviour was not individually verified in automated tests.
- **Safe Browsing** uses GeckoView's built-in provider configuration; whether lists download depends on the engine build.
- Third-party detection in the filter engine approximates registrable domains without the full Public Suffix List.
- Single Gradle module (layers are separated by package, not by Gradle module).
- Android Keystore is used indirectly through BiometricPrompt/device credential; app data itself relies on Android's
  per-app sandbox and is excluded from backups.

## Known limitations

- **Chromium engine:** no extensions (Chromium on Android has none); no DNS over HTTPS or fingerprinting protection
  (use Android's Private DNS); WebView doesn't report resource types, so Shield infers them from the URL;
  Global Privacy Control is sent only on Loxry-initiated page loads; back/forward history of a Chromium tab isn't
  restored after the app is closed (the page itself is); blob: downloads are not supported (use Gecko).
- Private Chromium tabs need Android System WebView with multi-profile support; on older WebViews private tabs
  use Gecko automatically.
- Translate sends the page address to Google Translate; Photo of the day contacts bing.com (both opt-in by use).
- Pull to refresh in Gecko tabs uses the page scroll position and can trigger on pages with their own scrolling.
- Extension compatibility depends on GeckoView; the recommended add-ons install through the real AMO flow but are
  not individually verified by automated tests.
- Single Gradle module (layers separated by package).

