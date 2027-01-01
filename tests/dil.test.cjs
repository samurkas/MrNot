// Ekrandaki her yazının İngilizcesi var mı, yer tutucular ({0}, {1}) tutuyor mu, İngilizcede Türkçe harf kalmış mı? Kullanım: node tests/dil.test.cjs
const fs = require("fs"), path = require("path"), A = path.join(__dirname, "../app/src/main/assets"), J = path.join(__dirname, "../app/src/main/java/app/katman/notes");
const en = JSON.parse(fs.readFileSync(A + "/dil/en.json", "utf8")), used = new Map(), bad = [];
const read = (dir, ext) => fs.readdirSync(dir).filter(f => f.endsWith(ext)).map(f => [f, fs.readFileSync(path.join(dir, f), "utf8")]);
for (const [f, s] of [...read(A, ".js"), ...read(J, ".java")]) for (const m of s.matchAll(/\b(?:L|Ln|Dil\.t|Dil\.n)\(\s*(?:[\w.$()+\-\[\] ]+,\s*)?("(?:[^"\\\n]|\\.)*")/g)) { let k; try { k = JSON.parse(m[1]); } catch { continue; } used.set(k, f); }
const slots = s => [...new Set(s.match(/\{\d\}/g) || [])].sort().join();
const ok = new Set(["members"]);
for (const [k, f] of used) if (!(k in en) && !ok.has(k) && /\p{L}{2}/u.test(k)) bad.push(`çevirisi yok (${f}): ${k}`);
for (const [k, v] of Object.entries(en)) {
  for (const p of v.split("|")) if (slots(p) !== slots(k) && !(v.includes("|") && slots(k).replace("{0}", "").replace(/^,/, "") === slots(p).replace("{0}", "").replace(/^,/, ""))) bad.push(`yer tutucu: ${k} → ${v}`);
  if (/[çğıöşüÇĞİÖŞÜ]/.test(v) && !/Türkçe/.test(v)) bad.push(`Türkçe harf: ${k} → ${v}`);
}
if (bad.length) { console.log(bad.join("\n")); process.exit(1); }
console.log(`GEÇTİ: ${used.size} yazının hepsinin İngilizcesi var, sözlükte ${Object.keys(en).length} yazı`);
