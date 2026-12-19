/* Loxry content script: cosmetic ad filtering for every frame, Reader mode for the top frame. */
(function () {
  "use strict";

  const isTop = window.top === window;
  const httpPage = location.protocol === "http:" || location.protocol === "https:";

  // ---------------------------------------------------------------- cosmetic filtering
  if (httpPage && location.hostname) {
    browser.runtime.sendMessage({ type: "css", host: location.hostname }).then((css) => {
      if (!css) return;
      const style = document.createElement("style");
      style.setAttribute("data-loxry", "shield");
      style.textContent = css;
      const attach = () => (document.head || document.documentElement).appendChild(style);
      attach();
      // Some pages rebuild <head>; put the rules back if they disappear.
      new MutationObserver(() => {
        if (!style.isConnected) attach();
      }).observe(document.documentElement, { childList: true });
    }).catch(() => {});
  }

  if (!isTop || !httpPage) return;

  // ---------------------------------------------------------------- reader mode
  let port = null;
  try {
    port = browser.runtime.connectNative("loxry");
  } catch (e) {
    return;
  }

  let overlay = null;
  let savedOverflow = "";
  let fontSize = 19;

  const NEGATIVE = /comment|footer|foot|sidebar|nav|menu|related|share|social|promo|sponsor|advert|\bad-|cookie|banner|subscribe|newsletter|popup|modal/;
  const POSITIVE = /article|content|post|entry|story|main|body|text|prose|blog/;

  function findContent() {
    const article = document.querySelector("article");
    if (article && article.innerText && article.innerText.length > 1500) return { el: article, score: 100 };
    const scores = new Map();
    for (const p of document.querySelectorAll("p, pre, blockquote")) {
      const text = (p.innerText || "").trim();
      if (text.length < 40) continue;
      const s = 1 + text.split(/[,，、]/).length + Math.min(Math.floor(text.length / 100), 3);
      const parent = p.parentElement;
      const grand = parent && parent.parentElement;
      if (parent) scores.set(parent, (scores.get(parent) || 0) + s);
      if (grand) scores.set(grand, (scores.get(grand) || 0) + s / 2);
    }
    let best = null;
    let bestScore = 0;
    for (const [el, raw] of scores) {
      const label = ((el.className && el.className.baseVal === undefined ? el.className : "") + " " + el.id).toLowerCase();
      let s = raw;
      if (NEGATIVE.test(label)) s *= 0.3;
      if (POSITIVE.test(label)) s *= 1.25;
      const total = (el.innerText || "").length || 1;
      let linkText = 0;
      for (const a of el.querySelectorAll("a")) linkText += (a.innerText || "").length;
      s *= 1 - Math.min(linkText / total, 0.9);
      if (s > bestScore) {
        best = el;
        bestScore = s;
      }
    }
    return { el: best, score: bestScore };
  }

  function isReaderable() {
    const r = findContent();
    return !!r.el && r.score > 20 && (r.el.innerText || "").length > 1200;
  }

  const KEEP_TAGS = new Set(["P", "H1", "H2", "H3", "H4", "H5", "H6", "UL", "OL", "LI", "BLOCKQUOTE", "PRE", "CODE",
    "EM", "STRONG", "B", "I", "A", "IMG", "FIGURE", "FIGCAPTION", "BR", "HR", "TABLE", "THEAD", "TBODY", "TR", "TD", "TH",
    "SPAN", "DIV", "SECTION", "ARTICLE", "SUP", "SUB", "PICTURE", "SMALL", "MARK", "DL", "DT", "DD"]);

  function cleanClone(node) {
    if (node.nodeType === Node.TEXT_NODE) return document.createTextNode(node.textContent);
    if (node.nodeType !== Node.ELEMENT_NODE) return null;
    const tag = node.tagName;
    if (!KEEP_TAGS.has(tag)) return null;
    const label = ((typeof node.className === "string" ? node.className : "") + " " + node.id).toLowerCase();
    if (tag !== "A" && NEGATIVE.test(label) && (node.innerText || "").length < 400) return null;
    const out = document.createElement(tag === "SECTION" || tag === "ARTICLE" ? "DIV" : tag);
    if (tag === "A") {
      const href = node.getAttribute("href");
      if (href && !/^\s*javascript:/i.test(href)) out.setAttribute("href", new URL(href, location.href).href);
    } else if (tag === "IMG") {
      const src = node.currentSrc || node.getAttribute("data-src") || node.getAttribute("src");
      if (!src) return null;
      out.setAttribute("src", new URL(src, location.href).href);
      if (node.alt) out.setAttribute("alt", node.alt);
      return out;
    }
    for (const child of node.childNodes) {
      const c = cleanClone(child);
      if (c) out.appendChild(c);
    }
    if ((tag === "DIV" || tag === "SPAN") && !out.textContent.trim() && !out.querySelector("img")) return null;
    return out;
  }

  function open(dark) {
    if (overlay) return;
    const { el } = findContent();
    if (!el) return;
    const host = document.createElement("div");
    host.setAttribute("data-loxry", "reader");
    host.style.cssText = "position:fixed;inset:0;z-index:2147483647;";
    const root = host.attachShadow({ mode: "closed" });
    const h1 = document.querySelector("h1");
    const title = (h1 && h1.innerText.trim()) || document.title;
    root.innerHTML = `
<style>
:host{all:initial}
.wrap{position:absolute;inset:0;overflow:auto;-webkit-overflow-scrolling:touch;background:var(--bg);color:var(--fg);
 --bg:${dark ? "#0B0B0F" : "#FBFAF7"};--fg:${dark ? "#E8E6F0" : "#1C1B22"};--mute:${dark ? "#8F8CA3" : "#6A6878"};--acc:${dark ? "#A78BFA" : "#6D3EF0"}}
.bar{position:sticky;top:0;display:flex;gap:8px;justify-content:flex-end;padding:12px 16px;background:var(--bg);opacity:.96}
button{font:600 14px system-ui;border:1px solid color-mix(in srgb,var(--fg) 18%,transparent);background:transparent;color:var(--fg);border-radius:999px;padding:8px 14px}
main{max-width:680px;margin:0 auto;padding:8px 22px 80px;font-family:Georgia,'Noto Serif',serif;line-height:1.65}
.site{font:600 13px system-ui;color:var(--acc);letter-spacing:.04em;text-transform:uppercase}
h1.t{font:700 30px/1.2 system-ui;letter-spacing:-.02em;margin:10px 0 24px}
img{max-width:100%;height:auto;border-radius:12px}
a{color:var(--acc)}
pre,code{font-family:ui-monospace,monospace;font-size:.85em;white-space:pre-wrap}
blockquote{border-left:3px solid var(--acc);margin:0;padding-left:16px;color:var(--mute)}
figcaption{font:13px system-ui;color:var(--mute)}
</style>
<div class="wrap"><div class="bar"><button id="minus">A−</button><button id="plus">A+</button><button id="close">Close</button></div>
<main><div class="site"></div><h1 class="t"></h1><div class="body"></div></main></div>`;
    root.querySelector(".site").textContent = location.hostname.replace(/^www\./, "");
    root.querySelector("h1.t").textContent = title;
    const body = root.querySelector(".body");
    const content = cleanClone(el);
    if (content) body.appendChild(content);
    const main = root.querySelector("main");
    main.style.fontSize = fontSize + "px";
    root.getElementById("close").addEventListener("click", close);
    root.getElementById("plus").addEventListener("click", () => { fontSize = Math.min(fontSize + 2, 30); main.style.fontSize = fontSize + "px"; });
    root.getElementById("minus").addEventListener("click", () => { fontSize = Math.max(fontSize - 2, 14); main.style.fontSize = fontSize + "px"; });
    savedOverflow = document.documentElement.style.overflow;
    document.documentElement.style.overflow = "hidden";
    document.documentElement.appendChild(host);
    overlay = host;
    port.postMessage({ type: "reader", active: true });
  }

  function close() {
    if (!overlay) return;
    overlay.remove();
    overlay = null;
    document.documentElement.style.overflow = savedOverflow;
    port.postMessage({ type: "reader", active: false });
  }

  port.onMessage.addListener((msg) => {
    if (msg && msg.type === "reader") {
      if (msg.on) open(!!msg.dark);
      else close();
    }
  });

  function report() {
    try { port.postMessage({ type: "readerable", value: isReaderable() }); } catch (e) { /* port closed */ }
  }
  if (document.readyState === "complete") setTimeout(report, 300);
  else window.addEventListener("load", () => setTimeout(report, 300), { once: true });
})();
