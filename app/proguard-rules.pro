-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
# AGP 9 / R8 strict full mode: kütüphane kuralları sınıfı korur ama boş yapıcıyı korumaz.
# WorkManager, Room veritabanını yansıma ile oluşturur (WorkDatabase_Impl.<init>()).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
# WorkManager işçilerini (Worker) yansıma ile oluşturur.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
# androidx.startup başlatıcıları yansıma ile oluşturulur.
-keep class * implements androidx.startup.Initializer { <init>(); }
# Asistan kitaplığı (C++) bu adları arar.
-keep class app.katman.notes.AskLlama { native <methods>; }
-keep interface app.katman.notes.AskLlama$Step { *; }
-keepclassmembers class * implements app.katman.notes.AskLlama$Step { void at(int); }
