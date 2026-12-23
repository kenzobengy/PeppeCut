package it.peppecut.video;

import android.content.Context;
import android.media.*;
import android.view.Surface;
import it.peppecut.audio.Mixer;
import it.peppecut.model.*;
import java.io.File;
import java.nio.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.IntConsumer;

/** Crea il file finale: video dal compositore, audio dal mixer, tutto alla qualità piena. */
public class Esportatore {
    private final Context ctx; private final Project p; private final Uscita u; private final File out; private final AtomicBoolean stop; private final AtomicReference<Throwable> err=new AtomicReference<>();
    private MediaMuxer mux; private int tv=-1,ta=-1; private final CountDownLatch via=new CountDownLatch(1); private volatile long tVideo;
    public Esportatore(Context c,Project p,Uscita u,File out,AtomicBoolean stop){ ctx=c; this.p=p.copia(); this.u=u; this.out=out; this.stop=stop; }
    private synchronized void traccia(MediaFormat f,boolean video){ if(video) tv=mux.addTrack(f); else ta=mux.addTrack(f); if(tv>=0&&ta>=0){ mux.start(); via.countDown(); } }
    private void scrivi(boolean v,ByteBuffer b,MediaCodec.BufferInfo i) throws InterruptedException { while(!via.await(200,TimeUnit.MILLISECONDS)) if(err.get()!=null||stop.get()) return; synchronized(this){ mux.writeSampleData(v?tv:ta,b,i); } }
    private void guaio(Throwable t){ err.compareAndSet(null,t); }

    public void esegui(IntConsumer prog) throws Exception {
        String pb=u.problema(); if(pb!=null) throw new Exception(pb); AudioStore st=AudioStore.get(ctx); st.prepara(p); while(!st.tuttoPronto(p)){ if(stop.get()) return; Thread.sleep(100); }
        for(Traccia t:p.tracce) for(Clip c:t.clip) if(c.haAudio&&!c.muto&&st.errore(c.uri)!=null) throw new Exception("Audio di "+c.nome+": "+st.errore(c.uri));
        long dur=p.durata(); if(dur<=0) throw new Exception("Il progetto è vuoto"); int n=(int)Math.max(1,Math.round(dur*(double)u.fps/1e6));
        MediaFormat f=MediaFormat.createVideoFormat(u.cv,u.w,u.h); f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface); f.setInteger(MediaFormat.KEY_BIT_RATE,u.video); f.setInteger(MediaFormat.KEY_FRAME_RATE,u.fps); f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2);
        f.setInteger(MediaFormat.KEY_COLOR_STANDARD,MediaFormat.COLOR_STANDARD_BT709); f.setInteger(MediaFormat.KEY_COLOR_RANGE,MediaFormat.COLOR_RANGE_LIMITED); f.setInteger(MediaFormat.KEY_COLOR_TRANSFER,MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
        MediaCodecInfo info=Uscita.encoder(u.cv,false); MediaCodecInfo.EncoderCapabilities ec=info.getCapabilitiesForType(u.cv).getEncoderCapabilities(); int modo=u.cbr?MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR:MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR; if(ec.isBitrateModeSupported(modo)) f.setInteger(MediaFormat.KEY_BITRATE_MODE,modo);
        MediaCodec ev=MediaCodec.createByCodecName(info.getName()); Surface sup=null; Egl egl=null; Compositore comp=null; Thread d=null,a=null; boolean fine=false;
        try{
            ev.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE); sup=ev.createInputSurface(); ev.start(); mux=new MediaMuxer(out.getPath(),u.webm()?MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM:MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            egl=new Egl(); egl.superficie(sup); comp=new Compositore(ctx); final MediaCodec e2=ev; d=new Thread(()->scarica(e2),"scarica-video"); d.start(); a=new Thread(()->audio(dur),"audio-uscita"); a.start();
            for(int i=0;i<n&&!stop.get()&&err.get()==null;i++){ long t=Math.min(dur-1,(long)(i*1e6/u.fps)); tVideo=t; if(i==0&&p.copertina()>=0) comp.disegnaCopertina(p,0,u.w,u.h); else comp.disegna(p,t,0,u.w,u.h,null); if(comp.errore!=null) throw new Exception(comp.errore); egl.tempo((long)(i*1e9/u.fps)); if(!egl.scambia()) throw new Exception("Il codificatore si è interrotto"); prog.accept((int)(i*100L/n)); }
            tVideo=Long.MAX_VALUE/2; if(!stop.get()&&err.get()==null){ ev.signalEndOfInputStream(); d.join(60_000); a.join(60_000); if(d.isAlive()||a.isAlive()) throw new Exception("La codifica non si è conclusa"); }
            if(err.get()!=null) throw new Exception(err.get().getMessage()==null?err.get().toString():err.get().getMessage(),err.get()); fine=!stop.get();
        } catch(Exception e){ guaio(e); throw e; }
        finally { if(!fine) guaio(new Exception("Interrotto")); try{ if(d!=null) d.join(3000); if(a!=null) a.join(3000); }catch(InterruptedException ignored){} if(comp!=null) comp.chiudi(); if(egl!=null) egl.chiudi(); try{ ev.stop(); }catch(Exception ignored){} ev.release(); if(sup!=null) sup.release();
            Exception em=null; if(mux!=null){ try{ if(via.getCount()==0) mux.stop(); }catch(Exception e){ em=e; } mux.release(); } if(!fine) out.delete(); else if(em!=null) throw new Exception("Chiusura del file non riuscita: "+em.getMessage()); }
        prog.accept(100);
    }
    private void scarica(MediaCodec c){ try{ MediaCodec.BufferInfo i=new MediaCodec.BufferInfo(); while(err.get()==null&&!stop.get()){ int o=c.dequeueOutputBuffer(i,20_000); if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) traccia(c.getOutputFormat(),true); else if(o>=0){ if((i.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0&&i.size>0) scrivi(true,c.getOutputBuffer(o),i); c.releaseOutputBuffer(o,false); if((i.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) return; } } }catch(Throwable t){ guaio(t); } }
    private void audio(long dur){
        MediaCodec c=null; try{ boolean he=u.ca.equals(Uscita.HEAAC); String m=he?Uscita.AAC:u.ca; MediaFormat f=MediaFormat.createAudioFormat(m,48000,2); f.setInteger(MediaFormat.KEY_BIT_RATE,u.audio); f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,16384); if(m.equals(Uscita.AAC)) f.setInteger(MediaFormat.KEY_AAC_PROFILE,he?MediaCodecInfo.CodecProfileLevel.AACObjectHE:MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            c=MediaCodec.createEncoderByType(m); c.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE); c.start(); Mixer x=new Mixer(AudioStore.get(ctx)); x.setProject(p); final int N=1024; float[] l=new float[N],r=new float[N]; long s=0,tot=dur*48/1000; boolean in=false; MediaCodec.BufferInfo i=new MediaCodec.BufferInfo(); long ult=-1;
            while(err.get()==null&&!stop.get()){
                if(!in&&s*1000/48<tVideo+1_500_000){ int b=c.dequeueInputBuffer(5000); if(b>=0){ int q=(int)Math.min(N,tot-s); if(q<=0){ c.queueInputBuffer(b,0,0,s*1000/48,MediaCodec.BUFFER_FLAG_END_OF_STREAM); in=true; } else { x.render(s,l,r,q); ByteBuffer z=c.getInputBuffer(b); z.clear(); z.order(ByteOrder.nativeOrder()); ShortBuffer w=z.asShortBuffer(); for(int k=0;k<q;k++){ w.put((short)Math.round(l[k]*32767)); w.put((short)Math.round(r[k]*32767)); } c.queueInputBuffer(b,0,q*4,s*1000/48,0); s+=q; } } }
                int o=c.dequeueOutputBuffer(i,5000); if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) traccia(c.getOutputFormat(),false); else if(o>=0){ if((i.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0&&i.size>0){ if(i.presentationTimeUs<=ult) i.presentationTimeUs=ult+1; ult=i.presentationTimeUs; scrivi(false,c.getOutputBuffer(o),i); } c.releaseOutputBuffer(o,false); if((i.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) return; } }
        }catch(Throwable t){ guaio(t); } finally { if(c!=null){ try{ c.stop(); }catch(Exception ignored){} c.release(); } }
    }
}
