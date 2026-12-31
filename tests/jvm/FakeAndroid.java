package app.katman.notes;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.io.File;
import java.security.*;
import java.util.*;
import javax.crypto.*;

/** DeskStore'u bilgisayarda gerçek koduyla çalıştırmak için bellekte SharedPreferences ve AndroidKeyStore. */
final class FakeAndroid extends ContextWrapper {
    final Prefs prefs=new Prefs();final File dir;
    FakeAndroid(File dir){super(null);this.dir=dir;if(Security.getProvider("AndroidKeyStore")==null)Security.addProvider(new Keys());}
    @Override public SharedPreferences getSharedPreferences(String n,int m){return prefs;}
    @Override public File getFilesDir(){return dir;}
    @Override public Context getApplicationContext(){return this;}
    @Override public File getExternalFilesDir(String t){return dir==null?null:new File(dir,t);}

    static final class Prefs implements SharedPreferences {
        final Map<String,Object> map=new TreeMap<>();
        public Map<String,?> getAll(){return map;}
        public String getString(String k,String d){return map.containsKey(k)?(String)map.get(k):d;}
        public Set<String> getStringSet(String k,Set<String> d){return d;}
        public int getInt(String k,int d){return d;}public long getLong(String k,long d){return d;}public float getFloat(String k,float d){return d;}
        public boolean getBoolean(String k,boolean d){return map.containsKey(k)?(Boolean)map.get(k):d;}
        public boolean contains(String k){return map.containsKey(k);}
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
        public Editor edit(){return new Editor(){
            final Map<String,Object> put=new HashMap<>();final Set<String> gone=new HashSet<>();
            public Editor putString(String k,String v){put.put(k,v);return this;}public Editor putStringSet(String k,Set<String> v){return this;}
            public Editor putInt(String k,int v){return this;}public Editor putLong(String k,long v){return this;}public Editor putFloat(String k,float v){return this;}
            public Editor putBoolean(String k,boolean v){put.put(k,v);return this;}public Editor remove(String k){gone.add(k);return this;}public Editor clear(){return this;}
            public boolean commit(){map.keySet().removeAll(gone);map.putAll(put);return true;}public void apply(){commit();}
        };}
    }
    public static final class Keys extends Provider {
        static final Map<String,SecretKey> store=new HashMap<>();
        Keys(){super("AndroidKeyStore","1","test");put("KeyStore.AndroidKeyStore",Store.class.getName());put("KeyGenerator.AES",Gen.class.getName());}
    }
    public static final class Gen extends KeyGeneratorSpi {
        String alias;
        protected void engineInit(SecureRandom r){}
        protected void engineInit(java.security.spec.AlgorithmParameterSpec p,SecureRandom r){alias=((android.security.keystore.KeyGenParameterSpec)p).getKeystoreAlias();}
        protected void engineInit(int n,SecureRandom r){}
        protected SecretKey engineGenerateKey(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);SecretKey k=new javax.crypto.spec.SecretKeySpec(b,"AES");Keys.store.put(alias,k);return k;}
    }
    public static final class Store extends KeyStoreSpi {
        public Key engineGetKey(String a,char[] p){return Keys.store.get(a);}
        public java.security.cert.Certificate[] engineGetCertificateChain(String a){return null;}
        public java.security.cert.Certificate engineGetCertificate(String a){return null;}
        public Date engineGetCreationDate(String a){return new Date();}
        public void engineSetKeyEntry(String a,Key k,char[] p,java.security.cert.Certificate[] c){}
        public void engineSetKeyEntry(String a,byte[] k,java.security.cert.Certificate[] c){}
        public void engineSetCertificateEntry(String a,java.security.cert.Certificate c){}
        public void engineDeleteEntry(String a){}
        public Enumeration<String> engineAliases(){return Collections.enumeration(Keys.store.keySet());}
        public boolean engineContainsAlias(String a){return Keys.store.containsKey(a);}
        public int engineSize(){return Keys.store.size();}
        public boolean engineIsKeyEntry(String a){return true;}
        public boolean engineIsCertificateEntry(String a){return false;}
        public String engineGetCertificateAlias(java.security.cert.Certificate c){return null;}
        public void engineStore(java.io.OutputStream o,char[] p){}
        public void engineLoad(java.io.InputStream i,char[] p){}
    }
}
