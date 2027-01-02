"""Asistanlı deneme sürümünü emülatörde gerçek modelle dolaşır: modelsiz liste, indirme, cevap, özet, düzeltme, görev, silme.
Kullanım: python3 tests/telefon/asistan.py YENI.apk CIKTI_KLASORU   (adb ile bağlı tek cihaz, en az 6 GB bellekli)"""
import os, pathlib, re, subprocess, sys, time, traceback, xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], pathlib.Path(sys.argv[2]); OUT.mkdir(parents=True, exist_ok=True)
PKG = os.environ.get("PAKET", "app.katman.notes.plan"); results = []; shot = 0
def adb(*a, ok=True, raw=False, timeout=120):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    if ok and r.returncode: raise RuntimeError(" ".join(a)[:120] + ": " + (r.stderr or r.stdout).decode(errors="replace")[:300])
    return r.stdout if raw else r.stdout.decode(errors="replace")
sh = lambda c, **k: adb("shell", c, **k)
def snap(name):
    global shot; shot += 1
    (OUT / f"{shot:02d}-{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True, ok=False))
def nodes():
    for _ in range(6):
        sh("uiautomator dump /sdcard/u.xml", ok=False); x = adb("exec-out", "cat", "/sdcard/u.xml", ok=False)
        try: return [n.attrib for n in ET.fromstring(x[x.index("<?xml"):]).iter("node")]
        except (ValueError, ET.ParseError): time.sleep(1)
    return []
label = lambda n: (n.get("text", "") + "\n" + n.get("content-desc", "") + "\n" + n.get("hint", "")).strip()
def find(pattern, wait=15):
    end = time.time() + wait; r = re.compile(pattern, re.S)
    while True:
        hits = [n for n in nodes() if r.search(label(n)) and n["bounds"] != "[0,0][0,0]"]
        if hits: return min(hits, key=lambda n: len(label(n)))
        if time.time() > end: return None
        time.sleep(.7)
def touch(n): a, b, c, d = [int(v) for v in re.findall(r"\d+", n["bounds"])]; sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(1)
def tap(pattern, wait=15):
    n = find(pattern, wait)
    if n is None: raise AssertionError("ekranda yok: " + pattern)
    touch(n)
def see(pattern, wait=15):
    n = find(pattern, wait)
    if n is None: raise AssertionError("görünmedi: " + pattern)
    return n
def field():
    end = time.time() + 12
    while time.time() < end:
        f = [n for n in nodes() if n["class"] == "android.widget.EditText"]
        if f: return max(f, key=lambda n: (lambda b: (b[2]-b[0])*(b[3]-b[1]))([int(v) for v in re.findall(r"\d+", n["bounds"])]))
        time.sleep(.7)
    raise AssertionError("yazı alanı yok")
def write(text): touch(field()); sh("input text '" + text.replace(" ", "%s") + "'"); time.sleep(.8)
def hide():
    if "mInputShown=true" in sh("dumpsys input_method", ok=False): sh("input keyevent 4"); time.sleep(1)
def start(): sh(f"am start -W -n {PKG}/app.katman.notes.DeskActivity"); time.sleep(4)
def home(): sh("am force-stop " + PKG); start()
def texts(): return " | ".join(label(n).replace("\n", " ") for n in nodes() if n.get("text"))
def step(name, fn):
    t = time.time(); adb("logcat", "-b", "crash", "-c", ok=False)
    try: info = fn() or ""; err = ""
    except Exception as e: info, err = "", str(e) or traceback.format_exc()
    log = adb("logcat", "-d", "-b", "crash", ok=False).splitlines(); c = [x for x in log if "FATAL" in x or "Caused by" in x or "katman" in x] if any("Process: " + PKG in x or ">>> " + PKG in x for x in log) else []; snap(re.sub(r"\W+", "-", name)[:40] + ("-HATA" if err or c else ""))
    if err: (OUT / f"{shot:02d}-ekran.txt").write_text(texts())
    if c: err += " ÇÖKME: " + " / ".join(c[:14])
    results.append((name, err)); print(("GEÇTİ  " if not err else "HATA   ") + name + (": " + err if err else "") + (" → " + info if info else "") + f"  ({time.time()-t:.0f} sn)", flush=True)
    if err: home()

NOTES = ["Final programi. Fizik finali 18 Ocak saat 10:00, B Blok 204. Matematik finali 20 Ocak saat 13:30, Amfi 2.", "Ev wifi. Ag adi Cinar, sifre limon4821", "Bisiklet servisi. Zincir degisti, 850 TL tuttu, usta Ali.",
         "yarin nermin hanima aidati sor bide kapi zili bozuk onu soyle cumartesi markete ugra sut al"]
def setup():
    sh("settings put global animator_duration_scale 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0"); adb("install", "-r", "-g", APK, timeout=180); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales tr", ok=False); start()
    for t in NOTES: tap("^Not yaz"); write(t); hide(); tap("^Kaydet"); time.sleep(1)
def ask(q): tap("^Defterine sor|Defterine sor"); write(q); hide(); tap("^Sor$")
def today(): tap("^Defterine sor|Defterine sor"); tap("Bu hafta neler var"); see("Bu hafta için", 10); home()
def without():
    ask("fizik finali ne zaman"); see("Bunları buldum", 10); see("18 Ocak"); see("Asistanı indir")
def info(): tap("Asistanı indir"); see("hiçbir yere göndermez")
def download():
    t = time.time(); tap("^İndir$|Mobil veriyle şimdi|bağlanınca indir"); see("iniyor|bekleniyor", 20); time.sleep(4); snap("iniyor"); last = ""
    while time.time() - t < 900:
        s = texts(); m = re.search(r"Asistan iniyor, %\d+|denetleniyor|Wi-Fi bekleniyor|Asistan hazır|İnen dosya[^|]*|İndirme tamam[^|]*|Telefonda yer[^|]*", s); now = m.group(0) if m else "?"
        if now != last: print("   ", round(time.time() - t), "sn", now, flush=True); last = now
        if m and "bekleniyor" in now: tap("Mobil veriyle indir", 3)
        if "tamamlanamadı" in now or "bozuk" in now or "yer yok" in now: raise AssertionError(now)
        if not re.search("iniyor|denetleniyor|bekleniyor", s): break
        time.sleep(5)
    return f"{time.time()-t:.0f} sn"
def reply(done, wait=420):
    t = time.time(); last = ""; r = re.compile(done, re.S); cut = lambda s: s[s.rfind("Geri |") if "Geri |" in s else -700:][:700]
    while time.time() - t < wait:
        s = texts()
        if r.search(s): return f"{time.time()-t:.0f} sn: " + cut(s) + "  [" + " / ".join(x.split("Asistan : ")[-1] for x in adb("logcat", "-d", "-s", "Asistan", ok=False).splitlines() if "okunan" in x)[-160:] + "]"
        m = re.search(r"Okuyorum, %\d+|Cevabı yazıyorum|bakıyorum", s); now = m.group(0) if m else "?"
        if now != last: print("   ", round(time.time() - t), "sn", now, flush=True); last = now; "Okuyorum" in now and snap("okuyor")
        time.sleep(4)
    raise AssertionError("cevap gelmedi: " + cut(s) + " " + adb("logcat", "-d", "-s", "Asistan", ok=False)[-600:])
END = "Buradan buldum|bulamadım|Emin olduğum|yeterli boş|çalışamadı"
def question(q, need):
    def f():
        home(); ask(q); s = reply(END); assert re.search(need, s), s; return s
    return f
def ozel():                                             # Play'in 15 Şubat 2027 bellek sınırı bu sayıya bakar: dosyadan geri okunamayan bellek + takas
    adb("root", ok=False); time.sleep(4); adb("wait-for-device"); out = []
    for ad, p in (("model", PKG + ":asistan"), ("uygulama", PKG)):
        pid = sh("pidof " + p, ok=False).split(); d = dict(re.findall(r"(RssAnon|RssFile|VmSwap):\s+(\d+)", sh(f"cat /proc/{pid[0]}/status", ok=False))) if pid else {}
        out.append(ad + " " + ", ".join(f"{k} {int(v)//1024} MB" for k, v in d.items()))
    return "; ".join(out)
def memory(): return ozel() + "; " + " ".join(re.findall(r"TOTAL PSS:\s+\d+|TOTAL RSS:\s+\d+", sh(f"dumpsys meminfo {PKG}:asistan", ok=False))) + " KB, " + (re.findall(r"kitaplik \S+", adb("logcat", "-d", "-s", "Asistan", ok=False)) or ["?"])[-1]
def on_note(button, done):
    def f():
        home(); tap("nermin"); hide(); tap("Özetle, düzelt"); tap(button); return reply(done)
    return f
def replace(): tap("Notun yerine koy"); see("Notun düzeltildi"); snap("duzeltildi"); tap("Eski hâline döndür")
def kart():                                             # asistanın hazırladığı soru kartları
    home(); tap("^Not yaz"); write("Hucre. Mitokondri hucrede ATP uretir. Ribozom protein sentezler. Insanda 46 kromozom bulunur. Golgi paketleme ve salgi yapar. Lizozom sindirim enzimleri tasir."); hide(); tap("^Kaydet"); time.sleep(1); home(); tap("Mitokondri"); tap("Kendini sına"); tap("Asistan hazırlasın")
    s = reply(r"\d+ kartı ekle|Kart seç|çıkaramadı|çıkmadı"); tap(r"\d+ kartı ekle"); see(r"Başla, \d+ kart"); return s
def cancel():
    home(); ask("bisiklet kac para tuttu"); time.sleep(3); sh("input keyevent 4"); time.sleep(2); ask("bisiklet kac para tuttu"); s = reply(END); assert "850" in s, s; return s
def bring(pattern):                                     # satır ekranın altındaysa yavaşça kaydırır; yoğun sunucuda hızlı kaydırma dokunma sayılabiliyor
    for _ in range(8):
        if find(pattern, 2): return
        if find("Sign in|Couldn", 0): sh("input keyevent 4"); time.sleep(2)
        if not find("Google ile oturum|Gizlilik ve veri silme|Çöp kutusu", 1): home(); tap("Profil ve ayarlar")
        sh("input swipe 1060 1700 1060 1100 1200"); time.sleep(1.5)
    raise AssertionError("kaydırınca da yok: " + pattern + " | " + texts()[-300:])
def delete():
    home(); tap("Profil ve ayarlar"); time.sleep(2); bring("Asistanı telefondan sil"); tap("Asistanı telefondan sil"); tap("^Sil$"); time.sleep(2); bring("Cevabı da yazsın"); return sh(f"ls -la /sdcard/Android/data/{PKG}/files/asistan", ok=False).strip().replace("\n", " ; ")

step("Kurulum ve notlar", setup); step("Modelsiz: gün listesi", today); step("Modelsiz: bulunan kayıtlar", without); step("İndirme bilgisi", info); step("İndirme", download)
step("Soru: fizik finali", question("fizik finali ne zaman", "18 Ocak")); step("Bellek", memory); step("Soru: wifi", question("evin internet sifresi neydi", "limon4821")); step("Soru: cevabı yok", question("pasaport ne zaman bitiyor", "bulamadım"))
step("Vazgeçip yeniden sorma", cancel); step("Özet", on_note("Notu özetle", "Yeni not yap|çıkaramadım")); step("Düzeltme", on_note("Yazıyı düzelt", "Notun yerine koy|çıkaramadım|düzeltilecek")); step("Notun yerine koyma ve geri alma", replace); step("Görev çıkarma", on_note("Görevleri çıkar", "görevi ekle|çıkaramadım|bulamadım")); step("Soru kartları", kart); step("Modeli silme", delete)
bad = [n for n, e in results if e]; (OUT / "asistan-log.txt").write_text(adb("logcat", "-d", "-s", "Asistan", ok=False)); print(f"{len(results)-len(bad)}/{len(results)} adım geçti"); sys.exit(1 if bad else 0)
