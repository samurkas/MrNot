"use strict";
/* Kalemle çizim. Kayıt biçimi Drawing.java ile aynıdır:
   [{"v":1,"p":"kareli","h":[[renk,kalınlık,"noktalar"],...],"s":[[renk,kalınlık,"noktalar"],...]},...]
   p kâğıt türü, h fosforlu kalem, s mürekkep. p ve h yoksa yazılmaz; 2.1 ve öncesi bunları atlar ve mürekkebi açar.
   Ekranda bir sayfa: {p, s:[{c,w,p,m}]}; m fosforlu çizgidir, mürekkebin altına çizilir. */
const DW = 1000, DH = 1400, DCODE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
const inks = ["#1f2b26", "#2464c4", "#cf3f34", "#22804f", "#d98a12", "#8446b8"];
const inkNames = [L("Siyah"), L("Mavi"), L("Kırmızı"), L("Yeşil"), L("Turuncu"), L("Mor")];
const penSizes = [5, 11, 24], penNames = [L("İnce kalem"), L("Orta kalem"), L("Kalın kalem")];
const marks = ["#f2cf1d", "#63cf72", "#ff86b6", "#62b5f4"], markNames = [L("Sarı"), L("Yeşil"), L("Pembe"), L("Mavi")], MARK_SIZE = 42, MARK_ALPHA = 0.45;
const papers = [["", L("Boş")], ["cizgili", L("Çizgili")], ["kareli", L("Kareli")], ["noktali", L("Noktalı")]], PAPER_INK = "#b7cdc1", PAPER_STEP = 50;
const DRAW_LIMIT = 200000, MAX_DRAWS = 10, INK_LIMIT = 300000;

function packPoints(xy) {
  let out = "", px = 0, py = 0;
  const put = (n) => {
    let v = n < 0 ? -2 * n - 1 : 2 * n;
    do {
      const more = v > 31;
      out += DCODE[(v & 31) | (more ? 32 : 0)];
      v >>= 5;
      if (!more) break;
    } while (true);
  };
  for (let i = 0; i < xy.length; i += 2) {
    put(xy[i] - px);
    put(xy[i + 1] - py);
    px = xy[i];
    py = xy[i + 1];
  }
  return out;
}
function unpackPoints(text) {
  const n = [];
  let value = 0, shift = 0;
  for (const ch of text) {
    const c = DCODE.indexOf(ch);
    if (c < 0 || shift > 25) return [];
    value |= (c & 31) << shift;
    if (c & 32) shift += 5;
    else {
      n.push(value & 1 ? -((value + 1) >> 1) : value >> 1);
      value = 0;
      shift = 0;
    }
  }
  if (shift || n.length % 2) return [];
  for (let i = 0, x = 0, y = 0; i < n.length; i += 2) {
    n[i] = x += n[i];
    n[i + 1] = y += n[i + 1];
    if (x < 0 || x > DW || y < 0 || y > DH) return [];
  }
  return n;
}
/** Az nokta, aynı çizgi: doğruya yakın ara noktaları atar (Douglas-Peucker). */
function thin(xy, tolerance = 1.3) {
  const count = xy.length / 2, keep = new Uint8Array(count), stack = [[0, count - 1]];
  if (count < 3) return xy.slice();
  keep[0] = keep[count - 1] = 1;
  while (stack.length) {
    const [a, b] = stack.pop(), ax = xy[2 * a], ay = xy[2 * a + 1], dx = xy[2 * b] - ax, dy = xy[2 * b + 1] - ay, len = Math.hypot(dx, dy);
    let far = 0, at = -1;
    for (let i = a + 1; i < b; i++) {
      const ex = xy[2 * i] - ax, ey = xy[2 * i + 1] - ay, d = len ? Math.abs(dx * ey - dy * ex) / len : Math.hypot(ex, ey);
      if (d > far) { far = d; at = i; }
    }
    if (far > tolerance) {
      keep[at] = 1;
      stack.push([a, at], [at, b]);
    }
  }
  const out = [];
  for (let i = 0; i < count; i++) if (keep[i]) out.push(xy[2 * i], xy[2 * i + 1]);
  return out;
}
/** Noktaları yumuşak bir çizgiye çevirir; aynı yol hem SVG'de hem tuvalde kullanılır. */
function strokePath(xy) {
  if (xy.length < 2) return "";
  let d = "M" + xy[0] + " " + xy[1];
  if (xy.length === 2) return d + "h.1";
  for (let i = 2; i < xy.length - 2; i += 2) d += "Q" + xy[i] + " " + xy[i + 1] + " " + (xy[i] + xy[i + 2]) / 2 + " " + (xy[i + 1] + xy[i + 3]) / 2;
  return d + "L" + xy[xy.length - 2] + " " + xy[xy.length - 1];
}
/** Hesaptan ya da yedekten gelen metni denetleyerek okur; tanımadığı çizimi atlar. */
function readDrawings(text) {
  if (!text) return [];
  const lines = (rows, colors, m) => (Array.isArray(rows) ? rows : []).map((r) => ({ c: Number(r[0]), w: Number(r[1]), p: unpackPoints(String(r[2])), ...(m ? { m } : {}) })).filter((s) => colors[s.c] && s.w > 0 && s.w <= 60 && s.p.length);
  try {
    return JSON.parse(text).filter((d) => d && d.v === 1 && Array.isArray(d.s)).map((d) => ({ p: papers.some((x) => x[0] === d.p) ? d.p : "", s: [...lines(d.h, marks, 1), ...lines(d.s, inks)] }));
  } catch (e) {
    return [];
  }
}
function writeDrawings(list) {
  const full = list.filter((d) => d.s.length), rows = (d, m) => d.s.filter((s) => !!s.m === m).map((s) => [s.c, s.w, packPoints(s.p)]);
  return full.length ? JSON.stringify(full.map((d) => {
    const h = rows(d, true);
    return { v: 1, ...(d.p ? { p: d.p } : {}), ...(h.length ? { h } : {}), s: rows(d, false) };
  })) : "";
}
/** Kâğıdın çizgileri; noktalı kâğıtta her nokta yuvarlak uçlu sıfır boylu çizgidir. */
function paperPath(kind) {
  let d = "";
  if (kind === "cizgili") for (let y = 120; y < DH; y += 60) d += "M0 " + y + "H" + DW;
  if (kind === "kareli") {
    for (let x = PAPER_STEP; x < DW; x += PAPER_STEP) d += "M" + x + " 0V" + DH;
    for (let y = PAPER_STEP; y < DH; y += PAPER_STEP) d += "M0 " + y + "H" + DW;
  }
  if (kind === "noktali") for (let y = PAPER_STEP; y < DH; y += PAPER_STEP) for (let x = PAPER_STEP; x < DW; x += PAPER_STEP) d += "M" + x + " " + y + "h.1";
  return d;
}
const paperWidth = (kind) => kind === "noktali" ? 7 : 2;
/** Çizim sırası: önce fosforlu, üstüne mürekkep. */
const inOrder = (strokes) => strokes.filter((s) => s.m).concat(strokes.filter((s) => !s.m));
function drawingSvg(page) {
  const line = (d, color, w, more = "") => '<path d="' + d + '" fill="none" stroke="' + color + '" stroke-width="' + w + '" stroke-linecap="round" stroke-linejoin="round"' + more + "/>";
  return '<svg class="drawing" viewBox="0 0 ' + DW + " " + DH + '" aria-hidden="true">' + (page.p ? '<g class="ruled">' + line(paperPath(page.p), PAPER_INK, paperWidth(page.p)) + "</g>" : "") + inOrder(page.s).map((s) => line(strokePath(s.p), (s.m ? marks : inks)[s.c], s.w, s.m ? ' stroke-opacity="' + MARK_ALPHA + '"' : "")).join("") + "</svg>";
}

/* ---- Çizim ekranı ---- */
let pad = null, lastPaper = "";
function openPad(index = -1) {
  const page = index >= 0 ? draft.draws[index] : { p: lastPaper, s: [] };
  pad = { index, paper: page.p, strokes: page.s, history: [], color: 0, mark: 0, size: 1, tool: "pen", w: DW, h: DH, pdf: null, live: null, pen: false, changed: false, view: { k: 1, x: 0, y: 0 }, touches: new Map(), pinch: null };
  drawPad();
}
/** PDF, aynı çizim ekranında açılır: altta sayfanın resmi durur, çizgiler sayfa sayfa saklanır. El aracıyla sayfa kaydırılır ve çevrilir. */
function openPdf(id) {
  const f = draft.files.find((x) => x.id === id), ink = {};
  if (!f) return;
  for (const [n, page] of Object.entries(f.ink || {})) ink[n] = (readDrawings(JSON.stringify([page]))[0] || { s: [] }).s;
  pad = { index: -2, paper: "", strokes: [], history: [], color: 2, mark: 0, size: 0, tool: "hand", w: DW, h: DH, pdf: { id, name: f.name, pages: f.pages, page: 0, ink, image: null }, live: null, pen: false, changed: false, view: { k: 1, x: 0, y: 0 }, touches: new Map(), pinch: null };
  drawPad();
  pdfPage(0);
}
function pdfPage(n) {
  const d = pad.pdf;
  if (d.image || d.wait) keepPage();
  d.page = Math.max(0, Math.min(d.pages - 1, n));
  d.image = null;
  const image = d.wait = new Image();
  pad.strokes = [];
  pad.history = [];
  pad.view = { k: 1, x: 0, y: 0 };
  image.onload = () => {
    if (!pad || pad.pdf !== d || d.wait !== image) return;
    // Çizim kutusu sayfayla aynı oranda, en çok 1000 x 1400 birimdir; PdfWrite.box ile aynı.
    const k = Math.min(DW / image.naturalWidth, DH / image.naturalHeight);
    pad.w = image.naturalWidth * k;
    pad.h = image.naturalHeight * k;
    d.image = image;
    d.wait = null;
    pad.strokes = d.ink[d.page] || [];
    if (modal === "draw") drawPad();
  };
  image.onerror = () => { if (pad && pad.pdf === d && d.wait === image) { d.wait = null; notify(L("Sayfa açılamadı.")); } };
  image.src = "ek/" + d.id + ".p" + d.page;
  drawPad();
}
/** Açık sayfanın çizgilerini PDF'nin çizimlerine yazar. Sayfa daha yüklenmediyse dokunmaz. */
function keepPage() {
  const d = pad.pdf;
  if (!d.image) return;
  if (pad.strokes.length) d.ink[d.page] = pad.strokes;
  else delete d.ink[d.page];
}
function pdfInk() {
  keepPage();
  const out = {};
  for (const [n, strokes] of Object.entries(pad.pdf.ink)) if (strokes.length) out[n] = JSON.parse(writeDrawings([{ p: "", s: strokes }]))[0];
  return Object.keys(out).length ? out : null;
}
function pdfBar() {
  const d = pad.pdf, step = (id, icon, label, off) => '<button class="ib" data-a="padPage" data-id="' + id + '" aria-label="' + label + '" ' + (off ? "disabled" : "") + ">" + ico(icon, 24) + "</button>";
  return '<div class="pad-papers pdf-bar">' + step(d.page - 1, "back", L("Önceki sayfa"), d.page === 0) + (d.pages > 1 ? '<input id="pdfPage" type="range" min="1" max="' + d.pages + '" value="' + (d.page + 1) + '" aria-label="' + L("Sayfa") + '">' : "<span></span>") + '<span class="pdf-no">' + (d.page + 1) + " / " + d.pages + "</span>" + step(d.page + 1, "right", L("Sonraki sayfa"), d.page === d.pages - 1) + "</div>";
}
function drawPad() {
  modal = "draw";
  overlay.hidden = false;
  const marking = pad.tool === "mark", tool = (a, id, label, on, body) => '<button class="tool ' + (on ? "on" : "") + '" data-a="' + a + '" data-id="' + id + '" aria-label="' + label + '" aria-pressed="' + !!on + '">' + body + "</button>";
  const colors = (marking ? marks : inks).map((c, i) => tool("padInk", i, (marking ? markNames : inkNames)[i], ["pen", "mark"].includes(pad.tool) && (marking ? pad.mark : pad.color) === i, '<i class="ink" style="background:' + c + '"></i>')).join("");
  overlay.innerHTML = '<section class="sheet editor pad" role="dialog" aria-modal="true" aria-label="' + L("Çizim") + '"><div class="edbar"><button class="ib" data-a="close" aria-label="' + L("Geri") + '">' + ico("back") + '</button><span class="ed-name">' + (pad.pdf ? esc(pad.pdf.name || "PDF") : L("Çizim")) + '</span>' + (pad.pdf && !draft.toVault && !draft.fromVault ? '<button class="ib" data-a="padShare" aria-label="' + L("PDF'yi paylaş") + '">' + ico("share", 23) + "</button>" : "") + '<button class="save green" data-a="padSave">' + ico("check", 20) + (pad.index === -1 ? L("Ekle") : L("Tamam")) + '</button></div>' + (pad.pdf ? pdfBar() : '<div class="pad-papers" role="group" aria-label="' + L("Kâğıt") + '">' + papers.map(([id, name]) => '<button class="pill ' + (pad.paper === id ? "on" : "") + '" data-a="padPaper" data-id="' + id + '" aria-pressed="' + (pad.paper === id) + '">' + name + "</button>").join("") + '</div>') + '<div class="pad-stage"><canvas id="pad" aria-label="' + L("Çizim alanı") + '"></canvas><button class="pill pad-fit" data-a="padFit" hidden></button></div><div class="pad-tools"><div class="pad-row">' + colors + '</div><div class="pad-row">' + (pad.pdf ? tool("padHand", "", L("Kaydır ve sayfa çevir"), pad.tool === "hand", ico("hand", 25)) : "") + (pad.pdf ? penSizes.slice(0, 2) : penSizes).map((s, i) => tool("padSize", i, penNames[i], pad.tool === "pen" && pad.size === i, '<i class="nib" style="width:' + (6 + i * 7) + "px;height:" + (6 + i * 7) + 'px"></i>')).join("") + tool("padMark", "", L("Fosforlu kalem"), marking, '<i class="marker" style="background:' + marks[pad.mark] + '"></i>') + tool("padErase", "", L("Silgi"), pad.tool === "erase", ico("eraser", 25)) + '<button class="tool" data-a="padUndo" aria-label="' + L("Geri al") + '" ' + (pad.history.length ? "" : "disabled") + ">" + ico("undo", 25) + "</button></div></div></section>";
  const canvas = $("#pad");
  pad.touches.clear();
  pad.pinch = null;
  fitPad();
  const range = $("#pdfPage");
  if (range) range.addEventListener("change", () => pdfPage(Number(range.value) - 1));
  canvas.addEventListener("pointerdown", padDown);
  canvas.addEventListener("pointermove", padMove);
  canvas.addEventListener("pointerup", padUp);
  canvas.addEventListener("pointercancel", padUp);
}
function fitPad() {
  const canvas = $("#pad"), box = canvas && canvas.parentElement;
  if (!box) return;
  const w = Math.min(box.clientWidth, box.clientHeight * pad.w / pad.h), ratio = Math.min(window.devicePixelRatio || 1, 2.5);
  canvas.style.width = w + "px";
  canvas.style.height = w * pad.h / pad.w + "px";
  canvas.width = Math.round(w * ratio);
  canvas.height = Math.round(w * ratio * pad.h / pad.w);
  paintPad();
}
function paintPad() {
  const canvas = $("#pad"), g = canvas.getContext("2d"), v = pad.view, k = canvas.width / pad.w * v.k, fit = $(".pad-fit");
  g.setTransform(1, 0, 0, 1, 0, 0);
  g.clearRect(0, 0, canvas.width, canvas.height);
  g.setTransform(k, 0, 0, k, -v.x * k, -v.y * k);
  g.lineCap = g.lineJoin = "round";
  if (pad.pdf) {
    g.fillStyle = "#ffffff";
    g.fillRect(0, 0, pad.w, pad.h);
    if (pad.pdf.image) g.drawImage(pad.pdf.image, 0, 0, pad.w, pad.h);
  }
  if (pad.paper) {
    g.strokeStyle = PAPER_INK;
    g.lineWidth = paperWidth(pad.paper);
    g.stroke(new Path2D(paperPath(pad.paper)));
  }
  for (const s of inOrder(pad.live ? pad.strokes.concat(pad.live) : pad.strokes)) {
    g.globalAlpha = s.m ? MARK_ALPHA : 1;
    g.strokeStyle = (s.m ? marks : inks)[s.c];
    g.lineWidth = s.w;
    g.stroke(new Path2D(strokePath(s.p)));
  }
  g.globalAlpha = 1;
  fit.hidden = v.k === 1;
  fit.textContent = L("Tam sayfa");
}
/** Görünümü sayfanın içinde tutar: x ve y sol üst köşenin sayfadaki yeridir. */
function setView(k, x, y) {
  k = Math.max(1, Math.min(5, k));
  if (k < 1.04) k = 1;
  pad.view = { k, x: Math.max(0, Math.min(pad.w - pad.w / k, x)), y: Math.max(0, Math.min(pad.h - pad.h / k, y)) };
  paintPad();
}
/** İki parmağın ortası ve açıklığı, ekran pikseli olarak. */
function pinchNow() {
  const r = $("#pad").getBoundingClientRect(), [a, b] = [...pad.touches.values()];
  return { x: (a[0] + b[0]) / 2 - r.left, y: (a[1] + b[1]) / 2 - r.top, d: Math.max(20, Math.hypot(a[0] - b[0], a[1] - b[1])), unit: pad.w / r.width };
}
function startPinch() {
  // İlk parmağın bıraktığı yarım çizgi ya da silme geri alınır.
  if (pad.wiping) pad.strokes = pad.wiping;
  pad.live = pad.wiping = pad.drag = pad.id = null;
  const at = pinchNow(), v = pad.view;
  pad.pinch = { d: at.d, k: v.k, x: v.x + at.x * at.unit / v.k, y: v.y + at.y * at.unit / v.k };
  paintPad();
}
function padPoint(e) {
  const r = $("#pad").getBoundingClientRect(), fix = (v, max) => Math.max(0, Math.min(max, Math.round(v))), v = pad.view;
  return [fix(v.x + (e.clientX - r.left) * pad.w / r.width / v.k, Math.floor(pad.w)), fix(v.y + (e.clientY - r.top) * pad.h / r.height / v.k, Math.floor(pad.h))];
}
function padDown(e) {
  if (e.pointerType === "pen") pad.pen = true;
  if (e.pointerType === "touch" && !(pad.pen && (pad.live || pad.wiping))) {
    pad.touches.set(e.pointerId, [e.clientX, e.clientY]);
    if (pad.touches.size === 2) {
      e.preventDefault();
      startPinch();
    }
    if (pad.touches.size > 1) return;
  }
  // Kalem kullanan birinin ekrana değen eli çizgi bırakmasın.
  if (pad.live || pad.wiping || pad.pinch || pad.pen && e.pointerType === "touch" && pad.tool !== "hand") return;
  e.preventDefault();
  $("#pad").setPointerCapture(e.pointerId);
  pad.id = e.pointerId;
  if (pad.pdf && !pad.pdf.image) return;
  if (pad.tool === "hand" && e.pointerType !== "pen") {
    pad.drag = { x: e.clientX, y: e.clientY, view: pad.view };
    return;
  }
  if (pad.tool === "erase" || e.buttons & 32) {
    pad.wiping = pad.strokes;
    wipe(padPoint(e));
    return;
  }
  pad.live = pad.tool === "mark" ? { c: pad.mark, w: MARK_SIZE, p: padPoint(e), m: 1 } : { c: pad.color, w: penSizes[pad.size], p: padPoint(e) };
  paintPad();
}
function padMove(e) {
  if (pad.touches.has(e.pointerId)) pad.touches.set(e.pointerId, [e.clientX, e.clientY]);
  if (pad.pinch) {
    if (pad.touches.size > 1) {
      const at = pinchNow(), k = Math.max(1, Math.min(5, pad.pinch.k * at.d / pad.pinch.d));
      setView(k, pad.pinch.x - at.x * at.unit / k, pad.pinch.y - at.y * at.unit / k);
    }
    return;
  }
  if (pad.drag && e.pointerId === pad.id) {
    const unit = pad.w / $("#pad").getBoundingClientRect().width / pad.drag.view.k;
    if (pad.drag.view.k > 1) setView(pad.drag.view.k, pad.drag.view.x - (e.clientX - pad.drag.x) * unit, pad.drag.view.y - (e.clientY - pad.drag.y) * unit);
    return;
  }
  if (e.pointerId !== pad.id || !pad.live && !pad.wiping) return;
  const events = e.getCoalescedEvents ? e.getCoalescedEvents() : [];
  for (const one of events.length ? events : [e]) {
    const at = padPoint(one);
    if (pad.wiping) wipe(at);
    else {
      const p = pad.live.p, n = p.length;
      if (Math.hypot(at[0] - p[n - 2], at[1] - p[n - 1]) >= 2 / pad.view.k) p.push(at[0], at[1]);
    }
  }
  if (pad.live) paintPad();
}
function padUp(e) {
  pad.touches.delete(e.pointerId);
  // Büyütme, iki parmak da kalkınca biter; kalan parmak çizgi bırakmaz.
  if (pad.pinch) {
    if (!pad.touches.size) pad.pinch = null;
    return;
  }
  if (e.pointerId !== pad.id) return;
  if (pad.drag) {
    const dx = e.clientX - pad.drag.x, dy = e.clientY - pad.drag.y, whole = pad.drag.view.k === 1;
    pad.drag = pad.id = null;
    if (whole && e.type === "pointerup" && Math.abs(dx) > 50 && Math.abs(dx) > 1.5 * Math.abs(dy)) {
      const next = pad.pdf.page + (dx < 0 ? 1 : -1);
      if (next >= 0 && next < pad.pdf.pages) pdfPage(next);
    }
    return;
  }
  if (e.type === "pointerup") padMove(e); // hızlı çizgide parmağın kalktığı yer son hareketten ileride olabilir
  pad.id = null;
  if (pad.wiping) {
    if (pad.wiping !== pad.strokes) remember(pad.wiping);
    pad.wiping = null;
  } else if (pad.live) {
    const s = pad.live;
    pad.live = null;
    remember(pad.strokes);
    pad.strokes = pad.strokes.concat({ ...s, p: thin(s.p, 1.3 / pad.view.k) });
    paintPad();
  }
}
function remember(strokes) {
  pad.history.push(strokes);
  pad.changed = true;
  $('[data-a="padUndo"]').disabled = false;
}
/** Silgi değdiği çizginin tamamını kaldırır. */
function wipe([x, y]) {
  const left = pad.strokes.filter((s) => {
    const reach = 20 / pad.view.k + s.w / 2, p = s.p;
    if (p.length === 2) return Math.hypot(p[0] - x, p[1] - y) > reach;
    for (let i = 2; i < p.length; i += 2) {
      const dx = p[i] - p[i - 2], dy = p[i + 1] - p[i - 1], len = dx * dx + dy * dy, t = len ? Math.max(0, Math.min(1, ((x - p[i - 2]) * dx + (y - p[i - 1]) * dy) / len)) : 0;
      if (Math.hypot(p[i - 2] + t * dx - x, p[i - 1] + t * dy - y) <= reach) return false;
    }
    return true;
  });
  if (left.length !== pad.strokes.length) {
    pad.strokes = left;
    paintPad();
  }
}
function padAct(a, id) {
  switch (a) {
    case "padPaper":
      if (pad.paper !== id) {
        pad.paper = lastPaper = id;
        if (pad.strokes.length) pad.changed = true;
      }
      drawPad();
      break;
    case "padFit":
      setView(1, 0, 0);
      break;
    case "padInk":
      if (pad.tool === "mark") pad.mark = Number(id);
      else {
        pad.color = Number(id);
        pad.tool = "pen";
      }
      drawPad();
      break;
    case "padSize":
      pad.size = Number(id);
      pad.tool = "pen";
      drawPad();
      break;
    case "padHand": pad.tool = "hand"; drawPad(); break;
    case "padPage": pdfPage(Number(id)); break;
    case "padShare": command("pdfShare:" + JSON.stringify({ id: pad.pdf.id, name: pad.pdf.name, ink: pdfInk() })); break;
    case "padMark": case "padErase": {
      const next = a === "padMark" ? "mark" : "erase";
      pad.tool = pad.tool === next ? "pen" : next;
      drawPad();
      break;
    }
    case "padUndo":
      if (pad.history.length) pad.strokes = pad.history.pop();
      pad.changed = true;
      drawPad();
      break;
    case "padSave": {
      if (pad.pdf) {
        const ink = pdfInk();
        if (ink && JSON.stringify(ink).length > INK_LIMIT) {
          notify(L("Bu PDF'deki çizimler çok ayrıntılı. PDF'yi yeni bir nota ekleyip oradan devam et."));
          return;
        }
        if (pad.changed) {
          draft.files = draft.files.map((f) => {
            if (f.id !== pad.pdf.id) return f;
            const { ink: old, ...rest } = f;
            return ink ? { ...rest, ink } : rest;
          });
          dirty = true;
        }
        pad = null;
        drawNote();
        break;
      }
      const next = draft.draws.slice(), page = { p: pad.paper, s: pad.strokes };
      if (pad.index < 0) next.push(page);
      else next[pad.index] = page;
      if (!pad.strokes.length && pad.index < 0) {
        notify(L("Önce bir şey çiz."));
        return;
      }
      if (writeDrawings(next).length > DRAW_LIMIT) {
        notify(L("Bu nota daha fazla çizim sığmıyor. Kalanını yeni bir nota çiz."));
        return;
      }
      draft.draws = next.filter((d) => d.s.length);
      if (pad.changed) dirty = true;
      pad = null;
      drawNote();
      break;
    }
  }
}
function leavePad() {
  if (!pad.changed || !pad.strokes.length && pad.index === -1) {
    pad = null;
    drawNote();
    return;
  }
  confirmBox(L("Çizimden çıkılsın mı?"), L("Eklemeden çıkarsan bu ekranda çizdiklerin kaybolur."), () => {
    pad = null;
    drawNote();
  }, drawPad, L("Eklemeden çık"));
}
window.addEventListener("resize", () => { if (typeof modal !== "undefined" && modal === "draw" && pad) fitPad(); });
