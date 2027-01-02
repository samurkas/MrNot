"""2.2'nin yeniliklerini sanal telefonda dolaşır: kâğıt, fosforlu kalem, soru kartları, PDF ekleme, üstüne yazma, paylaşma.
Kullanım: python3 tests/telefon/defter.py YENI.apk CIKTI_KLASORU"""
import pathlib
exec(compile(pathlib.Path(__file__).with_name("asistan.py").read_text(encoding="utf-8").split("\nNOTES = ")[0], "asistan.py", "exec"))
W = H = 0
def box(pattern): return [int(v) for v in re.findall(r"\d+", see(pattern)["bounds"])]
def stroke(a, b, c, d, ms=500):                          # çizim alanının oranlarıyla
    x, y, X, Y = box("^Çizim alanı$"); w, h = X - x, Y - y; sh(f"input swipe {int(x+a*w)} {int(y+b*h)} {int(x+c*w)} {int(y+d*h)} {ms}"); time.sleep(.6)
def fields():                                          # WebView alan adlarını vermez: yukarıdan aşağı sıralanır
    see("^Kaydet"); return sorted((n for n in nodes() if n["class"] == "android.widget.EditText"), key=lambda n: int(re.findall(r"\d+", n["bounds"])[1]))
def title(text): touch(fields()[0]); sh("input text '" + text.replace(" ", "%s") + "'"); time.sleep(.6)
def setup():
    global W, H
    sh("settings put global animator_duration_scale 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    adb("install", "-r", "-g", APK, timeout=180); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales tr", ok=False)
    adb("push", str(pathlib.Path(__file__).with_name("ornek.pdf")), "/sdcard/Download/Ders-4.pdf"); sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/Ders-4.pdf", ok=False); start(); see("Çalışma masam", 40)
def page():
    tap("^Not yaz"); title("Matematik"); hide(); tap("^Ekle"); tap("Kalemle çiz"); tap("^Kareli$"); time.sleep(.5)
    stroke(.15, .2, .8, .25); stroke(.2, .5, .5, .8); stroke(.5, .8, .85, .45); tap("Fosforlu kalem"); tap("^Yeşil$"); stroke(.12, .22, .82, .26); snap("kareli")
    for n in ("Noktalı", "Çizgili"): tap("^" + n + "$"); time.sleep(.5); snap(n)
    tap("^Kareli$"); tap("^Ekle$"); see("Çizimi aç"); snap("notta"); tap("^Kaydet"); time.sleep(1); home(); see("Matematik"); tap("Matematik"); tap("Çizimi aç"); see("Nottan kaldır"); snap("yeniden")
def cards():
    home(); tap("Matematik"); tap("Kendini sına"); see("Henüz kart yok")
    for q, a in (("Turevin tanimi nedir", "Limit"), ("Integral neyi bulur", "Alani")):
        tap("Kartı kendim yazayım|^Kart ekle"); f = fields(); assert len(f) == 2, f"alan sayısı {len(f)}"
        touch(f[0]); sh("input text '" + q.replace(" ", "%s") + "'"); hide(); touch(fields()[1]); sh(f"input text '{a}'"); time.sleep(.5); hide(); tap("^Kaydet")
    see("Başla, 2 kart"); snap("kartlar")
def quiz():
    tap("Başla, 2 kart"); tap("Cevabı göster"); snap("cevap"); tap("Tekrar sor"); tap("Cevabı göster"); tap("^Bildim"); tap("Cevabı göster"); tap("^Bildim"); see("2 karttan 1 tanesini"); snap("bitti"); tap("^Tamam"); see("2 kart"); home()
def pdf():
    tap("^Not yaz"); title("Veri yapilari"); hide(); tap("^Ekle"); tap("PDF ekle"); time.sleep(4); snap("secici")
    n = find("Ders-4", 8)
    if not n:                                           # seçici son dosyaları boş gösterebilir: İndirilenler'e gidilir
        tap("Show roots|Kök|navigation|menü", 8); tap("^Downloads|^İndirilenler"); time.sleep(2); n = see("Ders-4", 12)
    touch(n); see("3 sayfa", 25); snap("notta-pdf")
def write_on():
    tap("PDF'yi aç"); see("1 / 3", 15); time.sleep(3); snap("sayfa-1"); tap("^İnce kalem$"); stroke(.1, .55, .8, .6); tap("Fosforlu kalem"); stroke(.08, .1, .6, .1); snap("ustune")
    tap("Sonraki sayfa"); see("2 / 3"); time.sleep(3); tap("^İnce kalem$"); tap("^Mavi$"); stroke(.2, .8, .8, .7); snap("yatay")
    tap("Kaydır ve sayfa çevir"); stroke(.8, .5, .2, .5, 250); see("3 / 3"); time.sleep(2); stroke(.2, .5, .8, .5, 250); see("2 / 3"); time.sleep(3); snap("geri-dondu")
def share():
    tap("PDF'yi paylaş"); time.sleep(8); snap("paylas"); adb("root", ok=False); time.sleep(3); f = sh(f"find /data/data/{PKG}/cache/foto -name '*.pdf'", ok=False).split("\n")[0].strip(); assert f.endswith("Ders-4.pdf"), "dosya: " + f
    d = adb("exec-out", "cat", f, raw=True); assert d.startswith(b"%PDF-") and d.rstrip().endswith(b"%%EOF"), repr(d[:150]); (OUT / "paylasilan.pdf").write_bytes(d); left = sh(f"ls /data/data/{PKG}/no_backup", ok=False); assert ".tmp" not in left, left; sh("input keyevent 4"); time.sleep(1); return f"{(OUT / 'paylasilan.pdf').stat().st_size} bayt"
def keep():
    tap("^Tamam$"); see("2 sayfada çizim"); tap("^Kaydet"); time.sleep(1); home(); tap("Veri yapilari"); see("2 sayfada çizim"); tap("PDF'yi aç"); time.sleep(4); snap("yeniden-pdf")
def turn():                                              # ekran dönünce sayfa ve çizgiler yerinde
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(4); snap("yan"); see("1 / 3"); sh("settings put system user_rotation 0"); time.sleep(3); see("1 / 3")
for a, b in [("Kurulum", setup), ("Defter sayfası", page), ("Kart yazma", cards), ("Kendini sına", quiz), ("PDF ekleme", pdf), ("PDF üstüne yazma", write_on), ("PDF paylaşma", share), ("PDF kaydetme", keep), ("Ekranı döndürme", turn)]: step(a, b)
bad = [n for n, e in results if e]; (OUT / "defter-log.txt").write_text(adb("logcat", "-d", "-s", "MrNot", "chromium", "AndroidRuntime", ok=False)); print(f"{len(results)-len(bad)}/{len(results)} adım geçti"); sys.exit(1 if bad else 0)
