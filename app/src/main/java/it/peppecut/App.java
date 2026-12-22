package it.peppecut;

import android.app.*;
import android.os.Build;
import java.io.*;

public class App extends Application {
    @Override public void onCreate(){ super.onCreate(); getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("esporta","Esportazione",NotificationManager.IMPORTANCE_LOW));
        Thread.UncaughtExceptionHandler h=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{ try(PrintWriter w=new PrintWriter(errore(this))){ w.println("PeppeCut "+versione(this)+" - "+Build.MANUFACTURER+" "+Build.MODEL+" - Android "+Build.VERSION.RELEASE); e.printStackTrace(w); }catch(Exception ignored){} h.uncaughtException(t,e); }); }
    public static File errore(android.content.Context c){ return new File(c.getFilesDir(),"errore.txt"); }
    public static String versione(android.content.Context c){ try{ return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName; }catch(Exception e){ return "?"; } }
}
