package it.peppecut.video;

import android.content.Context;
import android.media.*;
import android.os.*;
import android.view.*;
import it.peppecut.audio.Mixer;
import it.peppecut.model.Project;

/** Anteprima in tempo reale: un thread disegna, uno suona. L'orologio è quello dell'audio. */
public class Anteprima implements SurfaceHolder.Callback {
    public interface Ascolto { void tempo(long us); void stato(boolean suona); void errore(String s); /** Motivo per cui un video non si vede, null quando torna a posto. */ void guasto(String s); /** Lavoro lungo in corso, null quando finisce. */ void lavoro(String s); }
    private final Context ctx; private final HandlerThread ht=new HandlerThread("anteprima",android.os.Process.THREAD_PRIORITY_DISPLAY); private final Handler gl; private final Handler ui=new Handler(Looper.getMainLooper());
    private Egl egl; private Compositore comp; private volatile Project p; private volatile long pos; private volatile boolean suona,chiuso; private Suono suono; public final Mixer mixer; private final Ascolto asc;
    public volatile String senzaLook; private boolean inCoda; private long lento; public volatile float qualita=1; public volatile boolean auto=true; private volatile float qa=1; private SurfaceHolder holder; private int vw,vh; private boolean detto; private String ultimoErr="",ultimoGuasto;

    public Anteprima(Context c,Ascolto a){ ctx=c; asc=a; mixer=new Mixer(AudioStore.get(c)); ht.start(); gl=new Handler(ht.getLooper()); gl.post(()->{ try{ egl=new Egl(); comp=new Compositore(ctx); comp.anteprima=true; }catch(RuntimeException e){ err(e.getMessage()); } }); }
    /** Fotogrammi del montaggio agli istanti dati, disegnati sul thread grafico. */
    public void catture(long[] ts,int W,int H,java.util.function.Consumer<android.graphics.Bitmap[]> r){ Project q=p; asc.lavoro("Cerco i fotogrammi migliori…"); gl.post(()->{ android.graphics.Bitmap[] b=new android.graphics.Bitmap[ts.length]; try{ Project z=q.copia(); z.vIn=z.vOut=0; for(int i=0;i<ts.length;i++) b[i]=comp.cattura(z,ts[i],W,H,null); }catch(RuntimeException e){ err(e.getMessage()); } ui.post(()->{ asc.lavoro(null); r.accept(b); }); aggiorna(); }); }
    private void err(String s){ if(s!=null&&!s.equals(ultimoErr)){ ultimoErr=s; ui.post(()->asc.errore(s)); } }
    public void setProject(Project q){ Project c=q.copia(); p=c; synchronized(mixer){ mixer.setProject(c); } aggiorna(); }
    public long posizione(){ return pos; } public boolean suona(){ return suona; }
    public void vai(long us){ boolean s=suona; if(s) ferma(); Project q=p; long d=q==null?0:q.durata(); pos=Math.max(0,Math.min(Math.max(0,d-1),us)); synchronized(mixer){ mixer.scalda(pos*48/1000,48_000); } aggiorna(); ui.post(()->asc.tempo(pos)); if(s) parti(); }
    public void parti(){ Project q=p; if(suona||q==null||q.durata()<=0) return; if(pos>=q.durata()-50_000) pos=0; suona=true; suono=new Suono(pos); suono.start(); asc.stato(true); gl.post(giro); }
    public void ferma(){ if(!suona) return; suona=false; Suono s=suono; if(s!=null){ pos=Math.min(s.ora(),Math.max(0,p.durata()-1)); s.stop=true; try{ s.join(400); }catch(InterruptedException ignored){} } asc.stato(false); aggiorna(); }
    public void aggiorna(){ synchronized(this){ if(inCoda) return; inCoda=true; } gl.post(()->{ synchronized(this){ inCoda=false; } if(!suona) disegna(); }); }
    public void ricaricaMoto(){ gl.post(()->{ if(comp!=null) comp.ricaricaMoto(); }); aggiorna(); }

    private final Runnable giro=new Runnable(){ public void run(){ if(!suona||chiuso) return; Suono s=suono; long t=s.ora(); Project q=p; if(t>=q.durata()){ ui.post(()->{ ferma(); }); pos=q.durata()-1; return; } pos=t; long a=System.nanoTime(); boolean ok=disegna(); long ms=(System.nanoTime()-a)/1_000_000; ui.post(()->asc.tempo(pos));
        if(auto){ lento=(lento*7+ms*8)/8; if(lento/8>45&&qa>.4f){ qa*=.75f; lento=0; } } if(!ok) SystemClock.sleep(15); gl.post(this); } };
    /** Se un disegno dura più di un quarto di secondo si mostra la rotellina. */ private void rotellina(){ asc.lavoro("Carico il video…"); } private final Runnable lento1=this::rotellina;
    private boolean disegna(){ ui.postDelayed(lento1,250); try{ return disegna0(); }finally{ ui.removeCallbacks(lento1); if(System.nanoTime()-t0>240_000_000L) ui.post(()->asc.lavoro(null)); } }
    private long t0;
    private boolean disegna0(){ t0=System.nanoTime(); Project q=p; if(q==null||egl==null||comp==null||!egl.haSuperficie()) return false; try{ comp.guasto=null; comp.riprova=false; comp.disegnaRidotto(q,pos,egl.larghezza(),egl.altezza(),(auto&&suona?qa:1)*qualita,senzaLook); egl.scambia(); if(comp.errore!=null){ err(comp.errore); comp.errore=null; } else ultimoErr=""; if(!detto&&Decodifica.modo(ctx)==Decodifica.AUTO&&Decodifica.cambiato){ detto=true; Decodifica.cambiato=false; ui.post(()->asc.errore("Il chip video si è bloccato: uso la decodifica sicura di Android")); } String g=comp.guasto; if(!java.util.Objects.equals(g,ultimoGuasto)){ ultimoGuasto=g; if(g!=null) it.peppecut.Diario.scrivi("video non visibile a "+pos/1000+" ms"); ui.post(()->asc.guasto(g)); } if(g!=null&&comp.riprova&&!suona) gl.postDelayed(this::aggiorna,700); return true; }catch(RuntimeException e){ err(e.getMessage()); return false; } }

    // ---- superficie ----
    public void collega(SurfaceView v){ holder=v.getHolder(); holder.addCallback(this); }
    public void vista(int w,int h){ vw=w; vh=h; dimensiona(); }
    private void dimensiona(){ if(holder==null||vw<8||vh<8) return; float k=1; float m=Math.min(1,1920f/Math.max(vw,vh)); holder.setFixedSize(Math.max(16,Math.round(vw*k*m)&~1),Math.max(16,Math.round(vh*k*m)&~1)); }
    /** Le misure a cui si disegna con quella qualità. */
    public String misure(float q){ float m=Math.min(1,1920f/Math.max(1,Math.max(vw,vh))); return (Math.round(vw*m*q)&~1)+"×"+(Math.round(vh*m*q)&~1); }
    public void setQualita(float q,boolean a){ qualita=q; auto=a; qa=1; lento=0; aggiorna(); }
    @Override public void surfaceCreated(SurfaceHolder h){}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int he){ Surface s=h.getSurface(); gl.post(()->{ try{ if(egl!=null&&s.isValid()){ egl.superficie(s); if(!suona) disegna(); } }catch(RuntimeException e){ err(e.getMessage()); } }); }
    @Override public void surfaceDestroyed(SurfaceHolder h){ ferma(); attendi(()->{ if(egl!=null) egl.superficie(null); }); }
    private void attendi(Runnable r){ java.util.concurrent.CountDownLatch l=new java.util.concurrent.CountDownLatch(1); gl.post(()->{ try{ r.run(); }catch(RuntimeException ignored){} finally { l.countDown(); } }); try{ l.await(3,java.util.concurrent.TimeUnit.SECONDS); }catch(InterruptedException ignored){} }
    /** Ricomincia da capo con i video, su richiesta. */
    public void riprova(){ liberaDecoder(); aggiorna(); }
    /** Libera i decodificatori (prima di esportare o analizzare). */
    public void liberaDecoder(){ ferma(); attendi(()->{ if(comp!=null) comp.liberaDecoder(); }); }
    public void chiudi(){ ferma(); chiuso=true; attendi(()->{ if(comp!=null) comp.chiudi(); if(egl!=null) egl.chiudi(); comp=null; egl=null; }); ht.quitSafely(); }

    private class Suono extends Thread {
        final long da; volatile boolean stop; private volatile AudioTrack at; private final AudioTimestamp ts=new AudioTimestamp(); private volatile long avvio;
        Suono(long us){ super("suono"); da=us; }
        long ora(){ AudioTrack a=at; if(a==null||avvio==0) return da; long f; try{ if(a.getTimestamp(ts)&&ts.framePosition>0) f=ts.framePosition+(System.nanoTime()-ts.nanoTime)*48/1_000_000; else f=Math.max(0,(a.getPlaybackHeadPosition()&0xffffffffL)-2000); }catch(IllegalStateException e){ return pos; } long t=da+f*1000/48; return Math.max(da,t); }
        public void run(){
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO); final int N=1024; it.peppecut.audio.Pcm.SUBITO.set(true); for(int i=0;i<100&&!stop;i++){ boolean c; synchronized(mixer){ c=mixer.scalda(da*48/1000,48_000); } if(c) break; SystemClock.sleep(10); } AudioTrack a=null;
            try{ int min=AudioTrack.getMinBufferSize(48000,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_FLOAT); a=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build()).setBufferSizeInBytes(Math.max(min*2,N*8*4)).build();
                float[] l=new float[N],r=new float[N],b=new float[N*2]; long s=da*48/1000; at=a; boolean via=false; int scritti=0;
                while(!stop){ synchronized(mixer){ mixer.render(s,l,r,N); } s+=N; if((s/N&15)==0) synchronized(mixer){ mixer.scalda(s,7*48_000); } for(int i=0;i<N;i++){ b[i*2]=l[i]; b[i*2+1]=r[i]; } if(!via&&++scritti>=3){ a.play(); avvio=1; via=true; } if(a.write(b,0,b.length,AudioTrack.WRITE_BLOCKING)<0) break; }
            }catch(RuntimeException e){ err("Audio: "+e.getMessage()); } finally { if(a!=null){ try{ a.pause(); a.flush(); }catch(IllegalStateException ignored){} AudioTrack z=a; gl.post(z::release); } }
        }
    }
}
