"""Google girişi (belirteç sonrası) ve Firestore eşitlemesini yerel Firebase öykünücüsüyle dener.
Kullanım: esitleme.py YENI.apk CIKTI_KLASORU   (adb ile tek cihaz; öykünücüler 9099 ve 8080'de, proje mrnot-dd4e8)"""
import json, pathlib, sys, time, urllib.request
APK, CIKTI = sys.argv[1], sys.argv[2]
kaynak = (pathlib.Path(__file__).parent.parent / "telefon/dene.py").read_text()
sys.argv = ["dene", APK, APK, CIKTI]; exec(kaynak[:kaynak.index("def old_app")])   # dene.py'nin ekran yardımcıları
KOK = "http://127.0.0.1:8080/v1/projects/mrnot-dd4e8/databases/(default)/documents/users"
def http(yol, govde=None, m=None):
    r = urllib.request.Request(KOK + yol, method=m or ("PATCH" if govde else "GET"), data=json.dumps(govde).encode() if govde else None, headers={"Authorization": "Bearer owner", "Content-Type": "application/json"})
    with urllib.request.urlopen(r, timeout=20) as c: return json.loads(c.read() or b"{}")
def gunluk(): return adb("logcat", "-d", "-s", "MrNotDeneme:*", ok=False)
def bekle(f, sure=60):
    son = time.time() + sure
    while time.time() < son:
        x = f()
        if x: return x
        time.sleep(2)
    return None
def komut(k): sh(f"am broadcast -n {PKG}/app.katman.notes.DenemeKomut --es komut {k}")
uid = ""
def basliklar(): return {d["fields"]["title"]["stringValue"]: d for d in http(f"/{uid}/records?pageSize=100").get("documents", [])}
def kur():
    adb("install", "-r", "-g", APK, timeout=180); sh("pm clear " + PKG); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales tr", ok=False); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", ok=False); start(); komut("yerel"); time.sleep(2); home(); assert "yerel sunucu açık" in gunluk(), "öykünücüye bağlanmadı"
def giris():
    global uid
    komut("giris"); assert bekle(lambda: "giriş tamam" in gunluk() or "giriş olmadı" in gunluk(), 40), "giriş yanıtı yok"
    g = gunluk(); assert "giriş tamam" in g, g[g.index("giriş olmadı"):][:400]
    uid = re.search(r"giriş tamam (\S+)", g).group(1); home()
def buluta():
    tap("^Görev ekle|^Yeni görev ekle"); write("Ne yapmak|^Görev$", "Buluta giden gorev"); hide(); tap("^Kaydet"); see("Buluta giden gorev")
    assert bekle(lambda: "Buluta giden gorev" in basliklar()), "görev sunucuya ulaşmadı"
def buluttan():
    d = basliklar()["Buluta giden gorev"]; d["fields"]["title"] = {"stringValue": "Buluttan gelen gorev"}; d["fields"]["updated"] = {"integerValue": str(int(time.time() * 1000) + 5000)}
    http(f"/{uid}/records/" + d["name"].split("/")[-1], {"fields": d["fields"]}); see("Buluttan gelen gorev", 40)
def kapali_ac(): home(); see("Buluttan gelen gorev"); assert bekle(lambda: "Buluttan gelen gorev" in basliklar(), 10)
def silinen():
    d = basliklar()["Buluttan gelen gorev"]; http(f"/{uid}/records/" + d["name"].split("/")[-1], m="DELETE"); end = time.time() + 40
    while time.time() < end and find("Buluttan gelen gorev", 1): time.sleep(1)
    gone("Buluttan gelen gorev")
def google_penceresi():                                 # sanal telefonda hesap yok: pencere ya da "hesap bulunamadı" yanıtı beklenir, çökme beklenmez
    sh("pm clear " + PKG); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales tr", ok=False); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", ok=False); start(); tap("Profil ve ayarlar"); tap("Google"); time.sleep(6); snap("google"); print("google ekranı:", [label(n) for n in nodes() if label(n)][:12]); back()
def workmanager():
    x = sh("dumpsys jobscheduler " + PKG, ok=False); assert "SystemJobService" in x, "WorkManager işi kurulmadı"
adb("wait-for-device"); [sh(f"settings put global {a}_animation_scale 0") for a in ("window", "transition")]; sh("settings put global animator_duration_scale 0")
for ad, f in [("yerel sunucuya bağlan", kur), ("WorkManager işleri", workmanager), ("Google belirteciyle giriş", giris), ("görev buluta gider", buluta), ("buluttaki değişiklik gelir", buluttan), ("yeniden açınca oturum ve kayıt", kapali_ac), ("bulutta silinen gider", silinen), ("Google hesap penceresi", google_penceresi)]: step(ad, f)
(OUT / "logcat.txt").write_text("\n".join(l for l in adb("logcat", "-d", ok=False, timeout=60).splitlines() if re.search(r"MrNot|katman|AndroidRuntime|Firebase|Firestore|WM-", l)))
kotu = [r for r in results if r[1]]; print(f"\n{len(results)-len(kotu)}/{len(results)} adım geçti"); sys.exit(1 if kotu else 0)
