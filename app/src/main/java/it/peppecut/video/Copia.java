package it.peppecut.video;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import it.peppecut.model.*;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

/** Esportazione senza ricompressione: i fotogrammi compressi passano identici dal file di partenza all'MP4. Si può solo se nel montaggio ci sono soltanto tagli. */
public class Copia {
    /** Dati del video di partenza, per «Come l'originale». */
    public static class Origine { public String mime=""; public int w,h; public float fps=30; public long bitrate; public int audio; }
    private static class Tratto { String uri; long in,out; /** Da quale fotogramma intero si parte; ultimo in ordine di lettura; fine vera. */ long chiave,ultimo,fine; }
    public static class Piano { final List<Tratto> l=new ArrayList<>(); public boolean audio; public int w,h,rot; public String mime; public long durata,byteTot,anticipo; public int spostati; }

    /** Solo tagli su V1, e nient'altro in tutto il montaggio. */
    public static boolean soloTagli(Project p){ List<Clip> l=p.tracce[0].clip; if(l.isEmpty()||!p.titoli.isEmpty()||p.vIn>0||p.vOut>0||!p.copClip.isEmpty()||p.filigrana.on&&!p.filigrana.uri.isEmpty()) return false; for(int k=1;k<Project.NT;k++) if(!p.tracce[k].clip.isEmpty()) return false; String base=new Look().toJson().toString(); boolean a=false,z=false;
        for(int i=0;i<l.size();i++){ Clip c=l.get(i); if(c.tipo!=Clip.VIDEO||c.velocita!=1||i>0&&c.trans!=0||c.rot!=0||c.angolo!=0||c.scala!=1||c.x!=0||c.y!=0||c.opacita!=1||c.vIn>0||c.vOut>0||c.stab||c.ritagliata()||!c.look.toJson().toString().equals(base)) return false; boolean g=c.rotSorgente%180!=0; float q=(g?c.h/(float)Math.max(1,c.w):c.w/(float)Math.max(1,c.h))*p.ah/p.aw; if(q<.9f||q>1.11f) return false; boolean s=c.haAudio&&!c.muto&&!p.tracce[0].muta; if(s){ a=true; if(c.volume!=1||c.aIn>0||c.aOut>0) return false; } else z=true; }
        return !(a&&z)&&(!a||p.volume==1&&p.tracce[0].volume==1&&p.tracce[0].catena.isEmpty()&&p.aIn==0&&p.aOut==0); }

    private static MediaExtractor apri(Context c,String uri) throws Exception { MediaExtractor x=new MediaExtractor(); try{ x.setDataSource(c,Uri.parse(uri),null); return x; }catch(Exception e){ x.release(); throw e; } }
    private static int traccia(MediaExtractor x,String t){ for(int i=0;i<x.getTrackCount();i++) if(x.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith(t)) return i; return -1; }
    private static long lungo(MediaFormat f,String k){ try{ return f.containsKey(k)?f.getLong(k):0; }catch(ClassCastException e){ return f.getInteger(k); } }
    private static byte[] csd(MediaFormat f,String k){ ByteBuffer b=f.getByteBuffer(k); if(b==null) return new byte[0]; b=b.duplicate(); b.rewind(); byte[] d=new byte[b.remaining()]; b.get(d); return d; }
    private static boolean uguali(MediaFormat a,MediaFormat b,String... k){ for(String s:k) if(a.containsKey(s)!=b.containsKey(s)||a.containsKey(s)&&a.getInteger(s)!=b.getInteger(s)) return false; return a.getString(MediaFormat.KEY_MIME).equals(b.getString(MediaFormat.KEY_MIME))&&Arrays.equals(csd(a,"csd-0"),csd(b,"csd-0"))&&Arrays.equals(csd(a,"csd-1"),csd(b,"csd-1")); }
    private static long peso(Context c,String uri){ try(android.content.res.AssetFileDescriptor f=c.getContentResolver().openAssetFileDescriptor(Uri.parse(uri),"r")){ return f==null?0:f.getLength(); }catch(Exception e){ return 0; } }

    public static Origine origine(Context c,Project p) throws Exception { Map<String,Long> m=new HashMap<>(); Clip r=null; long mx=0; for(Clip k:p.tracce[0].clip) if(k.tipo==Clip.VIDEO){ long t=m.merge(k.uri,k.durata(),Long::sum); if(t>mx){ mx=t; r=k; } } if(r==null) return null; Origine o=new Origine(); MediaExtractor x=apri(c,r.uri); try{ MediaFormat f=x.getTrackFormat(traccia(x,"video/")); o.mime=f.getString(MediaFormat.KEY_MIME); boolean g=r.rotSorgente%180!=0; o.w=g?r.h:r.w; o.h=g?r.w:r.h; int a=traccia(x,"audio/"); if(a>=0) o.audio=(int)lungo(x.getTrackFormat(a),MediaFormat.KEY_BIT_RATE);
            long d=Math.max(1,r.durSorgente); o.bitrate=lungo(f,MediaFormat.KEY_BIT_RATE); if(o.bitrate<=0) o.bitrate=Math.max(0,peso(c,r.uri)*8_000_000L/d-o.audio); x.selectTrack(traccia(x,"video/")); long t0=x.getSampleTime(),t=t0; int n=0; while(n<90&&x.advance()){ t=Math.max(t,x.getSampleTime()); n++; } o.fps=n>1&&t>t0?n*1e6f/(t-t0):r.fps; } finally { x.release(); } return o; }

    /** null se i file non si possono accodare così come sono. */
    public static Piano piano(Context c,Project p) throws Exception { if(!soloTagli(p)) return null; Piano r=new Piano(); MediaFormat v0=null,a0=null; Clip u=p.tracce[0].clip.get(0); r.audio=u.haAudio&&!u.muto&&!p.tracce[0].muta; r.rot=u.rotSorgente; r.w=r.rot%180!=0?u.h:u.w; r.h=r.rot%180!=0?u.w:u.h; Tratto pr=null;
        for(Clip k:p.tracce[0].clip){ if(k.rotSorgente!=r.rot) return null; MediaExtractor x=apri(c,k.uri); try{ int tv=traccia(x,"video/"),ta=traccia(x,"audio/"); if(tv<0) return null; MediaFormat v=x.getTrackFormat(tv); if(v0==null){ v0=v; r.mime=v.getString(MediaFormat.KEY_MIME); if(!r.mime.equals(Uscita.H264)&&!r.mime.equals(Uscita.HEVC)) return null; } else if(!uguali(v0,v,MediaFormat.KEY_WIDTH,MediaFormat.KEY_HEIGHT)) return null;
                if(r.audio){ if(ta<0) return null; MediaFormat a=x.getTrackFormat(ta); if(!a.getString(MediaFormat.KEY_MIME).equals(Uscita.AAC)) return null; if(a0==null) a0=a; else if(!uguali(a0,a,MediaFormat.KEY_SAMPLE_RATE,MediaFormat.KEY_CHANNEL_COUNT)) return null; }
                x.selectTrack(tv); x.seekTo(k.in,MediaExtractor.SEEK_TO_PREVIOUS_SYNC); long ch=x.getSampleTime(); if(ch<0) return null; boolean segue=pr!=null&&pr.uri.equals(k.uri)&&k.in>=pr.out-2000&&(k.in-pr.out<2000||ch<pr.fine); long da=segue?pr.fine:ch,ant=Math.max(0,k.in-da); if(ant>50_000&&!(segue&&k.in-pr.out<2000)){ r.spostati++; r.anticipo=Math.max(r.anticipo,ant); }
                Tratto t=segue?pr:new Tratto(); if(!segue){ t.uri=k.uri; t.in=k.in; t.chiave=ch; r.l.add(t); } t.out=k.out; fine(x,t); pr=t; long d=Math.max(1,k.durSorgente); r.byteTot+=(long)(peso(c,k.uri)*Math.min(1,(t.fine-da)/(double)d)); } finally { x.release(); } }
        for(Tratto t:r.l) r.durata+=t.fine-t.chiave; return r; }
    /** Con i fotogrammi B l'ordine di lettura non è quello di visione: si tiene anche quello che serve per mostrare l'ultimo. */
    private static void fine(MediaExtractor x,Tratto t){ x.seekTo(Math.max(t.chiave,t.out-1),MediaExtractor.SEEK_TO_PREVIOUS_SYNC); List<Long> l=new ArrayList<>(); int u=-1,dopo=0; do { long s=x.getSampleTime(); if(s<0) break; l.add(s); if(s<t.out-1000){ u=l.size()-1; dopo=0; } else if(++dopo>16) break; } while(x.advance()); u=Math.max(0,u); t.ultimo=l.get(u); TreeSet<Long> o=new TreeSet<>(l.subList(0,u+1)); long mx=o.last(); Long p=o.lower(mx),q=new TreeSet<>(l).higher(mx); long d=q!=null?q-mx:p!=null?mx-p:33_333; t.fine=mx+Math.max(1000,Math.min(200_000,d)); }

    public static void esegui(Context c,Project p,File out,IntConsumer av,AtomicBoolean st) throws Exception {
        Piano r=piano(c,p); if(r==null) throw new Exception("Questo montaggio non si può salvare senza ricompressione."); MediaMuxer m=new MediaMuxer(out.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); boolean ok=false; int tv=-1,ta=-1; long base=0,uv=-1,ua=-1; ByteBuffer b=ByteBuffer.allocateDirect(1<<20); MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo();
        try{ for(Tratto t:r.l){ MediaExtractor x=apri(c,t.uri),y=r.audio?apri(c,t.uri):null; try{ int iv=traccia(x,"video/"); x.selectTrack(iv); int ia=-1; if(y!=null){ ia=traccia(y,"audio/"); y.selectTrack(ia); }
                    if(tv<0){ if(r.rot!=0) m.setOrientationHint(((r.rot%360)+360)%360); tv=m.addTrack(x.getTrackFormat(iv)); if(y!=null) ta=m.addTrack(y.getTrackFormat(ia)); m.start(); ok=true; }
                    x.seekTo(t.chiave,MediaExtractor.SEEK_TO_PREVIOUS_SYNC); if(y!=null){ y.seekTo(t.chiave,MediaExtractor.SEEK_TO_PREVIOUS_SYNC); while(y.getSampleTime()>=0&&y.getSampleTime()<t.chiave&&y.advance()); } boolean fv=false;
                    while(!st.get()){ long sv=fv?-1:x.getSampleTime(),sa=y==null?-1:y.getSampleTime(); if(sa>=t.fine) sa=-1; if(sv<0&&sa<0) break; boolean au=sv<0||sa>=0&&sa<sv; MediaExtractor e=au?y:x; long s=au?sa:sv,d=e.getSampleSize(); if(d>b.capacity()) b=ByteBuffer.allocateDirect((int)d*3/2); b.clear(); int n=e.readSampleData(b,0); int fl=(e.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0; long pts=base+s-t.chiave;
                        if(au){ pts=Math.max(pts,ua+1); ua=pts; bi.set(0,n,pts,fl); m.writeSampleData(ta,b,bi); } else if(s>=t.chiave){ bi.set(0,n,pts,fl); m.writeSampleData(tv,b,bi); uv=pts; } if(!au&&s==t.ultimo) fv=true; e.advance(); av.accept((int)Math.min(99,100*Math.max(0,pts)/Math.max(1,r.durata))); }
                } finally { x.release(); if(y!=null) y.release(); } if(st.get()) return; base+=t.fine-t.chiave; }
            ok=false; m.stop(); av.accept(100);
        } finally { try{ if(ok) m.stop(); }catch(RuntimeException ignored){} finally { m.release(); } } }
}
