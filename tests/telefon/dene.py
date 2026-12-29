"""Deneme sürümünü gerçek Android'de (emülatörde) dolaşır: 1.8.0'dan güncelleme, ekler, bildirim, yedek, kasa.
Kullanım: python3 tests/telefon/dene.py ESKI.apk YENI.apk CIKTI_KLASORU   (adb ile bağlı tek cihaz, Android 13+)"""
import pathlib, re, subprocess, sys, time, traceback, xml.etree.ElementTree as ET
from datetime import datetime, timedelta

OLD, NEW, OUT = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3]); OUT.mkdir(parents=True, exist_ok=True)
PKG = "app.katman.notes.deneme"; results = []; shot = 0
def adb(*a, ok=True, raw=False, timeout=90):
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
def find(pattern, wait=15, last=False):
    end = time.time() + wait; r = re.compile(pattern, re.S)
    while True:
        hits = [n for n in nodes() if r.search(label(n)) and n["bounds"] != "[0,0][0,0]"]
        if hits: return min(hits, key=lambda n: len(label(n))) if not last else hits[-1]
        if time.time() > end: return None
        time.sleep(.7)
def box(n): return [int(v) for v in re.findall(r"\d+", n["bounds"])]
def touch(n): a, b, c, d = box(n); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(1)
def tap(pattern, wait=15, **k):
    n = find(pattern, wait, **k)
    if n is None: raise AssertionError("ekranda yok: " + pattern)
    touch(n); return n
def see(pattern, wait=15):
    if find(pattern, wait) is None: raise AssertionError("görünmedi: " + pattern)
def gone(pattern):
    if find(pattern, 1) is not None: raise AssertionError("hâlâ duruyor: " + pattern)
def body():                                             # boş yazı alanının adı ekran dökümünde görünmez; en büyük alan notun metnidir
    end = time.time() + 12
    while time.time() < end:
        f = [n for n in nodes() if n["class"] == "android.widget.EditText"]
        if f: return max(f, key=lambda n: (box(n)[2]-box(n)[0])*(box(n)[3]-box(n)[1]))
        time.sleep(.7)
    raise AssertionError("yazı alanı yok")
def write(pattern, text): touch(body()) if pattern == "Not metni" else tap(pattern); sh("input text '" + text.replace(" ", "%s") + "'"); time.sleep(.8)
def back(): sh("input keyevent 4"); time.sleep(1)
def hide():                                             # yalnızca klavye açıksa kapatır
    if "mInputShown=true" in sh("dumpsys input_method", ok=False): back()
def start(): sh(f"am start -W -n {PKG}/app.katman.notes.DeskActivity"); time.sleep(4)
def home(): sh("am force-stop " + PKG); start()
def later():                                            # tam alarm izni sorusu bir kez çıkar
    n = find("Tam vaktinde hatırlat", 4)
    if n: snap("alarm-izni"); tap("^.İMD. DE|^.IMD. DE|^Şimdi de")
def crashes():
    l = adb("logcat", "-d", "-b", "crash", ok=False).splitlines()
    return [x for x in l if "FATAL" in x or "Caused by" in x or "katman" in x] if any("Process: " + PKG in x for x in l) else []
def step(name, fn):
    t = time.time(); adb("logcat", "-b", "crash", "-c", ok=False)
    try: fn(); err = ""
    except Exception as e: err = str(e) or traceback.format_exc()
    c = crashes(); snap(re.sub(r"\W+", "-", name)[:40] + ("-HATA" if err or c else ""))
    if err: (OUT / f"{shot:02d}-ekran.txt").write_text("\n".join(label(n).replace("\n", " | ") + "  " + n["bounds"] for n in nodes() if label(n)))
    if c: err += " ÇÖKME: " + " / ".join(c[:14])
    results.append((name, err)); print(("GEÇTİ  " if not err else "HATA   ") + name + (": " + err if err else "") + f"  ({time.time()-t:.0f} sn)", flush=True)
    if err: home()

def old_app():
    adb("install", "-r", "-g", OLD, timeout=180); sh(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow", ok=False); start()
    tap("^Not yaz"); write("Not metni", "Eski not 18"); hide(); tap("^Kaydet"); tap("^Görev ekle|^Yeni görev ekle"); write("Ne yapmak|^Görev$", "Eski gorev"); hide(); tap("^Kaydet"); see("Eski gorev")
def upgrade(): adb("install", "-r", "-g", NEW, timeout=180); start(); see("Eski not 18"); see("Eski gorev")
def pictures():
    tap("^Not yaz"); write("Not metni", "Resimli not"); hide(); tap("^Ekle"); tap("Galeriden resim"); time.sleep(3); snap("secici")
    n = find("Photo taken|Fotoğraf|Media item", 12); assert n, "seçicide resim yok"; touch(n); snap("secildi"); tap("^(Add|Done|Ekle|Bitti)", 8); see("Resmi aç", 20)
def picture_open(): tap("Resmi aç"); time.sleep(1.5); see("Nottan kaldır"); snap("resim-acik"); back(); see("Resmi aç")
def camera():
    tap("^Ekle"); tap("Fotoğraf çek"); time.sleep(6); snap("kamera")
    for _ in range(3):                                  # ilk açılış soruları
        n = find("^(NEXT|Next|Got it|ALLOW|While using the app|Continue|Skip)$", 2)
        if n: touch(n)
    n = find("Shutter|Take photo", 5); touch(n) if n else sh("input keyevent 27"); time.sleep(4); snap("cekildi")
    tap("^(Done|OK|Accept|Confirm|✓)|Done", 10); time.sleep(3); assert len([x for x in nodes() if "Resmi aç" in label(x)]) >= 2, "ikinci resim yok"
def record():
    tap("^Ekle"); tap("Ses kaydet"); see("Kaydediliyor", 10); time.sleep(4); tap("Bitir ve ekle"); see("Ses kaydını çal", 10); tap("Ses kaydını çal"); time.sleep(1); snap("caliyor")
def record_home():
    tap("^Ekle"); tap("Ses kaydet"); see("Kaydediliyor", 10); time.sleep(3); sh("input keyevent 3"); time.sleep(2); start(); time.sleep(1); assert len([x for x in nodes() if "Ses kaydını kaldır" in label(x)]) >= 2, "arka plana geçince kayıt eklenmedi"
def draw():
    tap("^Ekle"); tap("Kalemle çiz"); time.sleep(1.5); w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    for a, b, c, d in ((.25, .35, .7, .45), (.7, .45, .3, .6), (.3, .6, .75, .62)): sh(f"input swipe {int(a*w)} {int(b*h)} {int(c*w)} {int(d*h)} 500")
    snap("cizim"); tap("^Ekle$"); see("Çizimi aç")
def save_note(): tap("^Kaydet"); see("Resimli not"); home(); see("Resimli not"); tap("Resimli not"); see("Resmi aç"); see("Çizimi aç"); see("Ses kaydını çal"); back()
def find_tasks():
    home(); tap("^Not yaz"); write("Not metni", "Cuma raporu teslim et. Hava guzel. Yarin saat 15 dis hekimi"); hide(); see("görev bulundu", 30); tap("görev bulundu"); time.sleep(1); snap("bulunan"); tap("görevi? ekle|görev ekle"); later(); tap("^Kaydet"); tap("^Görevler"); time.sleep(1)
def suggest_repeat():
    home(); tap("^Görev ekle"); write("Ne yapmak|^Görev$", "her sali 19:00 spor"); hide(); time.sleep(4); snap("oneri"); n = find("Her salı|salı", 10); assert n, "tekrar önerisi yok"; touch(n); time.sleep(1); see("Her salı"); tap("^Kaydet"); later(); tap("^Görevler"); see("Her salı")
def toggle_repeat(): tap("görevini tamamla", 10); time.sleep(1.5); snap("tamamlandi")
def trash():
    home(); tap("^Notlar$"); tap("Eski not 18"); hide(); n = find("^Notu sil|Notu sil", 5)
    if n is None: tap("^Seçenekler"); sh("input swipe 500 1500 500 600 300"); time.sleep(1); n = find("Notu sil", 8)
    assert n, "sil düğmesi yok"; touch(n); time.sleep(1); snap("silindi"); home(); tap("^Notlar$"); see("Resimli not"); gone("Eski not 18"); tap("Profil ve ayarlar"); tap("Çöp kutusu"); see("30 gün kaldı"); tap("^Geri al|geri al"); time.sleep(1); home(); tap("^Notlar$"); see("Eski not 18")
def notification():
    home(); t = datetime.strptime(sh("date +%H:%M").strip(), "%H:%M") + timedelta(minutes=3)
    tap("^Görev ekle"); write("Ne yapmak|^Görev$", "Ilac bugun saat " + t.strftime("%H:%M")); hide(); time.sleep(3); n = find(re.escape(t.strftime("%H:%M")) + "$", 8); assert n, "saat önerisi yok"; touch(n); snap("saatli"); tap("^Kaydet"); later()
    sh("input keyevent 3"); end = time.time() + 260
    while time.time() < end and PKG + "|4300" not in sh("dumpsys notification --noredact", ok=False).replace(" ", "") and "1 saat ertele" not in sh("dumpsys notification --noredact", ok=False): time.sleep(5)
    sh("cmd statusbar expand-notifications"); time.sleep(2); snap("bildirim"); n = find("Tamamlandı", 4)
    if n is None: tap("Expand|Genişlet", 4); n = find("Tamamlandı", 5)
    see("1 saat ertele", 4); touch(n); time.sleep(3); sh("cmd statusbar collapse"); start(); tap("^Görevler"); see("Ilac.*görevini geri aç|görevini geri aç", 8)
def snooze():
    home(); t = datetime.strptime(sh("date +%H:%M").strip(), "%H:%M") + timedelta(minutes=3)
    tap("^Görev ekle"); write("Ne yapmak|^Görev$", "Fatura bugun saat " + t.strftime("%H:%M")); hide(); time.sleep(3); touch(find(re.escape(t.strftime("%H:%M")) + "$", 8)); tap("^Kaydet"); later(); sh("input keyevent 3"); end = time.time() + 260
    while time.time() < end and "1 saat ertele" not in sh("dumpsys notification --noredact", ok=False): time.sleep(5)
    sh("cmd statusbar expand-notifications"); time.sleep(2); tap("1 saat ertele", 6); time.sleep(3); snap("ertelendi"); gone("Fatura"); sh("cmd statusbar collapse")
    a = sh("dumpsys alarm", ok=False); assert "TASK_REMINDER" in a, "erteleme alarmı kurulmadı"; start(); tap("^Görevler"); see("Fatura görevini tamamla", 8)
def killed():                                           # kamera açıkken Android uygulamayı kapatır; yarım not geri gelmeli
    home(); tap("^Not yaz"); write("Not metni", "Yarim kalan not"); hide(); tap("^Ekle"); tap("Fotoğraf çek"); time.sleep(5); old = sh("pidof " + PKG, ok=False).strip(); sh("am kill " + PKG); time.sleep(2)
    assert old and not sh("pidof " + PKG, ok=False).strip(), "uygulama kapatılamadı"; back(); time.sleep(5); snap("geri-geldi"); see("Yarim kalan not", 10); tap("^Kaydet"); see("Yarim kalan not")
def permission():                                       # veriler silindikten sonra izinler de kapalıdır
    home(); tap("^Not yaz"); write("Not metni", "Izinli kayit"); hide(); tap("^Ekle"); tap("Ses kaydet"); time.sleep(2); snap("mikrofon-izni"); tap("While using the app|Only this time", 8); see("Kaydediliyor", 10); time.sleep(3); tap("Bitir ve ekle"); see("Ses kaydını çal", 10); tap("^Kaydet")
def backup():
    home(); tap("Profil ve ayarlar"); tap("Yedek"); tap("^Yedek al"); time.sleep(3); snap("yedek-yeri"); tap("^(SAVE|Save|KAYDET|Kaydet)$", 12); see("Yedek kaydedildi", 20)
def restore():
    sh("pm clear " + PKG); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", ok=False); start(); gone("Resimli not"); tap("Profil ve ayarlar"); tap("Yedek"); tap("Yedekten geri yükle"); time.sleep(3); snap("yedek-sec"); tap(r"MrNot-yedek", 12); see("eklenecek", 20); snap("onay"); tap("^GER. YÜKLE$|^Geri yükle$"); see("geri yüklendi", 25); home(); tap("^Notlar$"); tap("Resimli not"); see("Resmi aç"); see("Ses kaydını çal"); see("Çizimi aç"); back()
def vault():
    sh("locksettings set-pin 1234"); home(); tap("^Kasa|Gizli kasa"); tap("Kasayı aç"); time.sleep(3); sh("input text 1234"); sh("input keyevent 66"); time.sleep(3); see("Kasan açık|Gizli not yaz|Kasayı kilitle", 10)
    tap("Gizli not yaz|^Not yaz"); write("Not metni", "Kasa notu"); hide(); tap("^Ekle"); tap("Galeriden resim"); time.sleep(3); n = find("Photo taken|Fotoğraf|Media item", 12); touch(n); tap("^(Add|Done|Ekle|Bitti)", 8); see("Resmi aç", 20); tap("^Kaydet"); see("Kasa notu")
def vault_locks(): home(); tap("^Kasa|Gizli kasa"); see("Kasayı aç"); gone("Kasa notu"); sh("locksettings clear --old 1234", ok=False)
def compact_idle(): home(); sh("input keyevent 3"); time.sleep(1); start(); see("Çalışma masam")

adb("wait-for-device"); sh("settings put global window_animation_scale 0"); sh("settings put global transition_animation_scale 0"); sh("settings put global animator_duration_scale 0"); sh("settings put secure immersive_mode_confirmations confirmed", ok=False)
for name, fn in [("1.8.0 kur ve kayıt ekle", old_app), ("1.9.0'a güncelle, kayıtlar yerinde", upgrade), ("galeriden resim", pictures), ("resmi büyüt", picture_open), ("kameradan resim", camera), ("ses kaydı ve çalma", record), ("kayıt sürerken ana ekran", record_home), ("kalemle çizim", draw), ("kaydet, kapat, yeniden aç", save_note), ("nottan görev", find_tasks), ("her salı önerisi", suggest_repeat), ("tekrarlı görevi tamamla", toggle_repeat), ("çöp kutusu", trash), ("bildirim ve Tamamlandı", notification), ("1 saat ertele", snooze), ("kamera açıkken kapanırsa", killed), ("yedek al", backup), ("silip yedekten geri yükle", restore), ("mikrofon izni", permission), ("kasaya resimli not", vault), ("kasa kilitli kalır", vault_locks), ("arka plandan dönüş", compact_idle)]: step(name, fn)
(OUT / "logcat.txt").write_text("\n".join(l for l in adb("logcat", "-d", ok=False, timeout=60).splitlines() if re.search(r"MrNot|katman|AndroidRuntime|chromium", l)))
bad = [r for r in results if r[1]]; print(f"\n{len(results)-len(bad)}/{len(results)} adım geçti"); sys.exit(1 if bad else 0)
