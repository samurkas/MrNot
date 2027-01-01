"use strict";
/* Kalemle çizim. Kayıt biçimi Drawing.java ile aynıdır: [{"v":1,"s":[[renk,kalınlık,"noktalar"],...]},...] */
const DW = 1000, DH = 1400, DCODE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
const inks = ["#1f2b26", "#2464c4", "#cf3f34", "#22804f", "#d98a12", "#8446b8"];
const inkNames = [L("Siyah"), L("Mavi"), L("Kırmızı"), L("Yeşil"), L("Turuncu"), L("Mor")];
const penSizes = [5, 11, 24], penNames = [L("İnce kalem"), L("Orta kalem"), L("Kalın kalem")];
const DRAW_LIMIT = 200000, MAX_DRAWS = 10;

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
  try {
    return JSON.parse(text).filter((d) => d && d.v === 1 && Array.isArray(d.s)).map((d) => d.s.map((r) => ({ c: Number(r[0]), w: Number(r[1]), p: unpackPoints(String(r[2])) })).filter((s) => inks[s.c] && s.w > 0 && s.w <= 60 && s.p.length));
  } catch (e) {
    return [];
  }
}
function writeDrawings(list) {
  const full = list.filter((d) => d.length);
  return full.length ? JSON.stringify(full.map((d) => ({ v: 1, s: d.map((s) => [s.c, s.w, packPoints(s.p)]) }))) : "";
}
function drawingSvg(strokes) {
  return '<svg class="drawing" viewBox="0 0 ' + DW + " " + DH + '" aria-hidden="true">' + strokes.map((s) => '<path d="' + strokePath(s.p) + '" fill="none" stroke="' + inks[s.c] + '" stroke-width="' + s.w + '" stroke-linecap="round" stroke-linejoin="round"/>').join("") + "</svg>";
}

/* ---- Çizim ekranı ---- */
let pad = null;
function openPad(index = -1) {
  pad = { index, strokes: index >= 0 ? draft.draws[index] : [], history: [], color: 0, size: 1, erase: false, live: null, pen: false, changed: false };
  drawPad();
}
function drawPad() {
  modal = "draw";
  overlay.hidden = false;
  const tool = (a, id, label, on, body) => '<button class="tool ' + (on ? "on" : "") + '" data-a="' + a + '" data-id="' + id + '" aria-label="' + label + '" aria-pressed="' + !!on + '">' + body + "</button>";
  overlay.innerHTML = '<section class="sheet editor pad" role="dialog" aria-modal="true" aria-label="' + L("Çizim") + '"><div class="edbar"><button class="ib" data-a="close" aria-label="' + L("Geri") + '">' + ico("back") + '</button><span class="ed-name">' + L("Çizim") + '</span><button class="save green" data-a="padSave">' + ico("check", 20) + (pad.index < 0 ? L("Ekle") : L("Tamam")) + '</button></div><div class="pad-stage"><canvas id="pad" aria-label="' + L("Çizim alanı") + '"></canvas></div><div class="pad-tools"><div class="pad-row">' + inks.map((c, i) => tool("padInk", i, inkNames[i], !pad.erase && pad.color === i, '<i class="ink" style="background:' + c + '"></i>')).join("") + '</div><div class="pad-row">' + penSizes.map((s, i) => tool("padSize", i, penNames[i], !pad.erase && pad.size === i, '<i class="nib" style="width:' + (6 + i * 7) + "px;height:" + (6 + i * 7) + 'px"></i>')).join("") + tool("padErase", "", L("Silgi"), pad.erase, ico("eraser", 25)) + '<button class="tool" data-a="padUndo" aria-label="' + L("Geri al") + '" ' + (pad.history.length ? "" : "disabled") + ">" + ico("undo", 25) + "</button></div></div></section>";
  const canvas = $("#pad");
  fitPad();
  canvas.addEventListener("pointerdown", padDown);
  canvas.addEventListener("pointermove", padMove);
  canvas.addEventListener("pointerup", padUp);
  canvas.addEventListener("pointercancel", padUp);
}
function fitPad() {
  const canvas = $("#pad"), box = canvas && canvas.parentElement;
  if (!box) return;
  const w = Math.min(box.clientWidth, box.clientHeight * DW / DH), ratio = Math.min(window.devicePixelRatio || 1, 2.5);
  canvas.style.width = w + "px";
  canvas.style.height = w * DH / DW + "px";
  canvas.width = Math.round(w * ratio);
  canvas.height = Math.round(w * ratio * DH / DW);
  paintPad();
}
function paintPad() {
  const canvas = $("#pad"), g = canvas.getContext("2d");
  g.setTransform(1, 0, 0, 1, 0, 0);
  g.clearRect(0, 0, canvas.width, canvas.height);
  g.setTransform(canvas.width / DW, 0, 0, canvas.width / DW, 0, 0);
  for (const s of pad.live ? pad.strokes.concat(pad.live) : pad.strokes) {
    g.strokeStyle = inks[s.c];
    g.lineWidth = s.w;
    g.lineCap = g.lineJoin = "round";
    g.stroke(new Path2D(strokePath(s.p)));
  }
}
function padPoint(e) {
  const r = $("#pad").getBoundingClientRect(), fix = (v, max) => Math.max(0, Math.min(max, Math.round(v)));
  return [fix((e.clientX - r.left) * DW / r.width, DW), fix((e.clientY - r.top) * DH / r.height, DH)];
}
function padDown(e) {
  if (e.pointerType === "pen") pad.pen = true;
  // Kalem kullanan birinin ekrana değen eli çizgi bırakmasın.
  if (pad.live || pad.wiping || pad.pen && e.pointerType === "touch") return;
  e.preventDefault();
  $("#pad").setPointerCapture(e.pointerId);
  pad.id = e.pointerId;
  if (pad.erase || e.buttons & 32) {
    pad.wiping = pad.strokes;
    wipe(padPoint(e));
    return;
  }
  pad.live = { c: pad.color, w: penSizes[pad.size], p: padPoint(e) };
  paintPad();
}
function padMove(e) {
  if (e.pointerId !== pad.id || !pad.live && !pad.wiping) return;
  const events = e.getCoalescedEvents ? e.getCoalescedEvents() : [];
  for (const one of events.length ? events : [e]) {
    const at = padPoint(one);
    if (pad.wiping) wipe(at);
    else {
      const p = pad.live.p, n = p.length;
      if (Math.hypot(at[0] - p[n - 2], at[1] - p[n - 1]) >= 2) p.push(at[0], at[1]);
    }
  }
  if (pad.live) paintPad();
}
function padUp(e) {
  if (e.pointerId !== pad.id) return;
  if (e.type === "pointerup") padMove(e); // hızlı çizgide parmağın kalktığı yer son hareketten ileride olabilir
  pad.id = null;
  if (pad.wiping) {
    if (pad.wiping !== pad.strokes) remember(pad.wiping);
    pad.wiping = null;
  } else if (pad.live) {
    const s = pad.live;
    pad.live = null;
    remember(pad.strokes);
    pad.strokes = pad.strokes.concat({ c: s.c, w: s.w, p: thin(s.p) });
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
    const reach = 20 + s.w / 2, p = s.p;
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
    case "padInk":
      pad.color = Number(id);
      pad.erase = false;
      drawPad();
      break;
    case "padSize":
      pad.size = Number(id);
      pad.erase = false;
      drawPad();
      break;
    case "padErase":
      pad.erase = !pad.erase;
      drawPad();
      break;
    case "padUndo":
      if (pad.history.length) pad.strokes = pad.history.pop();
      pad.changed = true;
      drawPad();
      break;
    case "padSave": {
      const next = draft.draws.slice();
      if (pad.index < 0) next.push(pad.strokes);
      else next[pad.index] = pad.strokes;
      if (!pad.strokes.length && pad.index < 0) {
        notify(L("Önce bir şey çiz."));
        return;
      }
      if (writeDrawings(next).length > DRAW_LIMIT) {
        notify(L("Bu nota daha fazla çizim sığmıyor. Kalanını yeni bir nota çiz."));
        return;
      }
      draft.draws = next.filter((d) => d.length);
      if (pad.changed) dirty = true;
      pad = null;
      drawNote();
      break;
    }
  }
}
function leavePad() {
  if (!pad.changed || !pad.strokes.length && pad.index < 0) {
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
