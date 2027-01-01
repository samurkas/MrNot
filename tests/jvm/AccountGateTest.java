package app.katman.notes;
/** Google hesabı hangi yaşta ve ülkede kapanır? Yaş bilinmiyorsa yaş varsayılmaz. */
public final class AccountGateTest{static int n;static void eq(String a,String b,String what){n++;if(!a.equals(b))throw new AssertionError(what+": beklenen "+b+", çıkan "+a);}
public static void main(String[] x){
    eq(AccountGate.fromAge(0,12),"child","12 ve altı");eq(AccountGate.fromAge(0,10),"child","özel aralık 0-10");eq(AccountGate.fromAge(11,12),"child","özel aralık 11-12");
    eq(AccountGate.fromAge(13,15),"","13-15");eq(AccountGate.fromAge(16,17),"","16-17");eq(AccountGate.fromAge(18,null),"","yetişkin");eq(AccountGate.fromAge(null,null),"","paylaşılmamış");
    eq(AccountGate.country("tr","de","FR"),"TR","önce hat");eq(AccountGate.country("","de","TR"),"DE","hat yoksa şebeke");eq(AccountGate.country(null,null,"GB"),"GB","ikisi de yoksa saat dilimi");eq(AccountGate.country("","","001"),"","bilinmiyor");
    for(String c:"TR US BR CA AU IN CH RS UA AZ".split(" "))eq(AccountGate.reason("",c,false),"","açık ülke "+c);
    for(String c:"DE FR NL AT IE PL GB NO IS LI".split(" ")){eq(AccountGate.reason("",c,false),"region","yeni giriş "+c);eq(AccountGate.reason("",c,true),"","açık hesap sürer "+c);}
    eq(AccountGate.reason("child","US",true),"child","çocuk, açık hesap");eq(AccountGate.reason("child","DE",false),"child","yaş önce gelir");eq(AccountGate.reason("verify","US",false),"verify","doğrulanmamış");eq(AccountGate.reason("","",false),"","ülke bilinmiyor");
    for(String r:new String[]{"child","verify","region"}){n++;if(AccountGate.text(r).length()<40)throw new AssertionError("açıklama yok "+r);}eq(AccountGate.text(""),"","açıkken yazı yok");
    System.out.println("GEÇTİ: "+n+" hesap kapısı denetimi");}}
