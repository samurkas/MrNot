"use strict";
/* Kendini sına: notun soru kartları. Kartı kullanıcı yazar ya da asistan önerir; önerilen kart kullanıcı ekleyene kadar saklanmaz.
   Bilinen kart giderek daha seyrek, bilinmeyen kart aynı turda yeniden sorulur. Kartlar telefonda ve yedekte kalır. */
let deck = null;
const CARD_DAYS = [0, 1, 3, 7, 14, 30, 60], MAX_CARDS = 100;
const cardsOf = (n) => n && Array.isArray(n.cards) ? n.cards : [];
const cardDue = (c) => !c.d || c.d <= today();
const cardNote = (id) => data.notes.find((n) => n.id === id);
function cardsNoteRow(n) {
  if (n.toVault || n.fromVault) return "";
  const c = cardsOf(cardNote(n.id)).length;
  return setting("cards", L("Kendini sına"), c ? Ln(c, "{0} kart") : L("Notundan soru kartları"), "cards");
}
/** Masada yalnızca bugün sorulacak kart varsa görünür. */
function cardsRow() {
  const due = data.notes.reduce((n, x) => n + cardsOf(x).filter((c) => c.d && cardDue(c)).length, 0);
  return due ? '<button class="ask-row" data-a="cardsToday"><span class="bubble">' + ico("cards", 26) + "</span><span><strong>" + L("Kendini sına") + "</strong><small>" + Ln(due, "Bugün {0} kart var") + "</small></span>" + ico("right", 20) + "</button>" : "";
}
function saveCards(noteId, cards) { return mutate("cards", { id: noteId, cards }); }
function openCards(noteId) {
  deck = { noteId, step: "list", edit: null, picks: [], left: [], total: 0, known: 0, missed: new Set(), shown: false, error: "" };
  drawCards();
}
/** Sorulacak kartlar: günü gelenler; hiçbiri gelmediyse hepsi. */
function startCards(noteId = "") {
  const rows = (noteId ? [cardNote(noteId)] : data.notes).flatMap((n) => cardsOf(n).map((c) => ({ note: n.id, id: c.id, q: c.q, a: c.a, d: c.d }))), due = rows.filter((c) => noteId ? cardDue(c) : c.d && cardDue(c)), list = (due.length || !noteId ? due : rows).slice();
  for (let i = list.length - 1; i > 0; i--) { const k = Math.floor(Math.random() * (i + 1)); [list[i], list[k]] = [list[k], list[i]]; }
  if (!list.length) return;
  deck = { ...(deck || {}), noteId, step: "quiz", left: list, total: list.length, known: 0, missed: new Set(), shown: false };
  drawCards();
}
/** Kartın sonucu hemen kaydedilir; yarıda bırakılan tur kaybolmaz. */
function answerCard(known) {
  const c = deck.left.shift(), key = c.note + c.id, note = cardNote(c.note), again = deck.missed.has(key);
  if (!known) { deck.missed.add(key); deck.left.splice(Math.min(3, deck.left.length), 0, c); }
  else deck.known++;
  if (note && !(known && again)) saveCards(c.note, cardsOf(note).map((x) => {
    if (x.id !== c.id) return x;
    const n = known ? Math.min(CARD_DAYS.length - 1, x.n + 1) : 0;
    return { ...x, n, d: today(known ? CARD_DAYS[n] : 1) };
  }));
  deck.shown = false;
  if (!deck.left.length) deck.step = "done";
  drawCards();
}
function cardsBody() {
  const d = deck, list = cardsOf(cardNote(d.noteId));
  const button = (cls, a, icon, label, more = "") => '<button class="' + cls + '" data-a="' + a + '" ' + more + ">" + (icon ? ico(icon, 21) : "") + label + "</button>";
  if (d.step === "quiz") {
    const c = d.left[0], n = cardNote(c.note);
    return '<div class="card-bar" role="progressbar" aria-valuemin="0" aria-valuemax="' + d.total + '" aria-valuenow="' + d.known + '"><i style="width:' + Math.round(100 * d.known / d.total) + '%"></i></div><p class="small-info">' + (d.noteId ? "" : esc(noteTitle(n)) + ", ") + L("{0} / {1} bildin", d.known, d.total) + '</p><div class="quiz-card" aria-live="polite"><small>' + L("Soru") + '</small><p class="quiz-q">' + esc(c.q) + "</p>" + (d.shown ? '<p class="quiz-a">' + esc(c.a) + "</p>" : "") + "</div>" + (d.shown ? '<div class="two">' + button("outline-cta", "cardsMiss", "", L("Tekrar sor")) + button("big-cta green", "cardsKnow", "check", L("Bildim")) + "</div>" : '<div class="stack-buttons">' + button("big-cta green", "cardsShow", "", L("Cevabı göster")) + "</div>") + (d.noteId ? "" : setting("notes", L("Notu aç"), esc(noteTitle(n)), "cardsNote"));
  }
  if (d.step === "done") return '<div class="center-empty">' + ico("check", 30) + "<h3>" + L("Bu tur bitti") + "</h3><p>" + L("{0} karttan {1} tanesini ilk seferde bildin.", d.total, d.total - d.missed.size) + (d.missed.size ? " " + L("Bilemediklerin yarın yeniden sorulacak.") : "") + '</p></div><div class="stack-buttons">' + button("big-cta green", "cardsEnd", "", L("Tamam")) + "</div>";
  if (d.step === "edit") return '<label class="float-label" for="cq">' + L("Soru") + '</label><textarea id="cq" class="field" rows="3" maxlength="300">' + esc(d.edit.q) + '</textarea><label class="float-label" for="ca">' + L("Cevap") + '</label><textarea id="ca" class="field" rows="4" maxlength="600">' + esc(d.edit.a) + '</textarea><div class="stack-buttons">' + button("big-cta green", "cardsSave", "check", L("Kaydet")) + (d.edit.id ? button("outline-cta danger", "cardsDrop", "trash", L("Kartı sil")) : "") + "</div>";
  if (d.step === "wait") return '<div class="ask-wait" role="status"><i></i><i></i><i></i><p id="cardStep">' + L("Notuna bakıyorum") + "</p></div>";
  if (d.step === "pick") {
    const n = d.picks.filter((c) => c.on).length;
    return '<p class="place">' + L("Asistanın önerdiği kartlar. Eklemeden önce nota göre kontrol et.") + "</p>" + d.picks.map((c, i) => '<div class="card-row"><button class="setting pick-row" data-a="cardsPick" data-id="' + i + '" aria-pressed="' + c.on + '"><span class="tick ' + (c.on ? "done" : "") + '"><span class="box">' + (c.on ? ico("check", 19) : "") + '</span></span><span class="txt"><strong>' + esc(c.q) + "</strong><small>" + esc(c.a) + '</small></span></button><button class="ib" data-a="cardsFix" data-id="' + i + '" aria-label="' + L("Kartı düzelt") + '">' + ico("edit", 22) + "</button></div>").join("") + (d.partial ? '<p class="small-info">' + L("Notun kalanı için bunları ekledikten sonra yeniden kart isteyebilirsin.") + "</p>" : "") + '<div class="stack-buttons">' + button("big-cta green", "cardsAdd", "check", n ? Ln(n, "{0} kartı ekle") : L("Kart seç"), n ? "" : "disabled") + "</div>";
  }
  const helper = askOn() && askPack().state !== "olmaz" && cardNote(d.noteId).body.trim(), due = list.filter(cardDue).length;
  const error = d.error ? '<p class="errorbox">' + esc(d.error) + "</p>" : "";
  if (!list.length) return '<div class="center-empty">' + ico("cards", 30) + "<h3>" + L("Henüz kart yok") + "</h3><p>" + L("Bir soru ve cevabını yaz, sonra kendini sına. Bilemediklerin yeniden sorulur.") + "</p></div>" + error + '<div class="stack-buttons">' + (helper ? button("big-cta green", "cardsAsk", "spark", L("Asistan hazırlasın")) : "") + button(helper ? "outline-cta" : "big-cta green", "cardsNew", "plus", L("Kartı kendim yazayım")) + "</div>";
  return '<div class="stack-buttons">' + button("big-cta green", "cardsStart", "", due ? Ln(due, "Başla, {0} kart") : L("Hepsini yeniden çalış")) + "</div>" + (due ? "" : '<p class="small-info">' + L("Bugünlük kart kalmadı.") + "</p>") + error + list.map((c) => '<button class="setting" data-a="cardsEdit" data-id="' + esc(c.id) + '"><span class="txt"><strong>' + esc(c.q) + "</strong><small>" + esc(c.a) + "</small></span>" + ico("right", 20) + "</button>").join("") + '<div class="stack-buttons">' + button("outline-cta", "cardsNew", "plus", L("Kart ekle")) + (helper ? button("outline-cta", "cardsAsk", "spark", L("Asistan kart hazırlasın")) : "") + "</div>";
}
function drawCards() {
  modal = "cards";
  overlay.hidden = false;
  overlay.innerHTML = '<section class="sheet editor" role="dialog" aria-modal="true" aria-label="' + L("Kendini sına") + '"><div class="edbar"><button class="ib" data-a="close" aria-label="' + L("Geri") + '">' + ico("back") + '</button><span class="ed-name">' + (deck.step === "edit" ? deck.edit.id || deck.edit.pick >= 0 ? L("Kartı düzelt") : L("Yeni kart") : L("Kendini sına")) + '</span></div><div class="edcontent">' + cardsBody() + "</div></section>";
}
function cardsAct(a, id) {
  const list = deck ? cardsOf(cardNote(deck.noteId)) : [];
  switch (a) {
    case "cards": savedNote(L("Kartlar, notun kaydedilmiş hâline eklenir."), openCards); break;
    case "cardsToday": deck = null; startCards(); break;
    case "cardsStart": startCards(deck.noteId); break;
    case "cardsShow": deck.shown = true; drawCards(); break;
    case "cardsKnow": case "cardsMiss": answerCard(a === "cardsKnow"); break;
    case "cardsEnd": closeCards(); break;
    case "cardsNote": { const ref = deck.left[0].note; deck = null; editorNote(ref); break; }
    case "cardsNew":
      if (list.length >= MAX_CARDS) { notify(L("Bir nota en çok {0} kart eklenebilir.", MAX_CARDS)); break; }
      deck.edit = { id: "", q: "", a: "", pick: -1 }; deck.step = "edit"; drawCards(); $("#cq").focus(); break;
    case "cardsEdit": { const c = list.find((x) => x.id === id); deck.edit = { id, q: c.q, a: c.a, pick: -1 }; deck.step = "edit"; drawCards(); break; }
    case "cardsFix": { const c = deck.picks[Number(id)]; deck.edit = { id: "", q: c.q, a: c.a, pick: Number(id) }; deck.step = "edit"; drawCards(); break; }
    case "cardsSave": {
      const q = $("#cq").value.trim(), answer = $("#ca").value.trim(), e = deck.edit;
      if (!q || !answer) { notify(L("Soruyu ve cevabı yaz.")); return; }
      if (e.pick >= 0) { deck.picks[e.pick] = { q, a: answer, on: true }; deck.step = "pick"; }
      else {
        if (!saveCards(deck.noteId, e.id ? list.map((c) => c.id === e.id ? { ...c, q, a: answer } : c) : list.concat({ id: "", q, a: answer, n: 0, d: "" }))) return;
        deck.step = "list";
      }
      drawCards();
      break;
    }
    case "cardsDrop": if (saveCards(deck.noteId, list.filter((c) => c.id !== deck.edit.id))) { deck.step = "list"; drawCards(); } break;
    case "cardsAsk":
      if (askPack().state !== "hazir") { ask = null; askGetSheet(); return; }
      deck.step = "wait"; deck.error = ""; drawCards();
      window.Katman.ask(JSON.stringify({ id: ++askId, kind: "kart", question: "", noteId: deck.noteId, previous: "", previousAnswer: "" }));
      break;
    case "cardsPick": deck.picks[Number(id)].on = !deck.picks[Number(id)].on; drawCards(); break;
    case "cardsAdd": {
      const add = deck.picks.filter((c) => c.on).slice(0, MAX_CARDS - list.length);
      if (!add.length) { notify(L("Bir nota en çok {0} kart eklenebilir.", MAX_CARDS)); return; }
      if (!saveCards(deck.noteId, list.concat(add.map((c) => ({ id: "", q: c.q, a: c.a, n: 0, d: "" }))))) return;
      deck.picks = []; deck.step = "list"; drawCards(); notify(Ln(add.length, "{0} kart eklendi."));
      break;
    }
  }
}
/** Asistanın cevabı kart ekranı beklerken gelirse buraya düşer. */
function cardsEvent(r) {
  if (!deck || deck.step !== "wait" || r.id !== askId) return false;
  if (r.state === "ara") { const s = $("#cardStep"); if (s) s.textContent = r.percent >= 100 ? L("Kartları hazırlıyorum") : r.percent > 0 ? L("Okuyorum, %{0}", r.percent) : L("Notuna bakıyorum"); return true; }
  deck.step = "list";
  if (r.state === "cevap") { deck.picks = r.cards.map((c) => ({ ...c, on: true })); deck.partial = r.partial; deck.step = "pick"; }
  else deck.error = r.state === "hata" ? r.message : r.state === "yok" ? L("Bu notta sorulacak yeni bir bilgi bulamadım.") : L("Güvenilir kart çıkaramadım. Yeniden deneyebilir ya da kartı kendin yazabilirsin.");
  if (modal === "cards") drawCards();
  return true;
}
function closeCards() {
  const id = deck.noteId;
  deck = null;
  if (id && cardNote(id)) editorNote(id);
  else { hide(); render(); }
}
/** Kart düzenlemeden ve turdan listeye, listeden nota dönülür. */
function cardsClose() {
  if (modal === "askGet" && deck) { drawCards(); return true; }
  if (modal !== "cards") return false;
  if (deck.step === "wait") { askId++; if (window.Katman.askCancel) window.Katman.askCancel(); }
  if (deck.step === "edit" && deck.edit.pick >= 0) deck.step = "pick";
  else if (["edit", "wait", "pick"].includes(deck.step) || deck.step === "quiz" && deck.noteId) deck.step = "list";
  else { closeCards(); return true; }
  drawCards();
  return true;
}
