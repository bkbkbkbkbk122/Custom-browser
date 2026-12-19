/*
 * Loxry Shield filter engine.
 * Parses Adblock Plus / EasyList syntax and matches requests against it.
 *
 * Supported: ||host^ anchors, plain and wildcard patterns, | anchors, ^ separators,
 * @@ exceptions, $third-party / $first-party, resource-type options, $domain=,
 * $document / $elemhide / $generichide page exceptions, ## and #@# cosmetic rules.
 * Rules with options this engine cannot honour (redirect, csp, removeparam, ...) are
 * skipped rather than applied incorrectly.
 */
"use strict";

const TYPE_BITS = {
  script: 1, image: 2, stylesheet: 4, object: 8, xmlhttprequest: 16, subdocument: 32,
  ping: 64, media: 128, font: 256, websocket: 512, other: 1024,
};
const ALL_TYPES = 2047;
const TYPE_ALIASES = { xhr: "xmlhttprequest", css: "stylesheet", frame: "subdocument", "object-subrequest": "object", beacon: "ping" };
const UNSUPPORTED_OPTIONS = new Set([
  "csp", "redirect", "redirect-rule", "rewrite", "removeparam", "queryprune", "replace", "header", "permissions",
  "sitekey", "webrtc", "genericblock", "denyallow", "to", "from", "cname", "badfilter", "inline-script",
  "inline-font", "empty", "mp4", "urltransform", "method", "popunder", "popup", "uritransform", "urlskip",
  "strict1p", "strict3p", "1p-strict", "3p-strict", "ipaddress", "reason",
]);
const PROCEDURAL = [":-abp-", ":has-text(", ":contains(", ":matches-css", ":style(", ":remove(", ":upward(",
  ":xpath(", ":min-text-length(", ":watch-attr(", ":others(", ":matches-path(", ":matches-attr(", ":matches-prop(",
  ":remove-attr(", ":remove-class(", ":nth-ancestor(", ":if(", ":if-not(", ":-abp-has("];

/** Maps WebRequest resource types to filter type bits. */
function requestTypeBit(type) {
  switch (type) {
    case "script": return TYPE_BITS.script;
    case "image": case "imageset": return TYPE_BITS.image;
    case "stylesheet": return TYPE_BITS.stylesheet;
    case "object": case "object_subrequest": return TYPE_BITS.object;
    case "xmlhttprequest": return TYPE_BITS.xmlhttprequest;
    case "sub_frame": return TYPE_BITS.subdocument;
    case "ping": case "beacon": return TYPE_BITS.ping;
    case "media": return TYPE_BITS.media;
    case "font": return TYPE_BITS.font;
    case "websocket": return TYPE_BITS.websocket;
    default: return TYPE_BITS.other;
  }
}

/** Approximate registrable domain without a full public suffix list. */
function baseDomain(host) {
  const parts = host.split(".");
  if (parts.length <= 2) return host;
  const sld = parts[parts.length - 2];
  const tld = parts[parts.length - 1];
  const twoLevel = tld.length === 2 && ["co", "com", "net", "org", "gov", "edu", "ac", "or", "ne", "go"].includes(sld);
  return parts.slice(twoLevel ? -3 : -2).join(".");
}

function hostOf(url) {
  try { return new URL(url).hostname.toLowerCase(); } catch (e) { return ""; }
}

function* hostSuffixes(host) {
  let h = host;
  while (h) {
    yield h;
    const i = h.indexOf(".");
    if (i < 0) break;
    h = h.slice(i + 1);
  }
}

function hostMatchesList(host, set) {
  for (const s of hostSuffixes(host)) if (set.has(s)) return true;
  return false;
}

function escapeRegex(s) {
  return s.replace(/[.+?${}()|[\]\\\/]/g, "\\$&");
}

function patternToRegex(pattern) {
  let re = "";
  let p = pattern;
  if (p.startsWith("||")) {
    re = "^[a-z][a-z0-9+.-]*:\\/+(?:[^\\/?#]*\\.)?";
    p = p.slice(2);
  } else if (p.startsWith("|")) {
    re = "^";
    p = p.slice(1);
  }
  let end = "";
  if (p.endsWith("|")) {
    end = "$";
    p = p.slice(0, -1);
  }
  for (const ch of p) {
    if (ch === "*") re += ".*";
    else if (ch === "^") re += "(?:[^a-z0-9_.%-]|$)";
    else re += escapeRegex(ch);
  }
  return re + end;
}

class Rule {
  constructor(pattern, opts, list) {
    this.pattern = pattern;
    this.list = list;
    this.types = opts.types;
    this.party = opts.party; // 0 any, 1 third-party only, 2 first-party only
    this.include = opts.include; // Set of domains or null
    this.exclude = opts.exclude; // Set of domains or null
    this.matchCase = opts.matchCase;
    this.regex = null;
  }

  optionsMatch(ctx) {
    if (!(this.types & ctx.typeBit)) return false;
    if (this.party === 1 && !ctx.thirdParty) return false;
    if (this.party === 2 && ctx.thirdParty) return false;
    if (this.include && !hostMatchesList(ctx.docHost, this.include)) return false;
    if (this.exclude && hostMatchesList(ctx.docHost, this.exclude)) return false;
    return true;
  }

  urlMatches(url, urlLower) {
    if (this.pattern === null) return true; // pure host rule, already matched by host
    if (!this.regex) {
      try { this.regex = new RegExp(patternToRegex(this.matchCase ? this.pattern : this.pattern.toLowerCase())); }
      catch (e) { this.regex = /$^/; }
    }
    return this.regex.test(this.matchCase ? url : urlLower);
  }
}

class FilterEngine {
  constructor() { this.reset(); }

  reset() {
    this.hostBlock = new Map();
    this.hostAllow = new Map();
    this.tokenBlock = new Map();
    this.tokenAllow = new Map();
    this.genericBlock = [];
    this.genericAllow = [];
    this.pageAllow = new Set(); // @@||host^$document
    this.genericHideAllow = new Set(); // $elemhide / $generichide
    this.cosmeticGeneric = [];
    this.cosmeticByHost = new Map();
    this.cosmeticExceptByHost = new Map();
    this.cosmeticGenericExcept = new Set();
    this.networkCount = 0;
    this.cosmeticCount = 0;
    this._genericCss = null;
  }

  addList(text, listId) {
    let n = 0;
    const lines = text.split(/\r?\n/);
    for (const raw of lines) {
      if (this.addRule(raw.trim(), listId)) n++;
    }
    this._genericCss = null;
    return n;
  }

  addRule(line, listId) {
    if (!line || line.startsWith("!") || line.startsWith("[")) return false;
    const cosmeticIdx = line.search(/#@?#/);
    if (cosmeticIdx >= 0 && !/#[?$%]#|#@[?$%]#/.test(line)) return this.addCosmetic(line, cosmeticIdx, listId);
    if (/#[?$%]#|#@[?$%]#|##\+js\(|#\+js\(/.test(line)) return false;
    return this.addNetwork(line, listId);
  }

  addCosmetic(line, idx, listId) {
    const exception = line.charAt(idx + 1) === "@";
    const domains = line.slice(0, idx);
    const selector = line.slice(idx + (exception ? 3 : 2)).trim();
    if (!selector || selector.startsWith("+js(") || PROCEDURAL.some((p) => selector.includes(p))) return false;
    if (!domains) {
      if (exception) this.cosmeticGenericExcept.add(selector);
      else this.cosmeticGeneric.push(selector);
      this.cosmeticCount++;
      return true;
    }
    const include = [];
    const exclude = [];
    for (const d of domains.split(",")) {
      const dom = d.trim().toLowerCase();
      if (!dom) continue;
      if (dom.startsWith("~")) exclude.push(dom.slice(1));
      else include.push(dom);
    }
    if (exception) {
      for (const d of include) this._push(this.cosmeticExceptByHost, d, selector);
    } else if (include.length) {
      for (const d of include) this._push(this.cosmeticByHost, d, selector);
      for (const d of exclude) this._push(this.cosmeticExceptByHost, d, selector);
    } else {
      this.cosmeticGeneric.push(selector);
      for (const d of exclude) this._push(this.cosmeticExceptByHost, d, selector);
    }
    this.cosmeticCount++;
    return true;
  }

  _push(map, key, value) {
    const arr = map.get(key);
    if (arr) arr.push(value);
    else map.set(key, [value]);
  }

  addNetwork(line, listId) {
    let exception = false;
    let text = line;
    if (text.startsWith("@@")) { exception = true; text = text.slice(2); }
    if (text.startsWith("/") && text.lastIndexOf("/") > 0 && /\/(\$[^/]*)?$/.test(text)) return false; // regex rules
    let pattern = text;
    let optText = "";
    const dollar = text.lastIndexOf("$");
    if (dollar >= 0 && !text.slice(dollar).includes("/")) {
      pattern = text.slice(0, dollar);
      optText = text.slice(dollar + 1);
    }
    const opts = { types: ALL_TYPES, party: 0, include: null, exclude: null, matchCase: false };
    let typeInclude = 0;
    let typeExclude = 0;
    let isDocument = false;
    let isElemHide = false;
    if (optText) {
      for (let o of optText.split(",")) {
        o = o.trim().toLowerCase();
        if (!o) continue;
        let negate = false;
        if (o.startsWith("~")) { negate = true; o = o.slice(1); }
        const eq = o.indexOf("=");
        const name = eq >= 0 ? o.slice(0, eq) : o;
        if (UNSUPPORTED_OPTIONS.has(name)) return false;
        if (name === "third-party" || name === "3p") opts.party = negate ? 2 : 1;
        else if (name === "first-party" || name === "1p") opts.party = negate ? 1 : 2;
        else if (name === "domain") {
          const inc = new Set();
          const exc = new Set();
          for (const d of o.slice(eq + 1).split("|")) {
            if (!d) continue;
            if (d.startsWith("~")) exc.add(d.slice(1)); else inc.add(d);
          }
          if (inc.size) opts.include = inc;
          if (exc.size) opts.exclude = exc;
        } else if (name === "match-case") opts.matchCase = true;
        else if (name === "important" || name === "all") { /* no-op */ }
        else if (name === "document" || name === "doc") isDocument = true;
        else if (name === "elemhide" || name === "ehide" || name === "generichide" || name === "ghide") isElemHide = true;
        else {
          const t = TYPE_ALIASES[name] || name;
          const bit = TYPE_BITS[t];
          if (!bit) return false; // unknown option: skip the rule
          if (negate) typeExclude |= bit; else typeInclude |= bit;
        }
      }
    }
    if (typeInclude) opts.types = typeInclude;
    if (typeExclude) opts.types &= ~typeExclude;

    // Page-level exceptions only make sense as exceptions for a host.
    if (isDocument || isElemHide) {
      if (!exception) return false;
      const m = /^\|\|([a-z0-9.-]+)\^?$/.exec(pattern.toLowerCase());
      if (!m) return false;
      if (isDocument) this.pageAllow.add(m[1]);
      if (isElemHide) this.genericHideAllow.add(m[1]);
      this.networkCount++;
      return true;
    }

    if (!pattern || pattern === "*" || pattern === "|" || pattern === "||") return false;

    // Pure host rule: ||example.com^
    const hostMatch = /^\|\|([a-z0-9.-]+)(\^|\^\|)$/.exec(pattern.toLowerCase());
    if (hostMatch && hostMatch[1].includes(".")) {
      const rule = new Rule(null, opts, listId);
      this._push(exception ? this.hostAllow : this.hostBlock, hostMatch[1], rule);
      this.networkCount++;
      return true;
    }

    const rule = new Rule(pattern, opts, listId);
    const token = this._bestToken(opts.matchCase ? pattern : pattern.toLowerCase());
    if (token) this._push(exception ? this.tokenAllow : this.tokenBlock, token, rule);
    else (exception ? this.genericAllow : this.genericBlock).push(rule);
    this.networkCount++;
    return true;
  }

  _bestToken(pattern) {
    const p = pattern.replace(/^\|\|?/, "").replace(/\|$/, "").toLowerCase();
    const re = /[a-z0-9%]{3,}/g;
    let best = null;
    let m;
    while ((m = re.exec(p)) !== null) {
      const start = m.index;
      const end = start + m[0].length;
      const before = start > 0 ? p[start - 1] : "";
      const after = end < p.length ? p[end] : "";
      // A token next to "*" may be partial, so it can't be used as an exact index key.
      if (before === "*" || after === "*") continue;
      if (start === 0 && !pattern.startsWith("|")) {
        if (!pattern.startsWith("||")) continue; // unanchored start could be mid-token
      }
      if (end === p.length && !pattern.endsWith("|") && after === "") continue;
      if (!best || m[0].length > best.length) best = m[0];
    }
    return best;
  }

  /**
   * Returns null when the request may proceed, or the matching rule's list id when it must be blocked.
   * ctx: { url, type, docUrl, topUrl }
   */
  match(ctx) {
    const url = ctx.url;
    const urlLower = url.toLowerCase();
    const reqHost = hostOf(url);
    if (!reqHost) return null;
    const docHost = hostOf(ctx.docUrl || ctx.topUrl || "") || reqHost;
    const topHost = hostOf(ctx.topUrl || ctx.docUrl || "") || docHost;
    if (hostMatchesList(topHost, this.pageAllow)) return null;
    const m = {
      typeBit: requestTypeBit(ctx.type),
      thirdParty: baseDomain(reqHost) !== baseDomain(docHost),
      docHost,
    };
    const blocked = this._find(reqHost, url, urlLower, m, this.hostBlock, this.tokenBlock, this.genericBlock);
    if (!blocked) return null;
    const allowed = this._find(reqHost, url, urlLower, m, this.hostAllow, this.tokenAllow, this.genericAllow);
    return allowed ? null : blocked.list;
  }

  _find(reqHost, url, urlLower, m, hostMap, tokenMap, generic) {
    for (const h of hostSuffixes(reqHost)) {
      const rules = hostMap.get(h);
      if (rules) for (const r of rules) if (r.optionsMatch(m)) return r;
    }
    const tokens = urlLower.match(/[a-z0-9%]{3,}/g);
    if (tokens) {
      const seen = new Set();
      for (const t of tokens) {
        if (seen.has(t)) continue;
        seen.add(t);
        const rules = tokenMap.get(t);
        if (rules) for (const r of rules) if (r.optionsMatch(m) && r.urlMatches(url, urlLower)) return r;
      }
    }
    for (const r of generic) if (r.optionsMatch(m) && r.urlMatches(url, urlLower)) return r;
    return null;
  }

  /** CSS that hides ad elements for a page host. mode: "all" | "specific" | "off". */
  cssFor(host, mode) {
    if (mode === "off" || !host) return "";
    if (hostMatchesList(host, this.pageAllow)) return "";
    const except = new Set(this.cosmeticGenericExcept);
    for (const h of hostSuffixes(host)) {
      const ex = this.cosmeticExceptByHost.get(h);
      if (ex) for (const s of ex) except.add(s);
    }
    const out = [];
    for (const h of hostSuffixes(host)) {
      const list = this.cosmeticByHost.get(h);
      if (list) for (const s of list) if (!except.has(s)) out.push(s);
    }
    let css = out.map((s) => s + "{display:none!important}").join("\n");
    if (mode === "all" && !hostMatchesList(host, this.genericHideAllow)) {
      if (except.size === this.cosmeticGenericExcept.size) {
        if (this._genericCss === null) {
          this._genericCss = this.cosmeticGeneric.filter((s) => !this.cosmeticGenericExcept.has(s))
            .map((s) => s + "{display:none!important}").join("\n");
        }
        css += "\n" + this._genericCss;
      } else {
        css += "\n" + this.cosmeticGeneric.filter((s) => !except.has(s)).map((s) => s + "{display:none!important}").join("\n");
      }
    }
    return css;
  }
}

if (typeof module !== "undefined") {
  module.exports = { FilterEngine, patternToRegex, baseDomain, requestTypeBit };
}
