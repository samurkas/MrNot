package app.katman.notes;

import com.sun.net.httpserver.HttpServer;
import org.json.JSONObject;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** tests/arayuz.test.cjs için: arayüzü gerçek DeskStore'a bağlar. Yalnızca bu bilgisayardan erişilir. */
public final class StoreServer {
    static DeskStore db;
    public static void main(String[] a) throws Exception {
        reset();
        HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",Integer.getInteger("port",8399)),0);
        s.createContext("/",x->{
            String out,in=new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8),p=x.getRequestURI().getPath().substring(1);
            try{
                switch(p){
                    case "state":out=db.view().toString();break;
                    case "stash":db.stash(in.trim());out="{}";break;
                    case "takeStash":out=db.takeStash();break;
                    case "reset":reset();out="{}";break;
                    case "unlock":db.unlock();out="{}";break;
                    case "lock":db.lock();out="{}";break;
                    case "google":db.connect("google","u1","Test","t@example.com");db.enableSync(db.scope());out="{}";break;
                    case "image":out=db.addMedia(new JSONObject().put("type","image").put("w",8).put("h",6),StoreTest.JPG,StoreTest.THUMB,in.equals("1")).toString();break;
                    case "audio":out=db.addMedia(new JSONObject().put("type","audio").put("ms",65000),StoreTest.M4A,null,in.equals("1")).toString();break;
                    case "pending":out=db.pending(db.scope()).toString();break;
                    default:db.change(p,new JSONObject(in));out="{\"ok\":true}";
                }
            }catch(IllegalArgumentException|IllegalStateException e){out="{\"error\":"+JSONObject.quote(e.getMessage())+"}";}
            catch(Exception e){e.printStackTrace();out="{\"error\":\"beklenmeyen\"}";}
            byte[] b=out.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,b.length);x.getResponseBody().write(b);x.close();
        });
        s.start();System.out.println("hazır");
    }
    private static void reset() throws Exception {db=StoreTest.fresh(Files.createTempDirectory("mrnot-ui").toFile());}
}
