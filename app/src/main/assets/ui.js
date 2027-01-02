"use strict";
const $ = (s) => document.querySelector(s), main = $("#main"), overlay = $("#overlay");
const labels = { desk: L("Masa"), notes: L("Notlar"), tasks: L("Görevler"), vault: L("Kasa") };
const tags = ["Genel", "Kişisel", "Okul", "İş", "Fikir"]; /*kimlik*/
const ALL = "Tümü", PINNED = "Sabit", OPEN = "Açık", TODAY = "Bugün", DONE = "Biten"; /*kimlik*/
const colors = [L("Adaçayı"), L("Kum"), L("Leylak"), L("Buz"), L("Mercan")];
const priorities = [L("Düşük"), L("Normal"), L("Yüksek")];
$("#nav").setAttribute("aria-label", L("Ana menü"));
/* Etiket ve süzgeç adları saklanan değerlerdir; ekranda L() ile gösterilir. */
let data = { notes: [], tasks: [], hidden: [], scope: "guest", profile: L("Misafir"), kind: "guest", motion: true, open: false };
let tab = "desk", modal = "", draft = null, dirty = false, filter = ALL, search = "", pending = "", more = false, confirmAction = null, returnFromConfirm = null;
let globalQ = "";
let toastTimer;
const date = new Intl.DateTimeFormat(LOC, { day: "numeric", month: "long", weekday: "long" });
const esc = (v) => String(v != null ? v : "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const fold = (v) => String(v || "").toLocaleLowerCase("tr-TR").normalize("NFKD").replace(/[\u0300-\u036f]/g, "").replace(/ı/g, "i");
function today(offset = 0) {
  const d = /* @__PURE__ */ new Date();
  d.setDate(d.getDate() + offset);
  return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
}
function dayLabel(day) {
  if (!day) return L("Tarih yok");
  if (day === today()) return L("Bugün");
  if (day === today(1)) return L("Yarın");
  return new Intl.DateTimeFormat(LOC, { day: "numeric", month: "short" }).format(/* @__PURE__ */ new Date(day + "T12:00:00"));
}
function noteTitle(n) {
  return n.title || n.body.split("\n")[0].slice(0, 65) || mediaTitle(n) || L("Başlıksız not");
}
/** undo verilirse iletide "Geri al" düğmesi çıkar. */
function notify(msg, undo = "") {
  const t = $("#toast");
  t.innerHTML = "<span>" + esc(msg) + "</span>" + (undo ? '<button data-a="untrash" data-id="' + esc(undo) + '">' + L("Geri al") + '</button>' : "");
  t.classList.toggle("toast-action", !!undo);
  t.classList.add("toast-visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove("toast-visible", "toast-action"), undo || msg.length > 70 ? 6100 : 3e3);
}
function read() {
  try {
    const s = JSON.parse(window.Katman.state());
    if (s.error) throw new Error(s.error);
    data = s;
    document.body.classList.toggle("no-motion", !s.motion);
    return true;
  } catch (e) {
    notify(e.message || L("Defter okunamadı."));
    return false;
  }
}
function command(a) {
  window.Katman.request(a);
}
function mutate(op, args) {
  try {
    const result = JSON.parse(window.Katman.mutate(op, JSON.stringify({ ...args, scope: data.scope })));
    if (result.error) throw new Error(result.error);
    read();
    return true;
  } catch (e) {
    notify(e.message);
    return false;
  }
}
function sortedNotes(items) {
  return items.slice().sort((a, b) => Number(b.pin) - Number(a.pin) || b.updated - a.updated);
}
function sortedTasks(items) {
  return items.slice().sort((a, b) => Number(a.done) - Number(b.done) || (a.day || "9999").localeCompare(b.day || "9999") || (a.time || "99").localeCompare(b.time || "99") || b.priority - a.priority || a.created - b.created);
}
function header() {
  const logged = data.kind !== "guest";
  $("#bar").innerHTML = '<div class="brand">' + logo() + 'MrNot</div><div class="top-actions"><button class="ib" data-a="search" aria-label="' + L("Defterde ara") + '">' + ico("search") + '</button><button class="ib avatar" data-a="account" aria-label="' + L("Profil ve ayarlar") + '">' + (logged ? esc(data.profile.slice(0, 1).toLocaleUpperCase(LOC)) : ico("profile", 23)) + "</button></div>";
  $("#nav").innerHTML = Object.entries(labels).map(([k, v]) => '<button class="navitem ' + (tab === k ? "current" : "") + '" data-a="go" data-id="' + k + '" ' + (tab === k ? 'aria-current="page"' : "") + '><span class="navicon">' + ico(k, 25) + "</span>" + v + "</button>").join("");
}
function head(k, title, action = "") {
  return '<div class="heading"><div>' + (k ? '<div class="dateline">' + k + "</div>" : "") + "<h1>" + title + "</h1></div>" + action + "</div>";
}
function plus(a, label) {
  return '<button class="circle-btn green" aria-label="' + label + '" data-a="' + a + '">' + ico("plus") + "</button>";
}
function titleRow(title, section, action) {
  return '<div class="title-row"><h2>' + title + '</h2><button class="textbtn" data-a="go" data-id="' + section + '">' + action + ico("right", 18) + "</button></div>";
}
function taskRow(t) {
  // Sade satır: yalnızca bilinmesi gereken bilgi yazılır. "Normal" öncelik gösterilmez.
  const late = !t.done && t.day && t.day < today(), meta = [];
  if (t.day) meta.push('<span class="' + (late ? "overdue" : "") + '">' + (late ? L("Gecikti:") + " " : "") + esc(dayLabel(t.day) + (t.time ? ", " + clockOf(t.time) : "")) + "</span>");
  if (t.repeat && t.day && !t.done) meta.push('<span class="rep">' + ico("repeat", 17) + repeatLabel(t.repeat, t.day) + "</span>");
  if (t.priority !== 1 && !t.done) meta.push('<span class="pri p' + t.priority + '"><i></i>' + L("{0} öncelik", priorities[t.priority]) + "</span>");
  return '<div class="task-row ' + (t.done ? "finished" : "") + '"><button aria-label="' + (t.done ? L("{0} görevini geri aç", esc(t.title)) : L("{0} görevini tamamla", esc(t.title))) + '" aria-pressed="' + t.done + '" class="tick ' + (t.done ? "done" : "") + '" data-a="toggle" data-id="' + esc(t.id) + '"><span class="box">' + (t.done ? ico("check", 19) : "") + '</span></button><button class="task-main" data-a="editTask" data-id="' + esc(t.id) + '"><span class="task-title">' + esc(t.title) + "</span>" + (meta.length ? '<span class="task-meta">' + meta.join("") + "</span>" : "") + "</button></div>";
}
function paper(n, hidden = false) {
  return '<button class="paper c' + n.color + '" data-a="' + (hidden ? "editHidden" : "editNote") + '" data-id="' + esc(n.id) + '"><span class="paper-top"><span class="tag">' + esc(L(n.tag || "Genel")) + "</span>" + (n.pin ? ico("pin", 18) : "") + "</span><h3>" + esc(noteTitle(n)) + "</h3>" + (n.title && n.body ? "<p>" + esc(n.body.slice(0, 180)) + "</p>" : "") + mediaBadges(n) + "</button>";
}
function empty(icon, title, sub, action = "", btn = "") {
  return '<div class="center-empty">' + ico(icon, 27) + "<h3>" + title + "</h3><p>" + sub + "</p>" + (action ? '<button class="big-cta green" data-a="' + action + '">' + ico("plus", 17) + btn + "</button>" : "") + "</div>";
}
function desk() {
  const notes = sortedNotes(data.notes).slice(0, 4);
  const tasks = sortedTasks(data.tasks.filter(t => !t.done)).slice(0, 3);
  const quick = '<div class="quick"><button class="green" data-a="newNote">' + ico("edit",22) + L("Not yaz") + '</button><button class="secondary" data-a="newTask">' + ico("listPlus",22) + L("Görev ekle") + '</button></div>' + planRow() + askRow() + cardsRow();
  const sheets = notes.length ? notes.map(n => paper(n)).join("") :
    '<button class="empty-notes" data-a="newNote"><span class="bubble">' + ico("edit",21) + '</span><span><strong>' + L("İlk notunu yaz") + '</strong><small>' + L("Notların burada kartlar halinde görünür.") + '</small></span></button>';
  return head(esc(date.format(new Date())), L("Çalışma masam")) + quick +
    titleRow(L("Görevlerim"), "tasks", L("Tümü")) +
    (tasks.length ? tasks.map(taskRow).join("") : '<button class="empty-line" data-a="newTask">' + ico("plus",22) + L("Yeni görev ekle") + '</button>') +
    titleRow(L("Notlarım"), "notes", L("Tümü")) + '<div class="notes-grid">' + sheets + '</div>' +
    (data.gate ? "" : '<button class="team-door" data-a="teams"><span class="bubble">' + ico("team",26) + '</span><span><strong>' + L("Ekip defterleri") + '</strong><small>' + L("Arkadaşlarınla ortak notlar") + '</small></span>' + ico("right",20) + '</button>');
}
function filterBar(opts) {
  return '<div class="filters">' + opts.map((f) => '<button class="pill ' + (filter === f ? "on" : "") + '" data-a="filter" data-id="' + esc(f) + '" aria-pressed="' + (filter === f) + '">' + esc(EN && f === OPEN ? "Open" : L(f)) + "</button>").join("") + "</div>";
}
function searchBox(id, placeholder, value = search) {
  return '<label class="searchbox">' + ico("search", 18) + '<input id="' + id + '" type="search" autocomplete="off" spellcheck="false" aria-label="' + placeholder + '" placeholder="' + placeholder + '" value="' + esc(value) + '"></label>';
}
function listContents() {
  if (tab === "tasks") {
    const all = sortedTasks(data.tasks).filter((t) => (filter === ALL || filter === TODAY && t.day === today() && !t.done || filter === OPEN && !t.done || filter === DONE && t.done) && fold(t.title).includes(fold(search)));
    return all.length ? all.map(taskRow).join("") : empty("tasks", data.tasks.length ? L("Görev bulunamadı") : L("Henüz görev yok"), data.tasks.length ? L("Başka bir filtre veya arama dene.") : L("Bir görev ekleyip tarihini ve önceliğini seç."), data.tasks.length ? "" : "newTask", L("Görev ekle"));
  }
  const hidden = tab === "vault";
  const items = hidden ? data.hidden : data.notes;
  const ns = sortedNotes(items).filter((n) => (filter === ALL || filter === PINNED && n.pin || n.tag === filter) && fold([n.title, n.body, n.tag].join(" ")).includes(fold(search)));
  return ns.length ? '<div class="notes-grid">' + ns.map((n) => paper(n, hidden)).join("") + "</div>" : empty(hidden ? "vault" : "notes", items.length ? L("Not bulunamadı") : hidden ? L("Kasan açık") : L("Henüz not yok"), items.length ? L("Başka bir filtre veya arama dene.") : hidden ? L("Burada yazdığın notlar ekran kilidinle korunur.") : L("Yazdığın notlar burada görünür."), items.length ? "" : hidden ? "newHidden" : "newNote", hidden ? L("Gizli not yaz") : L("Not yaz"));
}
function libraryPage() {
  if (tab === "vault" && !data.open) return head("", L("Gizli kasa")) + '<div class="vault-panel"><div class="vault-art"><span>' + ico("vault", 29) + '</span></div><h2>' + L("Sana özel notlar") + '</h2><p>' + L("Kasayı parmak izinle veya telefonunun ekran kilidiyle aç. Gizli notlar ana ekranda ve aramada görünmez.") + '</p><button class="big-cta green" data-a="unlock">' + ico("fingerprint", 19) + L("Kasayı aç") + "</button></div>";
  const task = tab === "tasks", v = tab === "vault";
  const choices = task ? [ALL, OPEN, TODAY, DONE] : [ALL, PINNED, ...new Set((v ? data.hidden : data.notes).map((n) => n.tag).filter(Boolean))];
  return head("", task ? L("Görevlerim") : v ? L("Gizli kasa") : L("Notlarım"), '<div class="inline">' + (v ? '<button class="ib" data-a="lock" aria-label="' + L("Kasayı kilitle") + '">' + ico("vault", 24) + "</button>" : "") + plus(task ? "newTask" : v ? "newHidden" : "newNote", task ? L("Görev ekle") : L("Not yaz")) + "</div>") + ((task ? data.tasks : v ? data.hidden : data.notes).length ? searchBox("listSearch", task ? L("Görevlerde ara") : v ? L("Kasada ara") : L("Notlarda ara")) + filterBar(choices) : "") + '<div id="listContents">' + listContents() + "</div>" + (v && data.hiddenTrash && data.hiddenTrash.length ? setting("trash", L("Kasa çöp kutusu"), Ln(data.hiddenTrash.length, "{0} kayıt, 30 gün saklanır"), "vaultTrash") : "");
}
function render(reset = false) {
  header();
  main.innerHTML = '<div class="page">' + (tab === "desk" ? desk() : libraryPage()) + "</div>";
  if (reset) main.scrollTop = 0;
}
function go(k) {
  if (!labels[k]) return;
  hide();
  tab = k;
  filter = ALL;
  search = "";
  render(true);
  if (k !== "vault" && data.open) command("lock");
}
function hide() {
  overlay.hidden = true;
  overlay.innerHTML = "";
  modal = "";
  draft = null;
  dirty = false;
  pending = "";
  deck = null;
}
function sheet(name, title, body, extra = "") {
  overlay.hidden = false;
  modal = name;
  overlay.innerHTML = '<section class="sheet ' + extra + '" role="dialog" aria-modal="true" aria-label="' + esc(title) + '"><div class="grab"></div><div class="sheet-header"><h2>' + title + '</h2><button class="ib" data-a="close" aria-label="' + L("Kapat") + '">' + ico("cross", 24) + "</button></div>" + body + "</section>";
}
function setting(icon, title, sub, act2, end = "") {
  return '<button class="setting" data-a="' + act2 + '"><span class="si">' + ico(icon, 23) + '</span><span class="txt"><strong>' + title + "</strong>" + (sub ? "<small>" + sub + "</small>" : "") + "</span>" + (end || ico("right", 20)) + "</button>";
}
function account() {
  const guest = data.kind === "guest";
  sheet("account", L("Profil ve ayarlar"), '<div class="splashrow"><span class="ib">' + ico("profile") + "</span><div><h3>" + esc(guest || data.kind === "local" ? L(data.profile) : data.profile) + "</h3><small>" + esc(data.email || (guest ? L("Misafir defteri · Bu telefon") : L("Ekran kilidiyle açılan yerel defter"))) + "</small></div></div>" + ((guest || data.sync === "Bu telefon" /*kimlik*/) ? '<div class="stack-buttons">' + (data.gate ? "" : '<button class="google-btn" data-a="google">' + gMark() + L("Google ile oturum aç") + '</button>') + '<button class="outline-cta" data-a="device">' + ico("fingerprint", 18) + L("Cihaz kilidiyle oturum aç") + "</button></div>" : "") + (data.kind === 'google' ? '<p class="small-info">' + L("Eşitleme · {0}", esc(L(data.sync))) + '</p>' : '') + '<p class="small-info">' + (data.gate ? esc(data.gate) : L("Google hesabındaki normal notlar ve görevler eşitlenir. Gizli kasa bu telefonda kalır.")) + '</p>' + setting("trash", L("Çöp kutusu"), trashSummary(), "trash") + setting("download", L("Yedekle ve geri yükle"), backupSummary(), "backupSheet") + setting("widget", L("Ana ekran widget’ları"), L("Görev panosu ve hızlı not"), "widgets") + setting("tasks", L("Günlük plan hatırlatması"), esc(reminderLabel()), "dailyReminder") + planSettings() + askSetting() + setting("speak", L("Dil · Language"), esc(languageLabel()), "language") + setting("shield", L("Gizlilik ve veri silme"), L("Politika, hesap silme, defteri silme"), "legal") + (!guest ? setting("logout", L("Oturumu kapat"), L("Misafir defterine dön"), "signout") : ""));
  askWatch();
}
function legal() {
  sheet("legal", L("Gizlilik ve veri silme"), setting("shield", L("Gizlilik politikası"), "", "privacy") + setting("trash", L("Hesap silme"), L("MrNot hesabını ve bulut kayıtlarını silme talebi"), "deletion") + setting("trash", L("Bu defteri telefondan sil"), L("Yerel verileri ve gizli kasayı kaldır"), "eraseLocal") + '<p class="small-info">' + L("Akıllı öneriler telefonunda çalışır, yazdıkların bunun için hiçbir yere gönderilmez. Model, MASSIVE veri seti (Amazon, CC BY 4.0) ve turkish-mini-bert-uncased (ytu-ce-cosmos, MIT) ile eğitildi.") + '</p>' + setting("spark", L("Açık kaynak lisansları"), L("Asistanın modeli ve kitaplığı"), "askLicense"));
}
function languageLabel() {
  const c = DIL.choice || "";
  return c === "tr" ? "Türkçe" : c === "en" ? "English" : L("Telefonun dili"); /*kimlik-degil*/
}
function reminderLabel() {
  try { return window.Katman.reminder(); } catch (e) { return ""; }
}
// ---------- Akıllı öneriler: model telefonda çalışır, öneri yalnızca dokununca uygulanır ----------
let smart = null, smartId = 0, smartTimer, smartWait = false;
function prepareSmart() {
  smart = null;
  smartWait = false;
  smartId++;
  clearTimeout(smartTimer);
  try { window.Katman.prepareSuggest(); } catch (e) { /* tarayıcı önizlemesi */ }
}
function askSmart(wait = 450) {
  clearTimeout(smartTimer);
  smartTimer = setTimeout(() => {
    if (!draft || modal !== "editTask" && modal !== "editNote") return;
    readDraft();
    const note = modal === "editNote", text = (note ? draft.title + "\n" + draft.body.slice(0, 400) : draft.title).trim();
    smartId++;
    if (text.length < 4 || note && draft.toVault) {
      smart = null;
      smartWait = false;
      paintSmart();
      return;
    }
    smartWait = true;
    paintSmart();
    try { window.Katman.suggest(text, draft.day || "", smartId); } catch (e) { smartWait = false; paintSmart(); }
  }, wait);
}
function paintSmart() {
  const box = $("#smart");
  if (!box) return;
  const out = [], pill = (a, label) => out.push('<button class="pill" data-a="' + a + '">' + esc(label) + "</button>");
  if (smart && smart.error) {
    box.innerHTML = "<span>" + L("Öneri çalışmadı ({0})", esc(smart.error)) + "</span>";
    return;
  }
  if (smart && modal === "editTask") {
    if (smart.day && (smart.day !== draft.day || smart.time && smart.time !== draft.time || smart.repeat && smart.repeat !== draft.repeat)) pill("smartWhen", (repeatLabel(smart.repeat, smart.day) || dayLabel(smart.day)) + (smart.time ? ", " + clockOf(smart.time) : ""));
    if (smart.priority !== 1 && smart.prioritySure >= 0.8 && smart.priority !== draft.priority) pill("smartPriority", L("{0} öncelik", priorities[smart.priority]));
  } else if (smart && !draft.toVault && !draft.tagPicked && smart.tagSure >= 0.9 && smart.tag !== draft.tag) pill("smartTag", L(smart.tag));
  box.innerHTML = out.length ? "<span>" + L("Öneri") + "</span>" + out.join("") : smartWait && modal === "editTask" ? "<span>" + L("Öneri aranıyor…") + "</span>" : "";
}
window.kAccount = () => { if (modal === "account") account(); };
function widgets() {
  sheet("widgets", L("Ana ekran widget’ları"), [["widgetTasks", L("Görev panosu"), L("Sıradaki üç görevini gör. Tamamlamak için göreve dokun.")], ["widgetNotes", L("Hızlı not"), L("Sabitlenen veya son yazdığın notu aç. + ile yeni bir not yaz.")]].map(([a, t, p]) => '<div class="widget-preview"><strong>' + t + "</strong><p>" + p + '</p><button class="big-cta green" data-a="' + a + '">' + ico("plus", 17) + L("Ana ekrana ekle") + "</button></div>").join("") + '<p class="small-info">' + L("Widget’lara ana ekranda boş bir alana basılı tutarak da ulaşabilirsin.") + '</p>');
}
function confirmBox(title, msg, action, back, ok = L("Sil")) {
  confirmAction = action;
  returnFromConfirm = back;
  sheet("confirm", title, '<p class="place">' + msg + '</p><div class="confirm-actions"><button class="outline-cta" data-a="cancelConfirm">' + L("Vazgeç") + '</button><button class="big-cta ' + (ok === L("Sil") ? "outline-cta danger" : "green") + '" data-a="accept">' + ok + "</button></div>");
}
function readDraft() {
  if (!draft) return;
  if (modal === "editNote") {
    draft.title = $("#nt").value;
    draft.body = $("#nb").value;
  } else if (modal === "editTask") {
    draft.title = $("#tt").value;
    draft.day = $("#td").value;
    draft.time = draft.day && $("#tm") ? $("#tm").value : "";
  }
}
function editorNote(id = "", secret = false) {
  var _a;
  const n = id ? (secret ? data.hidden : data.notes).find((x) => x.id === id) : null;
  if (id && !n) {
    notify(L("Not bulunamadı."));
    return;
  }
  draft = { id, title: (n == null ? void 0 : n.title) || "", body: (n == null ? void 0 : n.body) || "", color: (_a = n == null ? void 0 : n.color) != null ? _a : 0, tag: (n == null ? void 0 : n.tag) || "Genel", pin: !!(n == null ? void 0 : n.pin), files: n ? noteFiles(n).slice() : [], draws: n ? readDrawings(n.draw) : [], fromVault: !!id && secret, toVault: secret };
  dirty = false;
  more = false;
  found = [];
  foundFor = "";
  stopSound();
  prepareSmart();
  drawNote();
  askTasks(true);
}
function noteOptions(n) {
  return '<div class="float-label">' + L("Etiket") + '</div><div class="chips">' + tags.map((t) => '<button class="pill ' + (t === n.tag ? "on" : "") + '" data-a="tag" data-id="' + t + '">' + L(t) + "</button>").join("") + '</div><div class="float-label">' + L("Kâğıt rengi") + '</div><div class="swatches">' + colors.map((c, i) => '<button class="swatch c' + i + " " + (n.color === i ? "on" : "") + '" aria-label="' + c + '" data-a="swatch" data-id="' + i + '">' + (n.color === i ? ico("check", 22) : "") + "</button>").join("") + "</div>" + setting("pin", L("Üste sabitle"), "", "pin", '<i class="switch ' + (n.pin ? "on" : "") + '"></i>') + setting("vault", L("Kasada sakla"), L("Ekran kilidinle açılır."), "secret", '<i class="switch ' + (n.toVault ? "on" : "") + '"></i>') + (n.id ? setting("trash", L("Notu sil"), "", "deleteNote") : "");
}
function drawNote() {
  modal = "editNote";
  overlay.hidden = false;
  const n = draft;
  overlay.innerHTML = '<section class="sheet editor" role="dialog" aria-modal="true" aria-label="' + L("Not düzenleyici") + '"><div class="edbar"><button class="ib" data-a="close" aria-label="' + L("Geri") + '">' + ico("back") + '</button><span class="ed-name">' + (n.toVault ? L("Gizli not") : n.id ? L("Notu düzenle") : L("Yeni not")) + '</span><button class="save green" data-a="saveNote">' + ico("check", 20) + L("Kaydet") + '</button></div><div class="edcontent"><input id="nt" class="large-field" aria-label="' + L("Not başlığı") + '" placeholder="' + L("Başlık") + '" maxlength="140" autocomplete="off" value="' + esc(n.title) + '"><textarea id="nb" class="body-field" placeholder="' + L("Aklındakini yaz…") + '" aria-label="' + L("Not metni") + '" maxlength="160000" autocomplete="off" spellcheck="' + !n.toVault + '">' + esc(n.body) + '</textarea><div id="smart" class="smart" aria-live="polite"></div>' + mediaStrip(n) + '<div id="found">' + foundRow() + "</div>" + askNoteRow(n) + cardsNoteRow(n) + addRow() + '<button class="setting options" id="options" data-a="more" aria-expanded="' + more + '"><span class="txt"><strong>' + L("Seçenekler") + '</strong><small>' + esc([L(n.tag), n.pin ? L("Sabit") : "", n.toVault ? L("Kasada") : ""].filter(Boolean).join(", ")) + "</small></span>" + ico("right", 20) + "</button>" + (more ? noteOptions(n) : "") + (n.toVault ? '<p class="small-info">' + L("Uygulamadan ayrılınca kasa kilitlenir. Çıkmadan önce değişikliklerini kaydet.") + '</p>' : "") + "</div></section>";
  paintSmart();
}
function editorTask(id = "") {
  var _a;
  const t = id ? data.tasks.find((x) => x.id === id) : null;
  if (id && !t) return;
  draft = { id, title: (t == null ? void 0 : t.title) || "", day: t ? t.day : today(), time: (t && t.time) || "", priority: (_a = t == null ? void 0 : t.priority) != null ? _a : 1, repeat: (t == null ? void 0 : t.repeat) || "" };
  dirty = false;
  repeatOpen = false;
  prepareSmart();
  drawTask();
}
function drawTask() {
  const t = draft;
  sheet("editTask", t.id ? L("Görevi düzenle") : L("Yeni görev"), '<label class="float-label" for="tt">' + L("Görev") + '</label><div class="with-mic"><input id="tt" class="field" placeholder="' + L("Ne yapmak istiyorsun?") + '" maxlength="180" value="' + esc(t.title) + '">' + (can("voice") ? '<button class="mic" data-a="voice" aria-label="' + L("Görevi konuşarak yaz") + '">' + ico("mic", 25) + "</button>" : "") + '</div><div id="smart" class="smart" aria-live="polite"></div><span class="float-label">' + L("Planlanan gün") + '</span><div class="chips">' + [[L("Bugün"), today()], [L("Yarın"), today(1)], [L("Tarihsiz"), ""]].map(([l, v]) => '<button class="pill ' + (t.day === v ? "on" : "") + '" data-a="day" data-id="' + v + '">' + l + "</button>").join("") + '</div><input class="field" type="date" aria-label="' + L("Görev tarihi") + '" style="margin-top:12px" id="td" value="' + esc(t.day) + '">' + (t.day ? '<label class="float-label" for="tm">' + L("Saat") + '</label><div class="time-row"><input class="field" type="time" id="tm" value="' + esc(t.time) + '">' + (t.time ? '<button class="pill" data-a="noTime">' + L("Saati kaldır") + '</button>' : "") + '</div><p class="small-info">' + L("Saat seçersen 30 dakika önce bildirim gelir.") + '</p>' : "") + repeatRow(t) + '<div class="float-label">' + L("Öncelik") + '</div><div class="chips">' + priorities.map((v, i) => '<button data-a="priority" data-id="' + i + '" class="pill ' + (i === t.priority ? "on" : "") + '">' + v + "</button>").join("") + '</div><div class="stack-buttons"><button class="big-cta green" data-a="saveTask">' + ico("check", 17) + L("Kaydet") + "</button></div>" + (t.id ? setting("trash", L("Görevi sil"), "", "deleteTask") : ""));
  paintSmart();
}
function globalResults() {
  const q = fold(globalQ), ns = sortedNotes(data.notes).filter((n) => fold([n.title, n.body, n.tag].join(" ")).includes(q)), ts = sortedTasks(data.tasks).filter((t) => fold(t.title).includes(q));
  return [...ns.map((n) => ["editNote", n.id, noteTitle(n), L("Not")]), ...ts.map((t) => ["editTask", t.id, t.title, L("Görev")])].map(([a, id, title, kind]) => '<button class="result" data-a="' + a + '" data-id="' + esc(id) + '">' + ico(a === "editNote" ? "notes" : "tasks", 17) + "<span>" + esc(title) + '</span><small class="push">' + kind + "</small></button>").join("") || '<p class="small-info">' + (q ? L("Eşleşen kayıt bulunamadı.") : L("Notlarını ve görevlerini burada arayabilirsin.")) + "</p>";
}
function openSearch() {
  globalQ = "";
  sheet("search", L("Defterde ara"), searchBox("globalSearch", L("Not veya görev ara"), "") + '<div class="inside-list" id="results">' + globalResults() + "</div>");
  $("#globalSearch").focus();
}
function closeRequested() {
  if (modal === "confirm") {
    const f = returnFromConfirm;
    confirmAction = null;
    returnFromConfirm = null;
    if (f) f();
    else hide();
    return;
  }
  if ((modal === "editNote" || modal === "editTask") && dirty) {
    readDraft();
    const kind = modal;
    confirmBox(L("Değişiklikler kaydedilsin mi?"), L("Düzenlemeye dönüp kaydedebilir veya değişikliklerden vazgeçebilirsin."), () => {
      hide();
      render();
    }, () => kind === "editNote" ? drawNote() : drawTask(), L("Kaydetmeden çık"));
    return;
  }
  if (planClose() || cardsClose()) return;
  if (askClose()) return;
  if (extraClose()) return;
  if (["widgets", "legal"].includes(modal)) {
    account();
    return;
  }
  hide();
  search = "";
  render();
}
function saveItem(op) {
  readDraft();
  if (op === "note" && !draft.title.trim() && !draft.body.trim() && !draft.files.length && !draft.draws.length) {
    notify(L("Bir başlık veya not yaz."));
    $("#nt").focus();
    return;
  }
  if (op === "task" && !draft.title.trim()) {
    notify(L("Görevin adını yaz."));
    $("#tt").focus();
    return;
  }
  if (op === "task" && !draft.day) draft.repeat = "";
  stopSound();
  if (mutate(op, op === "note" ? noteArgs(draft) : draft)) {
    const secret = op === "note" && draft.toVault, removedFromVault = op === "note" && draft.fromVault && !secret, newItem = !draft.id;
    hide();
    if (secret) tab = "vault";
    else if (removedFromVault) tab = "notes";
    if (secret || removedFromVault || newItem) {
      filter = ALL;
      search = "";
    }
    render();
    if (removedFromVault) command("lock");
    notify(op === "note" ? secret ? L("Not kasaya kaydedildi.") : L("Not kaydedildi.") : L("Görev kaydedildi."));
  }
}
function deleteItem(op) {
  // Silinen kayıt çöp kutusuna gider, bu yüzden ayrıca sorulmaz; iletideki "Geri al" yeter.
  const secret = op === "deleteNote" && draft.fromVault, id = draft.id;
  stopSound();
  if (!mutate(op, { id, fromVault: secret })) return;
  hide();
  render();
  notify(op === "deleteNote" ? L("Not çöp kutusuna taşındı.") : L("Görev çöp kutusuna taşındı."), (secret ? "v:" : "") + id);
}
function act(a, id) {
  switch (a) {
    case "privacy": case "deletion": case "eraseLocal": case "dailyReminder": case "language": command(a); break;
    case "go":
      go(id);
      break;
    case "account":
      account();
      break;
    case "search":
      openSearch();
      break;
    case "close":
      closeRequested();
      break;
    case "teams": command("teams"); break;
    case "filter":
      filter = id;
      render();
      break;
    case "newNote":
      editorNote();
      break;
    case "editNote":
      editorNote(id);
      break;
    case "editHidden":
      editorNote(id, true);
      break;
    case "newHidden":
      if (data.open) editorNote("", true);
      break;
    case "newTask":
      editorTask();
      break;
    case "editTask":
      editorTask(id);
      break;
    case "toggle":
    {
      const before = new Set(data.tasks.map((t2) => t2.id));
      if (mutate("toggle", { id })) {
        render();
        const t = data.tasks.find((t2) => t2.id === id), next = data.tasks.find((t2) => !before.has(t2.id));
        notify((t == null ? void 0 : t.done) ? L("Görev tamamlandı.") + (next ? " " + L("Sıradaki: {0}.", dayLabel(next.day) + (next.time ? ", " + clockOf(next.time) : "")) : "") : L("Görev tekrar açıldı."));
      }
    }
      break;
    case "tag":
    case "swatch":
    case "pin":
    case "secret": {
      readDraft();
      if (a === "secret" && !draft.toVault && !data.open) {
        pending = "conceal";
        command("vault");
        return;
      }
      dirty = true;
      if (a === "tag") {
        draft.tag = id;
        draft.tagPicked = true;
      }
      if (a === "swatch") draft.color = Number(id);
      if (a === "pin") draft.pin = !draft.pin;
      if (a === "secret") draft.toVault = !draft.toVault;
      const y = $(".edcontent").scrollTop;
      drawNote();
      $(".edcontent").scrollTop = y;
      break;
    }
    case "smartTag":
      readDraft();
      dirty = true;
      draft.tag = smart.tag;
      drawNote();
      break;
    case "smartWhen":
      readDraft();
      dirty = true;
      draft.day = smart.day;
      if (smart.time) draft.time = smart.time;
      if (smart.rest) draft.title = smart.rest;
      if (smart.repeat) draft.repeat = smart.repeat;
      else if (draft.repeat) setRepeat(draft.repeat.split("-")[0]);
      drawTask();
      break;
    case "smartPriority":
      readDraft();
      dirty = true;
      draft.priority = smart.priority;
      drawTask();
      break;
    case "noTime":
    case "priority":
    case "day":
      readDraft();
      dirty = true;
      if (a === "priority") draft.priority = Number(id);
      else if (a === "noTime") draft.time = "";
      else draft.day = id;
      if (!draft.day) draft.repeat = "";
      else if (a === "day" && draft.repeat) setRepeat(draft.repeat.split("-")[0]);
      drawTask();
      break;
    case "saveNote":
      saveItem("note");
      break;
    case "saveTask":
      saveItem("task");
      break;
    case "deleteNote":
    case "deleteTask":
      deleteItem(a);
      break;
    case "accept": {
      const f = confirmAction;
      confirmAction = null;
      returnFromConfirm = null;
      if (f) f();
      break;
    }
    case "cancelConfirm":
      closeRequested();
      break;
    case "unlock":
      pending = "vault";
      command("vault");
      break;
    case "lock":
      command("lock");
      break;
    case "legal":
      legal();
      break;
    case "more":
      readDraft();
      more = !more;
      drawNote();
      if (more) $("#options").scrollIntoView({ block: "start" });
      break;
    case "widgets":
      widgets();
      break;
    case "widgetTasks":
    case "widgetNotes":
    case "device":
    case "google":
      command(a);
      break;
    default:
      if (a.startsWith("plan")) planAct(a, id);
      else if (a.startsWith("cards")) cardsAct(a, id);
      else if (a.startsWith("ask")) askAct(a, id);
      else extraAct(a, id);
      break;
    case "signout":
      confirmBox(L("Oturum kapatılsın mı?"), L("Bu hesaba ait notlar telefonda saklanır. Tekrar giriş yaptığında defterin açılır."), () => command("signout"), account, L("Oturumu kapat"));
      break;
  }
}
document.addEventListener("click", (e) => {
  if (e.target === overlay) {
    closeRequested();
    return;
  }
  const b = e.target.closest("[data-a]");
  if (b) act(b.dataset.a, b.dataset.id || "");
});
document.addEventListener("input", (e) => {
  if (e.target.id === "listSearch") {
    search = e.target.value;
    $("#listContents").innerHTML = listContents();
  } else if (e.target.id === "globalSearch") {
    globalQ = e.target.value;
    $("#results").innerHTML = globalResults();
  } else if (["nt", "nb", "tt", "td", "tm"].includes(e.target.id)) {
    dirty = true;
    if (["nt", "nb", "tt"].includes(e.target.id)) askSmart();
    if (e.target.id === "nb") askTasks();
  }
});
// Tarih veya saat ilk kez seçilince ya da silinince saat alanını göster/gizle.
document.addEventListener("change", (e) => {
  if (modal !== "editTask" || !["td", "tm"].includes(e.target.id)) return;
  const had = [!!draft.day, !!draft.time].join();
  readDraft();
  if (draft.repeat && e.target.id === "td") setRepeat(draft.day ? draft.repeat.split("-")[0] : "");
  if (had !== [!!draft.day, !!draft.time].join() || e.target.id === "td" && draft.repeat) {
    const y = $(".sheet").scrollTop;
    drawTask();
    $(".sheet").scrollTop = y;
  }
});
window.kBack = () => {
  if (modal) {
    closeRequested();
    return true;
  }
  if (tab !== "desk") {
    go("desk");
    return true;
  }
  return false;
};
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") {
    e.preventDefault();
    window.kBack();
  }
});
window.kEvent = (e, msg) => {
  if (planEvent(e, msg) || askEvent(e, msg) || extraEvent(e, msg)) return;
  if (e === "error" || e === "message") {
    pending = "";
    notify(msg);
    return;
  }
  if (e === "suggest") {
    const r = JSON.parse(msg);
    if (r.id === smartId && (modal === "editTask" || modal === "editNote")) {
      readDraft();
      smartWait = false;
      smart = r;
      paintSmart();
    }
    return;
  }
  if (e === "refresh") {
    dropKept();
    read();
    if (!modal) render();
    return;
  }
  if (e === "locked") {
    const sensitive = tab === "vault" || !!(draft && (draft.toVault || draft.fromVault));
    read();
    if (sensitive) {
      confirmAction = null;
      returnFromConfirm = null;
      hide();
      search = "";
      filter = ALL;
    }
    render();
    requestAnimationFrame(() => requestAnimationFrame(() => command("publicScreen")));
    return;
  }
  if (e === "unlocked") {
    read();
    if (pending === "conceal" && draft) {
      draft.toVault = true;
      dirty = true;
      pending = "";
      drawNote();
    } else {
      hide();
      tab = "vault";
      filter = ALL;
      search = "";
      render(true);
    }
    return;
  }
  if (e === "session") {
    read();
    go("desk");
    notify(msg);
    return;
  }
  if (e === "route") {
    let r;
    try {
      r = JSON.parse(msg);
    } catch (e2) {
      return;
    }
    // Açık ve kaydedilmemiş yazı varken bildirime ya da widget'a dokunulursa yazı silinmesin.
    if (dirty && draft) {
      notify(L("Önce açık olan kaydı kaydet ya da kapat."));
      return;
    }
    if (r.action === "plan" && modal === "plan") {
      if (plan.step === "review" || plan.step === "write") planAct("planTalk");
      else if (plan.step === "saved") openPlan(!!r.id);
      return;
    }
    if (modal === "plan" && plan.items.some((x) => x.on)) {
      notify(L("Önce açık olan planı kaydet ya da kapat."));
      return;
    }
    if (modal === "plan") command("planCancel");
    read();
    if (r.action === "plan") {
      go("desk");
      openPlan(r.id === "dinle");
    } else if (r.action === "tasks" || r.action === "notes") go(r.action);
    else if (r.action === "newTask") {
      go("tasks");
      editorTask();
    } else if (r.action === "newNote") {
      go("notes");
      editorNote();
    } else if (r.action === "note") {
      go("notes");
      editorNote(r.id);
    }
  }
};
read();
render();
restoreKept();
