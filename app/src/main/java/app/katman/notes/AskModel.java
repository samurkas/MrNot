package app.katman.notes;

/** Asistanın arkasındaki model. İnternetteki ya da telefondaki model aynı arayüzü uygular; seçim yapılana kadar uygulamada hiçbiri bağlı değildir. */
interface AskModel {
    /** Arka plan iş parçacığında çağrılır. JSON metni döndürür; bağlantı ya da model hatasında istisna atar. */
    String complete(String rules,String input) throws Exception;
    /** true ise istek telefondan çıkar: önce onay istenir, sırlar gizlenir. */
    boolean online();
    /** Tek istekte gönderilebilecek en uzun not metni (harf). */
    int limit();
}
