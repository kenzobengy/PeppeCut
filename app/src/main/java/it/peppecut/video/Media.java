package it.peppecut.video;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import it.peppecut.model.Clip;
import java.security.MessageDigest;

/** Informazioni sui file importati e miniature. */
public class Media {
    public static String chiave(String s){ try{ byte[] d=MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8")); StringBuilder b=new StringBuilder(); for(int i=0;i<10;i++) b.append(String.format("%02x",d[i])); return b.toString(); }catch(Exception e){ throw new RuntimeException(e); } }
    public static String nome(Context c,Uri u){ if("file".equals(u.getScheme())) return u.getLastPathSegment(); try(Cursor q=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){ if(q!=null&&q.moveToFirst()&&q.getString(0)!=null) return q.getString(0); }catch(Exception ignored){} String s=u.getLastPathSegment(); return s==null?"file":s; }

    /** Legge un file scelto dall'utente. soloAudio: usa soltanto la parte audio, anche di un video. */
    public static Clip leggi(Context ctx,Uri u,boolean soloAudio) throws Exception {
        Clip c=new Clip(); c.uri=u.toString(); c.nome=nome(ctx,u); String mime=ctx.getContentResolver().getType(u); if(mime==null){ String n=c.nome.toLowerCase(); mime=n.matches(".*\\.(png|jpe?g|webp|heic|gif|bmp)$")?"image/x":"video/x"; }
        if(mime.startsWith("image/")){ if(soloAudio) throw new Exception("Un'immagine non ha audio"); int[] d=new int[2]; ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.getContentResolver(),u),(x,i,s)->{ d[0]=i.getSize().getWidth(); d[1]=i.getSize().getHeight(); x.setTargetSampleSize(Math.max(1,Math.max(d[0],d[1])/64)); }).recycle();
            c.tipo=Clip.IMMAGINE; c.w=d[0]; c.h=d[1]; c.durSorgente=3_600_000_000L; c.out=4_000_000; return c; }
        MediaExtractor x=new MediaExtractor(); long dv=0,da=0; boolean v=false;
        try{ x.setDataSource(ctx,u,null); for(int i=0;i<x.getTrackCount();i++){ MediaFormat f=x.getTrackFormat(i); String m=f.getString(MediaFormat.KEY_MIME); long d=f.containsKey(MediaFormat.KEY_DURATION)?f.getLong(MediaFormat.KEY_DURATION):0;
                if(m.startsWith("video/")&&!v){ v=true; dv=d; c.w=f.getInteger(MediaFormat.KEY_WIDTH); c.h=f.getInteger(MediaFormat.KEY_HEIGHT); if(f.containsKey("sar-width")&&f.containsKey("sar-height")){ int a=f.getInteger("sar-width"),b=f.getInteger("sar-height"); if(a>0&&b>0) c.w=Math.round(c.w*a/(float)b); } if(f.containsKey(MediaFormat.KEY_ROTATION)) c.rotSorgente=f.getInteger(MediaFormat.KEY_ROTATION); if(f.containsKey(MediaFormat.KEY_FRAME_RATE)) try{ c.fps=f.getInteger(MediaFormat.KEY_FRAME_RATE); }catch(ClassCastException e){ c.fps=f.getFloat(MediaFormat.KEY_FRAME_RATE); } }
                else if(m.startsWith("audio/")&&!c.haAudio){ c.haAudio=true; da=d; } } } finally { x.release(); }
        if(!v&&!c.haAudio) throw new Exception("Formato non supportato: "+c.nome); if(soloAudio&&!c.haAudio) throw new Exception(c.nome+" non contiene audio");
        c.tipo=v&&!soloAudio?Clip.VIDEO:Clip.AUDIO; long d=c.tipo==Clip.VIDEO?dv:da;
        if(d<=0){ MediaMetadataRetriever r=new MediaMetadataRetriever(); try{ r.setDataSource(ctx,u); String s=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION); if(s!=null) d=Long.parseLong(s)*1000; } finally { r.release(); } }
        if(d<=0) throw new Exception("Durata sconosciuta: "+c.nome); c.durSorgente=c.out=d; return c;
    }

    /** Le miniature aprono un decodificatore ciascuna: una alla volta, per non toglierlo all'anteprima. */ private static final Object UNO=new Object();
    /** Miniatura o fotogramma piccolo, già ruotato dal sistema. */
    public static Bitmap fotogramma(Context ctx,Clip c,long us,int lato){
        try{ if(c.tipo==Clip.IMMAGINE) return Compositore.immagine(ctx,c.uri,lato);
            synchronized(UNO){ MediaMetadataRetriever r=new MediaMetadataRetriever(); try{ r.setDataSource(ctx,Uri.parse(c.uri)); boolean g=c.rotSorgente%180!=0; int w=g?c.h:c.w,h=g?c.w:c.h; float k=lato/(float)Math.max(w,h); return r.getScaledFrameAtTime(us,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,Math.max(2,Math.round(w*k)),Math.max(2,Math.round(h*k))); } finally { r.release(); } }
        }catch(Exception e){ return null; }
    }
    /** Cerca una dissolvenza dal nero (e verso il nero) già presente nel video e la salva nella clip. */
    public static void misuraNero(Context ctx,Clip c){
        c.nChiave=c.chiaveNero(); c.nIn0=c.nIn1=c.nOut0=c.nOut1=0; if(c.tipo!=Clip.VIDEO) return; MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{ r.setDataSource(ctx,Uri.parse(c.uri)); long d=Math.min(3_000_000,(c.out-c.in)/2); final int N=13; float[] a=new float[N],z=new float[N]; for(int i=0;i<N;i++) a[i]=luce(r,c.in+d*i/(N-1)); long[] e=salita(a,d); if(e!=null){ c.nIn0=c.in+e[0]; c.nIn1=c.in+e[1]; } for(int i=0;i<N;i++) z[i]=luce(r,c.out-60_000-d*i/(N-1)); e=salita(z,d); if(e!=null){ c.nOut1=c.out-60_000-e[0]; c.nOut0=c.out-60_000-e[1]; }
        }catch(Exception ignored){} finally { try{ r.release(); }catch(Exception ignored){} } }
    private static float luce(MediaMetadataRetriever r,long us){ Bitmap b; synchronized(UNO){ b=r.getScaledFrameAtTime(Math.max(0,us),MediaMetadataRetriever.OPTION_CLOSEST,32,32); } if(b==null) return -1; int[] p=new int[b.getWidth()*b.getHeight()]; b.copy(Bitmap.Config.ARGB_8888,false).getPixels(p,0,b.getWidth(),0,0,b.getWidth(),b.getHeight()); long s=0; for(int x:p) s+=(x>>16&255)*3+(x>>8&255)*6+(x&255); return s/10f/p.length; }
    /** Da nero a pieno: ritorna inizio e fine della salita, o null se il video non parte dal nero. */
    static long[] salita(float[] l,long d){ float mx=0; for(float x:l) mx=Math.max(mx,x); if(l[0]<0||l[0]>7||mx<18) return null; int i=0; while(i<l.length-1&&l[i+1]<Math.max(4,l[0]+2)) i++; int j=i+1; while(j<l.length-1&&l[j]<mx*.85f) j++; return new long[]{d*i/(l.length-1),d*j/(l.length-1)}; }
    /** Campioni di colore da 5 punti della clip, per la correzione automatica. */
    public static int[] campioni(Context ctx,Clip c){
        int n=c.tipo==Clip.IMMAGINE?1:5; java.io.ByteArrayOutputStream z=null; int[] tot=new int[0];
        for(int i=0;i<n;i++){ Bitmap b=fotogramma(ctx,c,c.in+(c.out-c.in)*(2*i+1)/(2*n),160); if(b==null) continue; Bitmap s=b.getConfig()==Bitmap.Config.ARGB_8888?b:b.copy(Bitmap.Config.ARGB_8888,false); int[] p=new int[s.getWidth()*s.getHeight()]; s.getPixels(p,0,s.getWidth(),0,0,s.getWidth(),s.getHeight()); int o=tot.length; tot=java.util.Arrays.copyOf(tot,o+p.length); System.arraycopy(p,0,tot,o,p.length); }
        return tot;
    }
}
