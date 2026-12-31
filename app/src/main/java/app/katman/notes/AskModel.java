package app.katman.notes;

/** Asistanın arkasındaki model. Yalnızca telefonda çalışan model bağlanır; internetteki bir hizmete istek gönderen kod uygulamada yoktur. */
interface AskModel {
    /** Arka plan iş parçacığında çağrılır. job: asistan.gbnf içindeki biçimin adı. JSON metni döndürür; model çalışmazsa istisna atar. */
    String complete(String job,String rules,String input) throws Exception;
    /** Tek istekte okunabilecek en uzun not metni (harf). */
    int limit();
}
