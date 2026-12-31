"use strict";
/* Asistan ekranı. Tek giriş: masadaki "Defterine sor" satırı; notun içinden açılınca aynı ekran o notla çalışır. Kendiliğinden hiçbir kaydı değiştirmez. */
let ask = null, askId = 0;
const askReady = ["Bu hafta neler var?", "Yarın ne yapmam lazım?", "Geciken işlerim hangileri?"];
function askOn() { return can("ask"); }
function askRow() {
  return askOn() ? '<button class="ask-row" data-a="ask"><span class="bubble">' + ico("spark", 26) + '</span><span><strong>Defterine sor</strong><small>Cevabı notlarından bulur</small></span>' + ico("right", 20) + "</button>" : "";
}
function askNoteRow(n) {
  return askOn() && !n.toVault && !n.fromVault ? setting("spark", "Defterine sor", "Özetle, düzelt, görev çıkar", "askNote") : "";
}
function openAsk(noteId = "") {
  ask = { noteId, wait: false, text: "", res: null, prev: "", prevAnswer: "", asked: "", undo: null };
  drawAsk();
}
function askSource(s) {
  return '<button class="result ask-source" data-a="askOpen" data-id="' + esc(s.kind + ":" + s.id) + '">' + ico(s.kind === "tasks" ? "tasks" : "notes", 22) + "<span>" + esc(s.title || "Not") + '</span><small class="push">' + (s.kind === "tasks" ? "Görev" : "Not") + "</small></button>";
}
function askResult() {
  if (ask.wait) return '<div class="ask-wait" role="status"><i></i><i></i><i></i><p>' + (ask.noteId ? "Notuna bakıyorum" : "Notlarına bakıyorum") + "</p></div>";
  const r = ask.res;
  if (!r) return ask.noteId ? '<div class="stack-buttons">' + [["ozet", "notes", "Notu özetle"], ["duzelt", "edit", "Yazıyı düzelt"], ["plan", "listPlus", "Görevleri çıkar"]].map(([k, i, t]) => '<button class="outline-cta ask-pick" data-a="askKind" data-id="' + k + '">' + ico(i, 23) + t + "</button>").join("") + "</div>"
    : '<div class="stack-buttons">' + askReady.map((q, i) => '<button class="outline-cta ask-pick" data-a="askReady" data-id="' + i + '">' + q + "</button>").join("") + "</div>";
  const asked = ask.asked ? '<p class="ask-asked">' + esc(ask.asked) + "</p>" : "", sent = r.sent && r.sent.length ? '<button class="textbtn" data-a="askSent">Ne gönderildi?</button>' : "", part = r.partial ? '<p class="small-info">Not çok uzun olduğu için yalnızca ilk bölümüne baktım.</p>' : "";
  if (r.state === "hata") return asked + '<div class="ask-answer"><p>' + esc(r.message) + '</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askAgain">Yeniden dene</button></div>';
  if (r.state === "yok") return asked + '<div class="ask-answer"><p>' + (r.kind === "plan" ? "Yapılacak bir iş bulamadım." : "Notlarında bulamadım.") + '</p></div><p class="small-info">Başka sözcüklerle sormayı deneyebilirsin.</p>' + sent;
  if (r.state !== "cevap") return asked + '<div class="ask-answer"><p>Güvenilir bir sonuç çıkaramadım, notun olduğu gibi duruyor.</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askAgain">Yeniden dene</button></div>' + sent;
  if (r.kind === "ozet") return '<div class="ask-answer"><ul>' + r.lines.map((l) => "<li>" + esc(l) + "</li>").join("") + "</ul></div>" + part + '<div class="stack-buttons"><button class="big-cta green" data-a="askNew">' + ico("plus", 20) + "Yeni not yap</button></div>" + sent;
  if (r.kind === "duzelt") return ask.undo ? '<div class="ask-answer"><p>Notun düzeltildi.</p></div><div class="stack-buttons"><button class="outline-cta" data-a="askUndo">' + ico("undo", 22) + "Eski hâline döndür</button></div>"
    : r.same ? '<div class="ask-answer"><p>Bu notta düzeltilecek bir şey bulamadım.</p></div>' + sent : '<div class="ask-answer"><p>' + esc(r.text) + "</p></div>" + (r.partial ? part : '<div class="stack-buttons"><button class="big-cta green" data-a="askReplace">' + ico("check", 20) + "Notun yerine koy</button></div>") + sent;
  if (r.kind === "plan") {
    const n = r.tasks.filter((t) => t.on).length;
    return r.tasks.map((t, i) => '<button class="setting pick-row" data-a="askPick" data-id="' + i + '" aria-pressed="' + !!t.on + '"><span class="tick ' + (t.on ? "done" : "") + '"><span class="box">' + (t.on ? ico("check", 19) : "") + '</span></span><span class="txt"><strong>' + esc(t.title) + "</strong><small>" + esc(when(t) || "Tarih yok") + "</small></span></button>").join("") + part + '<div class="stack-buttons"><button class="big-cta green" data-a="askTasks" ' + (n ? "" : "disabled") + ">" + ico("check", 20) + (n ? plural(n, "görevi ekle") : "Görev seç") + "</button></div>" + sent;
  }
  return asked + '<div class="ask-answer"><p>' + esc(r.text) + "</p></div>" + (r.unsure && r.unsure.length ? '<p class="small-info">' + esc(r.unsure.join(", ")) + (r.unsure.length > 1 ? " notlarında yazmıyor, ben hesapladım. Kontrol et." : " notlarında yazmıyor, ben hesapladım. Kontrol et.") + "</p>" : "") + '<div class="float-label">Buradan buldum</div>' + r.sources.map(askSource).join("") + sent;
}
function drawAsk() {
  modal = "ask";
  overlay.hidden = false;
  const n = ask.noteId ? data.notes.find((x) => x.id === ask.noteId) : null;
  overlay.innerHTML = '<section class="sheet editor ask" role="dialog" aria-modal="true" aria-label="Defterine sor"><div class="edbar"><button class="ib" data-a="close" aria-label="Geri">' + ico("back") + '</button><span class="ed-name">' + (n ? esc(noteTitle(n)) : "Defterine sor") + '</span></div><div class="edcontent" id="askBody" aria-live="polite">' + askResult() + '</div><div class="ask-box"><textarea id="askText" class="field" rows="1" maxlength="500" aria-label="Sorun" placeholder="' + (n ? "Bu nota sor" : "Sorunu yaz") + '">' + esc(ask.text) + "</textarea>" + (can("voice") ? '<button class="mic" data-a="askVoice" aria-label="Sorunu konuşarak yaz">' + ico("mic", 25) + "</button>" : "") + '<button class="mic green" data-a="askSend" aria-label="Sor" ' + (ask.wait ? "disabled" : "") + ">" + ico("arrow", 26) + "</button></div></section>";
}
function askConsent() {
  sheet("askConsent", "Asistanı aç", '<p class="place">Asistan, internetteki bir yapay zekâ modeliyle çalışır. Bir şey sorduğunda sorun ve onunla ilgili not ve görevlerin bu modele gönderilir.</p><p class="place"><strong>Hiç gönderilmez:</strong> gizli kasa, çöp kutusu, ekip defterleri, resimler ve ses kayıtları.</p><p class="place"><strong>Gizlenerek gönderilir:</strong> tanıyabildiği şifre, kart, IBAN, kimlik, telefon ve e-posta. Düz cümlenin içindeki bir şifreyi tanıyamayabilir.</p><p class="small-info">Cevaplar yanlış olabilir, önemli olanı notundan kontrol et. Asistanı istediğin zaman Profil ve ayarlar bölümünden kapatabilirsin.</p><div class="stack-buttons"><button class="big-cta green" data-a="askAccept">Kabul et ve aç</button><button class="outline-cta" data-a="close">Şimdi değil</button></div>');
}
function askSentSheet() {
  sheet("askSent", "Ne gönderildi?", '<p class="small-info">Bu soru için modele giden kayıtlar aşağıda. Köşeli ayraç içindekiler gizlenen bilgilerdir.</p>' + ask.res.sent.map((s) => '<div class="ask-sentitem"><strong>' + esc(s.baslik || "Başlıksız not") + "</strong><p>" + esc(s.metin || [s.gun, s.saat, s.durum].filter(Boolean).join(", ")) + "</p></div>").join(""));
}
/** Ayarlardaki satır: yalnızca model bağlıyken görünür. */
function askSetting() {
  const s = can("askExists");
  return s ? setting("spark", "Defterine sor", askOn() ? "Açık" : "Kapalı", "askSwitch", '<i class="switch ' + (askOn() ? "on" : "") + '"></i>') : "";
}
function sendAsk(kind, question) {
  ask.asked = kind === "sor" ? question : "";
  ask.last = [kind, question];
  ask.wait = true;
  ask.res = null;
  ask.undo = null;
  if (kind === "sor") ask.text = "";
  drawAsk();
  window.Katman.ask(JSON.stringify({ id: ++askId, kind, question, noteId: ask.noteId, previous: kind === "sor" ? ask.prev : "", previousAnswer: ask.prevAnswer }));
}
function askAct(a, id) {
  const note = ask && ask.noteId ? data.notes.find((n) => n.id === ask.noteId) : null, box = $("#askText");
  if (box && ask) ask.text = box.value;
  switch (a) {
    case "ask": openAsk(); break;
    case "askNote": {
      readDraft();
      const go = () => openAsk(draft.id), saved = () => { if (!mutate("note", noteArgs(draft))) return; const s = sortedNotes(data.notes).reduce((x, y) => x && x.updated > y.updated ? x : y, null); dirty = false; draft.id = draft.id || s.id; go(); };
      if (!draft.id || dirty) {
        if (!draft.title.trim() && !draft.body.trim()) { notify("Önce bir şey yaz."); return; }
        confirmBox("Not kaydedilsin mi?", "Defterine sor, notun kaydedilmiş hâliyle çalışır.", saved, drawNote, "Kaydet ve devam et");
      } else go();
      break;
    }
    case "askReady": sendAsk("sor", askReady[Number(id)]); break;
    case "askSend": {
      const q = ask.text.trim();
      if (q.length < 2) { notify("Sorunu yaz."); box.focus(); return; }
      sendAsk("sor", q);
      break;
    }
    case "askKind": sendAsk(id, id === "plan" ? "Nottan görev çıkar" : ""); break;
    case "askAgain": sendAsk(...ask.last); break;
    case "askVoice": command("voice"); break;
    case "askOpen": {
      const [kind, ref] = [id.slice(0, id.indexOf(":")), id.slice(id.indexOf(":") + 1)];
      askBack = ask;
      if (kind === "tasks") editorTask(ref);
      else editorNote(ref);
      break;
    }
    case "askSent": askSentSheet(); break;
    case "askAccept":
      command("ask:accept");
      drawAsk();
      if (ask.last) setTimeout(() => ask && modal === "ask" && sendAsk(...ask.last), 0);
      break;
    case "askSwitch": command(askOn() ? "ask:off" : "ask:on"); break;
    case "askNew": {
      const t = note ? noteTitle(note) : "";
      if (!mutate("note", { id: "", title: (t + " (özet)").slice(0, 140), body: ask.res.lines.map((l) => "- " + l).join("\n"), tag: note ? note.tag : "Genel", color: note ? note.color : 0, pin: false })) return;
      hide(); render(); notify("Özet yeni not olarak kaydedildi.");
      break;
    }
    case "askReplace": case "askUndo": {
      if (!note) { notify("Not bulunamadı."); return; }
      const back = a === "askUndo", body = back ? ask.undo : ask.res.text, old = note.body;
      if (!mutate("note", { id: note.id, title: note.title, body, tag: note.tag, color: note.color, pin: note.pin })) return;
      if (back) { ask.undo = null; ask.res = null; notify("Not eski hâline döndü."); } else ask.undo = old;
      drawAsk();
      break;
    }
    case "askPick": ask.res.tasks[Number(id)].on = !ask.res.tasks[Number(id)].on; drawAsk(); break;
    case "askTasks": {
      let n = 0;
      for (const t of ask.res.tasks.filter((x) => x.on)) if (mutate("task", { id: "", title: t.title, day: t.day || "", time: t.time || "", repeat: "", priority: 1 })) n++;
      if (!n) return;
      hide(); render(); notify(plural(n, "görev eklendi."));
      break;
    }
  }
}
/** Kaynak nota bakıp kapatınca cevaba dönülür. */
let askBack = null;
function askClose() {
  if (modal === "askSent" || modal === "askConsent" && ask) { if (modal === "askConsent") ask.res = null; drawAsk(); return true; }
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
  if (e === "askState") { if (modal === "account") account(); else if (!modal) render(); return true; }
  if (e === "voice" && modal === "ask" && ask) {
    let said = ""; try { said = String(JSON.parse(msg).text || "").trim(); } catch (x) { return true; }
    if (said) { ask.text = ((ask.text ? ask.text.trim() + " " : "") + said).slice(0, 500); drawAsk(); }
    return true;
  }
  if (e !== "ask") return false;
  let r; try { r = JSON.parse(msg); } catch (x) { return true; }
  if (!ask || r.id !== askId || !ask.wait) return true;
  ask.wait = false;
  if (r.state === "onay") { askConsent(); return true; }
  if (r.state === "kapali") r = { state: "hata", message: "Asistan kapalı. Profil ve ayarlar bölümünden açabilirsin." };
  if (r.tasks) r.tasks.forEach((t) => { t.on = true; });
  ask.res = r;
  if (r.kind === "sor" && r.state === "cevap") { ask.prev = ask.asked; ask.prevAnswer = r.text; }
  if (modal === "ask") { const t = $("#askText"); if (t) ask.text = t.value; drawAsk(); }
  return true;
}
