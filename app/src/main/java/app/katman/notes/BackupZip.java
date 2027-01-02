package app.katman.notes;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Yedek dosyası sıradan bir zip'tir: mrnot.json, resimler/KIMLIK.jpg, resimler/kucuk/KIMLIK.jpg, sesler/KIMLIK.m4a, pdf/KIMLIK.pdf (ilk sayfasının küçük resmi resimler/kucuk içinde).
 * Resim ve sesler uygulama olmadan da açılabilir. Okurken dosya adları asla diske yol olarak yazılmaz.
 */
final class BackupZip {
    private static final String BOOK="mrnot.json";
    private static final int MAX_JSON=64*1024*1024;
    private static final Pattern NAME=Pattern.compile("(resimler/kucuk|resimler|sesler|pdf)/([A-Za-z0-9-]{8,64})\\.(jpg|m4a|pdf)");
    private BackupZip(){}
    interface Source {byte[] open(String id,boolean small) throws Exception;}
    interface Sink {void put(String id,boolean small,byte[] data) throws Exception;}

    /** Yedeği yazar, dosyası okunamadığı için yedeğe giremeyen ek sayısını döndürür. */
    static int write(OutputStream out,String json,Source source) throws Exception {
        int missing=0;
        try(ZipOutputStream zip=new ZipOutputStream(out,StandardCharsets.UTF_8)){
            zip.setLevel(Deflater.BEST_SPEED);
            zip.putNextEntry(new ZipEntry(BOOK));zip.write(json.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            JSONArray notes=new JSONObject(json).getJSONArray("notes");java.util.Set<String> done=new java.util.HashSet<>();
            for(int i=0;i<notes.length();i++){
                JSONArray files=DeskStore.filesOf(notes.getJSONObject(i));
                for(int k=0;k<files.length();k++){
                    JSONObject f=files.getJSONObject(k);String id=f.getString("id");String type=f.getString("type");boolean audio=type.equals("audio");
                    if(!done.add(id))continue;
                    byte[] data=null;try{data=source.open(id,false);}catch(Exception ignored){}
                    if(data==null){missing++;continue;}
                    entry(zip,audio?"sesler/"+id+".m4a":type.equals("pdf")?"pdf/"+id+".pdf":"resimler/"+id+".jpg",data);
                    if(audio)continue;
                    byte[] small=null;try{small=source.open(id,true);}catch(Exception ignored){}
                    if(small!=null)entry(zip,"resimler/kucuk/"+id+".jpg",small);
                }
            }
        }
        return missing;
    }
    /** Resim ve ses zaten sıkıştırılmış olduğu için olduğu gibi konur. */
    private static void entry(ZipOutputStream zip,String name,byte[] data) throws IOException {
        CRC32 crc=new CRC32();crc.update(data);ZipEntry e=new ZipEntry(name);
        e.setMethod(ZipEntry.STORED);e.setSize(data.length);e.setCompressedSize(data.length);e.setCrc(crc.getValue());
        zip.putNextEntry(e);zip.write(data);zip.closeEntry();
    }

    static String readBook(InputStream in) throws Exception {
        try(ZipInputStream zip=new ZipInputStream(in,StandardCharsets.UTF_8)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;)if(BOOK.equals(e.getName()))return new String(all(zip,MAX_JSON),StandardCharsets.UTF_8);
        }catch(ZipException e){throw broken();}
        throw new IllegalArgumentException(Dil.t("Bu dosya bir MrNot yedeği değil. Adı MrNot-yedek ile başlayan dosyayı seç."));
    }
    /** Yalnızca istenen ekleri okur; tanınmayan ya da bozuk olanı atlar. */
    static void readMedia(InputStream in,java.util.Set<String> wanted,Sink sink) throws Exception {
        if(wanted.isEmpty())return;
        try(ZipInputStream zip=new ZipInputStream(in,StandardCharsets.UTF_8)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                Matcher m=NAME.matcher(e.getName());
                if(!m.matches()||!wanted.contains(m.group(2)))continue;
                byte[] data=all(zip,Media.MAX_BYTES);String kind=m.group(1);
                if(kind.equals("sesler")?sound(data):kind.equals("pdf")?PdfPages.looks(data):picture(data))sink.put(m.group(2),m.group(1).endsWith("kucuk"),data);
            }
        }catch(ZipException|java.io.EOFException e){throw broken();}
    }
    static boolean picture(byte[] d){return d.length>3&&(d[0]&255)==0xFF&&(d[1]&255)==0xD8&&(d[2]&255)==0xFF;}
    static boolean sound(byte[] d){return d.length>11&&d[4]=='f'&&d[5]=='t'&&d[6]=='y'&&d[7]=='p';}
    private static IllegalArgumentException broken(){return new IllegalArgumentException(Dil.t("Yedek dosyası bozuk ya da yarım inmiş. Dosyayı yeniden indirip dene."));}
    static byte[] all(InputStream in,int max) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[65536];
        for(int n;(n=in.read(buf))>0;){if(out.size()+n>max)throw new IllegalArgumentException(Dil.t("Yedek dosyası çok büyük."));out.write(buf,0,n);}
        return out.toByteArray();
    }
}
