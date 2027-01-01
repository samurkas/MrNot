"use strict";
/* Ekran yazılarının dili. Kodda Türkçe yazı durur, L() seçili dildeki karşılığını verir (dil/en.json, Java ile ortak).
   Saklanan değerler (etiket adı gibi) Türkçe kalır, gösterilirken L() ile çevrilir. */
const DIL = (() => { try { return JSON.parse(window.Katman.texts()); } catch (e) { return {}; } })();
const EN = !!DIL.words, LOC = EN ? DIL.locale || "en-US" : "tr-TR", H12 = EN && !!DIL.h12;
document.documentElement.lang = EN ? "en" : "tr";
const fill = (s, x) => s.replace(/\{(\d)\}/g, (all, i) => i < x.length ? x[i] : all);
function L(tr, ...x) { return fill(EN && DIL.words[tr] || tr, x); }
/** Sayılı yazı: İngilizcesi "1 task|{0} tasks" gibi tekil ve çoğul ayrı yazılır. */
function Ln(n, tr, ...x) {
  const s = EN && DIL.words[tr] || tr, i = s.indexOf("|");
  return fill(i < 0 ? s : n === 1 ? s.slice(0, i) : s.slice(i + 1), [n, ...x]);
}
/** Görevin saati: "19:00", İngilizcede telefon 12 saatlikse "7:00 PM". */
function clockOf(t) {
  if (!H12 || !/^\d\d:\d\d$/.test(t || "")) return t || "";
  const h = Number(t.slice(0, 2));
  return (h % 12 || 12) + t.slice(2) + (h < 12 ? " AM" : " PM");
}
