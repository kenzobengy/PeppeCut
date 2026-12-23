package it.peppecut.video;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.*;
import android.net.Uri;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import it.peppecut.Diario;
import java.nio.ByteBuffer;
import java.util.concurrent.*;

/** Decodifica un video su una texture e fornisce il fotogramma giusto per ogni istante. Va usato dal thread OpenGL. */
public class Decoder {
    private static final ExecutorService APRI=Executors.newCachedThreadPool(r->{ Thread t=new Thread(r,"apri-video"); t.setDaemon(true); return t; });
    private static final HandlerThread HT=new HandlerThread("frame-pronti"); static { HT.start(); }
    public final int tex; private final SurfaceTexture st; private final Surface sup; private final Semaphore pronto=new Semaphore(0); public final float[] matrice=new float[16];
    private MediaExtractor ex; private MediaCodec mc; private Future<?> apertura; public volatile String errore; private volatile String tipo="";
    private boolean finIn,finOut; private int pend=-1; private long pendPts; private final MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo();
    public long pts=-1; private boolean inviati; private boolean chiuso; private boolean primo; private long cercato=Long.MIN_VALUE; private final java.util.TreeSet<Long> attesi=new java.util.TreeSet<>();

    private final int scelta; private final Context ctx; private volatile boolean software; private volatile String mime=""; private String codec=""; private int entrati,usciti,saltati;
    /** Solo per le prove: finge il blocco del chip. */ static volatile boolean fingiBlocco;
    public Decoder(Context ctx,String uri){ this(ctx,uri,-1); }
    /** @param scelta -1 decide Decodifica, 0 chip, 1 software */
    public Decoder(Context ctx,String uri,int scelta){ this.scelta=scelta; this.ctx=ctx.getApplicationContext();
        int[] t=new int[1]; GLES30.glGenTextures(1,t,0); tex=t[0]; GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,tex);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE);
        st=new SurfaceTexture(tex); st.setOnFrameAvailableListener(x->pronto.release(),new Handler(HT.getLooper())); sup=new Surface(st);
        apertura=APRI.submit(()->{ try{ apri(ctx.getApplicationContext(),uri); }catch(Throwable e){ errore=e.getMessage()==null?e.toString():e.getMessage(); Diario.scrivi("apertura non riuscita: "+e); } });
    }
    private void apri(Context ctx,String uri) throws Exception {
        ex=new MediaExtractor(); ex.setDataSource(ctx,Uri.parse(uri),null); MediaFormat f=null;
        for(int i=0;i<ex.getTrackCount();i++){ MediaFormat q=ex.getTrackFormat(i); if(q.getString(MediaFormat.KEY_MIME).startsWith("video/")){ ex.selectTrack(i); f=q; break; } }
        if(f==null) throw new Exception("Nessuna traccia video"); f.setInteger(MediaFormat.KEY_ROTATION,0);
        int tr=f.containsKey(MediaFormat.KEY_COLOR_TRANSFER)?f.getInteger(MediaFormat.KEY_COLOR_TRANSFER):0;
        // solo i video HDR vengono convertiti: sugli altri la richiesta è inutile e può confondere il chip
        if(Build.VERSION.SDK_INT>=31&&(tr==MediaFormat.COLOR_TRANSFER_HLG||tr==MediaFormat.COLOR_TRANSFER_ST2084)) f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST,MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
        mime=f.getString(MediaFormat.KEY_MIME); software=scelta==1||scelta<0&&Decodifica.software(ctx,mime);
        tipo=f.getString(MediaFormat.KEY_MIME).replace("video/","")+" "+f.getInteger(MediaFormat.KEY_WIDTH)+"×"+f.getInteger(MediaFormat.KEY_HEIGHT); MediaCodec c=crea(f.getString(MediaFormat.KEY_MIME));
        try{ c.configure(f,sup,null,0); c.start(); }
        catch(Exception e){ Diario.scrivi("configurazione: "+e); c.release(); f.removeKey(MediaFormat.KEY_COLOR_TRANSFER_REQUEST); c=crea(f.getString(MediaFormat.KEY_MIME)); c.configure(f,sup,null,0); c.start(); }
        mc=c; codec=c.getName(); software=c.getCodecInfo().isSoftwareOnly()||diAndroid(codec); Diario.scrivi("decoder "+codec+" "+tipo);
    }
    private static boolean diAndroid(String n){ return n.startsWith("c2.android.")||n.startsWith("OMX.google."); }
    private MediaCodec crea(String mime) throws java.io.IOException { if(software) for(int g=0;g<2;g++) for(MediaCodecInfo i:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) if(!i.isEncoder()&&(g==1?i.isSoftwareOnly():diAndroid(i.getName()))) for(String t:i.getSupportedTypes()) if(t.equalsIgnoreCase(mime)) return MediaCodec.createByCodecName(i.getName()); return MediaCodec.createDecoderByType(mime); }
    private void guasto(String s){ errore=s; Diario.scrivi(codec+": "+s+" | pts "+pts+" pend "+pend+" fineIn "+finIn+" fineOut "+finOut+" entrati "+entrati+" usciti "+usciti+" saltati "+saltati); if(!software) Decodifica.segnaBlocco(ctx,mime); }
    private boolean aperto(){ if(apertura!=null){ try{ apertura.get(8,TimeUnit.SECONDS); }catch(Exception e){ if(errore==null) errore="Il video non si apre"; } apertura=null; } return errore==null&&mc!=null; }
    /** Vero se il codec è già partito: serve a non bloccare l'anteprima. */
    public boolean aperturaFinita(){ return apertura==null||apertura.isDone(); }

    private void salta(long us){ if(inviati) mc.flush(); ex.seekTo(Math.max(0,us),MediaExtractor.SEEK_TO_PREVIOUS_SYNC); finIn=finOut=false; pend=-1; pts=-1; inviati=false; cercato=us; attesi.clear(); }

    private void nutri(){
        while(!finIn){ int i=mc.dequeueInputBuffer(0); if(i<0) return; ByteBuffer b=mc.getInputBuffer(i); int n=ex.readSampleData(b,0);
            if(n<0){ mc.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); finIn=true; } else { long q=ex.getSampleTime(); attesi.add(q); mc.queueInputBuffer(i,0,n,q,0); entrati++; ex.advance(); } inviati=true; }
    }
    /** Prende il prossimo fotogramma decodificato (senza mostrarlo). */
    private boolean prossimo(long scadenza){
        while(pend<0&&!finOut){ if(fingiBlocco&&!software){ android.os.SystemClock.sleep(20); if(System.nanoTime()>scadenza) return false; continue; } nutri(); int o=mc.dequeueOutputBuffer(bi,4000);
            if(o>=0){ boolean vuoto=bi.size==0; if((bi.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) finOut=true; if(vuoto) mc.releaseOutputBuffer(o,false); else { pend=o; pendPts=bi.presentationTimeUs; usciti++; } }
            else if(System.nanoTime()>scadenza) return false; }
        return pend>=0;
    }
    private boolean mostra(int buf,long p){
        pronto.drainPermits(); mc.releaseOutputBuffer(buf,true);
        try{ if(!pronto.tryAcquire(software?1500:900,TimeUnit.MILLISECONDS)) return false; }catch(InterruptedException e){ Thread.currentThread().interrupt(); return false; }
        st.updateTexImage(); st.getTransformMatrix(matrice); pts=p; return true;
    }
    /** Il chip risponde in pochi millesimi: se tace per più di un secondo è bloccato. */
    private long attesa(){ return software||Decodifica.modo(ctx)==Decodifica.CHIP?3_000_000_000L:1_200_000_000L; }
    /** Porta sulla texture il fotogramma visibile all'istante us. Falso se non c'è ancora niente da mostrare. */
    public boolean fotogramma(long us){
        if(chiuso||!aperto()) return false;
        try{
            long lim=us+4000; if(pts>=0&&us<pts-4000&&us>=cercato&&primo) return true; // prima del primo fotogramma del video: resta quello
            if(pts>=0&&(us<pts-4000||us>pts+1_200_000)||pts<0&&!inviati) salta(us);
            // Si tiene fermo al massimo un fotogramma per volta: alcuni decodificatori hanno pochissimi buffer.
            long sc=System.nanoTime()+attesa(); boolean fatto=false;
            while(prossimo(sc)){ boolean oltre=pendPts>lim; if(oltre&&pts>=0){ fatto=true; break; } int b=pend; long q=pendPts; pend=-1;
                attesi.headSet(q,true).clear(); Long dopo=attesi.isEmpty()?null:attesi.first();
                // si salta solo se nel video c'è di sicuro un fotogramma più vicino all'istante chiesto
                if(dopo!=null&&dopo<=lim) { mc.releaseOutputBuffer(b,false); saltati++; } else if(!mostra(b,q)){ guasto("Il fotogramma non arriva sullo schermo ("+tipo+")"); return false; } primo=oltre; if(oltre){ fatto=true; break; } sc=System.nanoTime()+attesa(); }
            if(!fatto&&!finOut){ guasto("Il decodificatore non risponde ("+tipo+")"); return false; } return pts>=0;
        }catch(MediaCodec.CodecException e){ guasto("Decodifica interrotta ("+e.getDiagnosticInfo()+")"); return false; } catch(IllegalStateException e){ guasto("Decodifica interrotta"+(e.getMessage()==null?"":": "+e.getMessage())); return false; }
    }
    /** Lettura in sequenza, un fotogramma alla volta (analisi). */
    public boolean avanti(long da){ if(chiuso||!aperto()) return false; if(!inviati&&pts<0) salta(da); if(!prossimo(System.nanoTime()+4_000_000_000L)) return false; int b=pend; pend=-1; return mostra(b,pendPts); }

    public void chiudi(){
        if(chiuso) return; chiuso=true; Future<?> a=apertura;
        APRI.submit(()->{ try{ if(a!=null) a.get(); }catch(Exception ignored){} try{ if(mc!=null){ mc.stop(); } }catch(Exception ignored){} try{ if(mc!=null) mc.release(); if(ex!=null) ex.release(); }catch(Exception ignored){} sup.release(); st.release(); });
        GLES30.glDeleteTextures(1,new int[]{tex},0);
    }
}
