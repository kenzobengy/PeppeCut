package it.peppecut.video;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import it.peppecut.audio.*;
import it.peppecut.model.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

/** Prepara l'audio dei file importati (48 kHz stereo) e lo tiene pronto per montaggio, onde e analisi. */
public class AudioStore implements Mixer.Fonte {
    private static AudioStore I; public static synchronized AudioStore get(Context c){ if(I==null) I=new AudioStore(c.getApplicationContext()); return I; }
    private final Context ctx; private final Map<String,Pcm> ok=new ConcurrentHashMap<>(); private final Map<String,Future<?>> corso=new ConcurrentHashMap<>(); private final Map<String,String> err=new ConcurrentHashMap<>(); public final Map<String,Integer> progresso=new ConcurrentHashMap<>();
    private final ExecutorService ex=Executors.newFixedThreadPool(2,r->{ Thread t=new Thread(r,"audio-store"); t.setDaemon(true); return t; }); private final List<Runnable> ascolti=new CopyOnWriteArrayList<>();
    private final ExecutorService exOnde=Executors.newSingleThreadExecutor(r->{ Thread t=new Thread(r,"audio-onde"); t.setDaemon(true); return t; }); private final List<Runnable> onde=new CopyOnWriteArrayList<>();
    private AudioStore(Context c){ ctx=c; File[] f=cartella(c).listFiles(); if(f!=null) for(File x:f) if(x.getName().endsWith(".tmp")) x.delete(); }
    /** Chiamato, fuori dal filo dell'interfaccia, quando c'è un altro pezzo di onde da mostrare. */ public void ascoltaOnde(Runnable r){ onde.add(r); } public void nonAscoltareOnde(Runnable r){ onde.remove(r); }
    /** Da quanto in su un file si legge a pezzi invece di prepararlo tutto. */ public static long LUNGO=180_000_000L;
    /** Lascia i decodificatori quando l'app non è davanti. */ public void riposa(){ for(Pcm p:ok.values()) if(p instanceof PcmLungo) ((PcmLungo)p).riposa(); }
    public static File cartella(Context c){ File f=new File(c.getCacheDir(),"audio"); f.mkdirs(); return f; }
    public void ascolta(Runnable r){ ascolti.add(r); } public void nonAscoltare(Runnable r){ ascolti.remove(r); }
    public Pcm pcm(String u){ return ok.get(u); } public String errore(String u){ return err.get(u); }
    public void svuota(){ ok.clear(); File[] f=cartella(ctx).listFiles(); if(f!=null) for(File x:f) x.delete(); }

    public synchronized Future<?> prepara(String uri){
        Future<?> f=corso.get(uri); if(f!=null||ok.containsKey(uri)) return f; err.remove(uri);
        f=ex.submit(()->{ try{ File o=new File(cartella(ctx),Media.chiave(uri)+".pcm"); if(!o.exists()){ PcmLungo l=lungo(uri); if(l!=null){ ok.put(uri,l); exOnde.submit(()->l.disegnaOnde(()->{ for(Runnable r:onde) r.run(); })); return; } decodifica(uri,o); } ok.put(uri,new Pcm(o)); }catch(Throwable e){ err.put(uri,e.getMessage()==null?e.toString():e.getMessage()); } finally { progresso.remove(uri); corso.remove(uri); for(Runnable r:ascolti) r.run(); } });
        if(!f.isDone()) corso.put(uri,f); if(f.isDone()) corso.remove(uri); return f;
    }
    public void prepara(Project p){ for(Traccia t:p.tracce) for(Clip c:t.clip) if(c.haAudio&&c.tipo!=Clip.IMMAGINE) prepara(c.uri); }
    public boolean tuttoPronto(Project p){ for(Traccia t:p.tracce) for(Clip c:t.clip) if(c.haAudio&&c.tipo!=Clip.IMMAGINE&&!ok.containsKey(c.uri)&&!err.containsKey(c.uri)) return false; return true; }

    private PcmLungo lungo(String uri){ long d=0; MediaExtractor x=new MediaExtractor(); try{ x.setDataSource(ctx,Uri.parse(uri),null); for(int i=0;i<x.getTrackCount();i++){ MediaFormat f=x.getTrackFormat(i); if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){ if(f.containsKey(MediaFormat.KEY_DURATION)) d=f.getLong(MediaFormat.KEY_DURATION); break; } } }catch(Exception e){ return null; } finally { x.release(); } if(d<LUNGO) return null; try{ return new PcmLungo(ctx,uri,d,new File(cartella(ctx),Media.chiave(uri)+".onde")); }catch(Exception e){ it.peppecut.Diario.scrivi("audio lungo preparato per intero: "+e); return null; } }

    private void decodifica(String uri,File out) throws Exception {
        MediaExtractor x=new MediaExtractor(); MediaCodec mc=null; File tmp=new File(out.getPath()+".tmp"); Scrittore w=null;
        try{ x.setDataSource(ctx,Uri.parse(uri),null); MediaFormat f=null; for(int i=0;i<x.getTrackCount();i++){ MediaFormat q=x.getTrackFormat(i); if(q.getString(MediaFormat.KEY_MIME).startsWith("audio/")){ x.selectTrack(i); f=q; break; } }
            if(f==null) throw new Exception("Nessun audio"); long dur=f.containsKey(MediaFormat.KEY_DURATION)?f.getLong(MediaFormat.KEY_DURATION):0; if(cartella(ctx).getUsableSpace()<dur*192/1000+80_000_000L) throw new Exception("Spazio insufficiente sul dispositivo");
            mc=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)); mc.configure(f,null,null,0); mc.start(); w=new Scrittore(tmp); int sr=f.getInteger(MediaFormat.KEY_SAMPLE_RATE),ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT),enc=AudioFormat.ENCODING_PCM_16BIT; boolean in=false,primo=true; MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo(); long fermo=System.nanoTime();
            while(true){
                if(!in){ int i=mc.dequeueInputBuffer(2000); if(i>=0){ int n=x.readSampleData(mc.getInputBuffer(i),0); if(n<0){ mc.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); in=true; } else { mc.queueInputBuffer(i,0,n,x.getSampleTime(),0); x.advance(); } } }
                int o=mc.dequeueOutputBuffer(bi,2000);
                if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){ MediaFormat g=mc.getOutputFormat(); sr=g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch=g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); if(g.containsKey(MediaFormat.KEY_PCM_ENCODING)) enc=g.getInteger(MediaFormat.KEY_PCM_ENCODING); w.formato(sr); }
                else if(o>=0){ fermo=System.nanoTime(); if(bi.size>0){ if(primo){ primo=false; w.formato(sr); w.sposta(bi.presentationTimeUs*48/1000); } ByteBuffer b=mc.getOutputBuffer(o); b.position(bi.offset); b.limit(bi.offset+bi.size); b.order(ByteOrder.nativeOrder()); boolean fl=enc==AudioFormat.ENCODING_PCM_FLOAT; int n=bi.size/(fl?4:2)/ch; float[] l=new float[n],r=new float[n]; FloatBuffer fb=fl?b.asFloatBuffer():null; ShortBuffer sb=fl?null:b.asShortBuffer(); float[] c=new float[ch];
                            for(int i=0;i<n;i++){ for(int k=0;k<ch;k++) c[k]=fl?fb.get():sb.get()/32768f; if(ch==1) l[i]=r[i]=c[0]; else if(ch>=6){ l[i]=(c[0]+.7f*c[2]+.5f*c[4])*.6f; r[i]=(c[1]+.7f*c[2]+.5f*c[5])*.6f; } else { l[i]=c[0]; r[i]=c[1]; } } w.scrivi(l,r,n); if(dur>0) progresso.put(uri,(int)Math.min(99,bi.presentationTimeUs*100/dur)); }
                    mc.releaseOutputBuffer(o,false); if((bi.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) break; }
                else if(System.nanoTime()-fermo>15_000_000_000L) throw new Exception("La decodifica dell'audio si è bloccata");
            }
            w.chiudi(); w=null; if(!tmp.renameTo(out)) throw new IOException("Scrittura non riuscita");
        } finally { if(w!=null) try{ w.chiudi(); }catch(Exception ignored){} tmp.delete(); if(mc!=null) mc.release(); x.release(); }
    }

    /** Ricampiona a 48 kHz (sinc finestrato, 24 punti) e scrive a 16 bit. */
    static class Scrittore {
        private final OutputStream o; private int sr=48000; private double passo=1,pos=0; private float[] bl=new float[1<<15],br=new float[1<<15]; private int n=0; private long salta; private final byte[] bb=new byte[1<<16]; private int bn; static final int M=12,F=512; private float[][] tab;
        Scrittore(File f) throws IOException { o=new BufferedOutputStream(new FileOutputStream(f),1<<17); }
        void formato(int s){ if(tab!=null&&s==sr) return; sr=s; passo=s/48000.0; double c=Math.min(1,48000.0/s)*.97; tab=new float[F+1][2*M]; for(int i=0;i<=F;i++){ double sum=0; for(int k=0;k<2*M;k++){ double x=k-(M-1)-i/(double)F,a=Math.PI*x*c,w=Math.abs(x)>=M?0:.5+.5*Math.cos(Math.PI*x/M); double v=(Math.abs(a)<1e-9?1:Math.sin(a)/a)*w; tab[i][k]=(float)v; sum+=v; } for(int k=0;k<2*M;k++) tab[i][k]/=sum; } if(n==0){ n=M-1; pos=M-1; } }
        void sposta(long f) throws IOException { if(f>0) for(long i=0;i<f;i++) campione(0,0); else salta=-f; }
        void scrivi(float[] l,float[] r,int m) throws IOException {
            if(n+m>bl.length){ bl=Arrays.copyOf(bl,(n+m)*2); br=Arrays.copyOf(br,(n+m)*2); } System.arraycopy(l,0,bl,n,m); System.arraycopy(r,0,br,n,m); n+=m; svuota();
        }
        private void svuota() throws IOException { while(pos+M<n){ int i=(int)pos; if(sr==48000) campione(bl[i],br[i]); else { double fr=(pos-i)*F; int q=(int)fr; float z=(float)(fr-q); float[] a=tab[q],b=tab[q+1]; float x=0,y=0; for(int k=0;k<2*M;k++){ float c=a[k]+(b[k]-a[k])*z; int j=i-(M-1)+k; x+=bl[j]*c; y+=br[j]*c; } campione(x,y); } pos+=passo; }
            int d=(int)pos-(M-1); if(d>0&&d<=n){ System.arraycopy(bl,d,bl,0,n-d); System.arraycopy(br,d,br,0,n-d); n-=d; pos-=d; } }
        private void campione(float x,float y) throws IOException { if(salta>0){ salta--; return; } s(x); s(y); if(bn>=bb.length-8){ o.write(bb,0,bn); bn=0; } }
        private void s(float x){ int v=Math.round(Math.max(-1,Math.min(1,x))*32767); bb[bn++]=(byte)v; bb[bn++]=(byte)(v>>8); }
        void chiudi() throws IOException { if(tab!=null) scrivi(new float[M+1],new float[M+1],M+1); o.write(bb,0,bn); o.close(); }
    }
}
