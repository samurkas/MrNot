"""Sesle planı sanal telefonda dolaşır: kutucuk, izin, dinleme, onaylı ve onaysız kaydetme, geri alma, hatalar. Sözler sahte tanıyıcıdan gelir; gerçek ses tanıma denenmez.
Kullanım: python3 tests/telefon/plan.py YENI.apk CIKTI_KLASORU SAHTE.apk"""
import pathlib, sys
exec(compile(pathlib.Path(__file__).with_name("asistan.py").read_text(encoding="utf-8").split("\nNOTES = ")[0], "asistan.py", "exec"))
TILE = PKG + "/app.katman.notes.PlanTile"
def say(t): sh('settings put global sahte_ses "' + t + '"')
def tile():                                             # kutucuğa gerçekten dokunulur; öteki sayfadaysa kaydırılır
    sh("cmd statusbar expand-settings"); time.sleep(2)
    for i in range(16):                                   # yavaş açılan panel kaydırmayı atlayabilir: önce sağa, sonra başa dönerek aranır
        n = find("^Sesle planla", 2)
        if n: snap("kutucuk"); touch(n); return
        sh("input swipe 900 1000 150 1000 200" if i < 8 else "input swipe 150 1000 900 1000 200"); time.sleep(1.5)
    raise AssertionError("kutucuk panelde yok: " + texts()[:300])
def home():                                             # kutucuk bağlı kalsın diye uygulama durdurulmadan masaya dönülür
    sh("cmd statusbar collapse"); start()
    for _ in range(6):
        s = texts()
        if "Kaydetmeden çık" in s: tap("Kaydetmeden çık"); continue
        if "Çalışma masam" in s and not find("^Kapat$", 1): return
        sh("input keyevent 4") if "MrNot" in s or "Sesle planla" in s else start(); time.sleep(1)
    sh("am force-stop " + PKG); start()
def titles(*need):
    s = texts()
    for n in need: assert re.search(n, s), f"yok: {n} | {s}"
    return s[:500]
def setup():
    sh("settings put global animator_duration_scale 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    adb("install", "-r", "-g", sys.argv[3], timeout=180); adb("install", "-r", "-g", APK, timeout=180); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales tr", ok=False); sh(f"appops set {PKG} SCHEDULE_EXACT_ALARM allow", ok=False)
    sh("settings put secure voice_recognition_service app.sahte/.Ses"); sh("am start -W -n app.sahte/.Ac"); time.sleep(4); sh(f"pm revoke {PKG} android.permission.RECORD_AUDIO"); start(); see("Sesle planla")
def add_tile():
    tap("Profil ve ayarlar"); tap("Sesle planla kutucuğu"); time.sleep(2); snap("kutucuk-sorusu"); tap("^(Add tile|Kutu ekle|Kutucuk ekle|Ekle)$", 8); time.sleep(2)
    t = sh("settings get secure sysui_qs_tiles"); assert "PlanTile" in t, t; sh("input keyevent 4"); return t.strip()[-80:]
def approve():
    say("yarın 19'da toplantım var yarın akşam atölyede mesaim var|ayın 23'üne raporu bitirmem lazım|-|-"); tile(); tap("^(While using the app|Uygulamayı kullanırken)", 12); see("Dinliyorum", 10); snap("dinliyor")
    see("3 görev kaydet", 30); return titles("Toplantı", "Yarın, 19:00", "Atölyede mesai", "Raporu bitir", "23 Oca")
def not_saved(): tap("Atölyede mesai kaydedilecek"); see("2 görev kaydet"); snap("secildi")
def save(): tap("2 görev kaydet"); see("2 görev kaydedildi"); tap("^Tamam$"); see("Raporu bitir"); s = titles("Toplantı", "Raporu bitir"); assert "Atölyede" not in s, s; return s
def auto():
    sh(f"pm grant {PKG} android.permission.RECORD_AUDIO")   # ilk adım takıldıysa sonrakiler yine denensin
    tap("Profil ve ayarlar"); tap("Sesle planı onaysız"); see("doğrudan kaydedilir"); home()
    say("yarın sabah 9'da diş doktoruna gideceğim kapının şifresi 4821 bunu not et|-|-"); sh("input keyevent 3"); time.sleep(1); tile(); see("1 görev ve 1 not kaydedildi", 30); return titles("Diş doktoruna git", "Kapının şifresi 4821")
def undo(): tap("Hepsini geri al"); see("1 görev ve 1 not kaydet", 10); snap("geri-alindi"); sh("input keyevent 4"); see("Plan kaydedilmesin mi"); tap("Kaydetmeden çık"); s = texts(); assert "Diş doktoruna" not in s, s
def stop():
    say("yarın spora gideceğim|yarın 10'da noter|yarın kitap al|yarın ekmek al|yarın su al|yarın süt al|yarın çay al"); tap("Sesle planla"); see("Dinliyorum", 10); see("spora gideceğim", 10); tap("^Bitti$"); see("kaydedildi", 15); s = titles("Spora git"); tap("Hepsini geri al"); home(); return s
def leave():
    say("yarın arabayı yıkat|yarın halı al|yarın lamba al|yarın boya al|yarın tuz al"); tap("Sesle planla"); see("arabayı", 10); sh("input keyevent 3"); time.sleep(3); start(); see("görev kaydet", 10); s = texts(); assert "kaydedildi" not in s, s; home(); return "çıkınca kaydetmeden listede bekledi"
def network(): say("!"); tap("Sesle planla"); see("internete ulaşamadı", 15); see("Listeye çevir"); home()
def front(): say("yarın 8'de koşu var|-|-"); tile(); see("1 görev kaydedildi", 25); tap("Hepsini geri al"); home()
def quiet(): say("-"); tap("Sesle planla"); see("Bir şey duyamadım", 20); home()
def typed(): say("-"); tap("Sesle planla"); see("Listeye çevir", 20); write("yarin 15:30 berber cuma sinav var"); hide(); tap("Listeye çevir"); see("kaydedildi", 10); s = titles("Berber", "Sinav"); tap("^Tamam$"); return s
def denied():
    sh(f"pm revoke {PKG} android.permission.RECORD_AUDIO"); time.sleep(1); start(); sh(f"pm clear-permission-flags {PKG} android.permission.RECORD_AUDIO user-set user-fixed", ok=False); tap("Sesle planla"); tap("^(Don.t allow|İzin verme)$", 12); see("Mikrofon izni verilmedi", 10); see("Listeye çevir")
def outside():                                          # başka bir uygulamanın açtığı ekranda mikrofon kendiliğinden açılmaz
    sh(f"pm grant {PKG} android.permission.RECORD_AUDIO"); home(); say("yarın gizli iş al"); sh(f"am start -n {PKG}/app.katman.notes.DeskActivity -d 'katman://desk/plan?s=guest'"); time.sleep(4); see("Listeye çevir"); s = texts(); assert "gizli" not in s and "Dinliyorum" not in s, s; home()
def reminder(): n = sh("dumpsys alarm", ok=False).count(PKG); assert n, "bildirim kurulmadı"; return f"{n} satır"
for a, b in [("Kurulum", setup), ("Kutucuğu ayarlardan ekleme", add_tile), ("Kutucuk, izin, dinleme, önizleme", approve), ("Seçimi değiştirme", not_saved), ("Onaylı kaydetme", save), ("Saatli görevin bildirimi", reminder), ("Onaysız kaydetme", auto), ("Geri alma", undo), ("Bitti düğmesi", stop), ("Dinlerken uygulamadan çıkma", leave), ("İnternet yokken", network), ("MrNot öndeyken kutucuk", front), ("Sessizlik", quiet), ("Yazarak plan", typed), ("İzin verilmeyince", denied), ("Dışarıdan açılınca dinlememe", outside)]: step(a, b)
bad = [n for n, e in results if e]; (OUT / "plan-log.txt").write_text(adb("logcat", "-d", "-s", "MrNot", "ActivityTaskManager:I", "AppOps:*", ok=False)); print(f"{len(results)-len(bad)}/{len(results)} adım geçti"); sys.exit(1 if bad else 0)
