# Changelog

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

### Known limitations
- **Website translation is not included.** GeckoView ships a translations API, but it is not wired up in this version.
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
