package it.peppecut.video;

import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import it.peppecut.Diario;
import it.peppecut.model.Clip;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import org.json.JSONObject;

/** Porta i «.media» delle telecamere in MP4: il video è copiato com'è, l'audio telefonico diventa AAC. */
public class Telecamera {
    public static class Lettura { public List<Registrazione.Ripresa> riprese=new ArrayList<>(); public int scartati; public String perche; public int codiceAudio; public boolean audio(){ if(codiceAudio!=0&&codiceAudio!=105&&codiceAudio!=106) return false; for(Registrazione.Ripresa r:riprese) if(r.audio()) return true; return false; } public boolean audioIgnoto(){ if(codiceAudio==0||codiceAudio==105||codiceAudio==106) return false; for(Registrazione.Ripresa r:riprese) if(r.audio()) return true; return false; } }

    /** I «.media» e i «.info» di una cartella, comprese quelle dentro. */
    public static List<Uri> cartella(Context c,Uri albero,AtomicBoolean st){ List<Uri> l=new ArrayList<>(); ArrayDeque<String> q=new ArrayDeque<>(); q.add(DocumentsContract.getTreeDocumentId(albero)); while(!q.isEmpty()&&!st.get()){ Uri f=DocumentsContract.buildChildDocumentsUriUsingTree(albero,q.poll()); try(Cursor k=c.getContentResolver().query(f,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){ while(k!=null&&k.moveToNext()){ String n=k.getString(1)==null?"":k.getString(1).toLowerCase(Locale.ROOT); if(DocumentsContract.Document.MIME_TYPE_DIR.equals(k.getString(2))) q.add(k.getString(0)); else if(n.endsWith(".media")||n.endsWith(".info")||n.endsWith(".zip")) l.add(DocumentsContract.buildDocumentUriUsingTree(albero,k.getString(0))); } }catch(RuntimeException e){ Diario.scrivi("cartella telecamera: "+e); } } return l; }

    public static Lettura leggi(Context c,List<Uri> scelti,IntConsumer av,AtomicBoolean st) throws Exception { List<Uri> u=apriZip(c,scelti,av,st);
        Lettura r=new Lettura(); List<Registrazione> l=new ArrayList<>(); int fatti=0; boolean cifrati=false;
        for(Uri x:u){ if(st.get()) return r; av.accept(100*fatti++/u.size()); String n=Media.nome(c,x);
            if(n.toLowerCase(Locale.ROOT).endsWith("info")){ try(InputStream i=c.getContentResolver().openInputStream(x)){ byte[] b=new byte[8192]; int k=0,m; while(k<b.length&&(m=i.read(b,k,b.length-k))>0) k+=m; JSONObject o=new JSONObject(new String(b,0,k,"UTF-8")); if(o.optInt("encrypt",0)!=0) cifrati=true; r.codiceAudio=o.optInt("auido_codec",o.optInt("audio_codec",0)); }catch(Exception ignored){} continue; }
            Registrazione g=new Registrazione(()->apri(c,x),n); try{ g.scansiona(); l.add(g); }catch(Registrazione.Cifrata e){ cifrati=true; r.scartati++; }catch(Exception e){ r.scartati++; r.perche=e.getMessage(); Diario.scrivi("media "+n+": "+e); } }
        if(l.isEmpty()){ if(cifrati) throw new Registrazione.Cifrata(); throw new Exception(u.isEmpty()?"Qui non ci sono file «.media».":r.perche!=null&&u.size()==1?r.perche:"Nessuno di questi file è una registrazione che so leggere."); }
        r.riprese=Registrazione.riprese(l); Diario.scrivi("telecamera: "+l.size()+" file, "+r.riprese.size()+" riprese, "+l.get(0).w+"x"+l.get(0).h+(l.get(0).hevc?" H.265":" H.264")+" audio "+r.codiceAudio); return r; }
    private static File zip(Context c){ return new File(c.getCacheDir(),"zip-telecamera"); }
    private static void svuota(File d){ File[] f=d.listFiles(); if(f!=null) for(File x:f) x.delete(); }
    /** Tira fuori «.media» e «.info» dagli ZIP, da qualunque cartella. I nomi si ripetono, quindi ogni file prende un numero suo. */
    private static List<Uri> apriZip(Context c,List<Uri> u,IntConsumer av,AtomicBoolean st) throws Exception { List<Uri> l=new ArrayList<>(); File d=zip(c); svuota(d); int k=0; for(Uri x:u){ String n=Media.nome(c,x); if(!n.toLowerCase(Locale.ROOT).endsWith(".zip")){ l.add(x); continue; } d.mkdirs(); int prima=k; try(java.util.zip.ZipInputStream z=new java.util.zip.ZipInputStream(new BufferedInputStream(c.getContentResolver().openInputStream(x),1<<16))){ java.util.zip.ZipEntry e; byte[] b=new byte[1<<16]; while((e=z.getNextEntry())!=null&&!st.get()){ String m=e.getName().toLowerCase(Locale.ROOT); if(e.isDirectory()||m.startsWith("__macosx")||!m.endsWith(".media")&&!m.endsWith(".info")) continue; if(d.getUsableSpace()<50_000_000) throw new Exception("Spazio insufficiente per aprire lo ZIP."); File f=new File(d,k+++(m.endsWith(".media")?".media":".info")); try(OutputStream o=new FileOutputStream(f)){ int q; while((q=z.read(b))>0) o.write(b,0,q); } l.add(Uri.fromFile(f)); av.accept(k%100); } }catch(IOException e){ Diario.scrivi("zip "+n+": "+e); throw new Exception("Non riesco ad aprire «"+n+"»: se ha una password, estrailo prima con il gestore di file."); } if(k==prima&&!st.get()) throw new Exception("In «"+n+"» non ci sono file «.media»."); } return l; }
    private static FileChannel apri(Context c,Uri u) throws IOException { try{ ParcelFileDescriptor p=c.getContentResolver().openFileDescriptor(u,"r"); if(p==null) throw new IOException("File non accessibile"); return new ParcelFileDescriptor.AutoCloseInputStream(p).getChannel(); }catch(SecurityException e){ throw new IOException("File non accessibile"); } }

    static File radice(Context c){ File d=new File(c.getNoBackupFilesDir(),"telecamera"); d.mkdirs(); return d; }
    private static String ora(long ms){ return new SimpleDateFormat("yyyy-MM-dd HH.mm.ss",Locale.ITALY).format(new Date(ms)); }
    public static String nome(List<Registrazione.Ripresa> l){ return "Telecamera "+ora(l.get(0).inizio())+".mp4"; }

    /** Una clip pronta per il montaggio. Il file resta nell'app finché un montaggio lo usa. */
    public static Clip clip(Context c,Lettura t,List<Registrazione.Ripresa> l,IntConsumer av,AtomicBoolean st) throws Exception { StringBuilder k=new StringBuilder(); for(Registrazione.Ripresa r:l) for(Registrazione x:r.file) k.append(x.inizio).append('-').append(x.byteTot).append(';'); File d=new File(radice(c),Media.chiave(k.toString())),f=new File(d,nome(l)); d.mkdirs(); d.setLastModified(System.currentTimeMillis()); if(!f.exists()){ File z=new File(d,"parziale.tmp"); try{ unisci(c,t,l,z,av,st); if(st.get()) return null; if(!z.renameTo(f)) throw new IOException("Copia non riuscita"); } finally { z.delete(); } } return Media.leggi(c,Uri.fromFile(f),false); }
    /** Salva in galleria, cartella Movies/PeppeCut. */
    public static Uri salva(Context c,Lettura t,List<Registrazione.Ripresa> l,IntConsumer av,AtomicBoolean st) throws Exception { File z=File.createTempFile("telecamera",".tmp",c.getCacheDir()); Uri u=null; boolean ok=false; try{ unisci(c,t,l,z,av,st); if(st.get()) return null; ContentValues v=new ContentValues(); v.put(MediaStore.Video.Media.DISPLAY_NAME,nome(l)); v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4"); v.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/PeppeCut"); v.put(MediaStore.Video.Media.DATE_TAKEN,l.get(0).inizio()); v.put(MediaStore.Video.Media.IS_PENDING,1); u=c.getContentResolver().insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v); if(u==null) throw new Exception("La galleria non accetta il file"); try(OutputStream o=c.getContentResolver().openOutputStream(u); InputStream i=new FileInputStream(z)){ byte[] b=new byte[1<<16]; int n; while((n=i.read(b))>0) o.write(b,0,n); } v.clear(); v.put(MediaStore.Video.Media.IS_PENDING,0); c.getContentResolver().update(u,v,null,null); ok=true; return u; } finally { z.delete(); if(!ok&&u!=null) c.getContentResolver().delete(u,null,null); } }
    /** Toglie le copie che nessun montaggio usa più. */
    public static void pulisci(Context c){ svuota(zip(c)); File[] d=radice(c).listFiles(); if(d==null||d.length==0) return; StringBuilder s=new StringBuilder(); File[] p=new File(c.getFilesDir(),"progetti").listFiles(); if(p!=null) for(File f:p) if(f.getName().endsWith(".json")) try{ s.append(new String(java.nio.file.Files.readAllBytes(f.toPath()),"UTF-8")); }catch(IOException e){ return; } for(File x:d) if(s.indexOf(x.getName())<0&&System.currentTimeMillis()-x.lastModified()>86_400_000L){ File[] q=x.listFiles(); if(q!=null) for(File f:q) f.delete(); x.delete(); } }

    /** Più riprese diventano un filmato solo, una di seguito all'altra. */
    private static void unisci(Context c,Lettura t,List<Registrazione.Ripresa> l,File out,IntConsumer av,AtomicBoolean st) throws Exception {
        long tot=0; for(Registrazione.Ripresa r:l) tot+=r.byteTot(); if(out.getParentFile().getUsableSpace()<tot*12/10+20_000_000) throw new Exception("Spazio insufficiente: servono circa "+Uscita.mb(tot*12/10)+".");
        long[] base=new long[l.size()]; for(int i=1;i<base.length;i++) base[i]=base[i-1]+l.get(i-1).durata(); File ta=File.createTempFile("audio",".tmp",c.getCacheDir()); MediaMuxer m=null; boolean partito=false;
        try{ Aac a=null; int hz=t.audio()?Registrazione.campionamento(l):0; if(hz>0) a=audio(l,base,hz,t.codiceAudio==106?0:t.codiceAudio==105?1:Registrazione.legge(l),ta,x->av.accept(x*3/10),st); if(st.get()) return;
            Registrazione p=l.get(0).file.get(0); MediaFormat f=MediaFormat.createVideoFormat(p.hevc?"video/hevc":"video/avc",p.w,p.h); f.setByteBuffer("csd-0",ByteBuffer.wrap(p.csd0)); if(p.csd1!=null) f.setByteBuffer("csd-1",ByteBuffer.wrap(p.csd1));
            m=new MediaMuxer(out.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); int tv=m.addTrack(f),tA=a==null?-1:m.addTrack(a.formato); m.start(); partito=true; MediaMuxer mm=m; Aac aa=a; long T=tot; long[] n={0,-1}; int[] k={0}; MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo();
            try(RandomAccessFile ra=new RandomAccessFile(ta,"r")){ for(int i=0;i<l.size();i++) for(Registrazione x:l.get(i).file){ long b=base[i]+(x.sposta-l.get(i).inizio())*1000; x.scorri(true,(tipo,ms,d)->{ long pts=Math.max(n[1]+1000,b+ms*1000); while(aa!=null&&k[0]<aa.n&&aa.pts[k[0]]<=pts) aa.scrivi(mm,tA,ra,k[0]++); int s=Registrazione.immagine(d,x.hevc); d.position(s); bi.set(s,d.limit()-s,pts,tipo==1?MediaCodec.BUFFER_FLAG_KEY_FRAME:0); mm.writeSampleData(tv,d,bi); n[1]=pts; n[0]+=d.limit(); av.accept((int)(30+70*Math.min(T,n[0])/T)); return !st.get(); }); if(st.get()) return; }
                while(aa!=null&&k[0]<aa.n) aa.scrivi(mm,tA,ra,k[0]++); }
            m.stop(); partito=false;
        } finally { if(m!=null) try{ if(partito) m.stop(); }catch(RuntimeException ignored){} finally { m.release(); } ta.delete(); } }

    private static class Aac { MediaFormat formato; long[] pts=new long[4096]; int[] dim=new int[4096]; long[] pos=new long[4096]; int n; private byte[] b=new byte[4096];
        void metti(long p,long o,int d){ if(n==pts.length){ pts=Arrays.copyOf(pts,n*2); dim=Arrays.copyOf(dim,n*2); pos=Arrays.copyOf(pos,n*2); } pts[n]=p; pos[n]=o; dim[n++]=d; }
        void scrivi(MediaMuxer m,int t,RandomAccessFile r,int i) throws IOException { if(b.length<dim[i]) b=new byte[dim[i]]; r.seek(pos[i]); r.readFully(b,0,dim[i]); MediaCodec.BufferInfo x=new MediaCodec.BufferInfo(); x.set(0,dim[i],pts[i],0); m.writeSampleData(t,ByteBuffer.wrap(b,0,dim[i]),x); } }
    /** Codifica tutto l'audio in un file d'appoggio, tenendolo a tempo con l'ora di ogni pezzo. */
    private static Aac audio(List<Registrazione.Ripresa> l,long[] base,int hz,int legge,File f,IntConsumer av,AtomicBoolean st) throws Exception {
        Aac a=new Aac(); MediaCodec c=MediaCodec.createEncoderByType("audio/mp4a-latm"); try(FileOutputStream o=new FileOutputStream(f)){ MediaFormat m=MediaFormat.createAudioFormat("audio/mp4a-latm",48000,1); m.setInteger(MediaFormat.KEY_BIT_RATE,64_000); m.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC); c.configure(m,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE); c.start();
            long[] q={0,0}; long durata=base[base.length-1]+l.get(l.size()-1).durata(); Registrazione.Sale s=new Registrazione.Sale(hz); short[][] v={new short[0],new short[0]}; short[] zero=new short[4800];
            for(int i=0;i<l.size();i++) for(Registrazione x:l.get(i).file){ long b=base[i]; long in=l.get(i).inizio()-x.sposta; x.scorri(false,(t,ms,d)->{ long p=b*48/1000+(ms-in)*48; if(q[0]-p>48*400) return !st.get(); while(p-q[0]>48*80){ int k=(int)Math.min(zero.length,p-q[0]); dai(c,zero,k,q,a,o); } int n=d.limit(); if(v[0].length<n){ v[0]=new short[n]; v[1]=new short[n*s.L]; } Registrazione.decodifica(d,legge,v[0]); dai(c,v[1],s.sali(v[0],n,v[1]),q,a,o); av.accept((int)Math.min(100,q[0]*1_000_000/48000*100/durata)); return !st.get(); }); if(st.get()) return a; }
            int i; while((i=c.dequeueInputBuffer(10_000))<0) esce(c,a,o,q,0); c.queueInputBuffer(i,0,0,q[0]*1_000_000/48000,MediaCodec.BUFFER_FLAG_END_OF_STREAM); long fine=System.nanoTime()+5_000_000_000L; while(!esce(c,a,o,q,10_000)) if(System.nanoTime()>fine) break; c.stop(); } finally { c.release(); } return a.formato==null||a.n==0?null:a; }
    private static void dai(MediaCodec c,short[] v,int n,long[] q,Aac a,OutputStream o) throws IOException { int f=0; while(f<n){ int i=c.dequeueInputBuffer(10_000); if(i<0){ esce(c,a,o,q,10_000); continue; } ByteBuffer b=c.getInputBuffer(i); b.clear(); int k=Math.min(n-f,b.capacity()/2); b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer().put(v,f,k); c.queueInputBuffer(i,0,k*2,q[0]*1_000_000/48000,0); q[0]+=k; f+=k; esce(c,a,o,q,0); } }
    private static boolean esce(MediaCodec c,Aac a,OutputStream o,long[] q,long att) throws IOException { MediaCodec.BufferInfo bi=new MediaCodec.BufferInfo(); int i; while((i=c.dequeueOutputBuffer(bi,att))!=MediaCodec.INFO_TRY_AGAIN_LATER){ if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) a.formato=c.getOutputFormat(); if(i<0) continue; if(bi.size>0&&(bi.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){ byte[] b=new byte[bi.size]; ByteBuffer x=c.getOutputBuffer(i); x.position(bi.offset); x.get(b); o.write(b); a.metti(a.n==0?Math.max(0,bi.presentationTimeUs):Math.max(a.pts[a.n-1]+1,bi.presentationTimeUs),q[1],b.length); q[1]+=b.length; } c.releaseOutputBuffer(i,false); if((bi.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) return true; att=0; } return false; }
}
