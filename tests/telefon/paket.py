"""Play paketini (AAB) denetler: sürüm, işlemci türleri, 16 KB sayfa hizası, R8 oranı, izinler. Kullanım: paket.py uygulama.aab bundletool.jar"""
import json, os, re, struct, subprocess, sys, zipfile
aab, tool = sys.argv[1:3]; z = zipfile.ZipFile(aab); bad = []
def run(*a): return subprocess.run(["java", "-jar", tool, *a], capture_output=True, text=True, check=True).stdout
m = run("dump", "manifest", "--bundle=" + aab)
print("sürüm  ", re.search(r'versionName="([^"]+)"', m).group(1), re.search(r'versionCode="(\d+)"', m).group(1), "hedef", re.search(r'targetSdkVersion="(\d+)"', m).group(1), "en az", re.search(r'minSdkVersion="(\d+)"', m).group(1))
print("izinler", " ".join(sorted(x.split(".")[-1] for x in re.findall(r'<uses-permission[^>]*android:name="([^"]+)"', m))))
if 'debuggable="true"' in m or 'usesCleartextTraffic="true"' in m or "DenemeKomut" in m: bad.append("deneme ayarı yayında")
abi = {}
for i in z.infolist():
    p = i.filename.split("/")
    if not i.filename.startswith("base/lib/") or not p[-1].endswith(".so"): continue
    d = z.read(i); abi.setdefault(p[2], []).append(p[-1])
    if d[4] != 2: continue                              # 16 KB kuralı yalnızca 64 bit için
    off, = struct.unpack_from("<Q", d, 32); size, n = struct.unpack_from("<HH", d, 54)
    al = [struct.unpack_from("<Q", d, off + k * size + 48)[0] for k in range(n) if struct.unpack_from("<I", d, off + k * size)[0] == 1]
    if min(al) < 16384: bad.append(f"{i.filename} hizası {min(al)}")
print("işlemci", {k: len(v) for k, v in sorted(abi.items())})
if set(abi) != {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}: bad.append("işlemci türü eksik: " + str(sorted(abi)))
c = run("dump", "config", "--bundle=" + aab); print("hiza   ", re.findall(r"PAGE_ALIGNMENT_\w+", c))
if "PAGE_ALIGNMENT_16K" not in c: bad.append("paket 16 KB hizalı değil")
s = json.loads(z.read("BUNDLE-METADATA/com.android.tools/r8.json"))["stats"]; print("R8     ", {k[2:-10]: round(100 - v, 1) for k, v in s.items()})
print("simge  ", sum(i.compress_size for i in z.infolist() if "debugsymbols" in i.filename) // 1000000, "MB; dex", sum(i.file_size for i in z.infolist() if i.filename.startswith("base/dex/")) // 1000, "KB; aab", os.path.getsize(aab) // 1000000, "MB")
if any(re.search(r"\.(jks|keystore|pem)$", i.filename) for i in z.infolist()): bad.append("anahtar dosyası")
subprocess.run(["java", "-jar", tool, "validate", "--bundle=" + aab], check=True, stdout=subprocess.DEVNULL)
print("HATA    " + "; ".join(bad) if bad else "GEÇTİ   paket denetimi"); sys.exit(bool(bad))
