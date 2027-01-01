package app.sahte;
public final class Ac extends android.app.Activity{@Override protected void onResume(){super.onResume();startForegroundService(new android.content.Intent(this,Acik.class));new android.os.Handler(getMainLooper()).postDelayed(this::finish,2500);}}
