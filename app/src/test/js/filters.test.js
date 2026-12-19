// Run with: node app/src/test/js/filters.test.js
const path = require("path");
const { FilterEngine } = require(path.join(__dirname, "../../main/assets/extensions/core/filters.js"));
let failed = 0;
const e = new FilterEngine();
e.addList(`
! comment
[Adblock Plus 2.0]
||doubleclick.net^
||googlesyndication.com^$third-party
||adnxs.com^$script,image
@@||adnxs.com^$domain=allowed.com
/banner/ads/*
-ad-banner.
&ad_type=
@@||goodsite.com^$document
@@||goodsite2.com^$elemhide
||tracker.io^$~third-party
##.ad-slot
example.com##.sidebar-ad
~example.com##.promo-box
example.com#@#.ad-slot
||bad.com^$redirect=noop.js
example.net##+js(abort)
news.com#?#div:has-text(Sponsored)
/^https?:\\/\\/regex/$script
|https://exact.com/path|
`, "easylist");
function t(url, type, doc, expectBlock) {
  const r = e.match({ url, type, docUrl: doc, topUrl: doc });
  if (!!r !== expectBlock) { failed++; console.log("FAIL", url, "on", doc, "expected", expectBlock ? "block" : "allow"); }
}
t("https://ad.doubleclick.net/x.js", "script", "https://news.com/", true);
t("https://doubleclick.net.evil.com/x", "script", "https://news.com/", false);
t("https://pagead2.googlesyndication.com/a.js", "script", "https://news.com/", true);
t("https://googlesyndication.com/a.js", "script", "https://googlesyndication.com/", false);
t("https://ib.adnxs.com/x.js", "script", "https://news.com/", true);
t("https://ib.adnxs.com/x.css", "stylesheet", "https://news.com/", false);
t("https://ib.adnxs.com/x.js", "script", "https://www.allowed.com/", false);
t("https://cdn.site.com/banner/ads/123.png", "image", "https://news.com/", true);
t("https://cdn.site.com/top-ad-banner.png", "image", "https://news.com/", true);
t("https://cdn.site.com/x?id=1&ad_type=2", "xmlhttprequest", "https://news.com/", true);
t("https://ad.doubleclick.net/x.js", "script", "https://goodsite.com/", false);
t("https://tracker.io/p", "image", "https://tracker.io/", true);
t("https://tracker.io/p", "image", "https://other.com/", false);
t("https://bad.com/x.js", "script", "https://news.com/", false);
t("https://exact.com/path", "script", "https://news.com/", true);
t("https://exact.com/path2", "script", "https://news.com/", false);
const css = e.cssFor("example.com", "all");
if (!css.includes(".sidebar-ad") || css.includes(".ad-slot") || css.includes(".promo-box")) { failed++; console.log("FAIL cosmetic example.com", css); }
if (e.cssFor("goodsite2.com", "all") !== "") { failed++; console.log("FAIL elemhide exception"); }
if (e.cssFor("other.com", "specific") !== "") { failed++; console.log("FAIL specific mode"); }
// Performance sanity: 40k synthetic rules, 5k lookups
const big = new FilterEngine();
let rules = "";
for (let i = 0; i < 20000; i++) rules += `||ads${i}.example${i % 97}.com^\n/path${i}/banner-${i}.\n`;
let t0 = Date.now();
big.addList(rules, "easylist");
const parseMs = Date.now() - t0;
t0 = Date.now();
for (let i = 0; i < 5000; i++) big.match({ url: `https://cdn${i}.site.com/static/app-${i}.js?v=${i}`, type: "script", docUrl: "https://news.com/" });
const matchMs = Date.now() - t0;
console.log(`parse 40k rules: ${parseMs} ms, 5k lookups: ${matchMs} ms`);
if (failed) { console.log(failed + " failures"); process.exit(1); }
console.log("filters.js: all tests passed");
