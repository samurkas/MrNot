# MrNot 2.0.0 yayına hazırlık

Bu sürüm mevcut MrNot mağaza kaydını günceller. Paket adı `app.katman.notes`, sürüm kodu 14 ve hedef SDK 36'dır. Uygulama Android 8.0 ve üstünü destekler. Testten üretime geçiş iznini Play Console'da alabilirsin.

## 2.0.0'da değişen

- Yeni özellik **Defterine sor**: telefonda çalışan yapay zekâ asistanı. Firestore kuralları 1.9.0 ile aynıdır, yeniden yayınlanmaz.
- Yeni özellik **Sesle planla**: hızlı ayarlar kutucuğu ve kesintisiz dinleme. Yeni izin istemez (mikrofon izni 1.9.0'dan beri var). Kutucuk hizmetini yalnızca Android bağlayabilir.
- **Veri güvenliği formu değişmez.** Notlar ve sorular telefonda işlenir. Google'ın [tanımında](https://support.google.com/googleplay/android-developer/answer/10787469?hl=tr) telefondan çıkmayan veri "toplanan veri" değildir. Model dosyası Hugging Face'ten kullanıcı isteyince iner, bu sırada not gönderilmez.
- **Yeni izin yok.** Model bir veri dosyasıdır, çalıştırılabilir kod değildir; onu çalıştıran kitaplık paketin içindedir ([Cihaz ve ağın kötüye kullanımı](https://support.google.com/googleplay/android-developer/answer/16559646?hl=tr) kuralı).
- **Yapay zekâ içerik kuralı:** [kural](https://support.google.com/googleplay/android-developer/answer/14094294?hl=tr) sohbetin uygulamanın merkezinde olduğu uygulamaları kapsar, var olan özelliği yapay zekâyla geliştiren verimlilik uygulamalarını kapsam dışında sayar. MrNot bir not defteridir ve cevaplar yalnızca kullanıcının kendi notlarından gelir. Play yine de sorarsa bu cevap verilir; ısrar ederse uygulama içine "cevabı bildir" düğmesi eklemek gerekir.
- **Gizlilik sayfası** yeni bölümle birlikte, paket incelemeye gönderilmeden önce yayınlanmalıdır.
- **Bellek:** Play 15 Şubat 2027'den sonra geri okunamayan belleğe [sınır](https://support.google.com/googleplay/android-developer/answer/18852573?hl=tr) koyuyor (6 ve 8 GB telefonda ön planda 2,25 GB). Model ağırlıkları dosyadan okunduğu için bu sayıya girmez; 7 GB ve üstü telefonda hız için kullanılan ek dizilim girer. Ölçüm `tests/telefon/asistan.py` içindeki "Bellek" adımında.
- **Sonraki sürümlere:** Play, Nisan 2027'den sonra girişi olan uygulamalardan yeni telefonda dokunmadan oturum açmayı (Restore Credentials) isteyecek.

## 1. Ekip defterlerini etkinleştir

1. Firebase Console'da **MrNot** projesini aç. Proje kimliği `mrnot-dd4e8`.
2. **Firestore Database → Rules / Kurallar** sekmesini aç. Projedeki mevcut kuralları bir dosyaya kopyala. Bu arşivdeki `firestore.rules` hem kişisel defteri hem ekip kurallarını içerir. Eğer aynı veritabanında başka bir hizmetin kuralları varsa onları da koruyarak birleştir.
3. Kuralları düzenleyiciye aktar ve **Publish / Yayınla** düğmesine bas. Ekip koleksiyonlarını elle oluşturman gerekmez. Kullanıcı ilk ekibi kurunca Firestore kaydı oluşturur.
4. Firebase **Authentication → Sign-in method** bölümünde **Google** etkin olmalı. Play Console'da MrNot'un **Uygulama imzalama** sayfasından dağıtım sertifikasının SHA-1 değerini al. Firebase **Proje ayarları → Uygulamalarınız → app.katman.notes** altındaki parmak izlerine ekli olduğunu kontrol et. APK'yı doğrudan kurarak yapılan test için APK imzasının kaydı da gerekir. Güncel Android yapılandırmasında web OAuth istemcisi değiştiyse Firebase'den yeni `google-services.json` al, `app/` altına koy ve yeniden derle.

## 2. Veri açıklamalarını güncelle

Uygulama kişisel kayıtları ile ekip içeriğini ayrı saklar. Mağazanın veri güvenliği beyanını ekip üyeliği, profil adı, ortak notlar, yorumlar, anketler, hesapla ilişkilendirilen oylar ve içerik bildirimlerinin gerçek kullanımıyla karşılaştır. Mağaza metni ve yayın notları `store/Magaza-metni.txt` içinde.

1.9.0 ile gelenler: resimler ve ses kayıtları telefondan çıkmaz; yalnızca kullanıcının kendi kaydettiği yedek dosyasında bulunur. Çizimler notun bir parçası olarak hesaba eşitlenir. Konuşma, telefonun kendi konuşma tanıma hizmetine gider, uygulama yalnızca yazıyı alır. Google'ın [veri güvenliği tanımına](https://support.google.com/googleplay/android-developer/answer/10787469?hl=tr) göre telefondan çıkmayan veri "toplanan veri" sayılmaz; bu yüzden formda **Fotoğraflar** ve **Ses kayıtları** seçilmez. Notlar ve çizimler eşitlendiği için **Diğer kullanıcı tarafından oluşturulan içerik** seçili olmalı. Play Console mikrofon izni için ayrıca açıklama isterse gerekçe: "Kullanıcı düğmeye basınca nota ses kaydı eklemek".

Gizlilik ve hesap silme sayfaları `hosting-template/` altında. Proje kökünde aşağıdaki komuta kullandığın destek e-postasını ekleyerek `public/` dosyalarını üret. Mevcut barındırılan sitenin diğer sayfalarını koruyarak içerikleri ekle ve Firebase Hosting'e dağıt.

    node configure-hosting.cjs DESTEK_EPOSTAN

Mevcut mağaza girişindeki gizlilik ve hesap silme bağlantılarını gizli sekmede aç. Güncellenmiş ekip maddesi ve e-posta bağlantısı görünmeli. Şablonlardaki e-posta alanı kişiselleştirilmeden dağıtılmamalı.

## 3. İki hesapla kısa kabul testi

- Play Console'da mevcut MrNot kaydında bir test sürümü oluştur. 2.0.0 AAB'sini yükle. Önceki sürümde örnek kişisel not yazdığın telefona güncellemeyi Play'den kur. Aynı profilde notu aç. Gizli kasayı önceden kullandıysan cihaz kilidiyle açıp içeriği kontrol et.
- A ve B iki ayrı Google hesabıyla oturum açsın. A, **Masa → Ekip defterleri → Ekip oluştur** ile defteri oluştururken B'nin Google e-posta adresini yazsın (veya sonradan **Ekibi yönet → Kişi ekle**). B, **Ekip defterleri** ekranını açıp kuralları kabul edince ekip kendiliğinden listesinde görünsün. A'nın üye listesinde B'nin e-postası görünmeli; bekleyen davetler "Davet bekliyor" olarak listelenmeli.
- B bildirim iznini versin. A yeni bir not veya anket paylaşsın; B'nin telefonunda en geç 15-20 dakika içinde bildirim görünmeli ve dokununca paylaşım açılmalı. A, **Ekibi yönet** ekranında adı değiştirsin; sonra **Ekibi sil** ile silsin. Ekip B'nin listesinden kalkmalı.
- **Önce Firestore kurallarını yayınla:** 1.9.0 görevlere `repeat`, notlara `draw` alanı ekler. Eski kurallar bu alanları reddeder; kurallar yayınlanmadan tekrarlı görevler ve çizimli notlar Google hesabına eşitlenmez. Yeni kurallar eski sürümlerin kayıtlarını da kabul eder.
- Bugüne 35 dakika sonrası için saatli bir görev ekle; 5 dakika sonra bildirim gelmeli.
- Yeni görevde `yarın akşam 7'de toplantı` yaz; **Yarın, 19:00** önerisi çıkmalı, dokununca gün ve saat dolmalı, görev adı "Toplantı" kalmalı.
- **Profil ve ayarlar → Günlük plan hatırlatması** ile saati 2 dakika sonrasına ayarla; bildirim gelmeli ve dokununca Görevler açılmalı.
- A bir ortak not yayımlasın. B uygulamayı yeniden başlatmaya gerek kalmadan notu görsün, bir yorum ve önemli işareti eklesin. A değişiklikleri görsün. İkisi ankette oy versin. B seçimini değiştirdiğinde toplam oy sayısı iki kalmalı.
- B kendi masasında bir kişisel not oluştursun. A'nın ekip defterinde bu not görünmemeli. A üyeliği kaldırınca B sunucudan yeni ekip içeriği alamamalı. Önceden görülmüş bilgi veya alınmış ekran görüntüleri geri alınamaz.
- İki cihaz çevrimiçiyken ağ bağlantısını kesip geri getirerek hata ve yeniden deneme davranışını kontrol et. Ekip defterini açarken üyelik sunucudan doğrulanır.
- Play dağıtımında giriş başarısızsa hangi ekranda, hangi hata mesajıyla durduğunu kaydet. Google sağlayıcısını, Play dağıtım SHA-1 kaydını ve web OAuth istemcisinin doğru projede olduğunu kontrol et.

### 1.9.0'da yalnızca telefonda denenebilecekler

- Nota galeriden iki resim, kameradan bir resim ekle, kaydet ve notu yeniden aç. Dik çekilen fotoğraf dik görünmeli.
- Ses kaydı başlat. İlk seferde mikrofon izni sorulmalı. 10 saniye konuş, bitir, dinle. Kayıt sürerken ana ekrana dön; kayıt nota eklenmiş olmalı.
- Parmakla ve varsa kalemle çiz, silgiyi ve geri almayı dene, kaydet.
- Bir notu ve görevi sil, **Profil ve ayarlar → Çöp kutusu** ile geri al.
- **Yedek al** ile dosyayı İndirilenler'e kaydet. Uygulama verisi silinmiş ikinci bir telefonda **Yedekten geri yükle** ile aç; resimler ve sesler de gelmeli.
- 35 dakika sonrasına tekrarlı bir görev ekle. Bildirim gelince **Tamamlandı**'ya bas; uygulama açılmadan görev bitmeli, sıradaki görünmeli. Başka bir görevde **1 saat ertele**'yi dene.
- Yeni görevde ve yeni notta mikrofon düğmesiyle konuş; yazı doğru yere gelmeli.
- **Profil ve ayarlar → Sesle planla kutucuğu** ile kutucuğu ekle. Kutucuğa dokun, iki üç iş anlat, aralarda birkaç saniye sus: dinleme sürmeli. Liste doğru mu, günü ve saati bak, kaydet. Telefon kilitliyken de dene: önce kilit açılmalı.
- **Sesle planı onaysız kaydet**'i aç, yeniden anlat: doğrudan kaydedilmeli, **Hepsini geri al** kayıtları çöp kutusuna taşımalı. İnternet kapalıyken de dene.
- Kasadaki nota resim ekle; ekran kilidinden sonra kasa açılmadan resim görünmemeli.
- 1.8.0 kurulu telefona güncellemeyi kur; eski notlar, görevler ve kasa yerinde durmalı.
- Play'in puan penceresi yalnızca Play'den kurulan uygulamada çıkar ve çıkıp çıkmayacağına Play karar verir. Denemek için iç test kanalı ya da Play Console'daki dahili uygulama paylaşımı kullanılır.

## 4. Yayın

Mevcut uygulamada **Üretime başvur** etkinse başvuruyu gerçek kapalı test sonuçlarınla gönder. Erişim onaylandıktan ve test sürümü doğrulandıktan sonra aynı paketi üretime yükseltebilirsin. Sürüm kodu 14 Play tarafından zaten başka bir paket için kullanılmışsa kodu artırıp yeniden imzala. Play'e yüklenen dosya AAB, elle kurulum için APK'dır. Play'in dağıtım imzası doğrudan APK imzasından farklı olabilir. Verili test telefonunda uygulamayı kaldırmadan Play üzerinden güncelle.

## Bakım ve yeniden derleme

- Android Studio ve JDK 17 ile proje kökünü aç. SDK 36 ve Build Tools 36.0.0 kullan. Windows'ta `gradlew.bat lintRelease assembleRelease bundleRelease` çalıştır. Android Studio'da **Generate Signed App Bundle or APK** üzerinden kayıtlı yükleme anahtarınla imzala. Anahtarı ve parolasını ayrı sakla.
- Şikâyetler Firestore'da `teams/{ekip}/reports` altında tutulur. Geliştirici bildirimleri inceleyip gerekli moderasyonu yapmalıdır. Üyeler içerik veya yorum menüsünden bildirim gönderebilir ve yazarları bu cihazda engelleyebilir.
- Hesap silme talepleri için kayıtlı e-postayı doğrula. Yönetici erişimi olan hesapla `admin/` altında `npm install` ardından `node delete-account.cjs inspect UID` çalıştır. Kimliği doğrulanan kullanıcı için `node delete-account.cjs delete UID` hesabı, kişisel bulut verisini, sahibi olduğu ekipleri ve diğer ekiplerdeki katkılarını temizler. Ekip sahibinin hesabı silinirse o ekibin diğer üyelerinin ekip içeriği de silinir. Betik silme kilidini kullanır ve kesinti sonrası aynı UID ile sürdürülebilir. En az iki saat sonra `node delete-account.cjs cleanup UID` çalıştır. Kullanıcının cihazındaki yerel kopya ve gizli kasa için uygulamadaki yerel defter silme adımını açıkla.
- Kaynak arşivindeki `tests/firestore_emulator.py` ve `tests/firestore_kayitlar.py` yalnızca yerel Firestore emülatörüne gider. Emülatörü 8182 portunda bu kurallarla ve `demo-mrnot` proje kimliğiyle başlattıktan sonra `python tests/firestore_emulator.py` çalıştır.

## Resmî belgeler

- [Play App Signing](https://developer.android.com/studio/publish/app-signing)
- [Firebase Android Google girişi](https://firebase.google.com/docs/auth/android/google-signin)
- [Firestore güvenlik kuralları](https://firebase.google.com/docs/firestore/security/get-started)
