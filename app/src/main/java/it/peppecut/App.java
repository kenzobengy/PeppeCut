package it.peppecut;

import android.app.*;
import android.os.*;
import java.io.*;

public class App extends Application {
    @Override public void onCreate(){ super.onCreate(); it.peppecut.ui.Ui.caricaAccento(this); registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks(){ public void onActivityPreCreated(Activity a,Bundle b){ if(a.getClass().getName().startsWith("it.peppecut.")) it.peppecut.ui.Ui.tema(a); } public void onActivityCreated(Activity a,Bundle b){} public void onActivityStarted(Activity a){ it.peppecut.ui.Blocco.entra(); } public void onActivityResumed(Activity a){} public void onActivityPaused(Activity a){} public void onActivityStopped(Activity a){ it.peppecut.ui.Blocco.esce(); } public void onActivitySaveInstanceState(Activity a,Bundle b){} public void onActivityDestroyed(Activity a){} }); getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("esporta","Esportazione",NotificationManager.IMPORTANCE_LOW)); getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("pronto","Importazione finita",NotificationManager.IMPORTANCE_DEFAULT));
        Thread.UncaughtExceptionHandler h=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{ try(PrintWriter w=new PrintWriter(errore(this))){ w.println("PeppeCut "+versione(this)+" - "+Build.MANUFACTURER+" "+Build.MODEL+" - Android "+Build.VERSION.RELEASE); e.printStackTrace(w); }catch(Exception ignored){} h.uncaughtException(t,e); }); }
    public static File errore(android.content.Context c){ return new File(c.getFilesDir(),"errore.txt"); }
    public static String versione(android.content.Context c){ try{ return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName; }catch(Exception e){ return "?"; } }
}
