package it.peppecut;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import it.peppecut.model.Clip;
import it.peppecut.video.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import org.json.*;

/** Importa le registrazioni della telecamera anche a schermo spento. La richiesta resta scritta finché non è conclusa: dopo uno spegnimento si riprende da lì. */
public class ImportaService extends Service {
    public static final String LEGGI="leggi",CLIP="clip",SALVA="salva";
    /** Un'importazione: cosa fare, a che punto è, com'è andata. */
    public static class Opera { public final JSONObject j; public final String id,tipo; public final int dove; public volatile int progresso; public volatile boolean finita; public volatile String errore; public volatile Object esito; public final AtomicBoolean stop=new AtomicBoolean(); Telecamera.Lettura lettura;
        Opera(JSONObject j,Telecamera.Lettura t){ this.j=j; lettura=t; id=j.optString("id"); tipo=j.optString("tipo"); dove=j.optInt("dove"); }
        public String titolo(){ return tipo.equals(LEGGI)?"Leggo le registrazioni":tipo.equals(CLIP)?"Preparo i video":"Salvo in MP4"; } }
    public interface Ascolto { /** Chiamato sul filo dell'interfaccia. */ void finita(Opera o); boolean davanti(); }
    private static volatile Opera ora; private static WeakReference<Ascolto> chi=new WeakReference<>(null);
    public static void ascolta(Ascolto a){ chi=new WeakReference<>(a); }
    public static Opera di(String id){ Opera o=ora; return o!=null&&o.id.equals(id)?o:null; }
    public static boolean occupato(){ Opera o=ora; return o!=null&&!o.finita; }

    // ---- la richiesta scritta ----
    private static SharedPreferences pr(Context c){ return c.getSharedPreferences("importa",0); }
    /** Una richiesta rimasta a metà perché il telefono si è spento o ha chiuso l'app. */
    public static JSONObject interrotta(Context c){ if(ora!=null) return null; String s=pr(c).getString("j",null); if(s==null) return null; try{ JSONObject j=new JSONObject(s); if(Archivio.carica(c,j.optString("id"))!=null) return j; }catch(JSONException ignored){} scorda(c); return null; }
    public static int punto(Context c){ return pr(c).getInt("punto",0); }
    /** C'è una richiesta in corso o da riprendere. */
    public static boolean aperta(Context c){ return ora!=null||pr(c).contains("j"); }
    public static void scorda(Context c){ String s=pr(c).getString("j",null); pr(c).edit().clear().commit(); if(s!=null) try{ permessi(c,new JSONObject(s),false); }catch(JSONException ignored){} }
    /** Conclusa e consegnata: non c'è più niente da riprendere. */
    public static void chiudi(Context c,Opera o){ if(ora!=o) return; ora=null; scorda(c); }
    public static JSONObject nuova(String id,int dove,List<Uri> l,Uri albero){ try{ JSONArray a=new JSONArray(); if(l!=null) for(Uri u:l) a.put(u.toString()); return new JSONObject().put("id",id).put("tipo",LEGGI).put("dove",dove).put("file",a).put("albero",albero==null?"":albero.toString()).put("una",true); }catch(JSONException e){ throw new IllegalStateException(e); } }
    private static List<Uri> file(JSONObject j){ List<Uri> l=new ArrayList<>(); JSONArray a=j.optJSONArray("file"); for(int i=0;a!=null&&i<a.length();i++) l.add(Uri.parse(a.optString(i))); return l; }
    /** Android ne conserva un numero limitato per app: con moltissimi file singoli si tiene solo il permesso momentaneo. */
    private static void permessi(Context c,JSONObject j,boolean prendi){ List<Uri> l=file(j); if(l.size()>(Build.VERSION.SDK_INT>=30?250:60)) l=new ArrayList<>(); if(!j.optString("albero").isEmpty()) l.add(Uri.parse(j.optString("albero"))); for(Uri u:l) if("content".equals(u.getScheme())) try{ if(prendi) c.getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); else c.getContentResolver().releasePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); }catch(SecurityException ignored){} }

    /** t: quello che è già stato letto, oppure null per rileggere i file. */
    public static boolean avvia(Context c,JSONObject j,Telecamera.Lettura t){ if(occupato()) return false; Opera o=new Opera(j,t); ora=o; permessi(c,j,true); int p=punto(c); String s=j.toString(); pr(c).edit().putString("j",s).putInt("punto",o.tipo.equals(LEGGI)?0:p).commit(); o.progresso=t==null&&!o.tipo.equals(LEGGI)?p:0;
        Context a=c.getApplicationContext(); try{ c.startForegroundService(new Intent(c,ImportaService.class)); }catch(RuntimeException e){ Diario.scrivi("importa senza servizio: "+e); new Thread(()->lavora(a,o,null),"telecamera").start(); } return true; }

    private static Notification n(Context c,Opera o,int p){ return new Notification.Builder(c,"esporta").setSmallIcon(R.drawable.ic_esporta).setContentTitle(o.titolo()).setContentText(p+"%").setProgress(100,p,p==0).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(torna(c)).build(); }
    /** Riporta davanti l'app com'era. */
    private static PendingIntent torna(Context c){ return PendingIntent.getActivity(c,2,c.getPackageManager().getLaunchIntentForPackage(c.getPackageName()),PendingIntent.FLAG_IMMUTABLE); }
    @Override public IBinder onBind(Intent i){ return null; }
    @Override public int onStartCommand(Intent in,int f,int s){ Opera o=ora; if(o==null||o.finita){ startForeground(3,new Notification.Builder(this,"esporta").setSmallIcon(R.drawable.ic_esporta).setContentTitle("PeppeCut").build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(s); return START_NOT_STICKY; } startForeground(3,n(this,o,0),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); new Thread(()->lavora(getApplicationContext(),o,()->{ if(!occupato()) stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(s); }),"telecamera").start(); return START_NOT_STICKY; }

    private static List<List<Registrazione.Ripresa>> gruppi(List<Registrazione.Ripresa> R,boolean una){ if(una) return Registrazione.blocchi(R); List<List<Registrazione.Ripresa>> g=new ArrayList<>(); for(Registrazione.Ripresa r:R) g.add(Collections.singletonList(r)); return g; }
    private static void lavora(Context c,Opera o,Runnable fuori){ PowerManager.WakeLock wl=c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"peppecut:importa"); wl.acquire(6*3600_000L); NotificationManager nm=c.getSystemService(NotificationManager.class); nm.cancel(4); int[] u={-1}; IntConsumer av=x->{ if(x==u[0]) return; u[0]=x; o.progresso=x; if(!o.tipo.equals(LEGGI)) pr(c).edit().putInt("punto",x).apply(); if(fuori!=null) nm.notify(3,n(c,o,x)); };
        try{ Telecamera.Lettura t=o.lettura; if(t==null){ String a=o.j.optString("albero"); t=Telecamera.leggi(c,a.isEmpty()?file(o.j):Telecamera.cartella(c,Uri.parse(a),o.stop),o.tipo.equals(LEGGI)?av:x->{},o.stop); }
            if(o.stop.get()||o.tipo.equals(LEGGI)) o.esito=t; else { List<List<Registrazione.Ripresa>> g=gruppi(t.riprese,o.j.optBoolean("una",true)); List<Clip> l=new ArrayList<>(); int n=0; for(int i=0;i<g.size()&&!o.stop.get();i++){ int k=i; IntConsumer q=x->av.accept((k*100+x)/g.size()); if(o.tipo.equals(CLIP)){ Clip z=Telecamera.clip(c,t,g.get(i),q,o.stop); if(z!=null) l.add(z); } else if(Telecamera.salva(c,t,g.get(i),q,o.stop)!=null) n++; } o.esito=o.tipo.equals(CLIP)?l:(Object)n; }
        }catch(Throwable e){ o.errore=e.getMessage()==null?e.toString():e.getMessage(); Diario.scrivi(o.titolo()+": "+e); }
        CountDownLatch fatto=new CountDownLatch(1); boolean[] visto={false}; new Handler(Looper.getMainLooper()).post(()->{ try{ o.finita=true; Ascolto a=chi.get(); if(a!=null){ visto[0]=a.davanti(); a.finita(o); } if(o.stop.get()) chiudi(c,o); } finally { fatto.countDown(); } }); try{ fatto.await(20,TimeUnit.SECONDS); }catch(InterruptedException ignored){}
        if(!visto[0]&&!o.stop.get()) nm.notify(4,new Notification.Builder(c,"pronto").setSmallIcon(R.drawable.ic_esporta).setContentTitle(o.errore!=null?"Importazione non riuscita":o.tipo.equals(LEGGI)?"Registrazioni lette":o.tipo.equals(CLIP)?"Ripresa pronta":"Salvato in MP4").setContentText(o.errore!=null?o.errore:o.tipo.equals(LEGGI)?"Tocca per scegliere come usarle":o.tipo.equals(CLIP)?"Tocca per tornare al montaggio":"Nella galleria, cartella Movies/PeppeCut").setAutoCancel(true).setContentIntent(torna(c)).build());
        if(fuori!=null) fuori.run(); if(wl.isHeld()) wl.release(); }
}
