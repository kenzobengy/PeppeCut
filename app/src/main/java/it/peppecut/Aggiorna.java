package it.peppecut;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.util.function.IntConsumer;

/** Aggiornamento dall'app: cerca l'ultima versione pubblicata su GitHub, la scarica e apre l'installazione di Android. */
public class Aggiorna extends BroadcastReceiver {
    public static class Versione { public String nome,url; public int numero; }
    private static final String BASE="https://github.com/kenzobengy/PeppeCut/releases";
    public static volatile String esito;
    public static long attuale(Context c){ try{ return c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode(); }catch(Exception e){ return Long.MAX_VALUE; } }
    private static HttpURLConnection apri(String u) throws IOException { HttpURLConnection h=(HttpURLConnection)new URL(u).openConnection(); h.setConnectTimeout(10000); h.setReadTimeout(20000); h.setRequestProperty("User-Agent","PeppeCut"); if(h.getResponseCode()!=200) throw new IOException("Risposta "+h.getResponseCode()); return h; }

    /** La versione pubblicata, se è più nuova di quella indicata; altrimenti null. */
    public static Versione cerca(long attuale) throws Exception {
        // la pagina "latest" rimanda all'ultima versione: a differenza dell'API di GitHub non ha un limite di richieste
        HttpURLConnection h=(HttpURLConnection)new URL(BASE+"/latest").openConnection(); h.setInstanceFollowRedirects(false); h.setConnectTimeout(10000); h.setReadTimeout(20000); h.setRequestProperty("User-Agent","PeppeCut");
        try{ String l=h.getHeaderField("Location"); if(l==null||!l.contains("/tag/V")) throw new IOException("Risposta "+h.getResponseCode()); Versione v=new Versione(); v.nome=l.substring(l.lastIndexOf('/')+1); v.numero=Integer.parseInt(v.nome.replaceAll("\\D","")); v.url=BASE+"/download/"+v.nome+"/PeppeCut_"+v.nome+".apk"; return v.numero>attuale?v:null; } finally { h.disconnect(); }
    }
    public static File scarica(Context c,Versione v,IntConsumer prog) throws Exception {
        File f=new File(c.getCacheDir(),"aggiornamento.apk"); HttpURLConnection h=apri(v.url); try(InputStream i=h.getInputStream();OutputStream o=new FileOutputStream(f)){ long tot=h.getContentLengthLong(),fatti=0; byte[] b=new byte[65536]; int n; while((n=i.read(b))>0){ o.write(b,0,n); fatti+=n; if(tot>0) prog.accept((int)(fatti*100/tot)); } } finally { h.disconnect(); }
        PackageInfo p=c.getPackageManager().getPackageArchiveInfo(f.getPath(),0); if(p==null||!c.getPackageName().equals(p.packageName)||p.getLongVersionCode()!=v.numero){ f.delete(); throw new IOException("Il file scaricato non è valido, riprova"); } return f;
    }
    public static boolean permesso(Context c){ return c.getPackageManager().canRequestPackageInstalls(); }
    public static Intent chiediPermesso(Context c){ return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+c.getPackageName())); }
    /** Consegna il file ad Android, che chiede conferma. La firma la controlla il sistema. */
    public static void installa(Context c,File f) throws IOException {
        esito=null; PackageInstaller pi=c.getPackageManager().getPackageInstaller(); PackageInstaller.SessionParams sp=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL); sp.setAppPackageName(c.getPackageName()); int id=pi.createSession(sp);
        try(PackageInstaller.Session s=pi.openSession(id)){ try(InputStream i=new FileInputStream(f);OutputStream o=s.openWrite("app",0,f.length())){ byte[] b=new byte[65536]; int n; while((n=i.read(b))>0) o.write(b,0,n); s.fsync(o); }
            s.commit(PendingIntent.getBroadcast(c,id,new Intent(c,Aggiorna.class),PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0)).getIntentSender()); }
    }
    @Override public void onReceive(Context c,Intent i){
        int s=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(s==PackageInstaller.STATUS_PENDING_USER_ACTION){ Intent k=i.getParcelableExtra(Intent.EXTRA_INTENT); if(k!=null) c.startActivity(k.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        else if(s!=PackageInstaller.STATUS_SUCCESS&&s!=PackageInstaller.STATUS_FAILURE_ABORTED){ esito=i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE); android.widget.Toast.makeText(c,"Aggiornamento non riuscito: "+esito,android.widget.Toast.LENGTH_LONG).show(); }
    }
}
