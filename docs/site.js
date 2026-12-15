"use strict";
const $ = (id) => document.getElementById(id);
const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
const store = {
  get(k) { try { return localStorage.getItem(k); } catch (e) { return null; } },
  set(k, v) { try { localStorage.setItem(k, v); } catch (e) {} },
};

/* ---------- Pages, the wipe, and the prompt bar ---------- */
const PAGES = ["home", "features", "multiplayer", "download", "updates", "questions"];
const INNER = PAGES.slice(1);
const NAMES = { features: "Features", multiplayer: "Multiplayer", download: "Download", updates: "Updates", questions: "Questions" };
// Old addresses still work: each goes to the page that took it over, with the right item selected
const MOVED = { guide: ["download"], models: ["features", "f-models"], particles: ["features", "f-particles"], extras: ["features", "f-reactions"],
  reactions: ["features", "f-reactions"], lyrics: ["features", "f-lyrics"], servers: ["multiplayer"] };
const keyOf = () => { const h = location.hash.slice(1), m = MOVED[h]; const k = m ? m[0] : h; return PAGES.includes(k) ? k : "home"; };
const menuLinks = [...document.querySelectorAll(".menu a")];
let current = null, timer = null, lastFrom = null;

function neighbours(key) {
  const i = INNER.indexOf(key);
  return { prev: INNER[i - 1] || null, next: INNER[i + 1] || null };
}
function swap(key) {
  document.querySelectorAll(".page").forEach((p) => p.classList.toggle("on", p.dataset.page === key));
  document.body.dataset.page = key;
  current = key;
  // Anything sized while its page was hidden (the bands, the character) measured zero; re-fit now it shows
  requestAnimationFrame(() => dispatchEvent(new Event("resize")));
  const moved = MOVED[location.hash.slice(1)];
  if (moved && moved[1]) { const b = document.querySelector(`[data-for="${moved[1]}"]`); if (b) b.click(); }
  playMedia();
  if (key === "home") {
    const a = lastFrom && menuLinks.find((l) => l.hash === "#" + lastFrom);
    if (a) { select(a); a.focus({ preventScroll: true }); }
    return;
  }
  const page = $("pg-" + key), { prev, next } = neighbours(key);
  $("pageAbout").textContent = page.dataset.about || "";
  const nav = $("promptNav");
  nav.replaceChildren();
  const link = (href, k, label) => { const a = document.createElement("a"); a.href = href; a.innerHTML = `<span class="key">${k}</span>`; a.append(label); nav.append(a); };
  if (page.querySelector("[data-picker], #logList")) { const s = document.createElement("span"); s.innerHTML = '<span class="key">↑↓</span>Select'; nav.append(s); }
  if (prev) link("#" + prev, "←", NAMES[prev]);
  if (next) link("#" + next, "→", NAMES[next]);
  link("#", "Esc", "Menu");
  const h = page.querySelector("h1[tabindex]");
  if (h) h.focus({ preventScroll: true });
}
function go() {
  const key = keyOf();
  if (key === current) { swap(key); return; }
  if (current && current !== "home") lastFrom = current;
  if (!current || still) { swap(key); return; }
  const w = $("wipe");
  clearTimeout(timer);
  w.classList.remove("run"); void w.offsetWidth; w.classList.add("run");
  timer = setTimeout(() => { swap(key); timer = setTimeout(() => w.classList.remove("run"), 420); }, 400);
}

/* Each highlightable item carries a red copy of its words, shown only inside the white wedge */
document.querySelectorAll(".pick").forEach((el) => {
  const r = document.createElement("span");
  r.className = "r"; r.setAttribute("aria-hidden", "true"); r.textContent = el.textContent;
  el.append(r);
});
// The red wedge beats every second or so: a quick swell out from behind the white one, drifting a random way
const BEAT = 280;
(function beatLoop() {
  setTimeout(beatLoop, BEAT + 450 + Math.random() * 650);
  if (still || !Element.prototype.animate) return;
  document.querySelectorAll(".page.on .pick.sel").forEach((el) => {
    const a = Math.random() * Math.PI * 2, d = 6 + Math.random() * 8;
    const dx = Math.cos(a) * d, dy = Math.sin(a) * d * 0.6;
    try {
      el.animate([
        { transform: "none" },
        { transform: `translate(${dx}px, ${dy}px) scale(1.12)`, offset: 0.3 },
        { transform: `translate(${dx * 0.6}px, ${dy * 0.6}px) scale(1.035)`, offset: 0.65 },
        { transform: "none" },
      ], { duration: BEAT, easing: "ease-out", pseudoElement: "::before" });
    } catch (e) {}
  });
})();

/* The home menu keeps one item selected, like a game cursor */
function select(a) { menuLinks.forEach((l) => l.classList.toggle("sel", l === a)); }
menuLinks.forEach((a) => {
  a.addEventListener("mouseenter", () => select(a));
  a.addEventListener("focus", () => select(a));
});
select(menuLinks[0]);

/* ---------- Lists on the inner pages: pick an item, its panel shows ---------- */
document.querySelectorAll("[data-picker]").forEach((area) => {
  const tabs = [...area.querySelectorAll(".list button")];
  const pick = (b) => {
    tabs.forEach((t) => {
      const on = t === b, panel = $(t.dataset.for);
      t.classList.toggle("sel", on); t.setAttribute("aria-selected", on); t.tabIndex = on ? 0 : -1;
      t.id = t.id || "tab-" + t.dataset.for; t.setAttribute("aria-controls", t.dataset.for);
      panel.setAttribute("aria-labelledby", t.id);
      panel.classList.toggle("on", on);
    });
    playMedia();
  };
  tabs.forEach((t) => { t.addEventListener("click", () => pick(t)); t.addEventListener("mouseenter", () => { if (matchMedia("(hover: hover)").matches) pick(t); }); });
  area.step = (d) => { const i = tabs.findIndex((t) => t.classList.contains("sel")); const n = tabs[(i + d + tabs.length) % tabs.length]; pick(n); n.focus({ preventScroll: true }); };
  pick(tabs[0]);
});

/* Videos in panels load the first time their panel shows, and only play while it's on screen */
function playMedia() {
  document.querySelectorAll("video[data-src]").forEach((v) => {
    const on = !!v.closest(".page.on") && !!v.closest(".panel.on") && !document.hidden;
    if (on && !v.dataset.loaded) {
      v.dataset.loaded = "1";
      for (const [ext, type] of [["webm", "video/webm"], ["mp4", "video/mp4"]]) { const s = document.createElement("source"); s.src = `${v.dataset.src}.${ext}`; s.type = type; v.append(s); }
      v.preload = "auto"; v.load();
    }
    if (on && !still) v.play().catch(() => {}); else v.pause();
  });
}
document.addEventListener("visibilitychange", playMedia);

document.addEventListener("keydown", (e) => {
  if (e.altKey || e.ctrlKey || e.metaKey) return;
  const tag = (e.target.tagName || "").toLowerCase();
  if (tag === "select") return;
  if (current !== "home") {
    if (e.key === "Escape") { e.preventDefault(); location.hash = ""; return; }
    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      const d = e.key === "ArrowDown" ? 1 : -1, page = $("pg-" + current), area = page.querySelector("[data-picker]");
      if (area) { e.preventDefault(); area.step(d); return; }
      if (current === "updates" && REL.length) { e.preventDefault(); const i = (relIndex + d + REL.length) % REL.length; openRel(i); $("logList").querySelectorAll("button")[i].focus({ preventScroll: true }); return; }
    }
    const { prev, next } = neighbours(current);
    if (e.key === "ArrowLeft" && prev) { e.preventDefault(); location.hash = prev; }
    if (e.key === "ArrowRight" && next) { e.preventDefault(); location.hash = next; }
    return;
  }
  const i = menuLinks.findIndex((l) => l.classList.contains("sel"));
  if (e.key === "ArrowDown" || e.key === "ArrowUp") {
    e.preventDefault();
    menuLinks[e.key === "ArrowDown" ? (i + 1) % menuLinks.length : (i - 1 + menuLinks.length) % menuLinks.length].focus();
  } else if (e.key === "Enter" && tag === "body") {
    menuLinks[i].click();
  }
});
addEventListener("hashchange", go);
go();

/* ---------- Animated water: Paper Shaders' Water shader (Apache 2.0), served from this site ---------- */
(async function () {
  try {
    const m = await import("./vendor/water.js");
    const img = new Image();
    img.src = m.emptyPixel;
    await img.decode();
    new m.ShaderMount($("water"), m.waterFragmentShader, {
      u_image: img,
      u_colorBack: m.getShaderColorFromString("rgba(0,0,0,0)"),
      u_colorHighlight: m.getShaderColorFromString("#ffffff"),
      u_highlights: 0.55, u_layering: 0.5, u_waves: 0.3, u_edges: 1, u_caustic: 0, u_size: 0.42,
      u_fit: m.ShaderFitOptions.cover, u_rotation: 0, u_scale: 1, u_offsetX: 0, u_offsetY: 0,
      u_originX: 0.5, u_originY: 0.5, u_worldWidth: 0, u_worldHeight: 0,
    }, { premultipliedAlpha: true, alpha: true }, still ? 0 : 0.35, 12, 1, 1920 * 1080);
    document.body.classList.add("live-water");
  } catch (e) { /* the still texture stays */ }
})();

/* ---------- Releases, read live from GitHub ---------- */
const REPO = "raincandyfx/rainium", RELEASES = `https://github.com/${REPO}/releases`;
const JAR = /^rainium-([^+]+)\+([0-9][0-9.]*)\.jar$/;
const PAPER = /^rainium-paper-([0-9][^+]*)\.jar$/;
const GH = /^https:\/\/github\.com\//;
let REL = [], relIndex = 0;

fetch(`https://api.github.com/repos/${REPO}/releases?per_page=100`)
  .then((r) => { if (!r.ok) throw new Error("HTTP " + r.status); return r.json(); })
  .then(render)
  .catch(() => {
    $("status").textContent = "Version details didn't load. The button still gets the latest release.";
    $("relStatus").innerHTML = `Releases didn't load. See them on <a href="${RELEASES}">GitHub</a>.`;
  });

function render(releases) {
  // Only links that really point at GitHub are used
  releases = (Array.isArray(releases) ? releases : []).filter((r) => r && !r.draft).map((r) => ({ ...r, assets: (r.assets || []).filter((a) => GH.test(a.browser_download_url || "")) }));
  const ALL = releases.flatMap((r) => r.assets.filter((a) => JAR.test(a.name) || PAPER.test(a.name)));
  REL = releases.filter((r) => !r.prerelease).map((r) => {
    const jar = r.assets.find((a) => JAR.test(a.name));
    if (!jar) return null;
    const [, version, mc] = jar.name.match(JAR);
    return { r, jar, version, mc, date: new Date(r.published_at) };
  }).filter(Boolean).sort((a, b) => b.date - a.date);
  if (!REL.length) { $("relStatus").textContent = "Nothing released yet."; return; }

  // The dropdown: one entry per Minecraft version (the newest main release for it, or the newest dev build
  // when no main release supports it yet), then the server plugin.
  const mcCmp = (a, b) => { const p = a.split(".").map(Number), q = b.split(".").map(Number);
    for (let i = 0; i < Math.max(p.length, q.length); i++) if ((p[i] || 0) !== (q[i] || 0)) return (q[i] || 0) - (p[i] || 0); return 0; };
  const builds = releases.flatMap((r) => r.assets.filter((a) => JAR.test(a.name)).map((jar) => {
    const [, version, mc] = jar.name.match(JAR);
    return { r, jar, version, mc, date: new Date(r.published_at), dev: !!r.prerelease };
  })).sort((a, b) => (a.dev - b.dev) || (b.date - a.date));
  const DL = [];
  for (const x of builds) if (!DL.some((d) => d.mc === x.mc)) DL.push(x);
  DL.sort((a, b) => mcCmp(a.mc, b.mc));
  const srv = releases.map((r) => ({ r, jar: r.assets.find((a) => PAPER.test(a.name)) }))
    .filter((x) => x.jar).sort((a, b) => (!!a.r.prerelease - !!b.r.prerelease) || (new Date(b.r.published_at) - new Date(a.r.published_at)))[0];
  if (srv) DL.push({ r: srv.r, jar: srv.jar, version: srv.jar.name.match(PAPER)[1], server: true, date: new Date(srv.r.published_at), dev: !!srv.r.prerelease });

  const latest = REL[0];
  const total = ALL.reduce((t, a) => t + (a.download_count || 0), 0);
  $("dlCount").hidden = total <= 0;
  $("dlCount").innerHTML = `<b>${total.toLocaleString("en-US")}</b> download${total === 1 ? "" : "s"}`;
  const showVer = (i) => {
    const x = DL[i];
    $("bigVer").textContent = x.version;
    $("srvNote").hidden = !x.server;
    $("bigCap").textContent = x.server
      ? `${x.dev ? "Dev build of the" : "The"} server plugin, released ${fmtDate(x.date)}.`
      : `${x.r.id === latest.r.id ? "The latest release" : x.dev ? "A dev build" : "The release"} for Minecraft ${x.mc}, released ${fmtDate(x.date)}.`;
    $("betaNote").hidden = !isBeta(x);
    $("mainDl").href = x.jar.browser_download_url;
    $("mainDlLabel").textContent = `Download ${x.version}`;
    $("mainDlSub").textContent = `${x.jar.name}, ${fmtSize(x.jar.size)}`;
  };
  showVer(0);
  const sel = $("verSel");
  sel.innerHTML = DL.map((x, i) => `<option value="${i}">${x.server ? "Server (Paper, Spigot)" : "Minecraft " + esc(x.mc)}</option>`).join("");
  sel.disabled = DL.length < 2;
  sel.addEventListener("change", () => showVer(+sel.value));

  $("logList").innerHTML = REL.map((x, i) => `<li><button class="pick" role="tab" id="tab-${i}" aria-selected="${i === 0}" aria-controls="logPanel" tabindex="${i === 0 ? 0 : -1}" data-i="${i}"><b>${esc(x.version)}</b><span>${fmtDate(x.date)}</span></button></li>`).join("");
  $("logList").querySelectorAll("button").forEach((t) => t.addEventListener("click", () => openRel(+t.dataset.i)));
  openRel(0);
}

function openRel(i) {
  const x = REL[i];
  relIndex = i;
  if (i === 0) store.set("rainium-seen", x.version);
  $("logList").querySelectorAll("button").forEach((b, k) => { b.setAttribute("aria-selected", k === i); b.tabIndex = k === i ? 0 : -1; b.classList.toggle("sel", k === i); });
  $("logPanel").setAttribute("aria-labelledby", "tab-" + i);
  $("logWho").textContent = x.version;
  const box = $("logDetail");
  box.innerHTML = `
    <div class="tags">${i === 0 ? '<span class="tag-chip latest">Latest</span>' : ""}${isBeta(x) ? '<span class="tag-chip beta">Beta</span>' : ""}<span class="tag-chip">${fmtDate(x.date)}</span></div>
    ${x.r.body ? `<div class="md">${md(x.r.body)}</div>` : ""}
    <a class="get" href="${esc(RELEASES + "/tag/" + encodeURIComponent(x.r.tag_name))}">All files for ${esc(x.version)} on GitHub</a>`;
  box.scrollTop = 0;
}

function isBeta(x) { return /^0\./.test(x.version); }
function esc(s) { return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])); }
function fmtDate(d) { return d.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" }); }
function fmtSize(b) { return b > 1048576 ? (b / 1048576).toFixed(1) + " MB" : Math.max(1, Math.round(b / 1024)) + " KB"; }

// Release notes come from CHANGELOG.md. Everything is escaped first; only https links are turned into links.
// Lines about dev builds are left out: the site lists main releases only.
function md(src) {
  const inline = (t) => esc(t).replace(/`([^`]+)`/g, "<code>$1</code>").replace(/\*\*([^*]+)\*\*/g, "<b>$1</b>")
    .replace(/\[([^\]]+)\]\((https:\/\/[^)\s"]+)\)/g, '<a href="$2" rel="noopener">$1</a>');
  let out = "", depth = 0, para = [];
  const flush = () => { if (para.length) { out += `<p>${inline(para.join(" "))}</p>`; para = []; } };
  const listTo = (n) => { while (depth < n) { out += "<ul>"; depth++; } while (depth > n) { out += "</ul>"; depth--; } };
  for (const raw of String(src).replace(/\r/g, "").split("\n")) {
    const line = raw.trimEnd(); let m;
    if (/dev build/i.test(line) && !/^\s*[-*]\s+\*\*/.test(line)) continue;
    if ((m = line.match(/^#{1,6}\s+(.*)/))) { flush(); listTo(0); out += `<h4>${inline(m[1])}</h4>`; }
    else if ((m = line.match(/^(\s*)[-*]\s+(.*)/))) { flush(); listTo(m[1].length >= 2 ? 2 : 1); out += `<li>${inline(m[2])}</li>`; }
    else if ((m = line.match(/^>\s?(.*)/))) { flush(); listTo(0); out += `<p><em>${inline(m[1])}</em></p>`; }
    else if (!line.trim()) { flush(); listTo(0); }
    else { listTo(0); para.push(line.trim()); }
  }
  flush(); listTo(0);
  return out;
}

/* ---------- RAINIUM up the white band on the home page, and each page's name up its own band ----------
   Each word is measured once the font is in, then drawn as thick as the band is wide at the bottom and the full
   height of the page; the band's slope cuts into it towards the top. */
(function fitNames() {
  const fit = (svg) => {
    const strip = svg.parentElement, text = svg.querySelector("text:not(.echo)");
    const W = strip.clientWidth, H = strip.clientHeight;
    if (!W || !H) return;
    const box = text.getBBox();
    if (!box.width) return;
    const cs = getComputedStyle(text), ctx = document.createElement("canvas").getContext("2d");
    ctx.font = `${cs.fontStyle} ${cs.fontWeight} 100px ${cs.fontFamily}`;
    const m = ctx.measureText(text.textContent);
    const A = m.actualBoundingBoxAscent || 72, D = m.actualBoundingBoxDescent || 0;
    const pad = W * 0.05, thick = W - 2 * pad, len = H - 2 * pad;
    svg.setAttribute("viewBox", `${-A} ${-(box.x + box.width)} ${A + D} ${box.width}`);
    svg.setAttribute("preserveAspectRatio", "none");
    svg.style.left = pad + "px"; svg.style.top = pad + "px";
    svg.style.width = thick + "px"; svg.style.height = len + "px";
  };
  const all = () => document.querySelectorAll(".page.on .strip svg").forEach(fit);
  all();
  addEventListener("resize", all);
  if (document.fonts) document.fonts.ready.then(all);
})();

/* ---------- Home: characters recorded in game, as a gallery that goes round and round ----------
   Each clip lives in hero/<id>/ and is made by hero/tools/make_loop.py from an in-game recording:
   clip.mp4 / clip.webm play a looping stretch of the recording in real time, with the picture in the
   top half and its transparency in the bottom half (so it works in every browser); WebGL puts them back together.
   If video or WebGL isn't available, 00–31.webp cross-fade instead.
   w/h: the clip's size (as printed by make_loop.py). Optional: k scales it on screen, x/y place its centre (0–1 of the area).
   A visitor gets a random one; the arrows step through the rest. */
const CLIPS = [
  { id: "halo", w: 770, h: 1078, f: 1056, mid: 686, k: 0.773, t: 5.5, label: "A player wearing the Gold halo" },
  { id: "wings", w: 662, h: 1142, f: 1127, k: 1.07, t: 6.4, label: "A player with dark red wings" },
  { id: "pod", w: 786, h: 1064, f: 1051, k: 0.896, t: 11.5, label: "A player with a floating robot pod" },
  { id: "spear", w: 992, h: 1054, f: 944, k: 0.946, t: 3.2, label: "A player holding a long red spear" },
  { id: "doll", w: 1000, h: 1140, f: 1085, k: 0.868, t: 10.3, label: "A player with a small doll sitting on their head" },
];
// f: the row the feet stand on (in the clip's pixels); every character's feet are lined up on the same line.
// k: sizes each clip so the distance from the feet to the top of the head is the same for every character
// (so heads line up too, even when the legs are bent); halo and spear are then at 0.75 of that. mid: instead of standing on the feet line, put this row
// (halfway between head and feet) halfway up the others.
// The doll is the reference: from the top of its plush to its feet it is as tall as `span` below.
// s: playback speed (1 = as recorded, the default). t: loop length in seconds (default 8), for pacing the still-picture fallback.
window.startHero = (function () {
  let started = false;
  const onHome = () => document.body.dataset.page === "home" && !document.hidden;
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  let host, hero, stage, back, front, canvas, gl, video, cur = 0, mode = "video";
  let fb = null; // the running still-picture fallback, if any

  // Size and place the current clip: one scale for all of them, feet on the same line.
  const FEET = 0.9; // where the feet stand, as a share of the area's height
  const HEAD = 764; // feet to top of head, in the units k is measured against
  const DOLL_TALL = 1005; // the doll clip from the top of the plush to the feet, in its pixels
  function layout() {
    const c = CLIPS[cur], W = hero.clientWidth, H = hero.clientHeight;
    // The height the old eight-item menu took up: about two thirds of the window, between 346 and 710 px
    const span = Math.min(710, Math.max(346, innerHeight * 0.672));
    const doll = CLIPS.find((d) => d.id === "doll");
    const s = span / (DOLL_TALL * (doll ? doll.k : 1)) * (c.k || 1);
    const w = c.w * s, h = c.h * s, left = W * (c.x ?? 0.5) - w / 2;
    const unit = s / (c.k || 1); // the shared feet-to-head height is HEAD of these units for every clip
    const top = c.mid != null ? H * FEET - (HEAD / 2) * unit - c.mid * s : H * FEET - (c.f ?? c.h) * s;
    for (const el of [canvas, back, front]) {
      if (!el) continue;
      el.style.left = left + "px"; el.style.top = top + "px"; el.style.width = w + "px"; el.style.height = h + "px";
    }
  }

  function setupGL() {
    canvas = document.createElement("canvas");
    gl = canvas.getContext("webgl", { premultipliedAlpha: true, alpha: true, antialias: false });
    if (!gl) return false;
    const vs = "attribute vec2 p; varying vec2 uv; void main(){ uv = vec2(p.x * 0.5 + 0.5, 0.5 - p.y * 0.5); gl_Position = vec4(p, 0.0, 1.0); }";
    const fs = "precision mediump float; varying vec2 uv; uniform sampler2D t; void main(){ vec3 c = texture2D(t, vec2(uv.x, uv.y * 0.5)).rgb; float a = texture2D(t, vec2(uv.x, 0.5 + uv.y * 0.5)).r; gl_FragColor = vec4(c * a, a); }";
    const sh = (type, src) => { const x = gl.createShader(type); gl.shaderSource(x, src); gl.compileShader(x); return x; };
    const prog = gl.createProgram();
    gl.attachShader(prog, sh(gl.VERTEX_SHADER, vs)); gl.attachShader(prog, sh(gl.FRAGMENT_SHADER, fs)); gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) return false;
    gl.useProgram(prog);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
    const loc = gl.getAttribLocation(prog, "p");
    gl.enableVertexAttribArray(loc); gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
    gl.bindTexture(gl.TEXTURE_2D, gl.createTexture());
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.clearColor(0, 0, 0, 0);

    video = document.createElement("video");
    video.muted = true; video.loop = true; video.playsInline = true; video.preload = "auto";
    video.setAttribute("muted", ""); video.setAttribute("playsinline", "");
    video.addEventListener("loadedmetadata", () => { video.playbackRate = CLIPS[cur].s || 1; });
    const draw = () => {
      if (video.readyState < 2) return;
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, video);
      gl.clear(gl.COLOR_BUFFER_BIT);
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    };
    const loop = () => { draw(); schedule(); };
    const schedule = () => (video.requestVideoFrameCallback ? video.requestVideoFrameCallback(loop) : requestAnimationFrame(loop));
    video.addEventListener("loadeddata", () => { draw(); reveal(); if (!still) { schedule(); sync(); } });
    video.addEventListener("error", () => { if (mode === "video") { mode = "stills"; host.classList.remove("video"); load(); } });
    stage.prepend(canvas);
    return true;
  }
  const sync = () => {
    if (mode !== "video" || still) return;
    onHome() ? video.play().catch(() => {}) : video.pause();
  };
  const mp4 = () => document.createElement("video").canPlayType('video/mp4; codecs="avc1.640028"');

  function reveal() {
    hero.classList.add("has-model");
    host.classList.remove("out");
  }

  // Still pictures, cross-faded in a loop
  function stills(c) {
    const N = 32, STEP = (c.t || 8) * 1000 / N / (c.s || 1), token = {};
    fb = token;
    const order = [...Array(N).keys()]; // the clips loop, so the stills do too
    const frames = [];
    for (let i = 0; i < N; i++) {
      const im = new Image();
      im.onload = () => { if (i === 0 && fb === token) { back.src = im.src; front.style.opacity = 0; reveal(); } };
      im.src = `hero/${c.id}/${String(i).padStart(2, "0")}.webp`;
      frames.push(im);
    }
    if (still) return;
    let i = 0, t0 = 0;
    const loaded = (k) => frames[k].complete && frames[k].naturalWidth > 0;
    const at = (k) => frames[order[k % order.length]];
    function tick(now) {
      if (fb !== token) return;
      requestAnimationFrame(tick);
      if (!onHome()) { t0 = 0; return; }
      const next = (i + 1) % order.length;
      if (!loaded(order[i]) || !loaded(order[next])) return;
      if (!t0) { t0 = now; back.src = at(i).src; front.src = at(next).src; }
      const u = (now - t0) / STEP;
      if (u >= 1) { i = next; t0 = now; back.src = at(i).src; front.src = at(i + 1).src; front.style.opacity = 0; return; }
      front.style.opacity = u;
    }
    requestAnimationFrame(tick);
  }

  // Download every clip once (the current one first) and play them from memory, so the arrows switch instantly
  const ready = {};
  const clipUrl = (c) => `hero/${c.id}/clip.${mp4() ? "mp4" : "webm"}`;
  async function preload() {
    const order = CLIPS.map((_, i) => CLIPS[(cur + i) % CLIPS.length]);
    const extra = [`img/particles.${mp4() ? "mp4" : "webm"}`];
    const total = order.length + extra.length;
    let done = 0;
    const tick = () => { done++; window.loadProgress = done / total; document.dispatchEvent(new Event("rainium-load")); };
    for (const c of order) {
      try { const r = await fetch(clipUrl(c)); if (r.ok) ready[c.id] = URL.createObjectURL(await r.blob()); } catch (e) {}
      tick();
    }
    for (const u of extra) { try { await (await fetch(u)).blob(); } catch (e) {} tick(); }
    for (const u of ["img/readme/characters.png", "img/editor.jpg", "img/reactions.jpg", "img/lyrics.jpg"]) { const im = new Image(); im.src = u; }
  }

  function load() {
    const c = CLIPS[cur];
    host.setAttribute("aria-label", c.label);
    fb = null;
    if (mode === "video") {
      canvas.width = c.w; canvas.height = c.h; gl.viewport(0, 0, c.w, c.h);
      video.defaultPlaybackRate = c.s || 1;
      video.src = ready[c.id] || clipUrl(c);
      video.load();
    } else {
      stills(c);
    }
    layout();
  }

  // Step to another clip: slide the current one out, swap, and fade the new one in when it's ready
  let busy = false;
  function go(dir) {
    if (busy) return;
    busy = true;
    host.style.setProperty("--dx", (dir > 0 ? -40 : 40) + "px");
    host.classList.add("out");
    setTimeout(() => {
      cur = (cur + dir + CLIPS.length) % CLIPS.length;
      host.style.setProperty("--dx", (dir > 0 ? 40 : -40) + "px");
      load();
      busy = false;
    }, still ? 0 : 230);
  }

  return function startHero() {
    if (started || !CLIPS.length) return;
    started = true;
    host = document.getElementById("heroModel"); hero = document.getElementById("hero");
    stage = host.querySelector(".stage"); back = host.querySelector(".b"); front = host.querySelector(".f");
    cur = Math.floor(Math.random() * CLIPS.length);
    let ok = false;
    try { ok = setupGL(); } catch (e) { ok = false; }
    if (ok) host.classList.add("video"); else { mode = "stills"; canvas = null; }
    host.classList.add("out");
    load();
    window.heroPreload = mode === "video" ? preload() : Promise.resolve();
    addEventListener("resize", layout);
    new MutationObserver(sync).observe(document.body, { attributes: true, attributeFilter: ["data-page"] });
    document.addEventListener("visibilitychange", sync);
    if (CLIPS.length > 1) {
      const prev = document.getElementById("heroPrev"), next = document.getElementById("heroNext");
      prev.hidden = next.hidden = false;
      prev.addEventListener("click", () => go(-1));
      next.addEventListener("click", () => go(1));
    }
  };
})();
// Start straight away, even behind the intro, so the first character is loaded and the rest download while it shows
window.startHero();

/* ---------- Intro: any click or key slides the white page away to reveal the home page ---------- */
(function () {
  const html = document.documentElement, intro = document.getElementById("intro");
  if (!html.classList.contains("intro-on")) return;
  intro.focus({ preventScroll: true });
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  let started = false, loaded = false;
  // A short wait first, so every clip is already in memory when the page opens
  const t0 = performance.now(), bar = intro.querySelector(".intro-load");
  const paint = () => bar.style.setProperty("--p", window.loadProgress || 0.05);
  document.addEventListener("rainium-load", paint); paint();
  const open = () => {
    if (loaded) return;
    loaded = true; intro.classList.remove("loading");
  };
  Promise.race([window.heroPreload || Promise.resolve(), new Promise((r) => setTimeout(r, 12000))])
    .then(() => setTimeout(open, Math.max(0, 700 - (performance.now() - t0))));
  const go = (e) => {
    if (e) { e.preventDefault(); e.stopImmediatePropagation(); }
    if (started || !loaded) return;
    started = true;
    removeEventListener("keydown", go, true);
    html.classList.remove("intro-on");
    if (window.musicStart) window.musicStart();
    try { screen.orientation.lock("landscape").catch(() => {}); } catch (e) {}
    window.startHero();
    if (still) return;
    intro.classList.add("panning");
    setTimeout(() => intro.classList.remove("panning"), 850);
  };
  intro.addEventListener("pointerdown", go);
  addEventListener("keydown", go, true);
})();

/* ---------- Music: starts on the first click or key (the intro one), then plays on every page ---------- */
(function () {
  const SONG = "https://soundcloud.com/asfsdfgj/color-your-night";
  const box = document.getElementById("music"), btn = document.getElementById("musBtn"), frame = document.getElementById("musFrame");
  const nameEl = document.getElementById("musName"), sub = document.getElementById("musSub"), bar = document.getElementById("musBar");
  let w = null, ready = false, wantPlay = false, touched = false;

  const paint = (on) => { box.dataset.playing = on; btn.setAttribute("aria-pressed", on); btn.setAttribute("aria-label", on ? "Pause music" : "Play music"); sub.textContent = on ? "Playing" : "Paused"; };
  const VOL = 25; // percent of full volume
  const play = () => { wantPlay = true; if (w && ready) { w.setVolume(VOL); w.play(); } };
  const pause = () => { wantPlay = false; if (w && ready) w.pause(); paint(false); };

  const load = document.createElement("script");
  load.src = "https://w.soundcloud.com/player/api.js";
  load.onload = () => {
    frame.src = "https://w.soundcloud.com/player/?url=" + encodeURIComponent(SONG) + "&auto_play=false&hide_related=true&show_comments=false&show_user=false&visual=false";
    w = SC.Widget(frame);
    w.bind(SC.Widget.Events.READY, () => {
      ready = true; box.hidden = false;
      w.setVolume(VOL);
      w.getCurrentSound((s) => { if (s && s.title) nameEl.firstChild.textContent = s.title; });
      if (wantPlay) w.play();
    });
    w.bind(SC.Widget.Events.PLAY, () => w.setVolume(VOL));
    w.bind(SC.Widget.Events.PLAY, () => paint(true));
    w.bind(SC.Widget.Events.PAUSE, () => paint(false));
    w.bind(SC.Widget.Events.PLAY_PROGRESS, (e) => bar.style.setProperty("--v", Math.round(e.relativePosition * 100) + "%"));
    w.bind(SC.Widget.Events.FINISH, () => { w.seekTo(0); w.play(); });
  };
  document.head.appendChild(load);

  btn.addEventListener("click", () => { touched = true; box.dataset.playing === "true" ? pause() : play(); });

  // First interaction anywhere (the intro screen, or the page itself when a link skips the intro) starts it
  const first = (e) => {
    if (touched) return;
    touched = true;
    removeEventListener("pointerdown", first, true); removeEventListener("keydown", first, true);
    if (e.target.closest && e.target.closest("#music")) return;
    play();
  };
  addEventListener("pointerdown", first, true);
  addEventListener("keydown", first, true);
  window.musicStart = () => first({ target: document });
  window.musicPause = pause;
})();

/* ---------- Keep casual visitors from right-clicking or opening the source/devtools.
   This is a deterrent, not real protection: anyone who knows the Network tab or
   view-source: still gets the page, and the repo is public anyway. ---------- */
(function () {
  addEventListener("contextmenu", (e) => e.preventDefault());
  addEventListener("keydown", (e) => {
    const k = e.key.toLowerCase();
    const blocked =
      k === "f12" ||
      (e.ctrlKey && !e.altKey && k === "u") ||
      ((e.ctrlKey || e.metaKey) && e.shiftKey && ["i", "j", "c"].includes(k));
    if (blocked) e.preventDefault();
  });
})();

