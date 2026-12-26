# MrNot

Notlarını, görevlerini ve ekip defterlerini tek bir çalışma masasında toplayan Android uygulaması.

**Sürüm:** 1.8.0 (sürüm kodu 12) · **Paket:** `app.katman.notes` · **Android 8.0+** (minSdk 26, targetSdk 36)

## Özellikler

- **Notlar ve görevler:** renk, etiket, sabitleme, tarih, saat ve öncelik.
- **Görev hatırlatması:** saati olan görevden 30 dakika önce bildirim. 30 dakikadan az kaldıysa görev saatinde gelir.
- **Akıllı öneriler:** görev adına "yarın akşam 7'de Ahmet'le toplantı" yazınca gün ve saat, notlarda etiket önerilir. Dokunmadan hiçbir şey değişmez. Model telefonda çalışır, yazılanlar bunun için hiçbir yere gönderilmez.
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

## Akıllı öneri modeli

- Temel model: [turkish-mini-bert-uncased](https://huggingface.co/ytu-ce-cosmos/turkish-mini-bert-uncased) (ytu-ce-cosmos, MIT)
- Eğitim verisi: [MASSIVE 1.0](https://github.com/alexa/massive) Türkçe bölümü (Amazon, CC BY 4.0; etiketler bu uygulamaya göre dönüştürüldü) ve bu uygulama için üretilen görev cümleleri
- Eğitimde kullanılmayan 80 görev cümlesinde: tarih, saat ve kişinin hepsi doğru %88,8 · etiket %77,5 · öncelik %97,5
- Etiket önerisi yalnızca model %90 ve üzeri emin olduğunda gösterilir.
- Düşük bellekli telefonlardaki hafif arayüzde öneri yoktur.

## Yayın

Firebase ve Google Play adımları için [YAYIN-KILAVUZU.md](YAYIN-KILAVUZU.md) dosyasına bak.

- Gizlilik politikası: https://mrnot-dd4e8.web.app/gizlilik
- Hesap silme: https://mrnot-dd4e8.web.app/hesap-silme
