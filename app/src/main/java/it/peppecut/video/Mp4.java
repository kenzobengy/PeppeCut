package it.peppecut.video;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Scrive un MP4 che si può interrompere e riprendere: i dati vanno subito nel file, l'indice si compone alla fine. Lo scrittore di Android non sa riprendere. */
public final class Mp4 implements Closeable {
    private static final int TESTA=40; private static final int AUDIO=1<<31,CHIAVE=1<<30,DIM=CHIAVE-1;
    private final File file,elenco,punto; private final RandomAccessFile d,e; private final byte[] bd=new byte[1<<20],be=new byte[1<<16]; private int nd,ne; private long pd,pe;
    /** Quello che chi scrive ha salvato all'ultimo punto, oppure null se si comincia da capo. */
    public final byte[] ripreso;

    public Mp4(File cartella) throws IOException { file=new File(cartella,"parziale.mp4"); elenco=new File(cartella,"parziale.idx"); punto=new File(cartella,"parziale.punto"); byte[] r=null; long a=0,b=0;
        try(DataInputStream i=new DataInputStream(new BufferedInputStream(new FileInputStream(punto)))){ if(i.readInt()==0x50435431){ a=i.readLong(); b=i.readLong(); byte[] x=new byte[i.readInt()]; i.readFully(x); if(file.length()>=a&&elenco.length()>=b) r=x; } }catch(IOException|RuntimeException ignored){}
        ripreso=r; d=new RandomAccessFile(file,"rw"); e=new RandomAccessFile(elenco,"rw"); if(r==null){ punto.delete(); a=b=0; } d.setLength(a); e.setLength(b); d.seek(a); e.seek(b); pd=a; pe=b;
        if(r==null){ Scatola s=new Scatola(); int f=s.apri("ftyp"); s.t("isom"); s.i(0x200); s.t("isom"); s.t("mp42"); s.chiudi(f); s.i(1); s.t("mdat"); s.l(0); dati(s.b,0,s.n); } }

    private void dati(byte[] b,int o,int n) throws IOException { if(nd+n>bd.length){ d.write(bd,0,nd); nd=0; } if(n>bd.length) d.write(b,o,n); else { System.arraycopy(b,o,bd,nd,n); nd+=n; } pd+=n; }
    private void segna(int v,int t) throws IOException { if(ne+8>be.length){ e.write(be,0,ne); ne=0; } for(int i=3;i>=0;i--){ be[ne++]=(byte)(v>>8*i); } for(int i=3;i>=0;i--) be[ne++]=(byte)(t>>8*i); pe+=8; }
    private final byte[] lun=new byte[4];
    /** Un fotogramma con i separatori: nel file ogni parte prende davanti la sua lunghezza. ms parte da zero. */
    public void video(byte[] b,int da,int fine,boolean chiave,long ms) throws IOException { int tot=0,i=sep(b,da,fine); while(i<fine){ int s=i+3,q=sep(b,s,fine),z=q; while(z>s&&b[z-1]==0) z--; int n=z-s; if(n>0){ for(int k=0;k<4;k++) lun[k]=(byte)(n>>24-8*k); dati(lun,0,4); dati(b,s,n); tot+=n+4; } i=q; } if(tot>0) segna(tot|(chiave?CHIAVE:0),(int)ms); }
    private static int sep(byte[] b,int i,int f){ for(;i+2<f;i++) if((b[i+2]&254)!=0) i+=2; else if(b[i]==0&&b[i+1]==0&&b[i+2]==1) return i; return f; }
    /** Un pezzo di AAC: 1024 campioni. */
    public void audio(byte[] b,int n) throws IOException { dati(b,0,n); segna(n|AUDIO,0); }
    public long scritti(){ return pd; }

    /** Fissa il punto da cui si potrà riprendere, anche dopo uno spegnimento. */
    public void punto(byte[] stato) throws IOException { scarica(); d.getFD().sync(); e.getFD().sync(); File t=new File(punto.getPath()+".tmp"); try(FileOutputStream f=new FileOutputStream(t)){ DataOutputStream o=new DataOutputStream(new BufferedOutputStream(f)); o.writeInt(0x50435431); o.writeLong(pd); o.writeLong(pe); o.writeInt(stato.length); o.write(stato); o.flush(); f.getFD().sync(); } Files.move(t.toPath(),punto.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
    private void scarica() throws IOException { d.write(bd,0,nd); nd=0; e.write(be,0,ne); ne=0; }
    @Override public void close() throws IOException { d.close(); e.close(); }
    /** Cancella il lavoro a metà. */
    public static void scarta(File cartella){ for(String n:new String[]{"parziale.mp4","parziale.idx","parziale.punto","parziale.punto.tmp"}) new File(cartella,n).delete(); }

    /** Scrive l'indice e dà al file il nome definitivo. asc: configurazione AAC, null senza audio. */
    public void finisci(File out,Registrazione r,byte[] asc,long inizioMs) throws IOException { scarica(); int n=(int)(pe/8),nv=0; int[] v=new int[n],t=new int[n]; e.seek(0); try(DataInputStream i=new DataInputStream(new BufferedInputStream(new FileInputStream(elenco),1<<16))){ for(int k=0;k<n;k++){ v[k]=i.readInt(); t[k]=i.readInt(); if(v[k]>=0) nv++; } } int na=n-nv; if(nv==0) throw new IOException("Nessun fotogramma");
        int[] tv=new int[nv]; for(int k=0,q=0;k<n;k++) if(v[k]>=0) tv[q++]=t[k]; long ult=nv>1?Math.max(1,Math.min(200,tv[nv-1]-tv[nv-2])):70,dv=tv[nv-1]+ult,da=na*1024L/48; boolean suono=na>0&&asc!=null; long data=inizioMs/1000+2_082_844_800L;
        Scatola s=new Scatola(); int m=s.apri("moov"),x=s.apri("mvhd"); s.i(0); s.i((int)data); s.i((int)data); s.i(1000); s.i((int)Math.max(dv,suono?da:0)); s.i(0x10000); s.i(0x1000000); s.i(0); s.i(0); matrice(s); for(int k=0;k<6;k++) s.i(0); s.i(suono?3:2); s.chiudi(x);
        traccia(s,1,false,v,nv,tv,ult,dv,r,asc,data); if(suono) traccia(s,2,true,v,na,null,0,da,r,asc,data); s.chiudi(m);
        long md=pd-24; d.seek(pd); d.write(s.b,0,s.n); d.seek(32); for(int k=7;k>=0;k--) d.write((int)(md>>8*k)); d.getFD().sync(); close(); if(!file.renameTo(out)) throw new IOException("Copia non riuscita"); elenco.delete(); punto.delete(); }
    private static void matrice(Scatola s){ int[] m={0x10000,0,0,0,0x10000,0,0,0,0x40000000}; for(int i:m) s.i(i); }
    private void traccia(Scatola s,int id,boolean au,int[] v,int n,int[] tv,long ult,long dur,Registrazione r,byte[] asc,long data){ int T=s.apri("trak"),x=s.apri("tkhd"); s.i(7); s.i((int)data); s.i((int)data); s.i(id); s.i(0); s.i((int)dur); s.i(0); s.i(0); s.h(0); s.h(0); s.h(au?0x100:0); s.h(0); matrice(s); s.i(au?0:r.w<<16); s.i(au?0:r.h<<16); s.chiudi(x);
        int M=s.apri("mdia"); x=s.apri("mdhd"); s.i(0); s.i((int)data); s.i((int)data); s.i(au?48000:1000); s.i((int)(au?n*1024L:dur)); s.h(0x55C4); s.h(0); s.chiudi(x); x=s.apri("hdlr"); s.i(0); s.i(0); s.t(au?"soun":"vide"); s.i(0); s.i(0); s.i(0); s.t(au?"SoundHandler":"VideoHandler"); s.c(0); s.chiudi(x);
        int I=s.apri("minf"); x=s.apri(au?"smhd":"vmhd"); if(au){ s.i(0); s.i(0); } else { s.i(1); s.i(0); s.i(0); } s.chiudi(x); x=s.apri("dinf"); int y=s.apri("dref"); s.i(0); s.i(1); int z=s.apri("url "); s.i(1); s.chiudi(z); s.chiudi(y); s.chiudi(x);
        int S=s.apri("stbl"); x=s.apri("stsd"); s.i(0); s.i(1); if(au) suono(s,asc); else immagine(s,r); s.chiudi(x);
        x=s.apri("stts"); s.i(0); int q=s.n; s.i(0); int k=0; if(au){ s.i(n); s.i(1024); k=1; } else { int c=0; long p=-1; for(int i=0;i<n;i++){ long g=i+1<n?tv[i+1]-tv[i]:ult; if(g!=p&&c>0){ s.i(c); s.i((int)p); k++; c=0; } p=g; c++; } s.i(c); s.i((int)p); k++; } s.metti(q,k); s.chiudi(x);
        if(!au){ x=s.apri("stss"); s.i(0); q=s.n; s.i(0); k=0; int f=0; for(int a:v) if(a>=0){ f++; if((a&CHIAVE)!=0){ s.i(f); k++; } } s.metti(q,k); s.chiudi(x); }
        x=s.apri("stsz"); s.i(0); s.i(0); s.i(n); for(int a:v) if(a<0==au) s.i(a&DIM); s.chiudi(x);
        int nc=0; for(int i=0;i<v.length;i++) if(v[i]<0==au&&(i==0||v[i-1]<0!=au)) nc++; long[] off=new long[nc]; int[] quanti=new int[nc]; long p=TESTA; int c=-1; for(int i=0;i<v.length;i++){ if(v[i]<0==au){ if(i==0||v[i-1]<0!=au) off[++c]=p; quanti[c]++; } p+=v[i]&DIM; }
        x=s.apri("stsc"); s.i(0); q=s.n; s.i(0); k=0; for(int i=0;i<nc;i++) if(i==0||quanti[i]!=quanti[i-1]){ s.i(i+1); s.i(quanti[i]); s.i(1); k++; } s.metti(q,k); s.chiudi(x);
        boolean g=p>0xFFFFFFFFL; x=s.apri(g?"co64":"stco"); s.i(0); s.i(nc); for(long o:off) if(g) s.l(o); else s.i((int)o); s.chiudi(x); s.chiudi(S); s.chiudi(I); s.chiudi(M); s.chiudi(T); }
    private static void suono(Scatola s,byte[] asc){ int x=s.apri("mp4a"); s.i(0); s.h(0); s.h(1); s.i(0); s.i(0); s.h(1); s.h(16); s.i(0); s.i(48000<<16); int e=s.apri("esds"); s.i(0); int n=asc.length; s.c(3); s.c(23+n); s.h(2); s.c(0); s.c(4); s.c(15+n); s.c(0x40); s.c(0x15); s.c(0); s.h(0x1800); s.i(64000); s.i(64000); s.c(5); s.c(n); for(byte b:asc) s.c(b); s.c(6); s.c(1); s.c(2); s.chiudi(e); s.chiudi(x); }
    private static List<byte[]> parti(byte[]... c){ List<byte[]> l=new ArrayList<>(); for(byte[] b:c) if(b!=null) for(int i=sep(b,0,b.length);i<b.length;){ int q=sep(b,i+3,b.length),z=q; while(z>i+3&&b[z-1]==0) z--; l.add(Arrays.copyOfRange(b,i+3,z)); i=q; } return l; }
    private static void immagine(Scatola s,Registrazione r){ int x=s.apri(r.hevc?"hvc1":"avc1"); s.i(0); s.h(0); s.h(1); for(int i=0;i<4;i++) s.i(0); s.h(r.w); s.h(r.h); s.i(0x480000); s.i(0x480000); s.i(0); s.h(1); for(int i=0;i<8;i++) s.i(0); s.h(24); s.h(0xFFFF); List<byte[]> l=parti(r.csd0,r.csd1); int y;
        if(!r.hevc){ y=s.apri("avcC"); byte[] q=null; int a=0,b=0; for(byte[] k:l) if((k[0]&31)==7){ if(q==null) q=k; a++; } else if((k[0]&31)==8) b++; s.c(1); s.c(q[1]); s.c(q[2]); s.c(q[3]); s.c(0xFF); s.c(0xE0|a); for(byte[] k:l) if((k[0]&31)==7){ s.h(k.length); s.b(k); } s.c(b); for(byte[] k:l) if((k[0]&31)==8){ s.h(k.length); s.b(k); } int p=q[1]&255; if(p==100||p==110||p==122||p==144){ int[] f=Registrazione.formato(Registrazione.pulito(q),false); s.c(0xFC|f[0]); s.c(0xF8|f[1]); s.c(0xF8|f[2]); s.c(0); } s.chiudi(y); }
        else { y=s.apri("hvcC"); byte[] q=null; for(byte[] k:l) if((k[0]>>1&63)==33&&q==null) q=Registrazione.pulito(k); int[] f=Registrazione.formato(q,true); s.c(1); for(int i=3;i<15;i++) s.c(q[i]); s.h(0xF000); s.c(0xFC); s.c(0xFC|f[0]); s.c(0xF8|f[1]); s.c(0xF8|f[2]); s.h(0); s.c(((q[2]>>1&7)+1)<<3|(q[2]&1)<<2|3); int na=0; for(int t=32;t<35;t++) for(byte[] k:l) if((k[0]>>1&63)==t){ na++; break; } s.c(na); for(int t=32;t<35;t++){ int n=0; for(byte[] k:l) if((k[0]>>1&63)==t) n++; if(n==0) continue; s.c(0x80|t); s.h(n); for(byte[] k:l) if((k[0]>>1&63)==t){ s.h(k.length); s.b(k); } } s.chiudi(y); }
        s.chiudi(x); }

    /** Le scatole di un MP4, una dentro l'altra. */
    private static final class Scatola { byte[] b=new byte[1<<16]; int n; private void posto(int k){ if(n+k>b.length) b=Arrays.copyOf(b,Math.max(n+k,b.length*2)); }
        void c(int v){ posto(1); b[n++]=(byte)v; } void h(int v){ c(v>>8); c(v); } void i(int v){ posto(4); b[n++]=(byte)(v>>24); b[n++]=(byte)(v>>16); b[n++]=(byte)(v>>8); b[n++]=(byte)v; } void l(long v){ i((int)(v>>32)); i((int)v); } void t(String s){ for(int k=0;k<s.length();k++) c(s.charAt(k)); } void b(byte[] x){ for(byte k:x) c(k); }
        int apri(String t){ int p=n; i(0); t(t); return p; } void chiudi(int p){ metti(p,n-p); } void metti(int p,int v){ for(int k=0;k<4;k++) b[p+k]=(byte)(v>>24-8*k); } }
}
