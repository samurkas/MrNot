"use strict";
/* Sesle plan: dinler, söylenenleri görevlere ve notlara ayırır. Onaylı kaydetmede önce liste gösterilir; onaysızda doğrudan kaydedilir ve tek dokunuşla geri alınır. */
let plan = null;
function planAuto() { try { return !!window.Katman.planAuto(); } catch (e) { return false; } }
const planCount = (list) => {
  const t = list.filter((x) => x.kind === "task").length, n = list.length - t;
  return [t ? t + " görev" : "", n ? n + " not" : ""].filter(Boolean).join(" ve ");
};
function planRow() {
  return '<button class="ask-row plan-row" data-a="plan"><span class="bubble">' + ico("mic", 26) + '</span><span><strong>Sesle planla</strong><small>Anlat, görev ve nota dönüşsün</small></span>' + ico("right", 20) + "</button>";
}
function planSettings() {
  return setting("mic", "Sesle planı onaysız kaydet", planAuto() ? "Açık, söylediklerin doğrudan kaydedilir" : "Kapalı, önce listeyi görürsün", "planAuto", '<i class="switch ' + (planAuto() ? "on" : "") + '"></i>') + setting("widget", "Sesle planla kutucuğu", "Hızlı ayarlardan tek dokunuşla konuş", "planTile");
}
/** listen: kutucuktan ya da düğmeden gelindiyse hemen dinlemeye başlar. */
function openPlan(listen = true) {
  plan = { step: "write", text: "", live: "", items: [], saved: [], edit: -1, error: "" };
  drawPlan();
  if (listen) planListen();
}
function planListen() {
  plan.before = plan.text;
  plan.error = "";
  if (can("listen")) { plan.step = "wait"; drawPlan(); command("planListen"); }
  else if (can("voice")) command("voice");
}
function planParse(text, auto) {
  plan.text = text.trim();
  plan.edit = -1;
  let items = [];
  try { items = JSON.parse(window.Katman.planRead(plan.text)); } catch (e) { items = []; }
  plan.items = items.map((x) => ({ ...x, on: true }));
  if (!plan.items.length) { plan.step = "write"; plan.error = plan.text ? "Bundan bir görev ya da not çıkaramadım. Yazıyı düzeltip yeniden dene." : "Bir şey duyamadım."; drawPlan(); return; }
  plan.step = "review";
  if (auto && planAuto()) planSave();
  else drawPlan();
}
function planSave() {
  const before = new Set(data.tasks.concat(data.notes).map((x) => x.id)), list = plan.items.filter((x) => x.on), saved = [];
  // Saatli görevlerin bildirim izni yalnızca sonuncuda, bir kez sorulur.
  const timed = list.filter((x) => x.kind === "task" && x.day && x.time), last = timed[timed.length - 1];
  for (const x of list) {
    const done = x.kind === "task" ? mutate("task", { id: "", title: x.title, day: x.day || "", time: x.day ? x.time || "" : "", repeat: x.day ? x.repeat || "" : "", priority: 1, quiet: x !== last })
      : mutate("note", { id: "", title: "", body: x.body, tag: "Genel", color: 0, pin: false });
    if (!done) break;
    const id = ((x.kind === "task" ? data.tasks : data.notes).find((y) => !before.has(y.id)) || {}).id;
    before.add(id);
    saved.push({ ...x, id });
    x.on = false;
  }
  if (!saved.length) { drawPlan(); return; }
  plan.saved = plan.saved.concat(saved);
  plan.items = plan.items.filter((x) => !saved.some((y) => y.title === x.title && y.body === x.body && y.day === x.day && y.time === x.time) && x.on);
  plan.step = plan.items.length ? "review" : "saved";
  drawPlan();
}
function planUndo() {
  let n = 0;
  for (const x of plan.saved) if (mutate(x.kind === "task" ? "deleteTask" : "deleteNote", { id: x.id, fromVault: false })) n++;
  plan.items = plan.saved.map((x) => ({ ...x, on: true }));
  plan.saved = [];
  plan.step = "review";
  drawPlan();
  if (n) notify("Geri alındı. Kayıtlar çöp kutusuna taşındı.");
}
const planName = (x) => x.kind === "task" ? x.title : x.body.split("\n")[0].slice(0, 90);
function planItem(x, i) {
  const sub = x.kind === "task" ? esc(when(x) || "Tarih yok") : "Not";
  if (plan.step === "saved") return '<div class="plan-item"><span class="si">' + ico(x.kind === "task" ? "tasks" : "notes", 23) + '</span><span class="txt"><strong>' + esc(planName(x)) + "</strong><small>" + sub + "</small></span></div>";
  if (plan.edit === i) return '<div class="plan-edit"><div class="chips"><button class="pill ' + (x.kind === "task" ? "on" : "") + '" data-a="planKind" data-id="task">Görev</button><button class="pill ' + (x.kind === "note" ? "on" : "") + '" data-a="planKind" data-id="note">Not</button></div>' + (x.kind === "task" ? '<input id="pt" class="field" maxlength="180" aria-label="Görevin adı" value="' + esc(x.title) + '"><div class="plan-when"><input id="pd" class="field" type="date" aria-label="Görev tarihi" value="' + esc(x.day) + '"><input id="pm" class="field" type="time" aria-label="Görev saati" value="' + esc(x.time) + '"></div>' : '<textarea id="pt" class="field" rows="3" aria-label="Not metni">' + esc(x.body) + "</textarea>") + '<button class="outline-cta" data-a="planEditDone">' + ico("check", 20) + "Tamam</button></div>";
  return '<div class="plan-item"><button class="tick ' + (x.on ? "done" : "") + '" data-a="planPick" data-id="' + i + '" aria-pressed="' + !!x.on + '" aria-label="' + esc(planName(x)) + (x.on ? " kaydedilecek" : " kaydedilmeyecek") + '"><span class="box">' + (x.on ? ico("check", 19) : "") + '</span></button><button class="txt" data-a="planEdit" data-id="' + i + '"><strong>' + esc(planName(x)) + "</strong><small>" + sub + "</small></button>" + '<button class="ib" data-a="planEdit" data-id="' + i + '" aria-label="' + esc(planName(x)) + ' kaydını düzelt">' + ico("edit", 22) + "</button></div>";
}
function planBody() {
  const p = plan, speak = can("listen") || can("voice");
  if (p.step === "wait" || p.step === "listen") return '<div class="recording"><span class="rec-dot"></span><strong class="plan-state">' + (p.step === "wait" ? "Hazırlanıyor" : "Dinliyorum") + '</strong><p>Planını sırayla anlat. "Yarın 19\'da toplantım var, ayın 23\'üne raporu bitirmem lazım" gibi.</p></div><div id="planLive" class="ask-answer" aria-live="polite" ' + (p.live ? "" : "hidden") + ">" + esc(p.live) + '</div><div class="stack-buttons"><button class="big-cta green" data-a="planStop">' + ico("check", 20) + 'Bitti</button><button class="outline-cta" data-a="close">Vazgeç</button></div><p class="small-info">Sesini telefonundaki konuşma tanıma hizmeti yazıya çevirir. MrNot sesini kaydetmez.</p>';
  if (p.step === "write") return (p.error ? '<p class="place">' + esc(p.error) + "</p>" : "") + '<textarea id="pw" class="field" rows="5" maxlength="8000" aria-label="Planın" placeholder="Yarın 19\'da toplantım var, akşam spora gideceğim…">' + esc(p.text) + '</textarea><div class="stack-buttons"><button class="big-cta green" data-a="planWrite">' + ico("listPlus", 20) + "Listeye çevir</button>" + (speak ? '<button class="outline-cta" data-a="planTalk">' + ico("mic", 22) + "Konuşarak anlat</button>" : "") + "</div>";
  if (p.step === "saved") return '<p class="place">' + planCount(p.saved) + ' kaydedildi.</p>' + p.saved.map(planItem).join("") + '<div class="stack-buttons"><button class="big-cta green" data-a="close">Tamam</button><button class="outline-cta" data-a="planUndo">' + ico("undo", 22) + "Hepsini geri al</button></div>";
  const on = p.items.filter((x) => x.on);
  return (p.saved.length ? '<p class="place">' + planCount(p.saved) + " kaydedildi, kalanlar aşağıda.</p>" : "") + p.items.map(planItem).join("") + '<div class="stack-buttons"><button class="big-cta green" data-a="planSave" ' + (on.length && p.edit < 0 ? "" : "disabled") + ">" + ico("check", 20) + (on.length ? planCount(on) + " kaydet" : "Kayıt seç") + "</button>" + (speak ? '<button class="outline-cta" data-a="planTalk">' + ico("mic", 22) + "Konuşmaya devam et</button>" : "") + '</div><button class="setting" data-a="planText"><span class="si">' + ico("speak", 23) + '</span><span class="txt"><strong>Duyduğum</strong><small class="plan-said">' + esc(p.text) + "</small></span>" + ico("edit", 20) + "</button>" + setting("check", "Bundan sonra onaysız kaydet", "Bu liste çıkmadan doğrudan kaydeder", "planAuto", '<i class="switch ' + (planAuto() ? "on" : "") + '"></i>');
}
function drawPlan() {
  sheet("plan", "Sesle planla", '<div id="planBody">' + planBody() + "</div>");
}
function planRead2() {                                   // açık düzeltmeyi listeye yazar
  const x = plan.items[plan.edit];
  if (!x || !$("#pt")) return;
  const v = $("#pt").value.trim();
  if (x.kind === "note") { if (v) x.body = v; } else { if (v) x.title = v; x.day = $("#pd").value; x.time = x.day ? $("#pm").value : ""; if (!x.day) x.repeat = ""; }
}
/** Dinleyerek gelen yeni sözler, önceden duyulanların sonuna eklenir. */
function planHeard(text, auto) {
  const all = [plan.before || "", text].filter((x) => x.trim()).join(" ");
  plan.live = "";
  if (!text.trim() && plan.items.length) { plan.step = "review"; drawPlan(); return; }
  planParse(all, auto && !plan.before);
}
function planAct(a, id) {
  switch (a) {
    case "plan": openPlan(); break;
    case "planTalk": if (plan.step === "write" && $("#pw")) plan.text = $("#pw").value; planRead2(); planListen(); break;
    case "planStop": command("planStop"); $(".plan-state").textContent = "Son sözler yazılıyor"; break;
    case "planWrite": planParse($("#pw").value, true); break;
    case "planText": planRead2(); plan.step = "write"; plan.error = ""; drawPlan(); break;
    case "planPick": planRead2(); plan.items[Number(id)].on = !plan.items[Number(id)].on; drawPlan(); break;
    case "planEdit": planRead2(); plan.edit = Number(id); drawPlan(); break;
    case "planEditDone": planRead2(); plan.edit = -1; drawPlan(); break;
    case "planKind": {
      planRead2();
      const x = plan.items[plan.edit];
      if (id === "note" && x.kind === "task") { x.body = x.title; x.kind = "note"; }
      else if (id === "task" && x.kind === "note") { x.title = x.body.replace(/\s+/g, " ").slice(0, 180); x.kind = "task"; x.day = x.day || ""; x.time = x.time || ""; x.repeat = ""; }
      drawPlan();
      break;
    }
    case "planSave": planSave(); break;
    case "planUndo": planUndo(); break;
    case "planAuto": {
      const on = !planAuto();
      try { window.Katman.setPlanAuto(on); } catch (e) { return; }
      if (modal === "account") account();
      else { planRead2(); drawPlan(); }
      break;
    }
    case "planTile": command("planTile"); break;
  }
}
function planClose() {
  if (modal !== "plan") return false;
  if (plan.step === "wait" || plan.step === "listen") {
    command("planCancel");
    if (plan.items.length) { plan.step = "review"; drawPlan(); return true; }
  } else if (plan.step === "review" && plan.items.some((x) => x.on)) {
    planRead2();
    confirmBox("Plan kaydedilmesin mi?", "Çıkarsan anlattıkların kaydedilmez.", () => { plan = null; hide(); render(); }, drawPlan, "Kaydetmeden çık");
    return true;
  } else if (plan.step === "write" && plan.items.length) { plan.step = "review"; drawPlan(); return true; }
  plan = null;
  hide();
  render();
  return true;
}
function planEvent(e, msg) {
  if (e === "voice" && modal === "plan") {
    try { planHeard(String(JSON.parse(msg).text || ""), true); } catch (x) { /* boş sonuç */ }
    return true;
  }
  if (e !== "plan") return false;
  let m = {};
  try { m = JSON.parse(msg); } catch (x) { return true; }
  if (!plan || modal !== "plan") return true;
  if (m.state === "on") { plan.step = "listen"; plan.live = ""; drawPlan(); }
  else if (m.state === "live") {
    plan.live = m.text;
    const box = $("#planLive");
    if (box) { box.hidden = !m.text; box.textContent = m.text; }
  } else if (m.state === "done" || m.state === "left") planHeard(m.text || "", m.state === "done");
  else if (m.state === "quiet") planHeard("", false);
  else if (m.state === "error") { if (plan.items.length) { plan.step = "review"; drawPlan(); notify(m.text); } else { plan.step = "write"; plan.error = m.text + " Planını aşağıya yazabilirsin."; drawPlan(); } }
  return true;
}
