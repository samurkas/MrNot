"use strict";
/* 1.9 ekranları: tekrar, çöp kutusu, yedek, nota eklenen resim-ses-çizim, sesle yazma, nottan görev. */
const can = (what) => { try { return !!window.Katman.can(what); } catch (e) { return false; } };
const plural = (n, one) => Ln(n, "{0} " + one);

/* ---- Tekrarlayan görev ---- */
const repeats = [["", L("Tekrar yok")], ["daily", L("Her gün")], ["weekdays", L("Hafta içi")], ["weekly", L("Her hafta")], ["monthly", L("Her ay")]];
let repeatOpen = false;
function dayOf(iso) { return new Date(iso + "T12:00:00"); }
function repeatLabel(repeat, day) {
  if (!repeat || !day) return "";
  if (EN) return repeatEnglish(repeat, day);
  if (repeat === "daily") return "Her gün"; /*kimlik*/
  if (repeat === "weekdays") return "Hafta içi her gün"; /*kimlik*/
  if (repeat === "weekly") return "Her " /*kimlik*/ + new Intl.DateTimeFormat("tr-TR", { weekday: "long" }).format(dayOf(day)).toLocaleLowerCase("tr-TR");
  if (!repeat.startsWith("monthly")) return "";
  const n = Number(repeat.slice(8)) || dayOf(day).getDate();
  const end = { 10: "u", 20: "si", 30: "u" }[n] || ["", "i", "si", "ü", "ü", "i", "sı", "si", "i", "u"][n % 10];
  return "Her ayın " /*kimlik*/ + n + "'" + end;
}
function repeatEnglish(repeat, day) {
  if (repeat === "daily") return "Every day";
  if (repeat === "weekdays") return "Every weekday";
  if (repeat === "weekly") return "Every " + new Intl.DateTimeFormat(LOC, { weekday: "long" }).format(dayOf(day));
  if (!repeat.startsWith("monthly")) return "";
  const n = Number(repeat.slice(8)) || dayOf(day).getDate();
  return "Monthly on the " + n + ({ 1: "st", 2: "nd", 3: "rd", 21: "st", 22: "nd", 23: "rd", 31: "st" }[n] || "th");
}
function repeatRow(t) {
  const now = t.repeat ? repeatLabel(t.repeat, t.day) : L("Tekrar yok"), kind = t.repeat.split("-")[0];
  return '<button class="setting options" id="repeatRow" data-a="repeatOpen" aria-expanded="' + repeatOpen + '"><span class="si">' + ico("repeat", 23) + '</span><span class="txt"><strong>' + L("Tekrar") + '</strong><small>' + now + "</small></span>" + ico("right", 20) + "</button>" + (repeatOpen ? '<div class="chips repeat-chips">' + repeats.map(([v, l]) => '<button class="pill ' + (v === kind ? "on" : "") + '" data-a="repeat" data-id="' + v + '">' + l + "</button>").join("") + "</div>" : "");
}
function setRepeat(choice) {
  if (choice && !draft.day) draft.day = today();
  if (choice === "weekdays") {
    const d = dayOf(draft.day);
    while (d.getDay() === 0 || d.getDay() === 6) d.setDate(d.getDate() + 1);
    draft.day = d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
  }
  draft.repeat = choice;
}

/* ---- Çöp kutusu ---- */
function trashSummary() {
  return data.trash && data.trash.length ? Ln(data.trash.length, "{0} kayıt, 30 gün saklanır") : L("Silinenler 30 gün burada kalır");
}
function trashSheet(secret = false) {
  const rows = (secret ? data.hiddenTrash : data.trash) || [], mark = secret ? "v:" : "";
  sheet(secret ? "vaultTrash" : "trash", secret ? L("Kasa çöp kutusu") : L("Çöp kutusu"), (rows.length ? '<p class="small-info">' + L("Silinenler bu telefonda 30 gün durur, sonra kalıcı olarak silinir.") + '</p>' + rows.map((r) => '<div class="trash-row"><span class="si">' + ico(r.kind === "tasks" ? "tasks" : "notes", 23) + '</span><span class="txt"><strong>' + esc(r.title || (r.kind === "tasks" ? L("Görev") : L("Başlıksız not"))) + "</strong><small>" + (r.days === 1 ? L("Son gün") : plural(r.days, "gün kaldı")) + '</small></span><button class="pill back" data-a="untrash" data-id="' + mark + esc(r.id) + '" aria-label="' + L("{0} geri al", esc(r.title || L("Kaydı"))) + '">' + (EN ? "Restore" : L("Geri al")) /*geri*/ + '</button></div>').join("") + '<div class="stack-buttons"><button class="outline-cta danger" data-a="emptyTrash" data-id="' + mark + '">' + ico("trash", 20) + L("Çöp kutusunu boşalt") + "</button></div>" : '<div class="center-empty">' + ico("trash", 27) + "<h3>" + L("Çöp kutusu boş") + "</h3><p>" + L("Sildiğin not ve görevler 30 gün burada bekler. Tek dokunuşla geri alabilirsin.") + "</p></div>"));
}
function untrash(ref) {
  const secret = ref.startsWith("v:"), id = secret ? ref.slice(2) : ref, from = modal;
  const row = ((secret ? data.hiddenTrash : data.trash) || []).find((r) => r.id === id);
  if (!mutate("restore", { id, fromVault: secret })) return;
  if (from === "trash" || from === "vaultTrash") trashSheet(secret);
  else if (!modal) render();
  notify(row && row.kind === "tasks" ? L("Görev geri alındı.") : L("Not geri alındı."));
}

/* ---- Yedek ---- */
function backupSummary() {
  return data.lastBackup ? L("Son yedek: {0}", new Intl.DateTimeFormat(LOC, { day: "numeric", month: "long" }).format(new Date(data.lastBackup))) : L("Defterini dosya olarak sakla");
}
function backupSheet() {
  sheet("backup", L("Yedekle ve geri yükle"), '<p class="place">' + L("Notların, görevlerin, resimlerin, seslerin ve çizimlerin tek dosyaya kaydedilir. Telefonun değişirse bu dosyadan geri yüklersin.") + '</p><div class="stack-buttons"><button class="big-cta green" data-a="backup">' + ico("download", 22) + L("Yedek al") + '</button><button class="outline-cta" data-a="restoreBackup">' + ico("undo", 22) + L("Yedekten geri yükle") + '</button></div><p class="small-info">' + L("Gizli kasa yedeğe girmez. Dosya şifreli değildir, açan herkes notlarını okuyabilir. Google Drive gibi sana ait bir yere kaydet.") + '</p>');
}

/* ---- Notun ekleri ---- */
const MAX_FILES = 20;
let playing = { id: "", on: false, pos: 0 }, recordTimer = 0, recordStart = 0;
const clock = (ms) => Math.floor(ms / 60000) + ":" + String(Math.floor(ms / 1000) % 60).padStart(2, "0");
const noteFiles = (n) => Array.isArray(n.files) ? n.files : [];
function drawCount(n) {
  try { return n.draw ? JSON.parse(n.draw).length : 0; } catch (e) { return 0; }
}
function mediaCounts(n) {
  const f = noteFiles(n);
  return { image: f.filter((x) => x.type === "image").length, audio: f.filter((x) => x.type === "audio").length, pdf: f.filter((x) => x.type === "pdf").length, draw: drawCount(n) };
}
function mediaTitle(n) {
  const c = mediaCounts(n);
  const doc = noteFiles(n).find((f) => f.type === "pdf");
  return doc ? doc.name || "PDF" : c.image ? L("Resimli not") : c.draw ? L("Çizim") : c.audio ? L("Ses kaydı") : "";
}
function mediaBadges(n) {
  const c = mediaCounts(n), names = { image: "resim", draw: "çizim", audio: "ses kaydı", pdf: "PDF" }; /*kimlik*/
  const out = ["image", "draw", "audio", "pdf"].filter((k) => c[k]).map((k) => '<span aria-label="' + plural(c[k], names[k]) + '">' + ico({ image: "image", draw: "pen", audio: "mic", pdf: "pdf" }[k], 19) + (c[k] > 1 ? c[k] : "") + "</span>").join("");
  return out ? '<span class="badges">' + out + "</span>" : "";
}
function mediaStrip(n) {
  const images = noteFiles(n).filter((f) => f.type === "image"), sounds = noteFiles(n).filter((f) => f.type === "audio"), docs = noteFiles(n).filter((f) => f.type === "pdf");
  const tiles = images.map((f) => '<button class="tile" data-a="viewImage" data-id="' + esc(f.id) + '" aria-label="' + L("Resmi aç") + '"><img alt="" src="ek/' + esc(f.id) + '.k"></button>').join("") + n.draws.map((d, i) => '<button class="tile sheet-tile" data-a="viewDraw" data-id="' + i + '" aria-label="' + L("Çizimi aç") + '">' + drawingSvg(d) + "</button>").join("");
  return (tiles ? '<div class="tiles">' + tiles + "</div>" : "") + docs.map(pdfRow).join("") + sounds.map(soundRow).join("") + (images.length + sounds.length + docs.length && data.kind === "google" && !n.toVault ? '<p class="small-info">' + L("Resimler, PDF'ler ve ses kayıtları hesabına eşitlenmez. Yalnızca bu telefonda ve aldığın yedekte durur.") + '</p>' : "");
}
function pdfRow(f) {
  const n = Object.keys(f.ink || {}).length;
  return '<div class="sound"><button class="pdf-thumb" data-a="openPdf" data-id="' + esc(f.id) + '" aria-label="' + L("PDF'yi aç") + '"><img alt="" src="ek/' + esc(f.id) + '.k"></button><button class="txt" data-a="openPdf" data-id="' + esc(f.id) + '"><strong>' + esc(f.name || "PDF") + "</strong><small>" + Ln(f.pages, "{0} sayfa") + (n ? ", " + Ln(n, "{0} sayfada çizim") : "") + '</small></button><button class="ib" data-a="dropPdf" data-id="' + esc(f.id) + '" aria-label="' + L("Nottan kaldır") + '">' + ico("trash", 21) + "</button></div>";
}
function soundRow(f) {
  const on = playing.id === f.id && playing.on;
  return '<div class="sound"><button class="play" data-a="play" data-id="' + esc(f.id) + '" aria-label="' + (on ? L("Duraklat") : L("Ses kaydını çal")) + '">' + ico(on ? "pause" : "play", 24) + '</button><span class="txt"><strong>' + L("Ses kaydı") + '</strong><small id="t-' + esc(f.id) + '">' + (playing.id === f.id ? clock(playing.pos) + " / " : "") + clock(f.ms || 0) + '</small></span><button class="ib" data-a="dropFile" data-id="' + esc(f.id) + '" aria-label="' + L("Ses kaydını kaldır") + '">' + ico("cross", 22) + "</button></div>";
}
function addRow() {
  return setting("plus", L("Ekle"), L("Resim, PDF, ses kaydı, çizim"), "add");
}
function addSheet() {
  sheet("add", L("Nota ekle"), setting("image", L("Galeriden resim seç"), "", "pick") + (can("camera") ? setting("camera", L("Fotoğraf çek"), "", "camera") : "") + (can("record") ? setting("mic", L("Ses kaydet"), "", "record") : "") + (can("pdf") ? setting("pdf", L("PDF ekle"), "", "addPdf") : "") + setting("pen", L("Kalemle çiz"), "", "draw") + (can("voice") && !draft.toVault ? setting("speak", L("Konuşarak yaz"), L("Söylediklerin yazıya çevrilir"), "voice") : "") + (draft.toVault ? '<p class="small-info">' + L("Seçtiğin ya da çektiğin resmin aslı galeride kalabilir. Kasadaki kopyası şifrelidir.") + '</p>' : ""));
}
function roomForFile() {
  if (draft.files.length < MAX_FILES) return true;
  notify(L("Bir nota en çok {0} resim, ses ve PDF eklenebilir.", MAX_FILES));
  return false;
}
const secretFlag = () => draft.toVault ? ":1" : ":0";
function viewImage(id) {
  sheet("viewImage", L("Resim"), '<img class="full-image" alt="' + L("Nottaki resim") + '" src="ek/' + esc(id) + '"><div class="stack-buttons"><button class="outline-cta danger" data-a="dropFile" data-id="' + esc(id) + '">' + ico("trash", 20) + L("Nottan kaldır") + "</button></div>");
}
function viewDraw(i) {
  sheet("viewDraw", L("Çizim"), '<div class="full-drawing">' + drawingSvg(draft.draws[i]) + '</div><div class="stack-buttons"><button class="big-cta green" data-a="editDraw" data-id="' + i + '">' + ico("pen", 20) + L("Düzenle") + '</button><button class="outline-cta danger" data-a="dropDraw" data-id="' + i + '">' + ico("trash", 20) + L("Nottan kaldır") + "</button></div>");
}
function recordSheet() {
  sheet("record", L("Ses kaydı"), '<div class="recording"><span class="rec-dot"></span><strong id="recTime" role="timer">0:00</strong><p>' + L("Kaydediliyor. En çok 10 dakika sürer.") + '</p></div><div class="stack-buttons"><button class="big-cta green" data-a="recordStop">' + ico("check", 20) + L("Bitir ve ekle") + '</button><button class="outline-cta" data-a="close">' + L("Vazgeç") + '</button></div>');
  recordStart = Date.now();
  clearInterval(recordTimer);
  recordTimer = setInterval(() => {
    const t = $("#recTime");
    if (t) t.textContent = clock(Date.now() - recordStart);
    else clearInterval(recordTimer);
  }, 500);
}
function stopSound() {
  if (playing.id) command("stopSound");
  playing = { id: "", on: false, pos: 0 };
}
/** Notun saklanacak hâli: çizimler metne çevrilir, ekran için tutulan alan gönderilmez. */
function noteArgs(d) {
  const { draws, ...rest } = d;
  return { ...rest, draw: writeDrawings(draws) };
}

/* ---- Nottan görev ---- */
let found = [], foundTimer = 0, foundFor = "";
function askTasks(now = false) {
  clearTimeout(foundTimer);
  if (!draft || modal !== "editNote" || draft.toVault || !can("noteTasks")) return;
  foundTimer = setTimeout(() => {
    const body = $("#nb");
    if (!body || modal !== "editNote" || !draft || draft.toVault) return;
    if (body.value.trim().length < 6) {
      setFound("", []);
      return;
    }
    if (body.value === foundFor) return;
    try { window.Katman.noteTasks(body.value); } catch (e) { /* eski köprü */ }
  }, now ? 0 : 1200);
}
function setFound(text, list) {
  foundFor = text;
  found = list.filter((f) => !data.tasks.some((t) => fold(t.title) === fold(f.title) && t.day === (f.day || ""))).map((f) => ({ ...f, on: true }));
  const box = $("#found");
  if (box) box.innerHTML = foundRow();
}
function foundRow() {
  return found.length && draft && !draft.toVault ? setting("tasks", Ln(found.length, "{0} görev bulundu"), L("Görev yapmak için dokun"), "found") : "";
}
function when(t) {
  return [t.repeat ? repeatLabel(t.repeat, t.day) : t.day ? dayLabel(t.day) : "", clockOf(t.time)].filter(Boolean).join(", ");
}
function foundSheet() {
  const n = found.filter((f) => f.on).length;
  sheet("found", L("Nottaki görevler"), found.map((f, i) => '<button class="setting pick-row" data-a="foundPick" data-id="' + i + '" aria-pressed="' + f.on + '"><span class="tick ' + (f.on ? "done" : "") + '"><span class="box">' + (f.on ? ico("check", 19) : "") + '</span></span><span class="txt"><strong>' + esc(f.title) + "</strong><small>" + esc(when(f) || L("Tarih yok")) + "</small></span></button>").join("") + '<p class="small-info">' + L("Notun değişmez, seçtiklerin görevlerine eklenir.") + '</p><div class="stack-buttons"><button class="big-cta green" data-a="foundSave" ' + (n ? "" : "disabled") + ">" + ico("check", 20) + (n ? Ln(n, "{0} görevi ekle") : L("Görev seç")) + "</button></div>");
}

/** Puan penceresi yalnızca ekranda form, pencere ya da yarım yazı yokken gösterilir. */
window.kIdle = () => !modal && !dirty && !$("#toast").classList.contains("toast-visible");

/* ---- Yarım kalan yazı ---- */
/** Telefonun başka bir ekranı açılmadan önce açık yazıyı saklar; Android o sırada uygulamayı kapatırsa geri gelir. */
function keepDraft() {
  readDraft();
  if (!window.Katman.stash || !draft || draft.toVault || draft.fromVault) return;
  window.Katman.stash(JSON.stringify({ scope: data.scope, task: modal === "editTask", at: Date.now(), draft }));
}
function dropKept() {
  if (window.Katman.stash) window.Katman.stash("");
}
function restoreKept() {
  let k = null;
  try { k = JSON.parse((window.Katman.takeStash && window.Katman.takeStash()) || "null"); } catch (e) { return; }
  if (!k || !k.draft || k.scope !== data.scope || Date.now() - k.at > 864e5) return;
  const d = k.draft;
  if (d.id && !(k.task ? data.tasks : data.notes).some((x) => x.id === d.id)) d.id = "";
  go(k.task ? "tasks" : "notes");
  if (k.task) editorTask(d.id);
  else editorNote(d.id);
  // 2.1'den kalan yarım yazıda çizim yalnızca çizgi listesiydi.
  if (Array.isArray(d.draws)) d.draws = d.draws.map((x) => Array.isArray(x) ? { p: "", s: x } : x);
  draft = d;
  if (k.task) drawTask();
  else drawNote();
  dirty = true;
}

/* ---- Ortak bağlantılar ---- */
function extraAct(a, id) {
  if (a.startsWith("pad")) { padAct(a, id); return; }
  switch (a) {
    case "repeatOpen":
      readDraft();
      repeatOpen = !repeatOpen;
      drawTask();
      if (repeatOpen) $("#repeatRow").scrollIntoView({ block: "center" });
      break;
    case "repeat":
      readDraft();
      dirty = true;
      setRepeat(id);
      drawTask();
      $("#repeatRow").scrollIntoView({ block: "center" });
      break;
    case "trash": trashSheet(); break;
    case "vaultTrash": trashSheet(true); break;
    case "untrash": untrash(id); break;
    case "emptyTrash": {
      const secret = id === "v:";
      confirmBox(L("Çöp kutusu boşaltılsın mı?"), L("İçindeki kayıtlar kalıcı olarak silinir, geri alınamaz."), () => {
        mutate("emptyTrash", { fromVault: secret });
        trashSheet(secret);
      }, () => trashSheet(secret));
      break;
    }
    case "backupSheet": backupSheet(); break;
    case "backup": case "restoreBackup": command(a); break;
    case "add":
      readDraft();
      addSheet();
      break;
    case "pick":
      if (roomForFile()) keepDraft(), command("pick" + secretFlag() + ":" + (MAX_FILES - draft.files.length));
      break;
    case "addPdf":
      if (draft.files.filter((f) => f.type === "pdf").length >= 5) notify(L("Bir nota en çok {0} PDF eklenebilir.", 5));
      else if (roomForFile()) keepDraft(), command("pdf" + secretFlag());
      break;
    case "openPdf":
      readDraft();
      stopSound();
      openPdf(id);
      break;
    case "dropPdf": {
      readDraft();
      const f = draft.files.find((x) => x.id === id), drop = () => { draft.files = draft.files.filter((x) => x.id !== id); dirty = true; drawNote(); };
      if (f && f.ink) confirmBox(L("PDF nottan kaldırılsın mı?"), L("Üstüne yazdıkların da kaldırılır."), drop, drawNote, L("Kaldır"));
      else drop();
      break;
    }
    case "camera":
      if (roomForFile()) keepDraft(), command("camera" + secretFlag());
      break;
    case "record":
      if (roomForFile()) {
        stopSound();
        command("record" + secretFlag());
      }
      break;
    case "recordStop": command("recordStop"); break;
    case "draw":
      if (draft.draws.length >= MAX_DRAWS) notify(L("Bir nota en çok {0} çizim eklenebilir.", MAX_DRAWS));
      else openPad();
      break;
    case "voice":
      keepDraft();
      command("voice");
      break;
    case "viewImage":
      readDraft();
      viewImage(id);
      break;
    case "viewDraw":
      readDraft();
      viewDraw(Number(id));
      break;
    case "editDraw": openPad(Number(id)); break;
    case "dropDraw":
      draft.draws.splice(Number(id), 1);
      dirty = true;
      drawNote();
      break;
    case "dropFile":
      if (modal === "editNote") readDraft();
      if (playing.id === id) stopSound();
      draft.files = draft.files.filter((f) => f.id !== id);
      dirty = true;
      drawNote();
      break;
    case "play": command("play:" + id); break;
    case "found":
      readDraft();
      foundSheet();
      break;
    case "foundPick":
      found[Number(id)].on = !found[Number(id)].on;
      foundSheet();
      break;
    case "foundSave": {
      let added = 0;
      for (const f of found.filter((x) => x.on)) if (mutate("task", { id: "", title: f.title, day: f.day || "", time: f.time || "", repeat: f.repeat || "", priority: 1 })) added++;
      if (!added) return;
      found = found.filter((f) => !f.on);
      drawNote();
      notify(Ln(added, "{0} görev eklendi."));
      break;
    }
  }
}
/** Alt ekran kapanınca bir üstteki ekrana dönülür; işlendiyse true. */
function extraClose() {
  switch (modal) {
    case "trash": case "backup": account(); return true;
    case "vaultTrash": hide(); render(); return true;
    case "record":
      command("recordCancel");
      clearInterval(recordTimer);
      drawNote();
      return true;
    case "draw": leavePad(); return true;
    case "add": case "viewImage": case "viewDraw": case "found": drawNote(); return true;
  }
  return false;
}
function extraEvent(e, msg) {
  if (!["media", "record", "audio", "voice", "noteTasks", "restored", "backedUp"].includes(e)) return false;
  let m = {};
  try { m = JSON.parse(msg || "{}"); } catch (x) { return true; }
  if (e === "media") {
    clearInterval(recordTimer);
    if (!draft || !draft.files) { notify(L("Not kapandığı için eklenemedi. Notu açıp yeniden dene.")); return true; }
    if (modal === "editNote") readDraft();
    draft.files = draft.files.concat(m.files || []);
    if ((m.files || []).length) dirty = true;
    drawNote();
    if (m.failed) notify(Ln(m.failed, "{0} resim açılamadı."));
  } else if (e === "record") {
    if (m.on && draft) recordSheet();
    else if (modal === "record") { clearInterval(recordTimer); drawNote(); }
  } else if (e === "audio") {
    const before = playing;
    playing = { id: m.id || "", on: !!m.on, pos: m.pos || 0 };
    if (modal === "editNote" && draft) {
      if (before.id === playing.id && before.on === playing.on) {
        const f = draft.files.find((x) => x.id === playing.id), t = f && document.getElementById("t-" + f.id);
        if (t) t.textContent = clock(playing.pos) + " / " + clock(f.ms || 0);
      } else document.querySelectorAll(".sound").forEach((el) => {
        const f = draft.files.find((x) => x.id === el.querySelector(".play").dataset.id);
        if (f) el.outerHTML = soundRow(f);
      });
    }
  } else if (e === "voice") {
    const said = String(m.text || "").trim();
    if (!said || !draft) return true;
    const task = modal === "editTask";
    if (!task) drawNote();
    const box = $(task ? "#tt" : "#nb"), joined = (box.value.trim() ? box.value.replace(/\s+$/, "") + (task ? " " : "\n") : "") + said;
    box.value = joined.slice(0, box.maxLength > 0 ? box.maxLength : joined.length);
    dirty = true;
    box.dispatchEvent(new Event("input", { bubbles: true }));
  } else if (e === "noteTasks") {
    if (modal === "editNote" && draft && !draft.toVault && $("#nb").value === m.text) setFound(m.text, m.items || []);
  } else {
    read();
    if (modal === "backup") backupSheet();
    else if (!modal) render();
    notify(m.message || L("Tamam."));
  }
  return true;
}
