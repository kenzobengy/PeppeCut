package it.peppecut;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import it.peppecut.model.Project;
import it.peppecut.ui.EsportaActivity;
import it.peppecut.video.*;
import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

/** Esporta anche a schermo spento o con un'altra app aperta. */
public class EsportaService extends Service {
    public static volatile boolean attivo; public static volatile int progresso; public static volatile String esito,errore; public static volatile Uri risultato; public static volatile long inizio; static AtomicBoolean stop=new AtomicBoolean();
    public static void annulla(){ stop.set(true); }
    public static void avvia(Context c,String id,Uscita u,Uri dove,String nome){ if(attivo) return; attivo=true; progresso=0; esito=errore=null; risultato=null; inizio=SystemClock.elapsedRealtime(); stop=new AtomicBoolean(); c.startForegroundService(new Intent(c,EsportaService.class).putExtra("id",id).putExtra("u",u.toJson().toString()).putExtra("dove",dove==null?null:dove.toString()).putExtra("nome",nome)); }
    @Override public IBinder onBind(Intent i){ return null; }
    private Notification n(int p){ return new Notification.Builder(this,"esporta").setSmallIcon(R.drawable.ic_esporta).setContentTitle("Esportazione in corso").setContentText(p+"%").setProgress(100,p,p==0).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,EsportaActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)).build(); }
    @Override public int onStartCommand(Intent in,int f,int s){
        if(in==null){ stopSelf(); return START_NOT_STICKY; } startForeground(1,n(0),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); AtomicBoolean st=stop;
        new Thread(()->{ PowerManager.WakeLock wl=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"peppecut:esporta"); wl.acquire(6*3600_000L); File tmp=null; Uri u=null; boolean mia=false;
            try{ Project p=Archivio.carica(this,in.getStringExtra("id")); Uscita q=Uscita.from(in.getStringExtra("u")); String d=in.getStringExtra("dove"),nome=in.getStringExtra("nome"); File dir=new File(getCacheDir(),"uscita"); dir.mkdirs(); File[] vecchi=dir.listFiles(); if(vecchi!=null) for(File x:vecchi) x.delete(); tmp=new File(dir,"video."+q.estensione()); if(dir.getUsableSpace()<q.peso(p.durata())*21/10) throw new Exception("Spazio insufficiente: servono circa "+Uscita.mb(q.peso(p.durata())*21/10)+" liberi durante l'esportazione");
                if(!p.filigrana.uri.isEmpty()&&p.filigrana.modo!=2&&!p.tracce[0].clip.isEmpty()){ java.util.List<it.peppecut.model.Clip> l=p.tracce[0].clip; for(it.peppecut.model.Clip c:new it.peppecut.model.Clip[]{l.get(0),l.get(l.size()-1)}) if(!c.nChiave.equals(c.chiaveNero())) Media.misuraNero(this,c); }
                int[] ult={-1}; java.util.function.IntConsumer av=x->{ progresso=x; if(x!=ult[0]){ ult[0]=x; getSystemService(NotificationManager.class).notify(1,n(x)); } }; if(q.copia) Copia.esegui(this,p,tmp,av,st); else { it.peppecut.audio.Pcm.guasto=null; new Esportatore(this,p,q,tmp,st).esegui(av::accept); if(it.peppecut.audio.Pcm.guasto!=null&&!st.get()) throw new Exception("Una parte dell'audio non si legge: "+it.peppecut.audio.Pcm.guasto); }
                if(!st.get()){ if(d!=null) u=Uri.parse(d); else { mia=true; ContentValues v=new ContentValues(); v.put(MediaStore.Video.Media.DISPLAY_NAME,nome+"."+q.estensione()); v.put(MediaStore.Video.Media.MIME_TYPE,q.mime()); v.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/PeppeCut"); v.put(MediaStore.Video.Media.IS_PENDING,1); u=getContentResolver().insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v); if(u==null) throw new Exception("La galleria non accetta il file"); }
                    try(OutputStream o=getContentResolver().openOutputStream(u,"w")){ if(o==null) throw new IOException("Destinazione non scrivibile"); Files.copy(tmp.toPath(),o); }
                    if(mia){ ContentValues v=new ContentValues(); v.put(MediaStore.Video.Media.IS_PENDING,0); getContentResolver().update(u,v,null,null); } risultato=u; esito=(d==null?"Salvato nella galleria, cartella Movies/PeppeCut":"Salvato dove hai scelto")+" ("+Uscita.mb(tmp.length())+")"; }
                else if(d!=null) try{ android.provider.DocumentsContract.deleteDocument(getContentResolver(),Uri.parse(d)); }catch(Exception ignored){}
            }catch(Throwable e){ errore=e.getMessage()==null?e.toString():e.getMessage(); if(mia&&u!=null) getContentResolver().delete(u,null,null); }
            finally { if(tmp!=null) tmp.delete(); if(wl.isHeld()) wl.release(); attivo=false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
        },"esportazione").start(); return START_NOT_STICKY;
    }
}
