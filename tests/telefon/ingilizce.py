"""Uygulamayı dili İngilizce olan sanal telefonda dolaşır: ekranlar, sesle plan, yazarken öneri, nottan görev, dil değiştirme, mağaza görüntüleri; MODEL=1 ise asistan da gerçek modelle denenir.
Kullanım: python3 tests/telefon/ingilizce.py YENI.apk CIKTI_KLASORU SAHTE.apk"""
import json, pathlib, sys
K = pathlib.Path(__file__); exec(compile(K.with_name("asistan.py").read_text(encoding="utf-8").split("\nNOTES = ")[0], "asistan.py", "exec"))
D = json.loads((K.parents[2] / "app/src/main/assets/dil/en.json").read_text(encoding="utf-8")); E = lambda s: re.escape(D[s])
def T(s, *x):                                           # Türkçe yazının İngilizcesi; sayılı yazıda çoğulu
    v = D[s].split("|")[-1]
    for i, y in enumerate(x): v = v.replace("{%d}" % i, str(y))
    return re.escape(v)
def say(t): sh('settings put global sahte_ses "' + t + '"')
def clean(where=""):                                    # İngilizce ekranda Türkçe harf kalmamalı
    s = texts(); bad = [x for x in s.split(" | ") if re.search("[çğışöüÇĞİŞÖÜ]", x) and "Türkçe" not in x]; assert not bad, f"{where} Türkçe kalmış: {bad}"; return s
def setup():
    sh("settings put global animator_duration_scale 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    adb("install", "-r", "-g", sys.argv[3], timeout=180); adb("install", "-g", APK, timeout=180); sh(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow", ok=False)
    sh("settings put secure voice_recognition_service app.sahte/.Ses"); sh("am start -W -n app.sahte/.Ac"); time.sleep(4); start(); see(T("Çalışma masam")); return clean("masa")[:400]
def menus():
    for t in ("Profil ve ayarlar", "Sesle planla", "Defterine sor"):
        home(); say("-"); tap("^" + T(t)) if t != "Profil ve ayarlar" else tap(T(t)); time.sleep(2); clean(t); snap(re.sub(r"\W+", "-", t))
    home(); tap(T("Profil ve ayarlar")); time.sleep(1); sh("input swipe 540 1800 540 600 800"); time.sleep(1.5); clean("ayarların altı"); snap("ayarlar-alt")
def plan():
    home(); say("tomorrow at 7 pm I have a meeting and tomorrow evening I have a shift at the workshop|I need to finish the report by the 23rd|-|-"); tap("^" + T("Sesle planla")); see("3 tasks", 40); s = clean("plan")
    for n in ("Meeting", "Tomorrow, 7:00", "Shift at the workshop", "Finish the report", "Jan 23"): assert n in s, f"yok: {n} | {s}"
    snap("plan-liste"); tap("3 tasks"); time.sleep(2); s = clean("kaydedildi"); snap("plan-kaydedildi"); tap("^" + T("Tamam") + "$"); see("Finish the report"); return s[:300]
def suggest():
    home(); tap("^" + T("Görev ekle")); write("gym every Tuesday 7 pm"); hide(); n = see("Every Tuesday, 7:00", 12); snap("oneri"); touch(n); time.sleep(1); s = clean("öneri"); tap("^" + T("Kaydet")); home(); tap("^Tasks$|^My tasks$"); see("Every Tuesday"); return s[:200]
def found():
    home(); tap("^" + T("Not yaz")); write("Trip. Book the hotel by January 15. The weather was nice. Call the vet tomorrow at 3 pm."); hide(); see("2 tasks found", 25); s = clean("nottan görev"); tap("2 tasks found"); time.sleep(1); clean("bulunan görevler"); snap("nottan-gorev"); return s[:200]
def notice():                                           # bildirim kanalları ve kutucuk adı da İngilizce
    s = sh("dumpsys notification --noredact", ok=False); names = sorted(set(re.findall(r"mName=([^,}]+)", s[s.find(PKG):][:20000]))); bad = [x for x in names if re.search("[çğışöüÇĞİŞÖÜ]", x)]; assert not bad, bad; return ", ".join(names)[:200]
def choose(name): home(); tap(T("Profil ve ayarlar") + "|Profil ve ayarlar"); bring("Language"); tap("Dil · Language|Language · Dil"); time.sleep(1); snap("dil"); tap("^" + name + "$"); time.sleep(5)
def bring(p):
    for _ in range(8):
        if find(p, 2): return
        sh("input swipe 1060 1700 1060 1100 1200"); time.sleep(1.5)
    raise AssertionError("kaydırınca da yok: " + p)
def turkish(): choose("Türkçe"); home(); see("Çalışma masam"); snap("turkce"); s = texts(); return s[:200]
def english(): choose("English"); home(); see(T("Çalışma masam")); return clean("dönüş")[:200]
def legal(): home(); tap(T("Profil ve ayarlar")); bring(T("Gizlilik ve veri silme")); tap(T("Gizlilik ve veri silme")); time.sleep(1); snap("gizlilik"); return clean("gizlilik")[:300]
# ---- mağaza görüntüleri: gerçek ekranlar, uydurma kayıtlar
TASKS = ["Send the invoice to Hannah tomorrow at 10 am", "Water the plants every Sunday", "Dentist on Friday at 5:15 pm"]
NOTES = ["Lisbon trip. Flight to Lisbon on March 12 at 7:40 AM. Hotel Mirador, 5 nights. Day trip to Sintra on the 15th.", "Home wifi. Network Maple, password lemon4821", "Groceries. Milk, eggs, rice, dish soap", "Book ideas. A story about the last ferry captain"]
KITCHEN = "Kitchen renovation. Pay the deposit by January 20. Measure the counter on Saturday. Dave is the contractor."
def shop():
    sh("pm clear " + PKG); sh(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow", ok=False)
    for p in ("RECORD_AUDIO", "POST_NOTIFICATIONS"): sh(f"pm grant {PKG} android.permission.{p}", ok=False)
    sh("cmd statusbar collapse"); start()
    for t in NOTES: tap("^" + T("Not yaz")); write(t); hide(); tap("^" + T("Kaydet")); time.sleep(1); home()
    for t in TASKS:
        tap("^" + T("Görev ekle")); write(t); hide(); n = find(", \\d+:\\d\\d|^Every |^Sun", 8)
        if n: touch(n)
        tap("^" + T("Kaydet")); time.sleep(1); home()
    size(); snap("MAGAZA-masa"); tap("^Notes$"); time.sleep(1); snap("MAGAZA-notlar"); tap("^Tasks$"); time.sleep(1); snap("MAGAZA-gorevler"); home(); tap("^Vault$"); time.sleep(1); snap("MAGAZA-kasa"); clean("kasa"); home()
    tap("^" + T("Not yaz")); write(KITCHEN); hide(); n = find("tasks found", 20); touch(n); time.sleep(1); snap("MAGAZA-nottan-gorev"); home()
    say("tomorrow at 7 pm I have a meeting and tomorrow evening I have a shift at the workshop I need to finish the report by the 23rd|-|-"); tap("^" + T("Sesle planla")); see("3 tasks", 40); snap("MAGAZA-plan"); reset(); home()
def size(): sh("wm size 1080x2160"); time.sleep(3); home()
def reset(): sh("wm size reset; wm density reset")
# ---- asistan
END = "|".join(T(x) for x in D if re.match("Buradan buldum|Bunları buldum|.*bulamadım|Emin olduğum|.*yeterli boş|.*çalışamadı", x))
def reply(done, wait=420):
    t = time.time(); r = re.compile(done, re.S)
    while time.time() - t < wait:
        s = texts()
        if r.search(s): return f"{time.time()-t:.0f} sn: " + s[-700:]
        time.sleep(4)
    raise AssertionError("cevap gelmedi: " + s[-400:] + " " + adb("logcat", "-d", "-s", "Asistan", ok=False)[-400:])
def ask(q): tap("^" + T("Defterine sor")); write(q); hide(); tap("^" + T("Sor") + "$")
def download():
    ask("when do we fly to Lisbon"); see(T("Asistanı indir"), 15); clean("modelsiz"); snap("modelsiz"); tap(T("Asistanı indir")); time.sleep(1); clean("indirme"); tap("^" + T("İndir") + "$|mobile data|when on Wi-Fi", 8); t = time.time(); time.sleep(5); snap("iniyor"); clean("iniyor")
    while time.time() - t < 900:
        if int((re.findall(r"(\d{10})", sh(f"ls -l /sdcard/Android/data/{PKG}/files/asistan", ok=False)) or ["0"])[-1]) > 2 * 10**9 and not find("%|hecking", 1): break
        m = find("mobile data", 1)
        if m: touch(m)
        time.sleep(6)
    return f"{time.time()-t:.0f} sn"
def shot2(name):
    if name: sh("wm size 1080x2160"); time.sleep(3); snap(name); reset(); time.sleep(2)
def question(q, need, name=""):
    def f():
        home(); ask(q); s = reply(END); clean("cevap"); assert re.search(need, s, re.I), s; shot2(name); return s
    return f
def on_note(button, done, need, name=""):
    def f():
        home(); tap("^Notes$"); tap("Lisbon trip" if button != "Görevleri çıkar" else "Dave is|Kitchen"); hide(); tap(T("Özetle, düzelt, görev çıkar")); tap(T(button)); s = reply(done); clean(button); assert re.search(need, s, re.I), s; shot2(name); return s
    return f
def extra(): home(); tap("^" + T("Not yaz")); write(KITCHEN); hide(); tap("^" + T("Kaydet")); time.sleep(1)
def gate(age, country, why):                            # hesap yaş ya da ülke nedeniyle kapalı: düğme yok, nedeni yazıyor, defter çalışıyor
    def f():
        sh(f"settings put global mrnot_yas {age}; settings put global mrnot_ulke {country}"); sh("am force-stop " + PKG); start(); time.sleep(3); home()
        tap(T("Profil ve ayarlar")); time.sleep(1); s = clean("hesap")
        if why: see(T(why)[:40]); assert not find("^" + T("Google ile oturum aç"), 2), "google düğmesi duruyor"
        else: see("^" + T("Google ile oturum aç"))
        snap("hesap-" + age + "-" + country); home(); sh("input swipe 540 1800 540 500 600"); time.sleep(1); assert bool(find("^" + T("Ekip defterleri"), 3)) == (not why), "ekip kapısı"; home(); return s[:300]
    return f
GATE = [("Yaşı küçük", gate("child", "us", "Yaşın nedeniyle Google hesabıyla eşitleme ve ekip defterleri kapalı. Notların ve görevlerin bu telefonda çalışmaya devam eder.")),
        ("Yaşı doğrulanmamış", gate("verify", "us", "Google hesabıyla eşitleme ve ekip defterleri için önce Play Store’da yaşını doğrula. Notların ve görevlerin bu telefonda çalışır.")),
        ("Avrupa'da hesap kapalı", gate("open", "de", "Google hesabıyla eşitleme ve ekip defterleri bulunduğun ülkede henüz açık değil. Notlarını yedek dosyasıyla başka telefona taşıyabilirsin.")),
        ("ABD'de yetişkine açık", gate("open", "us", ""))]
steps = [("Kurulum, İngilizce açılış", setup), *GATE, ("Ekranlarda Türkçe kalmaması", menus), ("Sesle plan", plan), ("Yazarken öneri", suggest), ("Nottan görev", found), ("Bildirim kanalları", notice), ("Gizlilik ekranı", legal), ("Türkçeye geçiş", turkish), ("İngilizceye dönüş", english), ("Mağaza görüntüleri", shop)]
if os.environ.get("MODEL"):
    steps += [("Ek not", extra), ("İndirme", download), ("Soru: uçuş", question("when do we fly to Lisbon", "March 12", "MAGAZA-sor")), ("Soru: wifi", question("what is the home wifi password", "lemon4821")), ("Soru: cevabı yok", question("when does my passport expire", "couldn.t find|not find")),
              ("Özet", on_note("Notu özetle", T("Yeni not yap"), "Sintra|Mirador", "MAGAZA-ozet")), ("Düzeltme", on_note("Yazıyı düzelt", T("Notun yerine koy") + "|" + "nothing to fix|couldn", "Lisbon")), ("Görev çıkarma", on_note("Görevleri çıkar", "Add \\d task|couldn", "deposit|counter"))]
steps.append(("Ekranı geri alma", reset))
for a, b in steps: step(a, b)
bad = [n for n, e in results if e]; (OUT / "ingilizce-log.txt").write_text(adb("logcat", "-d", "-s", "MrNot", "Asistan", ok=False)); print(f"{len(results)-len(bad)}/{len(results)} adım geçti"); sys.exit(1 if bad else 0)
