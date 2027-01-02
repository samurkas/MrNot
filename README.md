# MrNot

[Google Play'de](https://play.google.com/store/apps/details?id=app.katman.notes) · [English](#english)

<p>
<img src="store/2.0/2-masa.png" alt="Çalışma masası / Desk" width="23%">
<img src="store/2.0/5-notlar.png" alt="Notlar / Notes" width="23%">
<img src="store/2.0/6-gorevler.png" alt="Görevler / Tasks" width="23%">
<img src="store/2.0/1-sor.png" alt="Defterine sor / Ask your notebook" width="23%">
</p>

Notlarını, görevlerini ve ekip defterlerini tek bir çalışma masasında toplayan Android uygulaması.

**Sürüm:** 2.0.0 (sürüm kodu 14) · **Paket:** `app.katman.notes` · **Android 8.0+** (minSdk 26, targetSdk 36)

## Özellikler

- **Notlar ve görevler:** renk, etiket, sabitleme, tarih, saat ve öncelik.
- **Görev hatırlatması:** saati olan görevden 30 dakika önce bildirim. 30 dakikadan az kaldıysa görev saatinde gelir. Bildirimden görevi tamamlayabilir ya da 1 saat erteleyebilirsin.
- **Tekrarlayan görev:** her gün, hafta içi, her hafta ya da her ay. Tamamlayınca sıradaki görev kendiliğinden eklenir. "Her salı 19:00 spor" yazınca tekrar önerilir.
- **Notta resim, ses ve çizim:** galeriden ya da kameradan resim, en çok 10 dakikalık ses kaydı, parmak ya da kalemle çizim. Çizimler notla birlikte eşitlenir; resimler ve ses kayıtları yalnızca telefonda ve yedek dosyasında durur.
- **Konuşarak yazma:** görev ve notlarda telefonun kendi konuşma tanıma hizmeti kullanılır.
- **Nottan görev:** uzun notun içindeki işler bulunur, seçtiklerin görev olarak eklenir. Not değişmez.
- **Çöp kutusu:** silinen not ve görevler 30 gün boyunca telefonda bekler, tek dokunuşla geri alınır.
- **Yedek:** defter, resimler ve ses kayıtları tek bir ZIP dosyasına kaydedilir. Geri yüklerken defterdeki hiçbir kayıt silinmez. Gizli kasa yedeğe girmez.
- **Akıllı öneriler:** görev adına "yarın akşam 7'de Ahmet'le toplantı" yazınca gün ve saat, notlarda etiket önerilir. Dokunmadan hiçbir şey değişmez. Model telefonda çalışır, yazılanlar bunun için hiçbir yere gönderilmez.
- **Defterine sor (asistan):** "Fizik finali ne zaman?" diye sorunca cevabı kendi notlarından bulur ve hangi nottan aldığını gösterir. Notu özetler, yazısını düzeltir, içindeki işleri görev olarak önerir. Dil modeli (Gemma 4 E2B, Apache 2.0) isteğe bağlıdır, bir kez 2,6 GB olarak iner ve [llama.cpp](https://github.com/ggml-org/llama.cpp) ile telefonda çalışır; notlar ve sorular hiçbir yere gönderilmez. 64 bit işlemci, Android 9 ve en az 6 GB bellek ister. Uymayan telefonda ve model inmeden ilgili kayıtlar listelenir. Gizli kasa asistana verilmez.
- **Çevrimdışı çalışma:** internet yokken yaz, bağlantı gelince Google hesabına eşitlensin.
- **Gizli kasa:** cihaz kilidiyle açılan, sadece telefonda kalan şifreli notlar.
- **Ana ekran widget'ları:** hızlı not ve görev panosu.
- **Günlük plan hatırlatması:** her akşam (varsayılan 21:00) yarınki görevlerini gösteren bildirim. Profil ve ayarlar'dan saati değiştirilebilir veya kapatılabilir.
- **Misafir modu:** hesap açmadan kullanılabilir.
- **Ekip defterleri:** ortak not, yorum, önemli işareti ve anket.

## Ekip defterleri nasıl çalışır?

1. Google hesabınla giriş yap ve **Masa → Ekip defterleri → Ekip oluştur** de.
2. Ekip adını ve arkadaşlarının MrNot'a giriş yaptığı **Google e-posta adreslerini** yaz. Adresleri virgülle ya da alt alta ayırabilirsin. Sonradan **Ekibi yönet → Kişi ekle** ile de ekleyebilirsin.
3. Davet edilen kişi aynı e-postayla MrNot'a giriş yapıp **Ekip defterleri**ni açtığında ekip kendiliğinden listesinde görünür. Kod veya kimlik paylaşmak gerekmez.
4. Yönetici, üye listesinde herkesin e-postasını ve bekleyen davetleri görür. Üye çıkarabilir, davet iptal edebilir. Üyeler istedikleri zaman ekipten ayrılabilir.
5. Ekibi kuran kişi **Ekibi yönet** ekranında kişi ekleyip çıkarabilir, ekibin adını değiştirebilir ya da ekibi tüm içeriğiyle birlikte silebilir.
6. Ekipte yeni not veya anket paylaşılınca diğer üyelere **bildirim** gelir.

### Bildirimler hakkında

Firebase ücretsiz (Spark) planda sunucu kodu çalıştırılamadığı için bildirimler sunucusuz çalışır:
- Telefon, WorkManager ile yaklaşık 15 dakikada bir üyesi olduğu ekiplerdeki yeni paylaşımları kontrol eder.
- Yeni bir paylaşım varsa yerel bildirim gösterir.
- Yeni e-posta davetlerini de bu sırada kabul eder.
- Kendi paylaşımların ve engellediğin üyelerin paylaşımları için bildirim gelmez.
- Bildirimler ekip ekranından kapatılabilir.

Anlık bildirim istenirse Blaze planında bir Cloud Function ile FCM kullanılabilir.

Güvenlik Firestore kurallarıyla sağlanır:
- Bir kullanıcı ekibe yalnızca **Google'ın doğruladığı kendi e-postası** davet listesindeyse katılabilir.
- Başkasını ekleyemez, sahibi çıkaramaz.
- Katılmadan ekip içeriğini okuyamaz.

## Teknoloji

- Java ve WebView arayüzü (`app/src/main/assets`), yerel ekip ekranları (`TeamActivity.java`)
- WorkManager ile arka plan ekip bildirimleri (`TeamNotifyWorker.java`) ve günlük plan hatırlatması (`DailyReminder.java`)
- AlarmManager ile saatli görev bildirimi (`TaskReminder.java`); telefonda her an yalnızca sıradaki alarm kuruludur
- Resimler ve ses kayıtları uygulamanın kendi klasöründe AES-GCM ile şifreli durur (`Media.java`); çizimler notun içinde kısa bir yazı olarak saklanır (`Drawing.java`, `draw.js`)
- Play In-App Review: en az 7 gündür kurulu ve 5 ayrı gün kullanılmış uygulamada, bir görev tamamlandıktan sonra (`Rating.java`)
- Akıllı öneriler için telefonda çalışan 4 katmanlı BERT modeli: `SmartTask.java` (saf Java ile çalıştırır), `SmartDate.java` (ifadeyi güne ve saate çevirir), `akilli-gorev.bin` (8 bit ağırlıklar, 12 MB)
- Firebase Authentication (Google ile giriş, Credential Manager)
- Cloud Firestore ve güvenlik kuralları (`firestore.rules`)
- Firebase Hosting: gizlilik politikası ve hesap silme sayfaları (`hosting-template/`)

## Derleme

JDK 17+ ve Android SDK 36 gerekir. Android Gradle Plugin 9.5, Gradle 9.9, R8 kod küçültme açık.

```
gradlew lintRelease bundleRelease assembleRelease
```

Play'e yüklenecek AAB, geliştiricinin yükleme anahtarıyla imzalanır. İmza anahtarları bu depoda **yoktur**.

## Firestore kurallarını test etme

```
firebase emulators:start --only firestore --project demo-mrnot   # 8182 portu
python tests/firestore_emulator.py
```

Test dosyası şunları kontrol eder:
- e-posta daveti, otomatik katılma, daveti reddetme, ayrılma ve üye çıkarma
- ortak not, yorum, anket ve yetki sınırları
- ekip adı değiştirme ve ekip silme

`tests/firestore_kayitlar.py` aynı emülatörde kişisel kayıtları dener: tekrar, saat, çizim ve eski sürümlerin yazdığı kayıtlar.

## Uygulama mantığını test etme

Bu testler Android SDK istemez, bilgisayardaki Java 17 ile çalışır. `ANDROID_JAR`, Maven Central'daki `org.robolectric:android-all` dosyasıdır.

```
export ANDROID_JAR=android-all-16-robolectric-13921718.jar CIKTI=derleme-ciktisi
tests/jvm/calistir.sh                 # defter, çöp kutusu, tekrar, ekler, yedek, eski sürümden geçiş
tests/jvm/calistir.sh ReminderTest    # bildirim saatleri, erteleme, puan penceresinin zamanlaması
tests/jvm/calistir.sh NoteTasksTest   # nottan görev bulma, 50 örnek not
java -cp "$CIKTI:$ANDROID_JAR" app.katman.notes.StoreServer &
JSDOM=node_modules/jsdom node tests/arayuz.test.cjs   # ekranlar, gerçek defter koduyla
```

Kamera, mikrofon, dosya seçici, bildirim düğmeleri ve puan penceresi yalnızca gerçek telefonda denenebilir. Adımlar [YAYIN-KILAVUZU.md](YAYIN-KILAVUZU.md) dosyasında.

## Akıllı öneri modeli

- Temel model: [turkish-mini-bert-uncased](https://huggingface.co/ytu-ce-cosmos/turkish-mini-bert-uncased) (ytu-ce-cosmos, MIT)
- Eğitim verisi: [MASSIVE 1.0](https://github.com/alexa/massive) Türkçe bölümü (Amazon, CC BY 4.0; etiketler bu uygulamaya göre dönüştürüldü) ve bu uygulama için üretilen görev cümleleri
- Eğitimde kullanılmayan 80 görev cümlesinde: tarih, saat ve kişinin hepsi doğru %88,8 · etiket %77,5 · öncelik %97,5
- Etiket önerisi yalnızca model %90 ve üzeri emin olduğunda gösterilir.
- Nottan görev bulma: 50 örnek notta önerilerin %95'i gerçekten görev, 37 görevin 37'si bulundu. Örnekleri geliştirme sırasında biz yazdık, gerçek notlarda oran değişebilir.
- Düşük bellekli telefonlardaki hafif arayüzde nottan görev bulma yoktur. Resim, ses ve çizimler orada açılır ama eklenemez.

## Yayın

Firebase ve Google Play adımları için [YAYIN-KILAVUZU.md](YAYIN-KILAVUZU.md) dosyasına bak.

- Gizlilik politikası: https://mrnot-dd4e8.web.app/gizlilik
- Hesap silme: https://mrnot-dd4e8.web.app/hesap-silme

---

## English

MrNot is an Android app that keeps notes, tasks and shared team notebooks on one desk. It is on [Google Play](https://play.google.com/store/apps/details?id=app.katman.notes).

- **Notes and tasks:** colours, labels, due dates, priorities, repeating tasks, reminders you can complete or snooze from the notification. Notes also take pictures, voice recordings and drawings.
- **Offline first:** write without a connection; notes and tasks sync to your Google account later. Pictures and recordings stay on the phone and in the backup file.
- **Smart suggestions on the phone:** a small Turkish BERT model (12 MB) reads "tomorrow at 7" style phrases and suggests the day, time and label. It runs in plain Java on the device.
- **Ask your notebook:** an optional on-device language model (Gemma 4 E2B through llama.cpp, 2.6 GB download) answers questions from your own notes and shows which note the answer came from. Nothing is sent anywhere.
- **Private vault:** encrypted notes opened with the device lock. They stay on this phone and the assistant never reads them.
- **Team notebooks:** shared notes, comments and polls, with access controlled by Firestore security rules.

**Built with:** Java, a WebView interface in JavaScript, C++ (llama.cpp), Firebase Authentication, Cloud Firestore and WorkManager. Logic, interface and security rules have their own tests in `tests/`.

**Build:** JDK 17+ and Android SDK 36, then `gradlew assembleRelease`. Signing keys are not in this repository.
