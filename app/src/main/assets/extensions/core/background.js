/* Loxry Shield background: downloads filter lists, blocks requests, reports real counts to the app. */
"use strict";

const LISTS = {
  easylist: { title: "EasyList", url: "https://easylist.to/easylist/easylist.txt" },
  easyprivacy: { title: "EasyPrivacy", url: "https://easylist.to/easylist/easyprivacy.txt" },
};
const UPDATE_INTERVAL_MS = 4 * 24 * 60 * 60 * 1000;

let engine = new FilterEngine();
let config = { enabled: false, lists: [], cosmetic: "off", allowlist: [], custom: "" };
let allowlist = new Set();
let port = null;
let pendingStats = new Map();
let listStatus = [];
let updating = false;
let rebuildTimer = null;
let gotAppConfig = false;

function listMeta(id) {
  if (LISTS[id]) return LISTS[id];
  return { title: id.replace(/^https:\/\//, "").slice(0, 60), url: id };
}

function connect() {
  try {
    port = browser.runtime.connectNative("loxry");
    port.onMessage.addListener(onAppMessage);
    port.onDisconnect.addListener(() => {
      port = null;
      setTimeout(connect, 2000);
    });
  } catch (e) {
    port = null;
    setTimeout(connect, 2000);
  }
}

function send(msg) {
  if (port) {
    try { port.postMessage(msg); } catch (e) { /* app side gone; reconnect loop handles it */ }
  }
}

function sendStatus() {
  send({
    type: "lists",
    lists: listStatus,
    network: engine.networkCount,
    cosmetic: engine.cosmeticCount,
    updating,
  });
}

async function onAppMessage(msg) {
  if (!msg || !msg.type) return;
  if (msg.type === "config") {
    const listsChanged = JSON.stringify(msg.lists) !== JSON.stringify(config.lists) || msg.custom !== config.custom;
    config = msg;
    gotAppConfig = true;
    browser.storage.local.set({ config: msg });
    allowlist = new Set((msg.allowlist || []).map((h) => h.toLowerCase()));
    if (listsChanged || !listStatus.length) scheduleRebuild(false);
    else sendStatus();
  } else if (msg.type === "update") {
    scheduleRebuild(true);
  }
}

function scheduleRebuild(force) {
  clearTimeout(rebuildTimer);
  rebuildTimer = setTimeout(() => rebuild(force), 300);
}

async function fetchList(id, force) {
  const key = "list:" + id;
  const stored = (await browser.storage.local.get(key))[key];
  const fresh = stored && Date.now() - stored.updated < UPDATE_INTERVAL_MS;
  if (stored && fresh && !force) return { text: stored.text, updated: stored.updated, error: null };
  try {
    const res = await fetch(listMeta(id).url, { cache: "no-cache", credentials: "omit" });
    if (!res.ok) throw new Error("HTTP " + res.status);
    const text = await res.text();
    if (text.length < 100) throw new Error("List looks empty");
    const entry = { text, updated: Date.now() };
    await browser.storage.local.set({ [key]: entry });
    return { text, updated: entry.updated, error: null };
  } catch (e) {
    if (stored) return { text: stored.text, updated: stored.updated, error: "Update failed: " + e.message };
    return { text: "", updated: 0, error: "Download failed: " + e.message };
  }
}

async function rebuild(force) {
  updating = true;
  sendStatus();
  const next = new FilterEngine();
  const status = [];
  for (const id of config.lists || []) {
    const r = await fetchList(id, force);
    const n = r.text ? next.addList(r.text, LISTS[id] ? id : "custom") : 0;
    status.push({ id, title: listMeta(id).title, rules: n, updated: r.updated, error: r.error || "" });
  }
  if (config.custom && config.custom.trim()) {
    const n = next.addList(config.custom, "custom");
    status.push({ id: "custom", title: "Your custom rules", rules: n, updated: Date.now(), error: "" });
  }
  engine = next;
  listStatus = status;
  updating = false;
  sendStatus();
}

function topUrlOf(details) {
  if (details.type === "main_frame") return details.url;
  const anc = details.frameAncestors;
  if (anc && anc.length) return anc[anc.length - 1].url;
  return details.documentUrl || details.originUrl || "";
}

function hostAllowed(host) {
  let h = host;
  while (h) {
    if (allowlist.has(h)) return true;
    const i = h.indexOf(".");
    if (i < 0) return false;
    h = h.slice(i + 1);
  }
  return false;
}

function pageHost(url) {
  try { return new URL(url).hostname.toLowerCase(); } catch (e) { return ""; }
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (!config.enabled || details.type === "main_frame") return {};
    if (!details.url.startsWith("http") && !details.url.startsWith("ws")) return {};
    const topUrl = topUrlOf(details);
    const top = pageHost(topUrl);
    if (top && hostAllowed(top)) return {};
    const list = engine.match({ url: details.url, type: details.type, docUrl: details.documentUrl || topUrl, topUrl });
    if (!list) return {};
    const key = top + "\u0000" + list;
    pendingStats.set(key, (pendingStats.get(key) || 0) + 1);
    return { cancel: true };
  },
  { urls: ["<all_urls>"] },
  ["blocking"],
);

setInterval(() => {
  if (!pendingStats.size || !port) return;
  const items = [];
  for (const [key, n] of pendingStats) {
    const [page, cat] = key.split("\u0000");
    items.push({ page, cat, n });
  }
  pendingStats = new Map();
  send({ type: "stats", items });
}, 1000);

// Cosmetic filtering: content scripts ask for the CSS of their page.
browser.runtime.onMessage.addListener((msg, sender) => {
  if (msg && msg.type === "css") {
    if (!config.enabled) return Promise.resolve("");
    const host = (msg.host || "").toLowerCase();
    if (hostAllowed(host)) return Promise.resolve("");
    return Promise.resolve(engine.cssFor(host, config.cosmetic));
  }
  return undefined;
});

// Periodic automatic list updates while the browser runs.
setInterval(() => scheduleRebuild(false), 6 * 60 * 60 * 1000);

// Start blocking with the last known configuration and cached lists before the app connects.
browser.storage.local.get("config").then((r) => {
  if (r && r.config && !gotAppConfig) {
    config = r.config;
    allowlist = new Set((config.allowlist || []).map((h) => h.toLowerCase()));
  }
  scheduleRebuild(false);
});

connect();
