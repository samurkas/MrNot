package app.katman.notes;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Nota eklenen resim ve ses dosyaları. Her dosya AES-GCM ile şifreli durur. Normal notların ekleri "n" klasöründe,
 * kasadaki notlarınki "k-DEFTER" klasöründe ve kasa anahtarıyla saklanır; kasa kilitliyken okunamaz.
 * Dosya adı yalnızca rastgele kimliktir. Resimlerin küçük hâli aynı kimlikle ".k" uzantısını alır.
 */
final class Media {
    static final int MAX_BYTES=24*1024*1024;
    private static final byte VERSION=1;
    private final File root;
    Media(File base){root=new File(base,"ekler");}

    static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9-]{8,64}");}
    private File folder(String vault){return new File(root,vault==null?"n":"k-"+vault);}
    private File file(String id,boolean small,String vault){
        if(!validId(id))throw new IllegalArgumentException(Dil.t("Ek kimliği geçersiz."));
        return new File(folder(vault),small?id+".k":id);
    }
    private static byte[] label(File f){return ("ek."+f.getParentFile().getName()+"."+f.getName()).getBytes(StandardCharsets.UTF_8);}

    boolean has(String id,String vault){return file(id,false,vault).isFile();}

    void write(String id,boolean small,String vault,SecretKey key,byte[] plain) throws Exception {
        if(plain.length>MAX_BYTES)throw new IllegalArgumentException(Dil.t("Bu dosya çok büyük."));
        File target=file(id,small,vault),dir=target.getParentFile();
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException(Dil.t("Klasör oluşturulamadı."));
        byte[] iv=new byte[12];new SecureRandom().nextBytes(iv);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));c.updateAAD(label(target));
        byte[] sealed=c.doFinal(plain),out=new byte[13+sealed.length];
        out[0]=VERSION;System.arraycopy(iv,0,out,1,12);System.arraycopy(sealed,0,out,13,sealed.length);
        File part=new File(dir,target.getName()+".tmp");
        try{
            Files.write(part.toPath(),out);
            Files.move(part.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }catch(IOException e){part.delete();throw new IllegalStateException(Dil.t("Ek için telefonda yeterli yer yok."));}
    }
    byte[] read(String id,boolean small,String vault,SecretKey key) throws Exception {
        File f=file(id,small,vault);byte[] in=Files.readAllBytes(f.toPath());
        if(in.length<29||in[0]!=VERSION)throw new IOException(Dil.t("Ek okunamadı."));
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,in,1,12));c.updateAAD(label(f));
        return c.doFinal(in,13,in.length-13);
    }
    /** Not kasaya girerken ya da çıkarken eki yeni anahtarla yazar. Eskisi, defter kaydedildikten sonra silinir. */
    void copy(String id,String from,SecretKey fromKey,String to,SecretKey toKey) throws Exception {
        if(has(id,to))return;
        if(file(id,true,from).isFile())write(id,true,to,toKey,read(id,true,from,fromKey));
        write(id,false,to,toKey,read(id,false,from,fromKey));
    }
    void delete(String id,String vault){file(id,false,vault).delete();file(id,true,vault).delete();}

    /** Klasördeki, en az verilen yaştaki ek kimlikleri. Yarım kalmış geçici dosyalar bu sırada silinir. */
    List<String> ids(String vault,long olderThan){
        List<String> out=new ArrayList<>();File[] all=folder(vault).listFiles();if(all==null)return out;
        for(File f:all){
            if(f.lastModified()>olderThan)continue;
            String name=f.getName();
            if(name.endsWith(".tmp")){f.delete();continue;}
            if(name.endsWith(".k"))name=name.substring(0,name.length()-2);
            if(validId(name)&&!out.contains(name))out.add(name);
        }
        return out;
    }
    void dropVault(String scope){File[] all=folder(scope).listFiles();if(all!=null)for(File f:all)f.delete();folder(scope).delete();}
}
