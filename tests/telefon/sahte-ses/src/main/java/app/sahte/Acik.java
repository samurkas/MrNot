package app.sahte;
import android.app.*;
public final class Acik extends Service{
    @Override public android.os.IBinder onBind(android.content.Intent i){return null;}
    @Override public int onStartCommand(android.content.Intent i,int f,int id){getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("s","s",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"s").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Sahte ses").build(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);return START_STICKY;}
}
