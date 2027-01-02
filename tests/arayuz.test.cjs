// Arayüzü (ui.js, extras.js, draw.js) sahte bir sayfada, gerçek DeskStore ile dener. Tarayıcı ya da telefon gerekmez.
// Önce: tests/jvm/calistir.sh StoreServer &   Sonra: JSDOM=/yol/node_modules/jsdom node tests/arayuz.test.cjs
const { JSDOM } = require(process.env.JSDOM || "jsdom"), fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const { spawnSync } = require("child_process");
const A = path.join(__dirname, "../app/src/main/assets/");
const call = (p, body = "") => { const r = spawnSync("curl", ["-s", "--noproxy", "127.0.0.1", "--data-binary", "@-", "http://127.0.0.1:8399/" + p], { input: body || " " }); return r.stdout.toString(); };
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
let n = 0;
const ok = (v, what) => { assert.ok(v, what); n++; }, eq = (a, b, what) => { assert.strictEqual(JSON.stringify(a), JSON.stringify(b), what); n++; };

let english = false;
function app(features = ["voice", "camera", "record"]) {
  const html = fs.readFileSync(A + "index.html", "utf8").replace(/<script.*<\/script>/, "");
  const dom = new JSDOM(html, { url: "https://katman.invalid/index.html", runScripts: "outside-only", pretendToBeVisual: true }), w = dom.window, sent = [], errors = [];
  w.pack = { state: "hazir", name: "Deneme", site: "Site", size: 1281000000 };
  w.Katman = { texts: () => english ? JSON.stringify({ words: JSON.parse(fs.readFileSync(A + "dil/en.json", "utf8")), locale: "en-US", h12: true }) : "{}", state: () => call("state"), mutate: (op, a) => call(op, a), request: (a) => sent.push(a), reminder: () => english ? "Every evening 9:00 PM" : "Her akşam 21:00", planAuto: () => !!w.planAutoOn, setPlanAuto: (v) => { w.planAutoOn = v; }, planRead: (t) => call("planRead", t), can: (x) => /^ask/.test(x) ? call("can", x) === "true" : features.includes(x), ask: (j) => { sent.push("ask"); w.asked = j; }, askCancel: () => sent.push("askCancel"), askPack: () => JSON.stringify(w.pack), stash: (t) => call("stash", t), takeStash: () => call("takeStash"), noteTasks: (t) => sent.push("noteTasks:" + t), prepareSuggest: () => {}, suggest: (t, d, i) => sent.push("suggest:" + i + ":" + t) };
  w.Element.prototype.scrollIntoView = () => {};
  const g = new Proxy({}, { get: (t, k) => t[k] || (() => {}), set: (t, k, v) => { t[k] = v; return true; } });
  w.HTMLCanvasElement.prototype.getContext = () => g;
  w.HTMLCanvasElement.prototype.setPointerCapture = () => {};
  w.HTMLCanvasElement.prototype.getBoundingClientRect = () => ({ left: 0, top: 0, width: 500, height: 700 });
  w.Path2D = class { constructor(d) { this.d = d; } };
  w.addEventListener("error", (e) => errors.push(e.message));
  for (const f of ["dil.js", "icons.js", "draw.js", "extras.js", "ask.js", "cards.js", "plan.js", "ui.js"]) new vm.Script(fs.readFileSync(A + f, "utf8"), { filename: f }).runInContext(dom.getInternalVMContext());
  const q = (s) => w.document.querySelector(s), all = (s) => [...w.document.querySelectorAll(s)];
  const tap = (s, i = 0) => { const e = typeof s === "string" ? all(s)[i] : s; assert.ok(e, "düğme yok: " + s); assert.ok(!e.disabled, "düğme kapalı: " + s); e.dispatchEvent(new w.MouseEvent("click", { bubbles: true })); };
  const type = (s, v) => { q(s).value = v; q(s).dispatchEvent(new w.Event("input", { bubbles: true })); };
  const date = (v) => { type("#td", v); q("#td").dispatchEvent(new w.Event("change", { bubbles: true })); };
  const ev = (e, m) => w.kEvent(e, typeof m === "string" ? m : JSON.stringify(m));
  const js = (code) => vm.runInContext(code, dom.getInternalVMContext());
  return { w, q, all, tap, type, date, ev, js, sent, errors, toast: () => q("#toast").textContent, state: () => JSON.parse(call("state")), act: (a, id) => js(`act(${JSON.stringify(a)}, ${JSON.stringify(id || "")})`) };
}
const iso = (off = 0) => { const d = new Date(); d.setDate(d.getDate() + off); return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0"); };

async function tasks() {
  call("reset"); const p = app();
  p.act("newTask"); p.type("#tt", "Su iç");
  ok(p.q('[data-a="voice"]'), "görev ekranında mikrofon"); ok(!p.q('[data-a="repeat"]'), "tekrar seçenekleri kapalı başlar");
  p.tap('[data-a="repeatOpen"]'); eq(p.all('[data-a="repeat"]').length, 5, "beş seçenek"); eq(p.q("#tt").value, "Su iç", "yazı kaybolmaz");
  p.tap('[data-a="repeat"][data-id="daily"]'); ok(p.q("#repeatRow").textContent.includes("Her gün"), "seçim satırda"); p.tap('[data-a="saveTask"]');
  let t = p.state().tasks[0]; eq([t.repeat, t.day], ["daily", iso()], "tekrar kaydedildi"); ok(p.q("#main").textContent.includes("Her gün"), "listede görünür");
  p.tap('[data-a="toggle"]'); ok(p.toast().includes("Sıradaki: Yarın"), "sıradaki söylenir: " + p.toast()); eq(p.state().tasks.length, 2, "sıradaki oluştu");
  p.act("toggle", t.id); eq(p.state().tasks.length, 1, "geri alınca kalkar");
  // tarih kaldırılınca tekrar da kalkar, haftalık etiketi günle değişir
  p.act("editTask", t.id); p.tap('[data-a="day"][data-id=""]'); ok(p.q("#repeatRow").textContent.includes("Tekrar yok"), "tarihsizde tekrar yok");
  p.tap('[data-a="repeatOpen"]'); p.tap('[data-a="repeat"][data-id="weekly"]'); p.date("2027-01-05"); ok(p.q("#repeatRow").textContent.includes("Her salı"), "gün adı: " + p.q("#repeatRow").textContent);
  p.tap('[data-a="repeat"][data-id="monthly"]'); ok(p.q("#repeatRow").textContent.includes("Her ayın 5'i"), "ay günü"); p.tap('[data-a="repeat"][data-id="weekdays"]'); p.date("2027-01-02"); eq(p.q("#td").value, "2027-01-04", "hafta içi kayar"); 
  p.tap('[data-a="repeat"][data-id="monthly"]'); p.date("2027-01-31"); p.tap('[data-a="saveTask"]'); eq(p.state().tasks[0].repeat, "monthly-31", "ayın 31'i saklanır");
  p.act("editTask", t.id); p.type("#tt", "Kira"); p.tap('[data-a="saveTask"]'); eq([p.state().tasks[0].repeat, p.state().tasks[0].title], ["monthly-31", "Kira"], "başka düzenleme tekrarı bozmaz");
  const names = p.js(`[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31].map((d)=>repeatLabel("monthly-"+String(d).padStart(2,"0"),"2027-01-01").slice(9)).join(" ")`);
  eq(names, "1'i 2'si 3'ü 4'ü 5'i 6'sı 7'si 8'i 9'u 10'u 11'i 12'si 13'ü 14'ü 15'i 16'sı 17'si 18'i 19'u 20'si 21'i 22'si 23'ü 24'ü 25'i 26'sı 27'si 28'i 29'u 30'u 31'i", "Türkçe ekler");
  // "her salı 19:00" önerisi tek dokunuşla
  p.act("newTask"); p.type("#tt", "her salı 19:00 spor"); await wait(500); const ask = p.sent.pop().split(":"); eq(ask[0], "suggest", "öneri istenir");
  p.ev("suggest", { id: Number(ask[1]), day: "2027-01-05", time: "19:00", rest: "Spor", repeat: "weekly", tag: "Kişisel", tagSure: 0, priority: 1, prioritySure: 1 }); ok(p.q("#smart").textContent.includes("Her salı, 19:00"), "öneri yazısı: " + p.q("#smart").textContent); p.tap('[data-a="smartWhen"]');
  eq([p.q("#tt").value, p.q("#td").value, p.q("#tm").value], ["Spor", "2027-01-05", "19:00"], "hepsi doldu"); ok(!p.q('[data-a="smartWhen"]'), "uygulanan öneri kalkar"); p.tap('[data-a="saveTask"]'); const sp = p.state().tasks.find((x) => x.title === "Spor"); eq([sp.repeat, sp.time], ["weekly", "19:00"], "tekrar ve saat kaydedildi");
  p.act("toggle", sp.id); ok(p.toast().includes(", 19:00"), "sıradakinin saati söylenir: " + p.toast()); eq(p.state().tasks.filter((x) => x.title === "Spor").map((x) => x.time), ["19:00", "19:00"], "saat sıradakine taşınır"); ok(p.q("#main").textContent.includes(", 19:00"), "listede saat");
  // sesle görev
  p.act("newTask"); p.tap('[data-a="voice"]'); eq(p.sent.pop(), "voice", "konuşma istenir"); p.ev("voice", { text: "yarın toplantı" }); eq(p.q("#tt").value, "yarın toplantı", "söylenen yazılır"); p.ev("voice", { text: "x".repeat(300) }); eq(p.q("#tt").value.length, 180, "sınır aşılmaz");
  eq(p.errors, [], "hata yok"); const bare = app([]); bare.act("newTask"); ok(!bare.q(".mic"), "konuşma hizmeti yoksa düğme yok");
}

async function trash() {
  call("reset"); const p = app();
  p.act("newNote"); p.type("#nt", "Tarif"); p.type("#nb", "un <b>şeker</b>"); p.tap('[data-a="saveNote"]'); const id = p.state().notes[0].id;
  p.act("editNote", id); p.tap('[data-a="more"]'); p.tap('[data-a="deleteNote"]'); eq(p.state().notes.length, 0, "silindi"); ok(p.toast().includes("çöp kutusuna taşındı"), "ileti");
  p.tap('#toast [data-a="untrash"]'); eq(p.state().notes[0].body, "un <b>şeker</b>", "iletiden geri alındı"); ok(p.q("#main").textContent.includes("Tarif"), "ekranda");
  p.act("editNote", id); p.tap('[data-a="more"]'); p.tap('[data-a="deleteNote"]'); p.act("newTask"); p.type("#tt", "<img src=x>"); p.tap('[data-a="saveTask"]'); p.act("editTask", p.state().tasks[0].id); p.tap('[data-a="deleteTask"]');
  p.act("account"); ok(p.q("#overlay").textContent.includes("2 kayıt"), "ayarlarda sayı"); p.tap('[data-a="trash"]'); eq(p.all(".trash-row").length, 2, "iki satır"); ok(!p.q(".trash-row img"), "başlık kod gibi çalışmaz"); ok(p.q(".trash-row").textContent.includes("30 gün kaldı"), "süre");
  p.tap('[data-a="untrash"]', 1); eq(p.all(".trash-row").length, 1, "liste yenilenir"); eq(p.state().notes.length, 1, "geri geldi");
  p.tap('[data-a="emptyTrash"]'); ok(p.q("#overlay").textContent.includes("kalıcı olarak"), "boşaltmadan önce sorar"); p.tap('[data-a="cancelConfirm"]'); eq(p.state().trash.length, 1, "vazgeçince durur"); p.tap('[data-a="emptyTrash"]'); p.tap('[data-a="accept"]'); ok(p.q("#overlay").textContent.includes("boş"), "boş ekran"); eq(p.state().trash.length, 0, "boşaldı");
  p.tap('[data-a="close"]'); ok(p.q("#overlay").textContent.includes("Profil ve ayarlar"), "geri ayarlara döner"); ok(p.w.kBack(), "geri tuşu kapatır"); ok(p.q("#overlay").hidden, "kapandı");
  // kasa
  call("unlock"); p.ev("unlocked", ""); p.tap('[data-a="newHidden"]'); p.type("#nt", "PIN"); p.tap('[data-a="saveNote"]'); p.act("editHidden", p.state().hidden[0].id); p.tap('[data-a="more"]'); p.tap('[data-a="deleteNote"]');
  eq([p.state().trash.length, p.state().hiddenTrash.length], [0, 1], "kasa çöpü ayrı"); p.tap('[data-a="vaultTrash"]'); ok(p.q("#overlay").textContent.includes("PIN"), "kasa çöpünde");
  call("lock"); p.ev("locked", ""); ok(p.q("#overlay").hidden && !p.w.document.body.textContent.includes("PIN"), "kilitlenince ekrandan kalkar");
  p.act("account"); p.tap('[data-a="backupSheet"]'); ok(p.q("#overlay").textContent.includes("Gizli kasa yedeğe girmez") && p.q("#overlay").textContent.includes("şifreli değildir"), "yedek açıklaması"); p.tap('[data-a="backup"]'); eq(p.sent.pop(), "backup", "yedek istenir"); p.tap('[data-a="restoreBackup"]'); eq(p.sent.pop(), "restoreBackup", "geri yükleme istenir");
  p.ev("restored", { message: "3 not eklendi." }); eq(p.toast(), "3 not eklendi.", "sonuç"); eq(p.errors, [], "hata yok");
}

function pointer(p, type, x, y, kind = "pen") { const e = new p.w.MouseEvent(type, { bubbles: true, clientX: x, clientY: y, buttons: 1 }); Object.defineProperties(e, { pointerId: { value: 1 }, pointerType: { value: kind } }); p.q("#pad").dispatchEvent(e); }
function line(p, pts, kind) { pointer(p, "pointerdown", ...pts[0], kind); for (const a of pts.slice(1)) pointer(p, "pointermove", ...a, kind); pointer(p, "pointerup", ...pts[pts.length - 1], kind); }

async function media() {
  call("reset"); const p = app();
  p.act("newNote"); eq(p.all('[data-a="add"]').length, 1, "tek ekleme düğmesi"); p.type("#nt", "Gezi"); p.tap('[data-a="add"]'); eq(p.all("#overlay .setting").length, 5, "resim, fotoğraf, ses, çizim, konuşma");
  p.tap('[data-a="pick"]'); eq(p.sent.pop(), "pick:0:20", "galeri istenir"); p.ev("media", { files: [JSON.parse(call("image", "0")), JSON.parse(call("image", "0"))], failed: 1 });
  eq(p.q("#nt").value, "Gezi", "başlık korunur"); eq(p.all(".tile img").length, 2, "iki küçük resim"); ok(p.toast().includes("1 resim açılamadı"), "açılamayan söylenir"); ok(/^ek\/[A-Za-z0-9-]+\.k$/.test(p.q(".tile img").getAttribute("src")), "resim adresi");
  p.tap('[data-a="viewImage"]'); p.tap('[data-a="dropFile"]'); eq(p.all(".tile img").length, 1, "kaldırıldı");
  p.tap('[data-a="add"]'); p.tap('[data-a="record"]'); eq(p.sent.pop(), "record:0", "kayıt istenir"); p.ev("record", { on: true }); ok(p.q("#recTime"), "kayıt ekranı"); p.tap('[data-a="recordStop"]'); eq(p.sent.pop(), "recordStop"); p.ev("media", { files: [JSON.parse(call("audio", "0"))] });
  ok(p.q(".sound").textContent.includes("1:05"), "süre"); p.tap('[data-a="play"]'); ok(p.sent.pop().startsWith("play:"), "çal"); const sid = p.q(".play").dataset.id; p.ev("audio", { id: sid, on: true, pos: 3000 }); ok(p.q(".sound").textContent.includes("0:03 / 1:05"), "ilerleme"); p.ev("audio", { id: sid, on: true, pos: 4000 }); ok(p.q(".sound").textContent.includes("0:04"), "ilerler");
  p.tap('[data-a="add"]'); p.tap('[data-a="record"]'); p.ev("record", { on: true }); p.w.kBack(); eq(p.sent.pop(), "recordCancel", "geri tuşu kaydı bırakır"); ok(p.q("#nt"), "nota döner");
  // çizim
  p.tap('[data-a="add"]'); p.tap('[data-a="draw"]'); ok(p.q("#pad"), "çizim ekranı"); p.tap('[data-a="padSave"]'); ok(p.toast().includes("Önce bir şey çiz"), "boş çizim eklenmez");
  line(p, [[50, 50], [60, 60], [70, 70], [200, 90]]); p.tap('[data-a="padInk"][data-id="2"]'); line(p, [[300, 300], [400, 500]]); line(p, [[10, 10], [480, 690]], "touch"); eq(p.js("pad.strokes.length"), 2, "kalem varken avuç çizmez");
  line(p, [[100, 600]]); eq(p.js("pad.strokes.length"), 3, "nokta"); p.tap('[data-a="padUndo"]'); eq(p.js("pad.strokes.length"), 2, "geri al"); p.tap('[data-a="padErase"]'); line(p, [[340, 400], [360, 400]]); eq(p.js("pad.strokes.length"), 1, "silgi değdiği çizgiyi siler"); p.tap('[data-a="padUndo"]'); eq(p.js("pad.strokes.length"), 2, "silgi geri alınır");
  p.w.kBack(); ok(p.q("#overlay").textContent.includes("Çizimden çıkılsın mı"), "çıkarken sorar"); p.tap('[data-a="cancelConfirm"]'); eq(p.js("pad.strokes.length"), 2, "çizim durur"); p.tap('[data-a="padSave"]'); eq(p.all(".tile .drawing path").length, 2, "çizim notta");
  p.tap('[data-a="saveNote"]'); let s = p.state().notes[0]; eq([s.title, s.files.length, JSON.parse(s.draw)[0].s.length], ["Gezi", 2, 2], "kaydedildi"); ok(p.q(".badges"), "listede işaret"); eq(JSON.parse(s.draw)[0].s[0][0], 0, "renk");
  p.act("editNote", s.id); eq([p.all(".tile").length, p.all(".sound").length], [2, 1], "yeniden açılınca yerinde"); eq(p.js("draft.draws[0].s[0].p"), [100, 100, 140, 140, 400, 180], "noktalar aynı, ara nokta atılmış");
  p.tap('[data-a="viewDraw"]'); p.tap('[data-a="editDraw"]'); line(p, [[20, 20], [30, 90]]); p.tap('[data-a="padSave"]'); p.tap('[data-a="saveNote"]'); eq(JSON.parse(p.state().notes[0].draw)[0].s.length, 3, "çizim düzenlendi");
  p.act("editNote", s.id); p.w.kBack(); ok(p.q("#overlay").hidden, "değişiklik yoksa sormaz");
  // defter sayfası: kâğıt, fosforlu kalem, büyütme
  p.act("newNote"); p.type("#nt", "Sayfa"); p.tap(`[data-a="add"]`); p.tap(`[data-a="draw"]`); eq(p.all('[data-a="padPaper"]').length, 4, "dört kâğıt"); p.tap('[data-a="padPaper"][data-id="kareli"]'); ok(p.q('[data-a="padPaper"][data-id="kareli"]').classList.contains("on"), "kâğıt seçili");
  line(p, [[50, 50], [200, 50]]); p.tap('[data-a="padMark"]'); eq(p.all('[data-a="padInk"]').length, 4, "fosforlu renkleri"); p.tap('[data-a="padInk"][data-id="2"]'); line(p, [[40, 50], [210, 50]]); eq(p.js("pad.strokes.map((s)=>[s.c,s.w,s.m||0])"), [[0, 11, 0], [2, 42, 1]], "fosforlu çizgi");
  eq(p.js("inOrder(pad.strokes).map((s)=>s.m||0)"), [1, 0], "fosforlu altta"); p.tap('[data-a="padMark"]'); eq(p.js("pad.tool"), "pen", "ikinci dokunuş kaleme döner");
  const finger = (type, id, x, y) => { const e = new p.w.MouseEvent("pointer" + type, { bubbles: true, cancelable: true, clientX: x, clientY: y, buttons: 1 }); Object.defineProperty(e, "pointerId", { value: id }); Object.defineProperty(e, "pointerType", { value: "touch" }); p.q("#pad").dispatchEvent(e); };
  p.js("pad.pen=false"); finger("down", 11, 200, 350); finger("move", 11, 205, 350); finger("down", 12, 300, 350); eq(p.js("[pad.strokes.length,pad.live]"), [2, null], "ikinci parmak yarım çizgiyi bırakır"); finger("move", 11, 150, 350); finger("move", 12, 350, 350);
  ok(p.js("pad.view.k") > 1.9 && p.js("pad.view.k") < 2.2, "büyüdü " + p.js("pad.view.k")); ok(!p.q(".pad-fit").hidden, "tam sayfa düğmesi"); finger("up", 11, 150, 350); finger("move", 12, 100, 100); finger("up", 12, 100, 100); eq(p.js("[pad.strokes.length,pad.pinch,pad.touches.size]"), [2, null, 0], "büyütürken çizgi kalmaz");
  p.js("setView(2,500,700)"); finger("down", 13, 0, 0); finger("move", 13, 250, 350); finger("up", 13, 250, 350); eq(p.js("pad.strokes[2].p"), [500, 700, 750, 1050], "büyükken nokta sayfadaki yerine gider"); p.js("setView(9,-50,9999)"); eq(p.js("[pad.view.k,pad.view.x,pad.view.y]"), [5, 0, 1120], "sınırlar"); p.tap('[data-a="padFit"]'); eq(p.js("pad.view.k"), 1, "tam sayfa"); ok(p.q(".pad-fit").hidden, "düğme gizlenir");
  p.tap('[data-a="padUndo"]'); p.tap('[data-a="padSave"]'); ok(p.q(".tile .drawing .ruled"), "notta kâğıt görünür"); p.tap('[data-a="saveNote"]'); { const d = JSON.parse(p.state().notes.find((x) => x.title === "Sayfa").draw)[0]; eq([d.v, d.p, d.h.length, d.s.length, d.h[0].slice(0, 2)], [1, "kareli", 1, 1, [2, 42]], "kayıt biçimi"); }
  { const id = p.state().notes.find((x) => x.title === "Sayfa").id; p.act("editNote", id); eq(p.js("[draft.draws[0].p,draft.draws[0].s.length]"), ["kareli", 2], "yeniden açılır"); p.tap('[data-a="viewDraw"]'); p.tap('[data-a="editDraw"]'); p.tap('[data-a="padPaper"][data-id=""]'); ok(p.js("pad.changed"), "kâğıt değişikliği sayılır"); p.tap('[data-a="padSave"]'); p.tap('[data-a="saveNote"]'); ok(!("p" in JSON.parse(p.state().notes.find((x) => x.id === id).draw)[0]), "boş kâğıt yazılmaz"); p.act("editNote", id); p.act("deleteNote"); }
  // yalnızca çizimden oluşan not
  p.act("newNote"); p.act("draw"); line(p, [[20, 20], [30, 90]]); p.act("padSave"); p.act("saveNote"); eq(p.state().notes.length, 2, "yazısız not olur"); ok(p.q("#main").textContent.includes("Çizim"), "listede adı");
  // Google hesabında uyarı, eklerin buluta gitmemesi
  call("google"); p.ev("session", "Açıldı"); p.act("newNote"); p.type("#nb", "x"); p.ev("media", { files: [JSON.parse(call("image", "0"))] }); ok(p.q("#overlay").textContent.includes("hesabına eşitlenmez"), "eşitlenmediği yazar"); p.act("saveNote"); const row = Object.values(JSON.parse(call("pending")))[0]; ok(!("files" in row.value), "kuyrukta ek yok");
  // kasada konuşarak yazma yok
  call("unlock"); p.ev("unlocked", ""); p.act("newHidden"); p.tap('[data-a="add"]'); ok(!p.q('#overlay [data-a="voice"]'), "kasada konuşma yok"); ok(p.q("#overlay").textContent.includes("galeride kalabilir"), "kasa uyarısı"); p.tap('[data-a="pick"]'); eq(p.sent.pop(), "pick:1:20", "kasa eki");
  p.ev("media", { files: [JSON.parse(call("image", "1"))] }); p.type("#nt", "Kimlik"); p.act("saveNote"); eq(p.state().hidden[0].files.length, 1, "kasaya kaydedildi"); eq(p.errors, [], "hata yok");
  // bozuk çizim ekranı bozmaz
  for (const bad of ["[", "[{}]", '[{"v":1,"s":[[9,5,"AA"]]}]', '[{"v":1,"s":[[0,5,"!!"]]}]', '[{"v":1,"s":[["\\"><b>",5,"AA"]]}]', '{"a":1}']) ok(p.js("readDrawings(" + JSON.stringify(bad) + ")").every((d) => !d.s.length), "bozuk çizim: " + bad);
  // kodlama: rastgele çizgiler aynen döner
  eq(p.js(`(()=>{let bad=0;for(let k=0;k<300;k++){const a=[];for(let i=0;i<2*(1+k%40);i++)a.push(Math.floor(Math.random()*((i%2?DH:DW)+1)));if(JSON.stringify(unpackPoints(packPoints(a)))!==JSON.stringify(a))bad++;}return bad;})()`), 0, "kodlama kayıpsız");
}

/* Puan penceresi yalnızca boş ekranda çıkabilir. */
async function idle() {
  call("reset"); const p = app([]);
  ok(p.w.kIdle(), "boş ekran"); p.act("newTask"); ok(!p.w.kIdle(), "form açıkken çıkmaz"); p.type("#tt", "Çöp at"); p.act("saveTask");
  p.q("#toast").classList.remove("toast-visible"); ok(p.w.kIdle(), "kaydedince boş"); p.act("toggle", p.state().tasks[0].id); ok(p.q("#toast").classList.contains("toast-visible") && !p.w.kIdle(), "ileti dururken çıkmaz");
}

/* Kamera açıkken Android uygulamayı kapatırsa yarım not geri gelir. */
async function stash() {
  call("reset"); let p = app(["camera", "voice", "record"]);
  p.act("newNote"); p.type("#nt", "Gezi"); p.type("#nb", "Uzun yazı"); p.tap('[data-a="add"]'); p.tap('[data-a="camera"]'); eq(p.sent.pop(), "camera:0", "kamera istendi");
  p = app(["camera", "voice", "record"]); eq([p.q("#nt").value, p.q("#nb").value], ["Gezi", "Uzun yazı"], "kapanınca yarım not geri gelir"); ok(p.js("dirty"), "çıkarken sorar");
  p.ev("media", { files: [JSON.parse(call("image", "0"))], failed: 0 }); eq(p.all(".tile").length, 1, "fotoğraf geri gelen nota eklenir"); p.act("saveNote"); eq(p.state().notes.map((n) => [n.title, n.files.length]), [["Gezi", 1]], "kaydedildi");
  p = app(["camera"]); ok(p.q("#overlay").hidden, "ikinci kez gelmez");
  const id = p.state().notes[0].id; p.act("editNote", id); p.type("#nb", "Değişti"); p.act("add"); p.act("pick"); p.w.kEvent("refresh", ""); p = app([]); ok(p.q("#overlay").hidden, "normal dönüşte saklanan silinir");
  p = app(["voice"]); p.act("editNote", id); p.type("#nb", "Değişti 2"); p.act("voice"); p = app(["voice"]); p.act("saveNote"); eq(p.state().notes.map((n) => n.body), ["Değişti 2"], "var olan not kopyalanmaz");
  p.act("newTask"); p.type("#tt", "Fatura"); p.act("voice"); p = app(["voice"]); eq(p.q("#tt").value, "Fatura", "yarım görev de geri gelir"); p.act("voice"); call("google"); p = app(["voice"]); ok(p.q("#overlay").hidden, "başka defterde açılmaz");
  call("reset"); call("unlock"); p = app(["camera"]); p.act("newHidden"); p.type("#nb", "gizli"); p.act("add"); p.act("camera"); eq(call("takeStash"), "", "kasadaki not saklanmaz"); eq(p.errors, [], "hata yok");
}

async function noteTasks() {
  call("reset"); const p = app(["noteTasks"]);
  p.act("newNote"); p.type("#nb", "Cuma raporu teslim et. Hava güzel. Her salı 19:00 spor"); await wait(1300); const text = p.sent.filter((x) => x.startsWith("noteTasks:")).pop().slice(10); eq(text, p.q("#nb").value, "not modele sorulur");
  const items = [{ title: "Raporu teslim et", day: "2027-01-01" }, { title: "Spor", day: "2027-01-05", time: "19:00", repeat: "weekly" }];
  p.ev("noteTasks", { text: "eski metin", items }); ok(!p.q('[data-a="found"]'), "eski cevap yok sayılır"); p.ev("noteTasks", { text, items }); ok(p.q("#found").textContent.includes("2 görev bulundu"), "tek satır");
  p.tap('[data-a="found"]'); ok(p.q("#overlay").textContent.includes("Her salı, 19:00"), "tarih anlaşılır"); p.tap('[data-a="foundPick"]', 0); ok(p.q('[data-a="foundSave"]').textContent.includes("1 görevi ekle"), "sayı değişir"); p.tap('[data-a="foundSave"]');
  const s = p.state(); eq(s.tasks.map((t) => [t.title, t.day, t.time, t.repeat]), [["Spor", "2027-01-05", "19:00", "weekly"]], "yalnız seçilen eklendi"); eq(p.q("#nb").value, text, "not değişmedi"); ok(p.q("#found").textContent.includes("1 görev bulundu"), "kalan durur");
  p.act("saveNote"); p.act("editNote", p.state().notes[0].id); p.ev("noteTasks", { text, items }); ok(p.q("#found").textContent.includes("1 görev bulundu"), "eklenen yeniden önerilmez"); eq(p.errors, [], "hata yok");
}
/* PDF: ekleme, sayfa çevirme, üstüne yazma, paylaşma. Sayfa resmi jsdom'da yüklenmediği için yüklenmiş gibi bildirilir. */
async function pdfs() {
  call("reset"); const p = app(["pdf"]), F = () => p.state().notes[0].files[0], load = (w = 990, h = 1400) => p.js(`(()=>{const i=pad.pdf.wait;Object.defineProperty(i,"naturalWidth",{value:${w}});Object.defineProperty(i,"naturalHeight",{value:${h}});i.onload();})()`);
  p.act("newNote"); p.type("#nt", "Veri yapıları"); p.tap('[data-a="add"]'); p.tap('[data-a="addPdf"]'); eq(p.sent.pop(), "pdf:0", "seçici istenir"); p.ev("media", { files: [JSON.parse(call("pdf", "0"))], failed: 0 }); ok(p.q(".sound").textContent.includes("3 sayfa") && p.q(".sound").textContent.includes("Ders <4>"), "satırda ad ve sayfa");
  p.tap('.pdf-thumb'); ok(p.q(".pdf-no").textContent === "1 / 3" && p.q(".ed-name").textContent === "Ders <4>", "açıldı"); ok(p.js("pad.pdf.wait.src").endsWith(".p0"), "ilk sayfa istenir"); p.tap('[data-a="padSize"]'); line(p, [[50, 50], [200, 50]]); eq(p.js("pad.strokes.length"), 0, "sayfa gelmeden çizilmez");
  load(); eq(p.js("[pad.w,pad.h]"), [990, 1400], "A4 kutusu"); line(p, [[50, 50], [200, 50]]); p.tap('[data-a="padMark"]'); line(p, [[50, 90], [200, 90]]); eq(p.js("pad.strokes.length"), 2, "çizildi");
  p.tap('[data-a="padPage"]', 1); eq(p.q(".pdf-no").textContent, "2 / 3", "sonraki sayfa"); eq(p.js("pad.strokes.length"), 0, "sayfanın kendi çizgileri"); load(1600, 900); eq(p.js("[pad.w,pad.h]"), [1000, 562.5], "yatay slayt"); line(p, [[500, 700], [400, 690]]); ok(p.js("pad.strokes[0].p.every(Number.isInteger)"), "noktalar tam sayı");
  const finger = (type, x, y) => { const e = new p.w.MouseEvent("pointer" + type, { bubbles: true, cancelable: true, clientX: x, clientY: y, buttons: 1 }); Object.defineProperty(e, "pointerId", { value: 5 }); Object.defineProperty(e, "pointerType", { value: "touch" }); p.q("#pad").dispatchEvent(e); }, swipe = (a, b) => { finger("down", a, 300); finger("move", b, 300); finger("up", b, 305); };
  p.tap('[data-a="padHand"]'); swipe(400, 100); eq(p.q(".pdf-no").textContent, "3 / 3", "kaydırınca sonraki"); load(); swipe(400, 100); eq(p.q(".pdf-no").textContent, "3 / 3", "son sayfada kalır"); swipe(100, 400); load(); swipe(100, 400); load(); eq([p.q(".pdf-no").textContent, p.js("pad.strokes.length")], ["1 / 3", 2], "geri dönünce çizgiler yerinde");
  p.js("setView(2,0,0)"); finger("down", 300, 300); finger("move", 200, 300); finger("up", 200, 300); ok(p.js("pad.view.x") > 90 && p.q(".pdf-no").textContent === "1 / 3", "büyükken kaydırır, sayfa çevirmez"); eq(p.js("pad.strokes.length"), 2, "el çizmez");
  p.tap('[data-a="padShare"]'); { const s = JSON.parse(p.sent.pop().slice(9)); eq(Object.keys(s.ink), ["0", "1"], "paylaşmaya çizimler gider"); } p.w.kBack(); ok(p.q("#overlay").textContent.includes("Çizimden çıkılsın mı"), "çıkarken sorar"); p.tap('[data-a="cancelConfirm"]'); p.tap('[data-a="padSave"]'); ok(p.q(".sound").textContent.includes("2 sayfada çizim"), "satırda çizimli sayfa"); p.tap('[data-a="saveNote"]');
  eq([Object.keys(F().ink), F().ink["0"].h.length, F().ink["0"].s.length], [["0", "1"], 1, 1], "kaydedildi"); ok(p.q(".badges"), "listede işaret"); p.act("editNote", p.state().notes[0].id); p.tap(".pdf-thumb"); load(); eq(p.js("pad.strokes.length"), 2, "yeniden açılınca yerinde"); p.w.kBack(); ok(p.q("#nt"), "değişiklik yoksa sormaz");
  p.tap(".pdf-thumb"); p.js("pad.pdf.wait.onerror()"); ok(p.toast().includes("Sayfa açılamadı"), "açılmayan sayfa söylenir"); p.w.kBack(); p.tap('[data-a="dropPdf"]'); ok(p.q("#overlay").textContent.includes("Üstüne yazdıkların"), "çizimli PDF'yi kaldırmadan sorar"); p.tap('[data-a="accept"]'); ok(!p.q(".pdf-thumb"), "kaldırıldı"); eq(p.errors, [], "hata yok");
}
/* Kendini sına: kart yazma, tur, asistanın önerdiği kartlar. */
async function cards() {
  call("reset"); call("askSet", "on"); call("askModel", "yok"); let p = app(); p.w.pack = { state: "olmaz", why: "" }; const C = () => p.state().notes[0].cards || [];
  p.act("newNote"); p.type("#nt", "Biyoloji"); p.type("#nb", "Mitokondri oksijenli solunumla ATP üretir. İnsanda 46 kromozom vardır."); p.tap('[data-a="cards"]'); ok(p.q("#overlay").textContent.includes("Not kaydedilsin mi"), "önce kaydeder"); p.tap('[data-a="accept"]');
  ok(p.q("#overlay").textContent.includes("Henüz kart yok") && !p.q('[data-a="cardsAsk"]'), "asistansız telefonda yalnız elle"); const stamp = p.state().notes[0].updated;
  const add = (q, a) => { p.tap('[data-a="cardsNew"]'); p.q("#cq").value = q; p.q("#ca").value = a; p.tap('[data-a="cardsSave"]'); };
  p.tap('[data-a="cardsNew"]'); p.tap('[data-a="cardsSave"]'); ok(p.toast().includes("Soruyu ve cevabı yaz"), "boş kart kaydolmaz"); p.w.kBack(); add("İnsanda kaç kromozom var?", "46"); add("<b>ATP</b> nerede üretilir?", "Mitokondri"); eq(C().map((c) => [c.a, c.n, c.d]), [["46", 0, ""], ["Mitokondri", 0, ""]], "iki kart"); eq(p.state().notes[0].updated, stamp, "not değişmiş sayılmaz"); ok(!p.q("#overlay b"), "soru düz yazıdır");
  p.w.kBack(); ok(p.q("#nt"), "nota döner"); ok(p.q('[data-a="cards"]').textContent.includes("2 kart"), "satırda sayı"); p.type("#nb", "Yeni yazı"); p.tap('[data-a="saveNote"]'); eq(C().length, 2, "not kaydedilince kartlar durur"); ok(!p.q('[data-a="cardsToday"]'), "hiç çalışılmamış kart masada çıkmaz");
  p.act("editNote", p.state().notes[0].id); p.tap('[data-a="cards"]'); ok(p.q('[data-a="cardsStart"]').textContent.includes("2 kart"), "başla"); p.tap('[data-a="cardsStart"]'); ok(!p.q(".quiz-a"), "cevap gizli"); p.tap('[data-a="cardsShow"]'); const first = p.q(".quiz-q").textContent; p.tap('[data-a="cardsMiss"]');
  ok(p.q(".quiz-q").textContent !== first, "öteki kart"); p.tap('[data-a="cardsShow"]'); p.tap('[data-a="cardsKnow"]'); eq(p.q(".quiz-q").textContent, first, "bilinmeyen yeniden sorulur"); p.tap('[data-a="cardsShow"]'); p.tap('[data-a="cardsKnow"]'); ok(p.q("#overlay").textContent.includes("2 karttan 1 tanesini"), "sonuç");
  eq(C().map((c) => [c.q === first ? "bilinmeyen" : "bilinen", c.n, c.d]).sort(), [["bilinen", 1, iso(1)], ["bilinmeyen", 0, iso(1)]], "sıradaki günler"); p.tap('[data-a="cardsEnd"]'); p.tap('[data-a="cards"]'); ok(p.q("#overlay").textContent.includes("Bugünlük kart kalmadı"), "bugün bitti");
  // günü gelen kart masada
  const n0 = p.state().notes[0]; call("cards", JSON.stringify({ scope: p.state().scope, id: n0.id, cards: n0.cards.map((c) => ({ ...c, d: iso(-1), n: 6 })) })); p.w.kBack(); p.w.kBack(); p.ev("refresh", ""); ok(p.q('[data-a="cardsToday"]').textContent.includes("Bugün 2 kart"), "masada satır"); p.tap('[data-a="cardsToday"]'); p.tap('[data-a="cardsShow"]'); p.tap('[data-a="cardsKnow"]'); ok(C().some((c) => c.d === iso(60)), "en çok 60 gün"); p.w.kBack(); ok(p.q("#overlay").hidden && p.q('[data-a="cardsToday"]').textContent.includes("Bugün 1 kart"), "yarıda bırakılan tur kaydedildi");
  p.act("editNote", n0.id); p.tap('[data-a="cards"]'); p.tap('[data-a="cardsEdit"]'); p.q("#ca").value = "46 tane"; p.tap('[data-a="cardsSave"]'); eq(C()[0].a, "46 tane", "düzeltildi"); p.tap('[data-a="cardsEdit"]', 1); p.tap('[data-a="cardsDrop"]'); eq(C().length, 1, "silindi"); p.w.kBack(); p.w.kBack();
  // asistan
  call("note", JSON.stringify({ scope: p.state().scope, title: "Fizik", body: "Ses havada 340 m/s hızla yayılır.\nIşık hızı 300000 km/s'dir.\nSes boşlukta yayılmaz." })); const card = (alinti, soru, cevap) => ({ alinti, soru, cevap });
  call("askModel", JSON.stringify({ kart: JSON.stringify({ kartlar: [card("Ses havada 340 m/s hızla yayılır", "Ses havada hangi hızla yayılır?", "340 m/s"), card("Işık hızı 300000 km/s", "Işığın hızı nedir?", "300000 km/s"), card("Ses suda 1500 m/s", "Ses suda hangi hızla yayılır?", "1500 m/s"), card("Ses havada 340 m/s", "Ses 340 m/s hızla nerede yayılır?", "havada 340 m/s")] }) }));
  p = app(); const fid = p.state().notes.find((x) => x.title === "Fizik").id, F = () => p.state().notes.find((x) => x.id === fid).cards || [], go = () => { p.tap('[data-a="cardsAsk"]'); ok(p.q(".ask-wait"), "bekler"); p.ev("ask", call("ask", p.w.asked)); };
  p.act("editNote", fid); p.tap('[data-a="cards"]'); go(); eq(p.all('[data-a="cardsPick"]').length, 3, "notta geçmeyen kart gösterilmez"); eq(F().length, 0, "eklenmeden saklanmaz"); p.tap('[data-a="cardsPick"]', 2); p.tap('[data-a="cardsFix"]', 1); p.q("#ca").value = "Saniyede 300000 km"; p.tap('[data-a="cardsSave"]'); p.tap('[data-a="cardsAdd"]'); eq(F().map((c) => c.a), ["340 m/s", "Saniyede 300000 km"], "seçilen ve düzeltilen eklendi");
  go(); ok(!p.all('[data-a="cardsPick"]').some((b) => b.textContent.includes("Işığın hızı")), "var olan kart yinelenmez"); ok(!JSON.parse(call("askSeen")).pop().includes("340 m/s"), "kartı olan satır yeniden gitmez"); p.w.kBack(); call("askModel", JSON.stringify({ kart: '{"kartlar":[]}' })); go(); ok(p.q(".errorbox").textContent.includes("yeni bir bilgi"), "kart yoksa söyler");
  call("askModel", JSON.stringify({ kart: "bozuk" })); go(); ok(p.q(".errorbox").textContent.includes("Güvenilir kart"), "bozuk cevap"); p.tap('[data-a="cardsAsk"]'); p.w.kBack(); p.ev("ask", { id: JSON.parse(p.w.asked).id, state: "cevap", cards: [] }); ok(!p.q(".ask-wait"), "vazgeçilen istek yok sayılır");
  p.w.pack = { state: "yok", name: "D", site: "S", size: 1e9 }; p.tap('[data-a="cardsAsk"]'); ok(p.q("#overlay").textContent.includes("Asistanı indir"), "inmemişse indirme"); p.w.kBack(); ok(p.q('[data-a="cardsNew"]'), "kartlara döner"); p.w.kBack(); p.w.kBack();
  call("google"); eq(p.state().notes.length >= 0, true); call("unlock"); p.ev("unlocked", ""); p.act("newHidden"); ok(!p.q('[data-a="cards"]'), "kasada yok"); p.w.kBack(); call("lock"); call("askModel", "yok"); eq(p.errors, [], "hata yok");
}
/* Asistan: sahte modelle, gerçek arama ve denetim koduyla; indirme durumları da burada denenir. */
async function assistant() {
  call("reset"); call("askSet", "on"); call("askModel", "yok"); let p = app(["voice"]); const answer = () => p.ev("ask", call("ask", p.w.asked)), steps = () => JSON.parse(call("askSteps"));
  const sc = JSON.parse(call("state")).scope, note = (title, body) => call("note", JSON.stringify({ scope: sc, title, body, tag: "Okul" })), D = iso(3);
  note("Final programı", "Fizik finali 18 Ocak 10:00, B Blok 204."); note("Ev wifi", "Ağ adı Cinar, şifre: limon-4821"); note("Uzun not", "yarın nermin hanıma aidatı sor bide kapı zili bozuk"); call("task", JSON.stringify({ scope: sc, title: "Bisikleti tamir et", day: iso(1), priority: 1 }));
  const reply = (cevap, metin, key = "K1") => JSON.stringify({ durum: "cevap", cevap, kaynaklar: [key], alinti: [{ kaynak: key, metin }] });
  const model = (o) => call("askModel", JSON.stringify({ sor: reply("18 Ocak saat 10:00, B Blok 204.", "Fizik finali 18 Ocak 10:00"), ...o }));
  // model inmeden: kayıtlar bulunur, indirme önerilir
  const none = { state: "yok", name: "Deneme", site: "Site", size: 1281000000, metered: false, error: "" }; p.w.pack = none; p.w.kEvent("refresh", ""); p.act("ask"); ok(p.q("#askPack").textContent.includes("1,3 GB"), "boyut yazar");
  p.type("#askText", "Fizik finali ne zaman?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q("#overlay").textContent.includes("Bunları buldum") && !p.q(".ask-answer"), "modelsiz liste"); ok(p.q(".ask-source").textContent.includes("18 Ocak 10:00"), "ilgili satır görünür"); ok(p.q('[data-a="askGet"]'), "listenin altında indirme önerisi");
  p.tap('[data-a="askGet"]'); ok(p.q("#overlay").textContent.includes("hiçbir yere göndermez") && p.q("#overlay").textContent.includes("Site sitesinden"), "ne indiği yazar"); ok(!p.q('[data-a="askGetAny"]'), "Wi-Fi'deyken tek düğme"); p.w.kBack(); ok(p.q(".ask-source"), "vazgeçince sonuç durur");
  p.w.pack = { ...none, metered: true }; p.tap('[data-a="askGet"]'); ok(p.q('[data-a="askGetAny"]') && p.q('[data-a="askGetWifi"]'), "mobil veride iki seçenek"); p.tap('[data-a="askGetWifi"]'); eq(p.sent.pop(), "pack:wifi", "indirme istenir");
  p.w.pack = { ...none, state: "bekliyor", done: 0 }; p.ev("askState", ""); ok(p.q("#askPack").textContent.includes("Wi-Fi bekleniyor"), "bekliyor"); p.tap('[data-a="askGetAny"]'); eq(p.sent.pop(), "pack:any", "mobil veriyle");
  p.type("#askText", "yarım soru"); p.w.pack = { ...none, state: "iniyor", done: 640500000 }; await wait(1100); ok(p.q("#askPack").textContent.includes("%50"), "yüzde kendiliğinden yenilenir: " + p.q("#askPack").textContent); eq(p.q("#askText").value, "yarım soru", "yenilenirken yazılan silinmez"); p.tap('[data-a="askStop"]'); eq(p.sent.pop(), "pack:stop", "durdurma");
  p.w.pack = { ...none, state: "denetleniyor" }; await wait(1100); ok(p.q("#askPack").textContent.includes("denetleniyor"), "denetleniyor"); p.w.pack = { ...none, state: "hazir" }; await wait(1100); ok(p.toast().includes("Asistan hazır") && !p.q("#askPack").textContent, "hazır olunca haber verir");
  p.w.pack = { ...none, error: "Telefonda yer yok." }; p.ev("askState", ""); ok(p.q(".ask-error").textContent.includes("yer yok"), "hata yazılır"); p.w.kBack();
  p.w.pack = { ...none, state: "olmaz", why: "En az 6 GB gerekiyor." }; p.act("ask"); ok(p.q("#askPack").textContent.includes("6 GB") && !p.q('[data-a="askGet"]'), "çalıştıramayan telefonda indirme önerilmez"); p.w.kBack(); p.act("editNote", p.state().notes[0].id); ok(!p.q('[data-a="askNote"]'), "çalıştıramayan telefonda not içinde satır yok"); p.w.kBack();
  p.w.pack = none; p.act("editNote", p.state().notes[0].id); p.tap('[data-a="askNote"]'); p.tap('[data-a="askKind"]', 0); ok(p.q("#overlay").textContent.includes("Asistanı indir"), "özet için önce indirme"); p.w.kBack(); p.w.kBack(); p.w.kBack();
  // model varken
  model({}); p = app(["voice"]); eq(p.all('[data-a="ask"]').length, 1, "masada tek giriş"); p.tap('[data-a="ask"]'); eq(p.all('[data-a="askReady"]').length, 3, "üç hazır soru");
  p.tap('[data-a="askSend"]'); ok(p.toast().includes("Sorunu yaz"), "boş soru gitmez"); p.type("#askText", "Fizik finali ne zaman?"); p.tap('[data-a="askSend"]'); ok(p.q(".ask-wait") && p.q('[data-a="askSend"]').disabled, "bekleme"); answer();
  const st = steps(); eq(st[0].state, "ara", "önce bulunanlar"); eq(st[0].near[0].title, "Final programı", "bulunan kayıt");
  p.type("#askText", "Fizik finali ne zaman?"); p.tap('[data-a="askSend"]'); p.ev("ask", { ...st[0], id: JSON.parse(p.w.asked).id }); ok(p.q(".ask-wait") && p.q(".ask-source"), "beklerken kayıtlar görünür"); p.type("#askText", "sıradaki"); p.ev("ask", { ...st[0], percent: 40, id: JSON.parse(p.w.asked).id }); ok(p.q("#askStep").textContent.includes("%40") && p.q("#askText").value === "sıradaki", "yüzde yazılanı silmez"); p.ev("ask", { ...st[0], percent: 100, id: JSON.parse(p.w.asked).id }); ok(p.q("#askStep").textContent.includes("yazıyorum"), "yazıyor"); p.ev("ask", { ...st[0], percent: 101, id: JSON.parse(p.w.asked).id }); ok(p.q("#askStep").textContent.includes("kontrol"), "kontrol ediyor"); p.type("#askText", ""); answer();
  ok(p.q(".ask-answer").textContent.includes("18 Ocak saat 10:00"), "cevap"); eq(p.all(".ask-source").length, 1, "kaynak kartı"); ok(p.q(".ask-asked").textContent.includes("Fizik"), "soru görünür");
  p.tap(".ask-source"); eq(p.q("#nt").value, "Final programı", "kaynak not açılır"); p.w.kBack(); ok(p.q(".ask-answer"), "geri dönünce cevap durur");
  p.ev("ask", { id: 9999, state: "cevap", text: "eski", sources: [] }); ok(!p.q(".ask-answer").textContent.includes("eski"), "eski cevap yok sayılır");
  model({ sor: reply("Şifren limon-4821", "şifre: limon-4821") }); p.type("#askText", "wifi şifresi ne"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("limon-4821"), "şifre sorusu"); ok(call("askSeen").includes("onceki"), "önceki soru bağlam olarak okunur");
  model({ sor: '{"durum":"yok"}' }); p.type("#askText", "Fizik kaç kredi?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("Notlarında bulamadım"), "bulamadım"); ok(p.q("#overlay").textContent.includes("En yakın kayıtlar"), "yakın kayıtlar");
  model({ sor: reply("Fizik finali 14:30", "Fizik finali 14:30") }); p.type("#askText", "Fizik finali kaçta?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("Emin olduğum") && p.q(".ask-source"), "denetimden geçmeyen cevap yerine kayıtlar");
  model({ down: true }); p.type("#askText", "Fizik finali?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("boş bellek"), "bellek yetmeyince"); ok(p.q(".ask-source"), "yine kayıtlar gösterilir");
  model({ sor: reply("<img src=x onerror=alert(1)> 18 Ocak", "18 Ocak") }); p.type("#askText", "Fizik finali?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("<img") && !p.q(".ask-answer img"), "cevap düz yazıdır");
  p.type("#askText", "Yarın ne var?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("Yarın için 1 görev ve 1 not buldum") && p.q(".ask-source").textContent.includes("Bisikleti tamir et"), "gün listesi");
  p.ev("voice", { text: "yarın ne var" }); eq(p.q("#askText").value, "yarın ne var", "konuşarak sorma"); p.w.kBack(); ok(p.q("#overlay").hidden, "kapanır");
  // not içinden
  const id = p.state().notes.find((n) => n.title === "Uzun not").id, tidy = "Yarın Nermin Hanım'a aidatı sor.\nBir de kapı zili bozuk.";
  model({ duzelt: JSON.stringify({ metin: tidy }), ozet: JSON.stringify({ maddeler: ["Aidat sorulacak", "Zil bozuk"] }), plan: JSON.stringify({ gorevler: [{ baslik: "Aidatı sor", zaman: "yarın", saat: "" }, { baslik: "Zili söyle", zaman: "", saat: "" }] }) });
  p.act("editNote", id); eq(p.all('[data-a="askNote"]').length, 1, "notta tek satır"); p.type("#nb", "yarın nermin hanıma aidatı sor bide kapı zili bozuk "); p.tap('[data-a="askNote"]'); ok(p.q("#overlay").textContent.includes("Not kaydedilsin mi"), "kaydetmeden önce sorar"); p.tap('[data-a="accept"]'); eq(p.all('[data-a="askKind"]').length, 3, "üç iş");
  const body = () => p.state().notes.find((n) => n.id === id).body, before = body(); p.tap('[data-a="askKind"]', 1); answer(); eq(body(), before, "düğmesiz değişmez"); p.tap('[data-a="askReplace"]'); eq(body(), tidy, "yerine kondu"); p.tap('[data-a="askUndo"]'); eq(body(), before, "geri alındı");
  p.tap('[data-a="askKind"]', 2); answer(); eq(p.state().tasks.length, 1, "görev kendiliğinden eklenmez"); p.tap('[data-a="askPick"]', 1); p.tap('[data-a="askTasks"]'); eq(p.state().tasks.map((t) => t.title), ["Bisikleti tamir et", "Aidatı sor"], "yalnız seçilen eklenir");
  p.act("editNote", id); p.tap('[data-a="askNote"]'); p.tap('[data-a="askKind"]', 0); answer(); eq(p.all(".ask-answer li").length, 2, "özet"); p.tap('[data-a="askNew"]'); ok(p.state().notes.some((n) => n.title === "Uzun not (özet)"), "özet yeni not");
  // kasa
  call("unlock"); p.ev("unlocked", ""); p.act("newHidden"); ok(!p.q('[data-a="askNote"]'), "gizli notta yok"); p.w.kBack(); model({}); p.act("ask"); p.type("#askText", "Fizik finali?"); p.tap('[data-a="askSend"]'); answer(); ok(p.q(".ask-answer").textContent.includes("Kasa açıkken"), "kasa açıkken çalışmaz"); eq(call("askSeen"), "[]", "kasa açıkken istek yok"); call("lock");
  call("askSet", "off"); p = app([]); ok(!p.q('[data-a="ask"]'), "kapatınca kaybolur"); p.act("account"); ok(p.q('[data-a="askSwitch"]'), "ayardan açılır"); p.tap('[data-a="askSwitch"]'); eq(p.sent.pop(), "ask:on"); ok(call("ask", JSON.stringify({ id: 1, kind: "sor", question: "Fizik finali" })).includes("Asistan kapalı"), "kapalıyken çalışmaz"); call("askSet", "on"); p = app([]); p.act("legal"); p.tap('[data-a="askLicense"]'); ok(p.q("#overlay").textContent.includes("Permission is hereby granted"), "lisans metni"); p.w.kBack(); ok(p.q("#overlay").textContent.includes("Gizlilik ve veri silme"), "lisanstan geri"); p.act("account"); p.tap('[data-a="askDelete"]'); ok(p.q("#overlay").textContent.includes("Notların silinmez"), "silmeden sorar"); p.tap('[data-a="accept"]'); eq(p.sent.pop(), "pack:delete", "silme"); eq(p.errors, [], "hata yok");
  call("askModel", "yok");
}
async function plans() {
  call("reset"); let p = app(["voice", "listen"]);
  // onaylı: dinle, önizle, düzelt, kaydet
  p.tap('[data-a="plan"]'); eq(p.sent.pop(), "planListen", "dinleme istenir"); p.ev("plan", { state: "on" }); ok(p.q("#overlay").textContent.includes("Dinliyorum"), "dinliyor");
  p.ev("plan", { state: "live", text: "yarın 19'da" }); eq(p.q("#planLive").textContent, "yarın 19'da", "duyulan görünür"); p.tap('[data-a="planStop"]'); eq(p.sent.pop(), "planStop");
  p.ev("plan", { state: "done", text: "yarın 19'da toplantım var faturayı yatırmam lazım kapının şifresi 4821 bunu not et" }); eq(p.all(".plan-item").length, 3, "üç kayıt"); eq(p.state().tasks.length, 0, "onaysız kaydedilmez");
  ok(p.q('[data-a="planSave"]').textContent.includes("2 görev ve 1 not kaydet"), "düğme sayısı: " + p.q('[data-a="planSave"]').textContent);
  p.tap('[data-a="planPick"]', 1); p.tap('button.ib[data-a="planEdit"]', 0); p.q("#pt").value = "Takım toplantısı"; p.q("#pm").value = "20:00"; p.tap('[data-a="planEditDone"]'); ok(p.q("#planBody").textContent.includes("20:00"), "düzeltme görünür");
  p.tap('[data-a="planTalk"]'); p.ev("plan", { state: "on" }); p.w.kBack(); eq(p.sent.pop(), "planCancel", "geri dinlemeyi keser"); eq(p.all(".plan-item").length, 3, "liste durur");
  p.tap('[data-a="planSave"]'); let s = p.state(); eq(s.tasks.map((t) => [t.title, t.day, t.time]), [["Takım toplantısı", iso(1), "20:00"]], "seçilen görev"); eq(s.notes.map((x) => x.body), ["Kapının şifresi 4821"], "not"); ok(p.q("#overlay").textContent.includes("1 görev ve 1 not kaydedildi"), "sonuç");
  p.tap('[data-a="planUndo"]'); s = p.state(); eq([s.tasks.length, s.notes.length, s.trash.length], [0, 0, 2], "geri alındı"); eq(p.all(".plan-item").length, 2, "liste geri geldi"); p.w.kBack(); ok(p.q("#overlay").textContent.includes("Plan kaydedilmesin mi"), "çıkarken sorar"); p.tap('[data-a="cancelConfirm"]'); eq(p.all(".plan-item").length, 2); p.w.kBack(); p.tap('[data-a="accept"]'); eq(p.q("#overlay").hidden, true, "kapandı");
  // onaysız, kutucuktan
  p.act("account"); p.tap('[data-a="planAuto"]'); ok(p.w.planAutoOn, "ayardan açılır"); p.w.kBack();
  p.ev("route", { action: "plan", id: "dinle" }); eq(p.sent.pop(), "planListen", "kutucuk dinler"); p.ev("plan", { state: "on" }); p.ev("plan", { state: "done", text: "yarın 9'da dersim var saat 11'de noter" }); eq(p.state().tasks.map((t) => [t.title, t.time]), [["Ders", "09:00"], ["Noter", "11:00"]], "doğrudan kaydedilir"); ok(p.q('[data-a="planUndo"]'), "geri al düğmesi");
  p.ev("route", { action: "plan", id: "dinle" }); eq(p.sent.pop(), "planListen", "ikinci plan"); p.ev("plan", { state: "on" }); p.ev("plan", { state: "left", text: "yarın spor" }); eq(p.state().tasks.length, 2, "uygulamadan çıkınca kaydetmez, sorar"); p.tap('[data-a="planSave"]'); p.tap('[data-a="close"]');
  // başka uygulamanın açtığı ekran dinlemez
  p.sent.length = 0; p.ev("route", { action: "plan", id: "" }); eq(p.sent, [], "kendiliğinden dinlemez"); ok(p.q("#pw"), "yazma alanı"); p.type("#pw", "ayın 23'üne şunları halletmem lazım poster basılacak bilet alınacak"); p.w.planAutoOn = false; p.tap('[data-a="planWrite"]'); eq(p.all(".plan-item").length, 2, "yazıdan liste");
  p.tap('[data-a="planText"]'); p.type("#pw", "<img src=x onerror=alert(1)> al"); p.tap('[data-a="planWrite"]'); ok(!p.q("#planBody img"), "metin kaçırılır");
  // hatalar
  p = app(["listen"]); p.tap('[data-a="plan"]'); p.ev("plan", { state: "error", text: "Mikrofon izni verilmedi." }); ok(p.q("#planBody").textContent.includes("izni verilmedi") && p.q("#pw"), "izin yoksa yazılır"); p.ev("plan", { state: "quiet", text: "" });
  p = app([]); p.act("plan"); ok(p.q("#pw") && !p.q('[data-a="planTalk"]'), "konuşma yoksa yalnız yazı");
  p = app(["voice"]); p.act("plan"); eq(p.sent.pop(), "voice", "telefonun konuşma penceresi"); p.ev("voice", { text: "yarın 10'da dişçi" }); eq(p.all(".plan-item").length, 1, "pencereden gelen söz"); eq(p.errors, [], "hata yok");
}
// Aynı ekranlar İngilizce: her ekranda Türkçe yazı kalmamalı, saat ve gün İngilizce biçimde olmalı.
async function inEnglish() {
  english = true; call("reset"); const p = app(), D = JSON.parse(fs.readFileSync(A + "dil/en.json", "utf8")), turkish = new Set(Object.entries(D).filter(([k, v]) => k !== v && /^\p{L}/u.test(k) && k.length > 3).map(([k]) => k));
  const left = new Set(), clean = (where) => {
    const walk = p.w.document.createTreeWalker(p.w.document.body, 5), seen = [];
    while (walk.nextNode()) { const e = walk.currentNode; if (e.nodeType === 3) seen.push(e.textContent); else for (const k of ["aria-label", "placeholder", "title"]) if (e.getAttribute(k)) seen.push(e.getAttribute(k)); }
    for (const t of seen.map((x) => x.trim()).filter(Boolean)) { n++; if ((/[çğışöüÇĞİŞÖÜ]/.test(t) && !/Türkçe/.test(t)) || turkish.has(t)) left.add(`${where}: ${t}`); }
  };
  eq(p.w.document.documentElement.lang, "en", "sayfa dili"); clean("masa");
  p.act("newTask"); clean("yeni görev"); p.type("#tt", "Water the plants"); p.tap('[data-a="repeatOpen"]'); p.date("2027-01-05"); clean("tekrar");
  p.tap('[data-a="repeat"][data-id="weekly"]'); ok(p.q("#repeatRow").textContent.includes("Every Tuesday"), "gün adı: " + p.q("#repeatRow").textContent); p.tap('[data-a="repeat"][data-id="monthly"]'); ok(/5th/.test(p.q("#repeatRow").textContent), "ayın günü: " + p.q("#repeatRow").textContent); p.type("#tm", "19:00"); p.q("#tm").dispatchEvent(new p.w.Event("change", { bubbles: true })); p.tap('[data-a="saveTask"]');
  p.act("newTask"); p.type("#tt", "Call Sam"); p.date(iso(1)); p.type("#tm", "19:00"); p.q("#tm").dispatchEvent(new p.w.Event("change", { bubbles: true })); p.tap('[data-a="saveTask"]'); ok(p.q("#main").textContent.includes("7:00 PM"), "12 saatlik saat"); clean("görevler");
  const t = p.state().tasks.find((x) => x.title === "Call Sam"); p.act("toggle", t.id); clean("tamamlandı"); p.act("toggle", t.id); p.act("editTask", t.id); clean("görev düzenleme"); p.act("close"); 
  p.act("newNote"); clean("yeni not"); p.act("more"); clean("seçenekler"); p.act("add"); clean("ekle"); p.act("close"); if (!p.q("#nb")) p.act("newNote"); p.type("#nb", "First line\nSecond"); p.tap('[data-a="saveNote"]'); eq(p.state().notes[0].tag, "Genel", "etiket her dilde aynı saklanır"); clean("not kaydedildi");
  for (const b of p.all('#nav [data-a="go"]').map((e) => e.dataset.id)) { p.tap(`#nav [data-a="go"][data-id="${b}"]`); clean("sekme " + b); }
  for (const a of ["account", "legal", "trash", "ask", "plan", "search"]) { p.act(a); clean(a); p.act("close"); }
  p.act("newTask"); p.type("#tt", "every Tuesday 7 pm gym"); p.ev("suggest", { id: p.js("typeof smartId === 'undefined' ? 0 : smartId"), day: "2027-01-05", time: "19:00", rest: "Gym", repeat: "weekly", tag: "Kişisel", tagSure: 1, priority: 2, prioritySure: 1 }); clean("öneri");
  eq([...left], [], "Türkçe kalan yazılar"); eq(p.errors, [], "hata yok"); english = false;
}
// Google hesabı yaş ya da ülke nedeniyle kapalıysa düğme ve ekip kapısı görünmez, nedeni yazar.
async function gate() {
  call("reset"); const p = app(); ok(p.q(".team-door"), "ekip kapısı"); p.act("account"); ok(p.q(".google-btn"), "google düğmesi"); p.act("close");
  p.js('data.gate = "Hesap <kapalı>"; render()'); ok(!p.q(".team-door"), "kapalıyken ekip kapısı yok"); p.js("account()"); ok(!p.q(".google-btn") && p.q('[data-a="device"]'), "yalnız cihaz kilidi"); ok(p.w.document.body.textContent.includes("Hesap <kapalı>"), "nedeni yazıyor"); eq(p.errors, [], "hata yok");
}
(async () => { for (const t of [gate, cards, pdfs, plans, tasks, trash, media, noteTasks, idle, stash, assistant, inEnglish]) await t(); console.log("GEÇTİ: " + n + " arayüz denetimi (tekrar, çöp kutusu, yedek, ekler, çizim, nottan görev, asistan, sesle plan, İngilizce ekranlar)"); process.exit(0); })().catch((e) => { console.error(e); process.exit(1); });
