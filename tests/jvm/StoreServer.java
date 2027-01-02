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
                    case "pdf":out=db.addMedia(new JSONObject().put("type","pdf").put("name","Ders <4>").put("pages",3),StoreTest.PDF,StoreTest.THUMB,in.equals("1")).toString();break;
                    case "can":out=String.valueOf(AskDesk.on(android()));break;
                    case "askSet":AskDesk.set(android(),in.trim().equals("on"));out="{}";break;
                    case "askModel":AskDesk.test=in.trim().equals("yok")?null:new Canned(new JSONObject(in));out="{}";break;
                    case "askSteps":out=steps.toString();steps.clear();break;
                    case "askSeen":out=((Canned)AskDesk.test).seen.toString();break;
                    case "ask":{java.util.concurrent.SynchronousQueue<String> q=new java.util.concurrent.SynchronousQueue<>();AskDesk.run(android(),db,in,r->{if(r.contains("\"state\":\"ara\"")){steps.add(r);return;}try{q.offer(r,5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){}});out=q.poll(5,java.util.concurrent.TimeUnit.SECONDS);if(out==null)out="{}";break;}
                    case "planRead":out=PlanTalk.read(in,java.time.LocalDateTime.now()).toString();break;
                    case "pending":out=db.pending(db.scope()).toString();break;
                    default:db.change(p,new JSONObject(in));out="{\"ok\":true}";
                }
            }catch(IllegalArgumentException|IllegalStateException e){out="{\"error\":"+JSONObject.quote(e.getMessage())+"}";}
            catch(Exception e){e.printStackTrace();out="{\"error\":\"beklenmeyen\"}";}
            byte[] b=out.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,b.length);x.getResponseBody().write(b);x.close();
        });
        s.start();System.out.println("hazır");
    }
    private static final FakeAndroid phone=new FakeAndroid(null);private static android.content.Context android(){return phone;}
    /** Sahte model: kaynak başlığına göre hazır cevap verir ve kendisine giden her şeyi saklar. */
    private static final java.util.List<String> steps=new java.util.concurrent.CopyOnWriteArrayList<>();
    static final class Canned implements AskModel{final JSONObject a;final org.json.JSONArray seen=new org.json.JSONArray();Canned(JSONObject a){this.a=a;}
        public int limit(){return 12000;}
        public String complete(String job,String rules,String input) throws Exception{seen.put(input);if(a.optBoolean("down"))throw new AskPhone.Down("bellek");return a.optString(job.replaceAll("^kart\\d","kart"),"{}");}}
    private static void reset() throws Exception {db=StoreTest.fresh(Files.createTempDirectory("mrnot-ui").toFile());}
}
