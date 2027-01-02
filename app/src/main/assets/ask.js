"use strict";
/* Asistan ekranı. Tek giriş: masadaki "Defterine sor" satırı; notun içinden açılınca aynı ekran o notla çalışır. Kendiliğinden hiçbir kaydı değiştirmez.
   Cevabı telefona bir kez indirilen model yazar. Model yoksa soruyla ilgili kayıtlar bulunup gösterilir. */
let ask = null, askId = 0;
const askReady = [L("Bu hafta neler var?"), L("Yarın ne yapmam lazım?"), L("Geciken işlerim hangileri?")];
function askOn() { return can("ask"); }
function askRow() {
  return askOn() ? '<button class="ask-row" data-a="ask"><span class="bubble">' + ico("spark", 26) + '</span><span><strong>' + L("Defterine sor") + '</strong><small>' + L("Aradığını notlarından bulur") + '</small></span>' + ico("right", 20) + "</button>" : "";
}
function askNoteRow(n) {
  return askOn() && askPack().state !== "olmaz" && !n.toVault && !n.fromVault ? setting("spark", L("Defterine sor"), L("Özetle, düzelt, görev çıkar"), "askNote") : "";
}
function openAsk(noteId = "") {
  ask = { noteId, wait: false, text: "", res: null, prev: "", prevAnswer: "", asked: "", undo: null };
  drawAsk();
}
// ---------- modelin indirilmesi ----------
function askPack() { try { return JSON.parse(window.Katman.askPack()); } catch (e) { return { state: "olmaz", why: "" }; } }
const askGb = (n) => (Math.round(n / 1e8) / 10).toLocaleString(LOC, { minimumFractionDigits: 1 }) + " GB";
const askBusy = (k) => ["iniyor", "bekliyor", "denetleniyor"].includes(k.state);
function askPackBody(k) {
  if (k.state === "hazir") return "";
  if (k.state === "olmaz") return '<p class="small-info">' + esc(k.why) + " " + L("Sorunla ilgili notlarını yine bulup gösterir.") + "</p>";
  if (!askBusy(k)) return '<div class="ask-pack"><strong>' + L("Cevabı da yazsın") + '</strong><p>' + L("Şu an yalnızca ilgili notlarını bulup gösterir. Asistanı bir kez indirirsen cevabı da yazar, notlarını özetler ve düzeltir.") + '</p>' + (k.error ? '<p class="ask-error">' + esc(k.error) + "</p>" : "") + '<button class="outline-cta" data-a="askGet">' + ico("download", 22) + L("Asistanı indir ({0})", askGb(k.size)) + "</button></div>";
  const p = Math.min(99, Math.floor(100 * (k.done || 0) / k.size));
  return '<div class="ask-pack" role="status"><strong>' + (k.state === "denetleniyor" ? L("İnen dosya denetleniyor") : k.state === "bekliyor" ? L("Wi-Fi bekleniyor") : L("Asistan iniyor, %{0}", p)) + '</strong><div class="ask-bar"><i style="width:' + (k.state === "denetleniyor" ? 100 : p) + '%"></i></div>' + (k.state === "denetleniyor" ? "" : "<p>" + L("{0} / {1}. Uygulamadan çıksan da sürer.", askGb(k.done || 0), askGb(k.size)) + "</p>" + (k.state === "bekliyor" ? '<button class="outline-cta" data-a="askGetAny">' + L("Mobil veriyle indir") + '</button>' : "") + '<button class="textbtn" data-a="askStop">' + L("İndirmeyi durdur") + '</button>') + "</div>";
}
/** İndirme sürerken yalnızca ilgili kutu yenilenir; yazılan soru silinmez. */
let askTimer;
function askWatch() {
  clearTimeout(askTimer);
  const box = $("#askPack");
  if (!box) return;
  const k = askPack(), html = askPackBody(k);
  if (box.innerHTML !== html && box.dataset.html !== html) { box.innerHTML = html; box.dataset.html = html; }
  if (askBusy(k)) askTimer = setTimeout(askWatch, 1000);
  else if (k.state === "hazir" && box.dataset.was === "1") { box.dataset.was = ""; notify(L("Asistan hazır.")); if (modal === "account") account(); }
  if (askBusy(k)) box.dataset.was = "1";
}
function askGetSheet() {
  const k = askPack();
  sheet("askGet", L("Asistanı indir"), '<p class="place">' + L("Asistan bir kez, {0} olarak iner. Sonra telefonunda, internetsiz çalışır.", askGb(k.size)) + '</p><p class="place"><strong>' + L("Asistan notlarını hiçbir yere göndermez.") + '</strong> ' + L("Cevabı telefonunda yazar, gizli kasana hiç bakmaz.") + '</p><p class="place">' + L("Cevabı telefonun hızına göre biraz bekleyebilirsin. Cevaplar yanlış olabilir, önemli olanı notundan kontrol et.") + '</p><p class="small-info">' + L("Dosya {0} sitesinden iner. İstediğin zaman Profil ve ayarlar bölümünden silebilirsin.", esc(k.site)) + "</p>" + '<div class="stack-buttons">' + (k.metered ? '<button class="big-cta green" data-a="askGetWifi">' + L("Wi-Fi'ye bağlanınca indir") + '</button><button class="outline-cta" data-a="askGetAny">' + L("Mobil veriyle şimdi indir") + '</button>' : '<button class="big-cta green" data-a="askGetWifi">' + ico("download", 20) + L("İndir") + '</button>') + '<button class="outline-cta" data-a="close">' + L("Şimdi değil") + '</button></div>');
}
function askSource(s) {
  return '<button class="result ask-source" data-a="askOpen" data-id="' + esc(s.kind + ":" + s.id) + '">' + ico(s.kind === "tasks" ? "tasks" : "notes", 22) + "<span>" + esc(s.title || L("Not")) + (s.line && s.line !== s.title ? "<small>" + esc(s.line) + "</small>" : "") + '</span><small class="push">' + (s.kind === "tasks" ? L("Görev") : L("Not")) + "</small></button>";
}
function askResult() {
  if (ask.wait) return (ask.asked ? '<p class="ask-asked">' + esc(ask.asked) + "</p>" : "") + '<div class="ask-wait" role="status"><i></i><i></i><i></i><p id="askStep">' + askStepText() + "</p></div>" + askNear(L("Bunlara bakıyorum"), ask.near);
  const r = ask.res, pack = '<div id="askPack"></div>';
  if (!r) return ask.noteId ? '<div class="stack-buttons">' + [["ozet", "notes", L("Notu özetle")], ["duzelt", "edit", L("Yazıyı düzelt")], ["plan", "listPlus", L("Görevleri çıkar")]].map(([k, i, t]) => '<button class="outline-cta ask-pick" data-a="askKind" data-id="' + k + '">' + ico(i, 23) + t + "</button>").join("") + "</div>"
    : '<div class="stack-buttons">' + askReady.map((q, i) => '<button class="outline-cta ask-pick" data-a="askReady" data-id="' + i + '">' + q + "</button>").join("") + "</div>" + pack;
  const asked = ask.asked ? '<p class="ask-asked">' + esc(ask.asked) + "</p>" : "", part = r.partial ? '<p class="small-info">' + L("Not çok uzun olduğu için yalnızca ilk bölümüne baktım.") + '</p>' : "";
  if (r.state === "hata") return asked + '<div class="ask-answer"><p>' + esc(r.message) + '</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askAgain">' + L("Yeniden dene") + '</button></div>';
  if (r.state === "yok") return asked + '<div class="ask-answer"><p>' + (r.kind === "plan" ? L("Yapılacak bir iş bulamadım.") : L("Notlarında bulamadım.")) + '</p></div><p class="small-info">' + L("Başka sözcüklerle sormayı deneyebilirsin.") + '</p>' + askNear(L("En yakın kayıtlar"), (r.near || []).slice(0, 3));
  if (r.state === "liste") return asked + '<div class="ask-answer"><p>' + esc(r.text) + "</p></div>" + (r.near.length ? askNear(L("Kayıtlar"), r.near) : "") + pack;
  if (r.state === "bulundu") return asked + (askPack().state === "hazir" ? '<div class="ask-answer"><p>' + (r.down ? L("Telefonunda yeterli boş bellek olmadığı için cevabı yazamadım. Cevap aşağıdaki kayıtlarda olabilir.") : L("Emin olduğum bir cevap yazamadım. Cevap aşağıdaki kayıtlarda olabilir.")) + "</p></div>" : "") + askNear(L("Bunları buldum"), r.near) + pack;
  if (r.state !== "cevap") return asked + '<div class="ask-answer"><p>' + L("Güvenilir bir sonuç çıkaramadım, notun olduğu gibi duruyor.") + '</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askAgain">' + L("Yeniden dene") + '</button></div>';
  if (r.kind === "ozet") return '<div class="ask-answer"><ul>' + r.lines.map((l) => "<li>" + esc(l) + "</li>").join("") + "</ul></div>" + part + '<div class="stack-buttons"><button class="big-cta green" data-a="askNew">' + ico("plus", 20) + L("Yeni not yap") + "</button></div>";
  if (r.kind === "duzelt") return ask.undo ? '<div class="ask-answer"><p>' + L("Notun düzeltildi.") + '</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askUndo">' + ico("undo", 22) + L("Eski hâline döndür") + "</button></div>"
    : r.same ? '<div class="ask-answer"><p>' + L("Bu notta düzeltilecek bir şey bulamadım.") + '</p></div>' : '<div class="ask-answer"><p>' + esc(r.text) + "</p></div>" + (r.partial ? part : '<div class="stack-buttons"><button class="big-cta green" data-a="askReplace">' + ico("check", 20) + L("Notun yerine koy") + "</button></div>");
  if (r.kind === "plan") {
    const n = r.tasks.filter((t) => t.on).length;
    return r.tasks.map((t, i) => '<button class="setting pick-row" data-a="askPick" data-id="' + i + '" aria-pressed="' + !!t.on + '"><span class="tick ' + (t.on ? "done" : "") + '"><span class="box">' + (t.on ? ico("check", 19) : "") + '</span></span><span class="txt"><strong>' + esc(t.title) + "</strong><small>" + esc(when(t) || L("Tarih yok")) + "</small></span></button>").join("") + part + '<div class="stack-buttons"><button class="big-cta green" data-a="askTasks" ' + (n ? "" : "disabled") + ">" + ico("check", 20) + (n ? Ln(n, "{0} görevi ekle") : L("Görev seç")) + "</button></div>";
  }
  return asked + '<div class="ask-answer"><p>' + esc(r.text) + "</p></div>" + (r.unsure && r.unsure.length ? '<p class="small-info">' + L("{0} notlarında yazmıyor, ben hesapladım. Kontrol et.", esc(r.unsure.join(", "))) + "</p>" : "") + '<div class="float-label">' + L("Buradan buldum") + '</div>' + r.sources.map(askSource).join("");
}
function askNear(title, list) { return list && list.length ? '<div class="float-label">' + title + "</div>" + list.map(askSource).join("") : ""; }
function askStepText() { const p = ask.percent; return p > 100 ? L("Cevabı kontrol ediyorum") : p === 100 ? L("Cevabı yazıyorum") : p > 0 ? L("Okuyorum, %{0}", p) : ask.noteId ? L("Notuna bakıyorum") : L("Notlarına bakıyorum"); }
function drawAsk() {
  modal = "ask";
  overlay.hidden = false;
  const n = ask.noteId ? data.notes.find((x) => x.id === ask.noteId) : null;
  overlay.innerHTML = '<section class="sheet editor ask" role="dialog" aria-modal="true" aria-label="' + L("Defterine sor") + '"><div class="edbar"><button class="ib" data-a="close" aria-label="' + L("Geri") + '">' + ico("back") + '</button><span class="ed-name">' + (n ? esc(noteTitle(n)) : L("Defterine sor")) + '</span></div><div class="edcontent" id="askBody" aria-live="polite">' + askResult() + '</div><div class="ask-box"><textarea id="askText" class="field" rows="1" maxlength="500" aria-label="' + L("Sorun") + '" placeholder="' + (n ? L("Bu nota sor") : L("Sorunu yaz")) + '">' + esc(ask.text) + "</textarea>" + (can("voice") ? '<button class="mic" data-a="askVoice" aria-label="' + L("Sorunu konuşarak yaz") + '">' + ico("mic", 25) + "</button>" : "") + '<button class="mic green" data-a="askSend" aria-label="' + L("Sor") + '" ' + (ask.wait ? "disabled" : "") + ">" + ico("arrow", 26) + "</button></div></section>";
  askWatch();
}
/** Ayarlardaki satırlar: aç/kapat ve inmişse modelin yeri. */
function askSetting() {
  const k = askPack(), on = askOn();
  return setting("spark", L("Defterine sor"), on ? L("Açık") : L("Kapalı"), "askSwitch", '<i class="switch ' + (on ? "on" : "") + '"></i>') + (k.state === "hazir" ? setting("trash", L("Asistanı telefondan sil"), L("{0} yer açılır", askGb(k.size)), "askDelete") : on && k.state !== "olmaz" ? '<div id="askPack"></div>' : "");
}
/** Uygulamayla dağıtılan kitaplığın lisans metni; MIT lisansı metnin uygulamada bulunmasını ister. */
const askMit = "MIT License\n\nCopyright (c) 2023-2026 The ggml authors\n\nPermission is hereby granted, free of charge, to any person obtaining a copy\nof this software and associated documentation files (the \"Software\"), to deal\nin the Software without restriction, including without limitation the rights\nto use, copy, modify, merge, publish, distribute, sublicense, and/or sell\ncopies of the Software, and to permit persons to whom the Software is\nfurnished to do so, subject to the following conditions:\n\nThe above copyright notice and this permission notice shall be included in all\ncopies or substantial portions of the Software.\n\nTHE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR\nIMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,\nFITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE\nAUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER\nLIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,\nOUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE\nSOFTWARE.";
function askLicenseSheet() {
  sheet("askLicense", L("Açık kaynak lisansları"), '<p class="place">' + L("<strong>Asistanın modeli:</strong> {0}, Apache 2.0. Telefonuna kendi sitesinden iner.", esc(askPack().name || "")) + '</p><p class="place"><strong>' + L("Modeli çalıştıran kitaplık:") + '</strong> llama.cpp</p><p class="small-info ask-license">' + esc(askMit) + "</p>");
}
function sendAsk(kind, question) {
  ask.asked = kind === "sor" ? question : "";
  ask.last = [kind, question];
  ask.wait = true;
  ask.near = [];
  ask.percent = 0;
  ask.res = null;
  ask.undo = null;
  if (kind === "sor") ask.text = "";
  drawAsk();
  window.Katman.ask(JSON.stringify({ id: ++askId, kind, question, noteId: ask.noteId, previous: kind === "sor" ? ask.prev : "", previousAnswer: ask.prevAnswer }));
}
/** Notun kaydedilmiş hâliyle çalışan ekranlar: açık yazı kaydedilmemişse önce sorar, sonra go(not kimliği) çağrılır. */
function savedNote(why, go) {
  readDraft();
  const saved = () => { if (!mutate("note", noteArgs(draft))) return; const s = sortedNotes(data.notes).reduce((x, y) => x && x.updated > y.updated ? x : y, null); dirty = false; draft.id = draft.id || s.id; go(draft.id); };
  if (!draft.id || dirty) {
    if (!draft.title.trim() && !draft.body.trim()) { notify(L("Önce bir şey yaz.")); return; }
    confirmBox(L("Not kaydedilsin mi?"), why, saved, drawNote, L("Kaydet ve devam et"));
  } else go(draft.id);
}
function askAct(a, id) {
  const note = ask && ask.noteId ? data.notes.find((n) => n.id === ask.noteId) : null, box = $("#askText");
  if (box && ask) ask.text = box.value;
  switch (a) {
    case "ask": openAsk(); break;
    case "askNote": {
      savedNote(L("Defterine sor, notun kaydedilmiş hâliyle çalışır."), openAsk);
      break;
    }
    case "askReady": sendAsk("sor", askReady[Number(id)]); break;
    case "askSend": {
      const q = ask.text.trim();
      if (q.length < 2) { notify(L("Sorunu yaz.")); box.focus(); return; }
      sendAsk("sor", q);
      break;
    }
    case "askKind": if (askPack().state !== "hazir") askGetSheet(); else sendAsk(id, id === "plan" ? L("Nottan görev çıkar") : ""); break;
    case "askAgain": sendAsk(...ask.last); break;
    case "askVoice": command("voice"); break;
    case "askOpen": {
      const [kind, ref] = [id.slice(0, id.indexOf(":")), id.slice(id.indexOf(":") + 1)];
      askBack = ask;
      if (kind === "tasks") editorTask(ref);
      else editorNote(ref);
      break;
    }
    case "askLicense": askLicenseSheet(); break;
    case "askGet": askGetSheet(); break;
    case "askGetWifi": case "askGetAny": case "askStop":
      command(a === "askStop" ? "pack:stop" : a === "askGetAny" ? "pack:any" : "pack:wifi");
      if (modal === "askGet") { if (ask) drawAsk(); else if (deck) { drawCards(); notify(L("Asistan iniyor. Bitince kart hazırlayabilir.")); } else account(); }
      break;
    case "askDelete": confirmBox(L("Asistan silinsin mi?"), L("Notların silinmez. Yeniden kullanmak istersen dosya baştan iner."), () => { command("pack:delete"); account(); }, account); break;
    case "askSwitch": command(askOn() ? "ask:off" : "ask:on"); break;
    case "askNew": {
      const t = note ? noteTitle(note) : "";
      if (!mutate("note", { id: "", title: L("{0} (özet)", t).slice(0, 140), body: ask.res.lines.map((l) => "- " + l).join("\n"), tag: note ? note.tag : tags[0], color: note ? note.color : 0, pin: false })) return;
      hide(); render(); notify(L("Özet yeni not olarak kaydedildi."));
      break;
    }
    case "askReplace": case "askUndo": {
      if (!note) { notify(L("Not bulunamadı.")); return; }
      const back = a === "askUndo", body = back ? ask.undo : ask.res.text, old = note.body;
      if (!mutate("note", { id: note.id, title: note.title, body, tag: note.tag, color: note.color, pin: note.pin })) return;
      if (back) { ask.undo = null; ask.res = null; notify(L("Not eski hâline döndü.")); } else ask.undo = old;
      drawAsk();
      break;
    }
    case "askPick": ask.res.tasks[Number(id)].on = !ask.res.tasks[Number(id)].on; drawAsk(); break;
    case "askTasks": {
      let n = 0;
      for (const t of ask.res.tasks.filter((x) => x.on)) if (mutate("task", { id: "", title: t.title, day: t.day || "", time: t.time || "", repeat: "", priority: 1 })) n++;
      if (!n) return;
      hide(); render(); notify(Ln(n, "{0} görev eklendi."));
      break;
    }
  }
}
/** Kaynak nota bakıp kapatınca cevaba dönülür. */
let askBack = null;
function askClose() {
  if (modal === "askLicense") { legal(); return true; }
  if (modal === "askGet") { if (ask) drawAsk(); else account(); return true; }
  if (modal === "ask") {
    if (window.Katman.askCancel) window.Katman.askCancel();
    const id = ask.noteId;
    ask = null; askBack = null; askId++;
    if (id && data.notes.some((n) => n.id === id)) editorNote(id); else { hide(); render(); }
    return true;
  }
  if ((modal === "editNote" || modal === "editTask") && askBack) { const a = askBack; hide(); render(); askBack = null; ask = a; drawAsk(); return true; }
  return false;
}
function askEvent(e, msg) {
  if (e === "askState") { if (modal === "account") account(); else if (!modal) render(); else askWatch(); return true; }
  if (e === "voice" && modal === "ask" && ask) {
    let said = ""; try { said = String(JSON.parse(msg).text || "").trim(); } catch (x) { return true; }
    if (said) { ask.text = ((ask.text ? ask.text.trim() + " " : "") + said).slice(0, 500); drawAsk(); }
    return true;
  }
  if (e !== "ask") return false;
  let r; try { r = JSON.parse(msg); } catch (x) { return true; }
  if (cardsEvent(r)) return true;
  if (!ask || r.id !== askId || !ask.wait) return true;
  if (r.state === "ara") {
    const first = !ask.near.length && r.near.length; ask.near = r.near; ask.percent = r.percent;
    if (modal !== "ask") return true;
    if (first) { const t = $("#askText"); if (t) ask.text = t.value; drawAsk(); } else if ($("#askStep")) $("#askStep").textContent = askStepText();
    return true;
  }
  ask.wait = false;
  if (r.tasks) r.tasks.forEach((t) => { t.on = true; });
  ask.res = r;
  if (r.kind === "sor" && ["cevap", "bulundu", "liste"].includes(r.state)) { ask.prev = ask.asked; ask.prevAnswer = r.text || ""; }
  if (modal === "ask") { const t = $("#askText"); if (t) ask.text = t.value; drawAsk(); }
  return true;
}
