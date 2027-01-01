package it.peppecut.video;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import it.peppecut.Diario;
import it.peppecut.audio.Pcm;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

/** Audio di un file lungo, letto dal file originale solo dove serve: si sente subito e non occupa spazio. Le onde si disegnano un po' alla volta e, se si chiude l'app, riprendono. */
public final class PcmLungo extends Pcm {
    /** Il file non è adatto: si prepara tutto prima, come per quelli corti. */
    public static class NonAdatto extends Exception { NonAdatto(String s){ super(s); } }
    private static final int B=480_000,TIENI=10; private final Context c; private final String uri; private final File onde; private volatile int ch;
    private final LinkedHashMap<Integer,short[]> blocchi=new LinkedHashMap<Integer,short[]>(16,.75f,true){ @Override protected boolean removeEldestEntry(Map.Entry<Integer,short[]> e){ return size()>TIENI; } };
    private final Object dec=new Object(); private Lettore let; private final ArrayDeque<Integer> coda=new ArrayDeque<>(); private boolean attivo;
    private static final ExecutorService EX=Executors.newCachedThreadPool(r->{ Thread t=new Thread(r,"audio-blocchi"); t.setDaemon(true); return t; });
    private volatile int fatti;

    public PcmLungo(Context c,String uri,long durataUs,File onde) throws Exception { super(durataUs*48/1000,new byte[(int)(durataUs*48/1000/PF)+1]); this.c=c; this.uri=uri; this.onde=onde; let=new Lettore(c,uri); try{ short[] z=decodifica(0); synchronized(blocchi){ blocchi.put(0,z); } }catch(Exception e){ libera(); throw e; }
        try(DataInputStream d=new DataInputStream(new BufferedInputStream(new FileInputStream(onde)))){ if(d.readInt()==1&&d.readLong()==frames){ int n=d.readInt(); if(n<=picchi.length){ d.readFully(picchi,0,n); fatti=n; } } }catch(IOException ignored){} }

    /** Quanta parte delle onde è disegnata, da 0 a 100. */
    public int ondePronte(){ return fatti>=picchi.length?100:(int)(fatti*100L/picchi.length); }

    @Override public void read(long pos,float[] l,float[] r,int o,int n){ while(n>0&&pos<0){ l[o]=r[o]=0; o++; pos++; n--; }
        while(n>0){ if(pos>=frames){ Arrays.fill(l,o,o+n,0); Arrays.fill(r,o,o+n,0); return; } int k=(int)(pos/B),q=(int)(pos-(long)k*B),m=(int)Math.min(Math.min(n,B-q),frames-pos); short[] d=blocco(k);
            if(d==null){ Arrays.fill(l,o,o+m,0); Arrays.fill(r,o,o+m,0); } else if(ch==1) for(int i=0;i<m;i++) l[o+i]=r[o+i]=d[q+i]/32768f; else for(int i=0;i<m;i++){ l[o+i]=d[(q+i)*2]/32768f; r[o+i]=d[(q+i)*2+1]/32768f; } o+=m; pos+=m; n-=m; } }
    private short[] blocco(int k){ short[] d; synchronized(blocchi){ d=blocchi.get(k); } if(d!=null) return d; if(SUBITO.get()){ chiedi(k); return null; } return prendi(k); }
    private short[] prendi(int k){ synchronized(dec){ short[] d; synchronized(blocchi){ d=blocchi.get(k); } if(d!=null) return d; Exception u=null; for(int g=0;g<3;g++) try{ if(let==null) let=new Lettore(c,uri); d=decodifica(k); synchronized(blocchi){ blocchi.put(k,d); } return d; }catch(Exception e){ u=e; libera(); } guasto=""+u.getMessage(); Diario.scrivi("audio al secondo "+k*10+": "+u); return null; } }
    /** Fa arrivare in anticipo l'audio da pos in poi. Vero se c'è già tutto. */
    @Override public boolean scalda(long pos,long n){ boolean ok=true; if(pos+n<=0||pos>=frames) return true; int a=(int)(Math.max(0,pos)/B),b=(int)(Math.min(frames-1,pos+n)/B); for(int k=Math.min(b,a+1);k>=a;k--){ boolean c; synchronized(blocchi){ c=blocchi.containsKey(k); } if(!c){ ok=false; chiedi(k); } } return ok; }
    private void chiedi(int k){ synchronized(coda){ if(coda.contains(k)) return; coda.addFirst(k); while(coda.size()>4) coda.removeLast(); if(attivo) return; attivo=true; } EX.execute(()->{ while(true){ int q; synchronized(coda){ if(coda.isEmpty()){ attivo=false; return; } q=coda.peekFirst(); } prendi(q); synchronized(coda){ coda.remove((Integer)q); } } }); }
    private void libera(){ if(let!=null) let.close(); let=null; }
    /** Lascia il decodificatore: si riapre da solo quando serve. */
    public void riposa(){ EX.execute(()->{ synchronized(dec){ libera(); } }); }

    private short[] decodifica(int k) throws Exception { long s0=(long)k*B,s1=Math.min(frames,s0+B); short[] o=null; if(s0>0) let.vai(s0-8192); else if(let.usato){ libera(); let=new Lettore(c,uri); } while(let.avanti()){ if(o==null){ if(let.sr!=48000||let.ch<1||let.ch>2||ch!=0&&ch!=let.ch) throw new NonAdatto(let.sr+" Hz, "+let.ch+" canali"); ch=let.ch; o=new short[(int)(s1-s0)*ch]; } long a=Math.max(s0,let.pos),b=Math.min(s1,let.pos+let.n); if(b>a){ let.dati.position((int)(a-let.pos)*ch); let.dati.get(o,(int)(a-s0)*ch,(int)(b-a)*ch); } if(let.pos+let.n>=s1) break; } if(o==null) throw new IOException("Nessun audio"); return o; }

    /** Disegna le onde mancanti. Lento apposta: lascia il passo alla riproduzione. */
    void disegnaOnde(Runnable avviso){ if(fatti>=picchi.length) return; android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); try(Lettore l=new Lettore(c,uri)){ int da=fatti; if(da>20) l.vai((long)da*PF-8192); long salvo=System.nanoTime(),detto=salvo; short[] t=new short[0]; int k=da,m=0; while(l.avanti()){ int q=l.n*ch; if(t.length<q) t=new short[q]; l.dati.get(t,0,q); for(int i=0;i<l.n;i++){ long p=l.pos+i; int w=(int)(p/PF); if(p<0||w<k) continue; if(w>=picchi.length) break; if(w>k){ picchi[k]=(byte)Math.min(127,m>>8); while(++k<w) picchi[k]=0; m=0; } for(int j=0;j<ch;j++) m=Math.max(m,Math.abs(t[i*ch+j])); }
                fatti=k; long ora=System.nanoTime(); if(ora-detto>1_500_000_000L){ detto=ora; avviso.run(); } if(ora-salvo>4_000_000_000L){ salvo=ora; salvaOnde(); } }
            if(k<picchi.length) picchi[k]=(byte)Math.min(127,m>>8); fatti=picchi.length; salvaOnde(); avviso.run(); }catch(Exception e){ Diario.scrivi("onde: "+e); } }
    private void salvaOnde() throws IOException { int n=fatti; File t=new File(onde.getPath()+".t"); try(DataOutputStream d=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(t),1<<16))){ d.writeInt(1); d.writeLong(frames); d.writeInt(n); d.write(picchi,0,n); } if(!t.renameTo(onde)) t.delete(); }

    /** Decodifica a 16 bit, da un punto qualunque in avanti. */
    private static final class Lettore implements Closeable { final MediaExtractor x=new MediaExtractor(); MediaCodec mc; int sr,ch; private boolean usato,fine,finito; private int preso=-1; private final MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo(); /** L'ultimo pezzo: dove comincia, quanti campioni, i dati. */ long pos; int n; ShortBuffer dati;
        Lettore(Context c,String uri) throws Exception { try{ x.setDataSource(c,Uri.parse(uri),null); MediaFormat f=null; for(int i=0;i<x.getTrackCount();i++){ MediaFormat q=x.getTrackFormat(i); if(q.getString(MediaFormat.KEY_MIME).startsWith("audio/")){ x.selectTrack(i); f=q; break; } } if(f==null) throw new IOException("Nessun audio"); sr=f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); mc=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)); mc.configure(f,null,null,0); mc.start(); }catch(Exception e){ close(); throw e; } }
        void vai(long campione){ x.seekTo(campione*1000/48,MediaExtractor.SEEK_TO_PREVIOUS_SYNC); if(usato){ lascia(); mc.flush(); } fine=finito=false; }
        private void lascia(){ if(preso>=0) mc.releaseOutputBuffer(preso,false); preso=-1; dati=null; }
        boolean avanti() throws Exception { usato=true; lascia(); if(finito) return false; long t=System.nanoTime(); while(System.nanoTime()-t<8_000_000_000L){
                for(int g=0;g<8&&!fine;g++){ int i=mc.dequeueInputBuffer(0); if(i<0) break; { int k=x.readSampleData(mc.getInputBuffer(i),0); if(k<0){ mc.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); fine=true; } else { mc.queueInputBuffer(i,0,k,x.getSampleTime(),0); x.advance(); } } }
                int o=mc.dequeueOutputBuffer(bi,fine?5000:1000); if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){ MediaFormat g=mc.getOutputFormat(); sr=g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch=g.getInteger(MediaFormat.KEY_CHANNEL_COUNT); if(g.containsKey(MediaFormat.KEY_PCM_ENCODING)&&g.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT) throw new NonAdatto("audio non a 16 bit"); }
                else if(o>=0){ finito=(bi.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0; if(bi.size<=0){ mc.releaseOutputBuffer(o,false); if(finito) return false; continue; } preso=o; ByteBuffer b=mc.getOutputBuffer(o); b.position(bi.offset); b.limit(bi.offset+bi.size); dati=b.order(ByteOrder.nativeOrder()).slice().order(ByteOrder.nativeOrder()).asShortBuffer(); n=bi.size/2/ch; pos=Math.round(bi.presentationTimeUs*48/1000d); return true; } }
            throw new IOException("La decodifica dell'audio si è bloccata"); }
        @Override public void close(){ try{ if(mc!=null) mc.release(); }catch(RuntimeException ignored){} mc=null; x.release(); } }
}
