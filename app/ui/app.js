"use strict";
const $ = (s) => document.querySelector(s);
const $$ = (s) => [...document.querySelectorAll(s)];
let S = null;
let game = { phase: "idle" };

async function api(path, body) {
  const opt = body === undefined ? {} : { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) };
  const r = await fetch("/api/" + path, opt);
  const data = await r.json();
  if (!r.ok) throw new Error(data.error || "Something went wrong");
  return data;
}

let toastTimer;
function toast(text) {
  const t = $("#toast");
  t.textContent = text; t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (t.hidden = true), 3200);
}

let saveTimer = null;
const pending = {};
function save(changes) {
  Object.assign(pending, changes);
  Object.assign(S.settings, changes);
  clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    const send = { ...pending };
    for (const k in pending) delete pending[k];
    await api("settings", send);
  }, 250);
}

function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
}

/* ---------- navigation ---------- */
function show(page) {
  document.body.dataset.page = page;
  $$(".page").forEach((p) => p.classList.toggle("on", p.id === "page-" + page));
  $$(".nav").forEach((n) => n.classList.toggle("on", n.dataset.page === page));
  if (page === "mods") renderLibrary();
  if (page === "profiles") renderProfiles();
  if (page === "modpacks" && !$("#mpGrid").children.length) mpSearch(true);
}
function showTab(tab) {
  $$(".tab").forEach((t) => t.classList.toggle("on", t.dataset.tab === tab));
  $$(".tabpage").forEach((p) => p.classList.toggle("on", p.id === "tab-" + tab));
  if (tab === "browse" && !$("#mrGrid").children.length) search(true);
  if (tab === "installed") renderLibrary();
  if (tab === "resourcepack" || tab === "shader") openContent(tab);
}
$$("[data-page]").forEach((b) => b.addEventListener("click", () => show(b.dataset.page)));
$$("[data-goto]").forEach((b) => b.addEventListener("click", () => { show(b.dataset.goto); if (b.dataset.tab) showTab(b.dataset.tab); }));
$$(".tab").forEach((t) => t.addEventListener("click", () => showTab(t.dataset.tab)));
$$("[data-open]").forEach((b) => b.addEventListener("click", () => api("open", { what: b.dataset.open })));

/* ---------- account ---------- */
function renderAccount() {
  const a = S.account;
  $("#whoName").textContent = a ? a.name : "Not signed in";
  $("#whoType").textContent = a ? (a.type === "microsoft" ? "Microsoft account" : "Offline") : "Sign in to play";
  const face = $("#face");
  if (a && a.type === "microsoft") { face.style.backgroundImage = `url(https://mc-heads.net/avatar/${a.id}/72)`; face.textContent = ""; }
  else { face.style.backgroundImage = ""; face.textContent = a ? a.name[0].toUpperCase() : "?"; }
  $("#accIn").hidden = !a;
  $("#accOut").hidden = !!a;
  if (a) $("#accLine").textContent = `Signed in as ${a.name} (${a.type === "microsoft" ? "Microsoft account" : "offline"}).`;
  const h = new Date().getHours();
  const part = h < 5 ? "Late night" : h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
  $("#greet").textContent = a ? `${part}, ${a.name}` : "Sign in to start";
}
function hint(sel, text, bad) { const e = $(sel); e.textContent = text; e.classList.toggle("bad", !!bad); }

$("#offLogin").addEventListener("click", async () => {
  try { S.account = (await api("login/offline", { name: $("#offName").value })).account; hint("#accHint", ""); renderAccount(); toast(`Playing offline as ${S.account.name}`); }
  catch (e) { hint("#accHint", e.message, true); }
});
let msPoll = null, msUrl = "https://www.microsoft.com/link";
async function copyCode(code) {
  try { await navigator.clipboard.writeText(code); return true; } catch (e) { return false; }
}
function msClose() { clearInterval(msPoll); $("#msDialog").close(); }
$("#msLogin").addEventListener("click", async () => {
  hint("#accHint", "");
  let st;
  try { st = await api("login/microsoft", {}); }
  catch (e) { hint("#accHint", e.message, true); return; }
  msUrl = st.url;
  $("#msCode").textContent = st.code;
  $("#msText").className = ""; $("#msText").textContent = "Open the page, sign in with the Microsoft account that owns Minecraft, and enter this code:";
  $("#msSmall").textContent = (await copyCode(st.code)) ? "The code is copied. Your password never goes through Reze." : "Your password never goes through Reze.";
  $("#msOpen").hidden = false;
  $("#msDialog").showModal();
  clearInterval(msPoll);
  msPoll = setInterval(async () => {
    const s2 = await api("login/status");
    if (s2.phase === "finishing") $("#msSmall").textContent = "Got it. Finishing sign-in...";
    else if (s2.phase === "done") {
      msClose(); S.account = s2.account; renderAccount(); toast(`Signed in as ${s2.account.name}`);
    } else if (s2.phase === "error") {
      clearInterval(msPoll);
      $("#msText").className = "bad"; $("#msText").textContent = s2.error;
      $("#msSmall").textContent = ""; $("#msOpen").hidden = true;
    }
  }, 2000);
});
$("#msOpen").addEventListener("click", () => api("login/open", { url: msUrl }));
$("#msCode").addEventListener("click", async () => { if (await copyCode($("#msCode").textContent)) toast("Code copied"); });
$("#msCancel").addEventListener("click", async () => { await api("login/microsoft/cancel", {}); msClose(); });
$("#msDialog").addEventListener("cancel", () => { api("login/microsoft/cancel", {}); clearInterval(msPoll); });
$("#logout").addEventListener("click", async () => { await api("logout", {}); S.account = null; renderAccount(); });

/* ---------- play ---------- */
function renderGame() {
  const btn = $("#play"), p = game.phase, pct = Math.round((game.progress || 0) * 100);
  btn.classList.toggle("busy", p === "installing");
  btn.classList.toggle("running", p === "running");
  $("#fill").style.width = (p === "installing" ? pct : 0) + "%";
  $("#spark").style.left = (p === "installing" ? pct : 0) + "%";
  const label = $("#playLabel"), sub = $("#playSub");
  if (p === "installing") { label.textContent = game.status; sub.textContent = pct + "%"; }
  else if (p === "running") { label.textContent = "Playing"; sub.textContent = "Click to close the game"; }
  else { label.textContent = "Play"; sub.textContent = "Fabric " + S.settings.minecraft_version; }
  const n = $("#notice");
  if (p === "error") { n.hidden = false; n.className = "notice"; n.textContent = game.error; }
  else if (game.skipped && game.skipped.length && p !== "installing") {
    n.hidden = false; n.className = "notice soft";
    n.textContent = `Not out yet for ${S.settings.minecraft_version}, so skipped: ${game.skipped.join(", ")}.`;
  } else n.hidden = true;
}
$("#play").addEventListener("click", async () => {
  if (game.phase === "installing") return;
  if (game.phase === "running") { await api("stop", {}); return; }
  if (!S.account) { show("settings"); $("#offName").focus(); hint("#accHint", "Sign in or pick an offline name first."); return; }
  await api("play", {});
  game = { phase: "installing", status: "Getting ready", progress: 0 };
  renderGame();
});

let wasRunning = false;
async function pollGame() {
  try {
    game = await api("game");
    renderGame();
    if (game.phase === "running" && !wasRunning && S.settings.on_start === "close") window.close();
    wasRunning = game.phase === "running";
  } catch (e) { /* launcher closed */ }
  setTimeout(pollGame, game.phase === "installing" ? 300 : 2500);
}

function setVersionText() {
  const v = S.settings.minecraft_version;
  $("#heroVer").textContent = v;
  $$(".mcv").forEach((e) => (e.textContent = v));
}
let versionList = null;
async function loadVersions() {
  if (versionList) return versionList;
  try { versionList = (await api("versions")).versions; } catch (e) { versionList = [S.settings.minecraft_version]; }
  return versionList;
}
$("#joinServer").addEventListener("input", (e) => save({ join_server: e.target.value.trim() }));

function tickClock() {
  const d = new Date();
  $("#clockLine").textContent = d.toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long" });
}

$("#repairTile").addEventListener("click", async () => {
  await api("repair", {});
  $("#repairText").textContent = "Done. Fresh files on next Play";
  toast("Reze will download fresh game files the next time you press Play.");
});

/* ---------- mods: installed ---------- */
const trash = '<svg viewBox="0 0 24 24"><path d="M5 7h14M10 7V4.5h4V7M7 7l1 13h8l1-13"/></svg>';
function sizeText(b) { return b > 1048576 ? (b / 1048576).toFixed(1) + " MB" : Math.max(1, Math.round(b / 1024)) + " KB"; }
let library = [];
let libSeq = 0;
async function renderLibrary(list) {
  const seq = ++libSeq;
  if (list) library = list;
  else try { const l = (await api("library")).mods; if (seq !== libSeq) return; library = l; } catch (e) { return; }
  const q = $("#libFilter").value.toLowerCase();
  const box = $("#libList");
  box.innerHTML = "";
  const shown = library.filter((m) => !q || m.title.toLowerCase().includes(q) || m.file.toLowerCase().includes(q));
  $("#libEmpty").hidden = library.length > 0;
  box.hidden = shown.length === 0;
  $("#modCount").textContent = library.length || "20+";
  const label = { reze: "Reze", pack: "Reze pack", modrinth: "Modrinth", file: "Added by you" };
  for (const m of shown) {
    const row = el("div", "item" + (m.on ? "" : " off"));
    const ico = el("div", "ico", m.icon ? "" : m.title[0].toUpperCase());
    if (m.icon) ico.style.backgroundImage = `url("${m.icon}")`;
    const meta = el("div", "meta");
    const t = el("strong", null, m.title);
    const b = el("span", "badge" + (m.source === "reze" ? " reze" : ""), label[m.source]);
    t.appendChild(b);
    meta.append(t, el("span", null, `${m.file}  ${sizeText(m.size)}`));
    const sw = el("label", "switch");
    sw.innerHTML = "<input type='checkbox'><b></b>";
    const cb = sw.querySelector("input");
    cb.checked = m.on;
    cb.setAttribute("aria-label", (m.on ? "Turn off " : "Turn on ") + m.title);
    cb.addEventListener("change", async () => renderLibrary((await api("library/toggle", { file: m.file, on: cb.checked })).mods));
    row.append(ico, meta);
    if (m.source === "modrinth" || m.source === "pack") {
      const vb = el("button", "ghost sm", "Versions");
      vb.addEventListener("click", () => openVersions(m));
      row.append(vb);
    }
    row.append(sw);
    if (m.source !== "reze" && m.source !== "pack") {
      const del = el("button", "icon-btn");
      del.innerHTML = trash;
      del.title = "Remove " + m.title;
      del.setAttribute("aria-label", "Remove " + m.title);
      del.addEventListener("click", async () => { renderLibrary((await api("library/delete", { file: m.file })).mods); toast(`Removed ${m.title}`); });
      row.append(del);
    }
    box.appendChild(row);
  }
}
$("#libFilter").addEventListener("input", () => renderLibrary(library));

/* ---------- mods: browse ---------- */
let mrOffset = 0, mrTimer = null, mrSeq = 0;
function fmt(n) { return n >= 1e6 ? (n / 1e6).toFixed(1) + "M" : n >= 1e3 ? Math.round(n / 1e3) + "K" : String(n); }
async function search(reset) {
  const seq = reset ? ++mrSeq : mrSeq;
  if (reset) { mrOffset = 0; $("#mrGrid").innerHTML = ""; }
  const empty = $("#mrEmpty");
  empty.hidden = true;
  try {
    const q = encodeURIComponent($("#mrQuery").value.trim());
    const r = await api(`modrinth/search?q=${q}&offset=${mrOffset}&sort=${$("#mrSort").value}`);
    if (seq !== mrSeq) return;
    for (const h of r.hits) $("#mrGrid").appendChild(mrCard(h));
    mrOffset += r.hits.length;
    $("#mrMore").hidden = mrOffset >= r.total;
    if (!r.total) { empty.hidden = false; empty.textContent = `No Fabric mods for ${r.mc} match that.`; }
  } catch (e) { empty.hidden = false; empty.textContent = e.message; }
}
function mrCard(h) {
  const c = el("article", "mr glass");
  const ico = el("div", "ico");
  if (h.icon) ico.style.backgroundImage = `url("${h.icon}")`;
  const title = el("h4", null, h.title);
  title.appendChild(el("small", null, fmt(h.downloads) + " downloads"));
  const foot = el("div", "foot2");
  for (const cat of h.categories) foot.appendChild(el("span", "chip", cat));
  const get = el("button", "get " + (h.installed ? "ghost done" : "solid"), h.installed ? "Installed" : "Install");
  if (!h.installed) get.addEventListener("click", async () => {
    get.disabled = true; get.textContent = "Installing";
    try {
      const r = await api("modrinth/install", { id: h.id });
      get.className = "get ghost done"; get.textContent = "Installed";
      library = r.mods;
      toast(r.added.length > 1 ? `Installed ${r.added[0]} and ${r.added.length - 1} mod${r.added.length > 2 ? "s" : ""} it needs` : `Installed ${h.title}`);
    } catch (e) { get.disabled = false; get.textContent = "Install"; toast(e.message); }
  });
  foot.appendChild(get);
  c.append(ico, title, el("p", null, h.desc), foot);
  return c;
}
$("#mrQuery").addEventListener("input", () => { clearTimeout(mrTimer); mrTimer = setTimeout(() => search(true), 350); });
$("#mrSort").addEventListener("change", () => search(true));
$("#mrMore").addEventListener("click", () => search(false));

/* ---------- mods: Reze pack ---------- */
async function renderPack() {
  const list = (await api("mods")).mods;
  const wrap = $("#packGroups");
  wrap.innerHTML = "";
  const groups = {};
  list.forEach((m) => (groups[m.group] ||= []).push(m));
  for (const [g, ms] of Object.entries(groups)) {
    const sec = el("div", "group");
    sec.appendChild(el("h3", null, g));
    const box = el("div", "list glass");
    for (const m of ms) {
      const row = el("label", "item");
      const meta = el("div", "meta");
      meta.append(el("strong", null, m.name), el("span", null, m.required ? m.desc + ". Always on." : m.desc));
      const sw = el("span", "switch");
      sw.innerHTML = "<input type='checkbox'><b></b>";
      const cb = sw.querySelector("input");
      cb.checked = m.enabled || m.required; cb.disabled = m.required;
      cb.setAttribute("aria-label", m.name);
      cb.addEventListener("change", async () => { try { await api("mods/toggle", { slug: m.slug, on: cb.checked }); } catch (e) { cb.checked = !cb.checked; } });
      row.append(meta, sw);
      box.appendChild(row);
    }
    sec.appendChild(box);
    wrap.appendChild(sec);
  }
}

/* ---------- performance ---------- */
function renderPresets() {
  const box = $("#presets");
  box.innerHTML = "";
  ["performance", "balanced", "quality"].forEach((key, i) => {
    const p = S.presets[key];
    const b = el("button", "preset glass");
    b.setAttribute("role", "radio");
    b.setAttribute("aria-checked", String(S.settings.fps_preset === key));
    b.innerHTML = `<div class="meter">${[0, 1, 2].map((n) => `<i class="${n <= i ? "lit" : ""}"></i>`).join("")}</div>`;
    b.append(el("strong", null, p.label), el("span", null, p.desc));
    b.addEventListener("click", () => { save({ fps_preset: key }); renderPresets(); });
    box.appendChild(b);
  });
  $("#tileFps").textContent = S.presets[S.settings.fps_preset].label;
}
function memLabel(mb) { return (mb / 1024).toFixed(mb % 1024 ? 1 : 0) + " GB"; }
$("#mem").addEventListener("input", (e) => { $("#memOut").textContent = memLabel(+e.target.value); save({ memory_mb: +e.target.value }); });
$("#jvmExtra").addEventListener("input", (e) => save({ extra_jvm_args: e.target.value }));

/* ---------- settings ---------- */
const THEME_INFO = {
  fuse: ["#ff4f8b", "#ffb347", "Pink spark into amber"], neon: ["#9b5cff", "#5cf2ff", "Violet into cyan"],
  frost: ["#7cc8ff", "#e6f6ff", "Ice blue and white"], venom: ["#22d3a6", "#c6f25c", "Teal and lime"], ash: ["#9a8fb0", "#efe9df", "Soft grey and cream"],
};
function renderThemes() {
  const box = $("#themes");
  box.innerHTML = "";
  for (const t of S.themes) {
    const [a2, a1, desc] = THEME_INFO[t];
    const b = el("button", "tcard");
    b.style.setProperty("--a1", a1); b.style.setProperty("--a2", a2);
    b.setAttribute("aria-pressed", String(S.settings.theme === t));
    b.innerHTML = `<div class="tprev"><div class="tside"><i></i><i></i><i></i><i></i></div><div class="tbody"><i></i><i></i><span class="tbtn"></span></div><span class="tspark"></span></div><span class="tick"><svg viewBox="0 0 24 24"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg></span>`;
    b.append(el("strong", null, t[0].toUpperCase() + t.slice(1)), el("span", null, desc));
    b.addEventListener("click", () => { save({ theme: t }); document.body.dataset.theme = t; renderThemes(); });
    box.appendChild(b);
  }
}

/* generic settings controls: <input type=checkbox data-set=key> and <select data-set=key> */
function bindSettings() {
  $$("[data-set]").forEach((e) => {
    const k = e.dataset.set;
    if (e.type === "checkbox") e.checked = !!S.settings[k]; else e.value = S.settings[k];
    e.addEventListener("change", () => {
      const v = e.type === "checkbox" ? e.checked : e.value;
      save({ [k]: v });
      if (k === "animations") document.body.classList.toggle("calm", !v);
    });
  });
  document.body.classList.toggle("calm", !S.settings.animations);
}

/* ---------- updates ---------- */
let updPoll = null;
function renderUpdate(u) {
  const pill = $("#updPill");
  $("#curVer").textContent = u.current;
  if (u.phase === "available") {
    pill.hidden = false; pill.classList.remove("busy");
    $("#updTitle").textContent = `Reze ${u.latest} is ready`;
    $("#updSub").textContent = "Click to install";
    $("#updText").textContent = `Version ${u.latest} is ready to install.`;
  } else if (u.phase === "downloading" || u.phase === "ready") {
    pill.hidden = false; pill.classList.add("busy");
    $("#updTitle").textContent = u.phase === "ready" ? "Restarting Reze" : `Downloading ${u.latest}`;
    $("#updSub").textContent = u.phase === "ready" ? "Reze will open again in a moment" : Math.round((u.progress || 0) * 100) + "%";
    $("#updBar").style.width = Math.round((u.progress || 0) * 100) + "%";
  } else {
    pill.hidden = true;
    $("#updText").textContent = u.phase === "checking" ? "Checking..." : u.phase === "error" ? u.error : "Reze is up to date.";
  }
}
async function pollUpdate() {
  const u = await api("update");
  renderUpdate(u);
  if (u.phase === "ready") setTimeout(() => window.close(), 1200);
  if (["checking", "downloading"].includes(u.phase)) { clearTimeout(updPoll); updPoll = setTimeout(pollUpdate, 500); }
}
$("#updPill").addEventListener("click", async () => {
  if ($("#updPill").classList.contains("busy")) return;
  try { renderUpdate(await api("update/install", {})); pollUpdate(); } catch (e) { toast(e.message); }
});
$("#updCheck").addEventListener("click", async () => { $("#updText").textContent = "Checking..."; renderUpdate(await api("update/check", {})); });

$("#fullscreen").addEventListener("change", (e) => save({ fullscreen: e.target.checked }));
$("#width").addEventListener("change", (e) => save({ width: +e.target.value || 1280 }));
$("#height").addEventListener("change", (e) => save({ height: +e.target.value || 720 }));
$("#clientId").addEventListener("input", (e) => save({ ms_client_id: e.target.value.trim() }));

/* ---------- start ---------- */
(async function init() {
  S = await api("state");
  game = S.game;
  const s = S.settings;
  document.body.dataset.theme = s.theme;
  $("#joinServer").value = s.join_server;
  const mem = $("#mem");
  mem.max = Math.max(4096, Math.floor(S.system_memory_mb * 0.75 / 512) * 512);
  mem.value = s.memory_mb;
  $("#memOut").textContent = memLabel(s.memory_mb);
  $("#jvmExtra").value = s.extra_jvm_args;
  $("#fullscreen").checked = s.fullscreen;
  $("#width").value = s.width;
  $("#height").value = s.height;
  $("#clientId").value = s.ms_client_id;
  $("#redir").textContent = S.redirect_uri;
  $("#ver").textContent = `${S.app.name} ${S.app.version}. Game files live in ${S.data_dir}`;
  setVersionText();
  $("#ramNote").textContent = `This PC has ${Math.round(S.system_memory_mb / 1024)} GB.`;
  renderAccount(); renderPresets(); renderThemes(); renderPack(); renderGame(); renderLibrary(); bindSettings();
  pollUpdate(); setTimeout(pollUpdate, 4000);
  tickClock(); setInterval(tickClock, 60000);
  pollGame();
  setInterval(() => api("ping", {}).catch(() => {}), 4000);
})();


/* ---------- confirm ---------- */
function ask(title, text, yes = "Delete") {
  return new Promise((resolve) => {
    $("#askTitle").textContent = title; $("#askText").textContent = text; $("#askYes").textContent = yes;
    const d = $("#askDialog");
    const done = (v) => { d.close(); resolve(v); };
    $("#askYes").onclick = () => done(true);
    $("#askNo").onclick = () => done(false);
    d.oncancel = () => resolve(false);
    d.showModal();
  });
}

/* ---------- mod versions ---------- */
async function openVersions(m) {
  const d = $("#verDialog");
  $("#verTitle").textContent = m.title;
  $("#verText").textContent = "Loading versions...";
  $("#verList").innerHTML = "";
  d.showModal();
  try {
    const r = await api("modversions?file=" + encodeURIComponent(m.file));
    $("#verText").textContent = `Versions for Minecraft ${S.settings.minecraft_version}. Reze keeps the one you pick until you pick another.`;
    for (const v of r.versions) {
      const row = el("div", "verrow");
      const info = el("div");
      info.append(el("strong", null, v.name), el("span", null, v.date));
      const tag = el("span", "tag " + (v.type || ""), v.type || "release");
      const use = el("button", "ghost vbtn", "Use");
      use.addEventListener("click", async () => {
        use.disabled = true; use.textContent = "Installing";
        try { library = (await api("modversions/use", { file: m.file, version: v.id })).mods; d.close(); renderLibrary(library); toast(`Using ${m.title} ${v.number}`); }
        catch (e) { toast(e.message); use.disabled = false; use.textContent = "Use"; }
      });
      row.append(info, tag, use);
      $("#verList").appendChild(row);
    }
    if (!r.versions.length) $("#verText").textContent = "No other versions for this Minecraft version.";
  } catch (e) { $("#verText").textContent = e.message; }
}
$("#verClose").addEventListener("click", () => $("#verDialog").close());

/* ---------- resource packs and shaders ---------- */
const ctState = {};
const ctListSeq = {};
async function openContent(kind) {
  const page = $("#tab-" + kind);
  const seq = ctListSeq[kind] = (ctListSeq[kind] || 0) + 1;
  const items = (await api("content?kind=" + kind)).items;
  if (seq !== ctListSeq[kind]) return;
  const list = page.querySelector(".ctlist");
  list.innerHTML = "";
  page.querySelector(".ctempty").hidden = items.length > 0;
  list.hidden = !items.length;
  for (const it of items) {
    const row = el("div", "item" + (it.on ? "" : " off"));
    const ico = el("div", "ico", it.icon ? "" : it.title[0].toUpperCase());
    if (it.icon) ico.style.backgroundImage = `url("${it.icon}")`;
    const meta = el("div", "meta");
    meta.append(el("strong", null, it.title), el("span", null, it.folder ? "Folder" : `${it.file}  ${sizeText(it.size)}`));
    const sw = el("label", "switch");
    sw.innerHTML = "<input type='checkbox'><b></b>";
    const cb = sw.querySelector("input");
    cb.checked = it.on;
    cb.setAttribute("aria-label", (kind === "shader" ? "Use " : "Turn on ") + it.title);
    cb.addEventListener("change", async () => { await api("content/toggle", { kind, file: it.file, on: cb.checked }); openContent(kind); });
    const del = el("button", "icon-btn");
    del.innerHTML = trash; del.setAttribute("aria-label", "Remove " + it.title);
    del.addEventListener("click", async () => { if (await ask(`Remove ${it.title}?`, "The file is deleted from this profile.")) { await api("content/delete", { kind, file: it.file }); openContent(kind); } });
    row.append(ico, meta, sw, del);
    list.appendChild(row);
  }
  if (!ctState[kind]) {
    ctState[kind] = { offset: 0 };
    const q = page.querySelector(".ctq");
    let t;
    q.addEventListener("input", () => { clearTimeout(t); t = setTimeout(() => ctSearch(kind, true), 350); });
    page.querySelector(".ctmore").addEventListener("click", () => ctSearch(kind, false));
    ctSearch(kind, true);
  }
}
async function ctSearch(kind, reset) {
  const page = $("#tab-" + kind), grid = page.querySelector(".ctgrid"), st = ctState[kind];
  const seq = reset ? (st.seq = (st.seq || 0) + 1) : st.seq;
  if (reset) { st.offset = 0; grid.innerHTML = ""; }
  try {
    const r = await api(`content/search?kind=${kind}&q=${encodeURIComponent(page.querySelector(".ctq").value.trim())}&offset=${st.offset}`);
    if (seq !== st.seq) return;
    for (const h of r.hits) grid.appendChild(card(h, h.installed ? "Installed" : "Install", async (btn) => {
      await api("content/install", { kind, id: h.id }); openContent(kind); toast(`Installed ${h.title}`);
    }));
    st.offset += r.hits.length;
    page.querySelector(".ctmore").hidden = st.offset >= r.total;
  } catch (e) { toast(e.message); }
}
function card(h, label, action) {
  const c = el("article", "mr glass");
  const ico = el("div", "ico");
  if (h.icon) ico.style.backgroundImage = `url("${h.icon}")`;
  const title = el("h4", null, h.title);
  title.appendChild(el("small", null, fmt(h.downloads) + " downloads"));
  const foot = el("div", "foot2");
  for (const cat of h.categories) foot.appendChild(el("span", "chip", cat));
  const done = label === "Installed";
  const get = el("button", "get " + (done ? "ghost done" : "solid"), label);
  if (!done) get.addEventListener("click", async () => {
    get.disabled = true; const old = get.textContent; get.textContent = "Working";
    try { await action(get); get.className = "get ghost done"; get.textContent = "Installed"; }
    catch (e) { get.disabled = false; get.textContent = old; toast(e.message); }
  });
  foot.appendChild(get);
  c.append(ico, title, el("p", null, h.desc), foot);
  return c;
}

/* ---------- modpacks ---------- */
let mpOffset = 0, mpTimer = null, mpPoll = null, mpSeq = 0;
async function mpSearch(reset) {
  const seq = reset ? ++mpSeq : mpSeq;
  if (reset) { mpOffset = 0; $("#mpGrid").innerHTML = ""; }
  $("#mpEmpty").hidden = true;
  try {
    const r = await api(`content/search?kind=modpack&q=${encodeURIComponent($("#mpQuery").value.trim())}&offset=${mpOffset}&sort=${$("#mpSort").value}`);
    if (seq !== mpSeq) return;
    for (const h of r.hits) $("#mpGrid").appendChild(card(h, h.installed ? "Installed" : "Get modpack", async () => {
      await api("modpacks/install", { id: h.id }); watchModpack();
    }));
    mpOffset += r.hits.length;
    $("#mpMore").hidden = mpOffset >= r.total;
    if (!r.total) { $("#mpEmpty").hidden = false; $("#mpEmpty").textContent = "No Fabric modpacks match that."; }
  } catch (e) { $("#mpEmpty").hidden = false; $("#mpEmpty").textContent = e.message; }
}
function watchModpack() {
  clearInterval(mpPoll);
  mpPoll = setInterval(async () => {
    const st = await api("modpacks/status");
    const bar = $("#mpBar");
    if (st.phase === "installing") {
      bar.hidden = false;
      $("#mpTitle").textContent = `Installing ${st.title || "modpack"}`;
      $("#mpStatus").textContent = st.status || "";
      $("#mpFill").style.width = Math.round((st.progress || 0) * 100) + "%";
    } else {
      clearInterval(mpPoll);
      bar.hidden = true;
      if (st.phase === "done") { toast(`${st.title} is ready. It's your selected profile now.`); await refreshState(); }
      else if (st.phase === "error") toast(st.error);
    }
  }, 600);
}
$("#mpQuery").addEventListener("input", () => { clearTimeout(mpTimer); mpTimer = setTimeout(() => mpSearch(true), 350); });
$("#mpSort").addEventListener("change", () => mpSearch(true));
$("#mpMore").addEventListener("click", () => mpSearch(false));
$("#mrpackFile").addEventListener("change", async (e) => {
  const f = e.target.files[0];
  if (!f) return;
  try {
    const r = await fetch("/api/modpacks/import", { method: "POST", headers: { "X-Filename": f.name }, body: f });
    const d = await r.json();
    if (!r.ok) throw new Error(d.error);
    watchModpack();
  } catch (err) { toast(err.message); }
  e.target.value = "";
});

/* ---------- profiles ---------- */
const PICONS = {
  spark: '<path fill="currentColor" stroke="none" d="M12 2l2 7.5L21.5 12 14 14.5 12 22l-2-7.5L2.5 12 10 9.5z"/>',
  cube: '<path d="M21 8 12 3 3 8v8l9 5 9-5z"/><path d="M3 8l9 5 9-5M12 13v8"/>',
  sword: '<path d="M14.5 3.5H20v5.5L9 20l-5-5zM6.5 13.5l4 4M3.5 20.5l2-2"/>',
  pickaxe: '<path d="M14 5c3-1.5 6-1 7 0-2.5 0-5 1-7 3M10 5C7 3.5 4 4 3 5c2.5 0 5 1 7 3M12 7l-8 13M10 11l3 3"/>',
  map: '<path d="M3.5 6.5l5.5-2.5 6 2.5 5.5-2.5v13.5L15 20l-6-2.5L3.5 20z"/><path d="M9 4v13.5M15 6.5V20"/>',
  star: '<path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z"/>',
  flame: '<path d="M12 21c4 0 6.5-2.6 6.5-6.2 0-4-3.3-6.3-4.3-10.3C12 6.5 10.6 8.3 10.4 10.5 9 9.5 8.6 8.2 8.6 7 6.6 9 5.5 11.6 5.5 14.8 5.5 18.4 8 21 12 21z"/>',
  leaf: '<path d="M5 19c0-9 6-14 15-14 0 9-5 15-14 15zM5 19l8-8"/>',
};
const picon = (name) => `<svg viewBox="0 0 24 24">${PICONS[name] || PICONS.cube}</svg>`;
let profilesCache = [], profileView = null;

async function refreshState() {
  const st = await api("state");
  S = st; game = st.game;
  setVersionText(); renderGame(); renderProfileSelect(); renderLibrary(); renderPack();
  if (document.body.dataset.page === "profiles") renderProfiles();
}
async function renderProfileSelect() {
  profilesCache = (await api("profiles")).profiles;
  const sel = $("#profileSel");
  sel.innerHTML = "";
  for (const p of profilesCache) sel.add(new Option(`${p.name} (${p.version})`, p.id, false, p.active));
}
$("#profileSel").addEventListener("change", async (e) => {
  await api("profiles/select", { id: e.target.value });
  await refreshState();
  for (const k in ctState) delete ctState[k];
  $("#mrGrid").innerHTML = "";
});

let profileSeq = 0;
async function renderProfiles() {
  const seq = ++profileSeq;
  const fresh = (await api("profiles")).profiles;
  const versions = await loadVersions();
  if (seq !== profileSeq) return; // a newer render started
  profilesCache = fresh;
  if (!profileView || !profilesCache.find((p) => p.id === profileView)) profileView = (profilesCache.find((p) => p.active) || profilesCache[0]).id;
  const list = $("#plist");
  list.innerHTML = "";
  for (const p of profilesCache) {
    const b = el("button", "pcard" + (p.id === profileView ? " on" : ""));
    const ic = el("span", "picon"); ic.innerHTML = picon(p.icon);
    const t = el("div");
    t.append(el("strong", null, p.name), el("span", null, `Fabric ${p.version}${p.active ? ", selected" : ""}`));
    b.append(ic, t);
    b.addEventListener("click", () => { profileView = p.id; renderProfiles(); });
    list.appendChild(b);
  }
  const p = profilesCache.find((x) => x.id === profileView);
  const d = $("#pdetail");
  d.innerHTML = "";
  const head = el("div", "phead");
  const ic = el("span", "picon"); ic.innerHTML = picon(p.icon);
  const nm = el("div"); nm.style.flex = "1";
  const name = el("input", "pname"); name.value = p.name; name.setAttribute("aria-label", "Profile name");
  name.addEventListener("change", async () => { await api("profiles/update", { id: p.id, changes: { name: name.value } }); renderProfiles(); renderProfileSelect(); });
  const ago = p.last_played ? `Played ${timeAgo(p.last_played)}` : "Not played yet";
  nm.append(name, el("div", "pmeta", `${p.mods} ${p.mods === 1 ? "mod" : "mods"}. ${ago}.`));
  head.append(ic, nm);
  const icons = el("div", "picons");
  for (const k of Object.keys(PICONS)) {
    const b = el("button"); b.innerHTML = picon(k); b.setAttribute("aria-pressed", String(k === p.icon)); b.setAttribute("aria-label", k + " icon");
    b.addEventListener("click", async () => { await api("profiles/update", { id: p.id, changes: { icon: k } }); renderProfiles(); });
    icons.appendChild(b);
  }
  const rows = el("div", "rows");
  const vrow = el("div", "rowi");
  vrow.innerHTML = `<div><strong>Minecraft</strong><span>Fabric runs on it. The Reze menu is made for 1.21.11.</span></div>`;
  const vsel = el("select", "sel");
  for (const v of (versions.includes(p.version) ? versions : [p.version, ...versions])) vsel.add(new Option(v, v, false, v === p.version));
  vsel.addEventListener("change", async () => { await api("profiles/update", { id: p.id, changes: { version: vsel.value } }); await refreshState(); });
  const vc = el("div", "ctl"); vc.append(vsel); vrow.append(vc);
  const toggle = (key, title, desc) => {
    const r = el("div", "rowi");
    r.innerHTML = `<div><strong>${title}</strong><span>${desc}</span></div><label class="switch"><input type="checkbox"><b></b></label>`;
    const cb = r.querySelector("input"); cb.checked = !!p[key];
    cb.addEventListener("change", async () => { await api("profiles/update", { id: p.id, changes: { [key]: cb.checked } }); toast("Applies the next time you press Play."); });
    return r;
  };
  rows.append(vrow, toggle("reze", "Reze menu", "Right Shift menu, HUD, minimap and waypoints"), toggle("pack", "Reze pack", "Sodium, Lithium, Iris and the other mods Reze adds"));
  const acts = el("div", "pactions");
  const play = el("button", "solid", p.active ? "Play" : "Select and play");
  play.addEventListener("click", async () => { if (!p.active) { await api("profiles/select", { id: p.id }); await refreshState(); } show("home"); $("#play").click(); });
  const folder = el("button", "ghost", "Open folder");
  folder.addEventListener("click", async () => { if (!p.active) { await api("profiles/select", { id: p.id }); await refreshState(); } api("open", { what: "game" }); });
  const dup = el("button", "ghost", "Duplicate");
  dup.addEventListener("click", async () => { await api("profiles/duplicate", { id: p.id }); renderProfiles(); renderProfileSelect(); toast("Profile copied"); });
  const del = el("button", "ghost danger", "Delete");
  del.addEventListener("click", async () => {
    if (!(await ask(`Delete ${p.name}?`, "Its folder moves to deleted-profiles in the Reze folder, so worlds can still be rescued."))) return;
    try { await api("profiles/delete", { id: p.id }); profileView = null; await refreshState(); renderProfiles(); } catch (e) { toast(e.message); }
  });
  acts.append(play, folder, dup, del);
  d.append(head, icons, rows, acts);
}
function timeAgo(t) {
  const s = Date.now() / 1000 - t;
  if (s < 3600) return Math.max(1, Math.round(s / 60)) + " min ago";
  if (s < 86400) return Math.round(s / 3600) + " h ago";
  return Math.round(s / 86400) + " days ago";
}
$("#newProfile").addEventListener("click", async () => {
  await api("profiles/create", { name: "New profile", version: "1.21.11", icon: "cube" });
  profileView = null;
  await refreshState();
  renderProfiles();
  toast("New profile made and selected. Rename it above.");
});
