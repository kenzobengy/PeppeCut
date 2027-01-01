package it.peppecut.video;

import java.io.IOException;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;

/** File «.media» delle telecamere Tuya. Una fila di pezzi, ognuno con 24 byte davanti: tipo (0 e 1 video, 3 audio), lunghezza, ora in millisecondi, contatore. */
public class Registrazione {
    public static final int TESTA=24;
    /** Apre il canale di lettura di un file: su Android viene dal selettore, nelle prove dal disco. */
    public interface Fonte { FileChannel apri() throws IOException; }
    public interface Lettore { /** Ritorna falso per fermarsi. */ boolean pezzo(int tipo,long ms,ByteBuffer dati) throws Exception; }
    public static class Cifrata extends Exception { public Cifrata(){ super("I video di questa telecamera sono cifrati: per leggerli serve una chiave che nei file non c'è."); } }

    public final Fonte fonte; public final String nome; public long inizio=-1,fine=-1,byteTot; /** Millesimi da aggiungere all'ora di questo file perché segua quello prima senza accavallarsi. */ public long sposta; public int fotogrammi,w,h; public long byteAudio,inizioAudio=-1,fineAudio=-1; public boolean hevc; /** SPS e PPS (con VPS per H.265), con i loro separatori. */ public byte[] csd0,csd1;
    public Registrazione(Fonte f,String n){ fonte=f; nome=n; }

    /** Legge solo le intestazioni e il primo fotogramma: veloce anche con file grandi. */
    public void scansiona() throws Exception {
        try(FileChannel c=fonte.apri()){ byteTot=c.size(); Finestra v=new Finestra(c,byteTot); ByteBuffer t=ByteBuffer.allocate(TESTA).order(ByteOrder.LITTLE_ENDIAN); long p=0; int pa=0;
            while(p+TESTA<=byteTot){ v.leggi(t,p,TESTA); int tipo=t.getInt(0),n=t.getInt(4); long ms=t.getLong(8); if(tipo<0||tipo>9||n<0||p+TESTA+n>byteTot||ms<1_000_000_000_000L||ms>5_000_000_000_000L) break; // coda incompleta: capita se la telecamera si è spenta
                if(tipo<2){ if(csd0==null){ if(n<8){ p+=TESTA+n; continue; } ByteBuffer b=ByteBuffer.allocate(Math.min(n,4096)); v.leggi(b,p+TESTA,b.capacity()); if(!inizia(b,0)) throw new Cifrata(); parametri(b); if(csd0==null){ p+=TESTA+n; continue; } inizio=ms; } fine=ms; fotogrammi++; }
                else if(tipo==3&&inizio>=0){ if(inizioAudio<0) inizioAudio=ms; fineAudio=ms; pa++; byteAudio+=n; } p+=TESTA+n; }
            if(fotogrammi==0) throw new Exception(nome+" non è una registrazione che so leggere"); }
    }
    /** Tutti i pezzi dall'inizio del primo fotogramma completo in poi. */
    public void scorri(boolean video,Lettore l) throws Exception { scorri(video,!video,l); }
    public void scorri(boolean video,boolean suono,Lettore l) throws Exception {
        try(FileChannel c=fonte.apri()){ long tot=c.size(),p=0; Finestra v=new Finestra(c,tot); ByteBuffer t=ByteBuffer.allocate(TESTA).order(ByteOrder.LITTLE_ENDIAN); ByteBuffer d=ByteBuffer.allocate(1<<16);
            while(p+TESTA<=tot){ v.leggi(t,p,TESTA); int tipo=t.getInt(0),n=t.getInt(4); long ms=t.getLong(8); if(tipo<0||tipo>9||n<0||p+TESTA+n>tot) break; if(ms>=inizio&&ms<=Math.max(fine,fineAudio)&&(tipo<2?video:tipo==3&&suono)&&n>0){ if(d.capacity()<n) d=ByteBuffer.allocate(n*3/2); v.leggi(d,p+TESTA,n); if(!l.pezzo(tipo,ms,d)) return; } p+=TESTA+n; } } }
    /** Legge a grandi blocchi: nei file ci sono centinaia di pezzi piccolissimi, e chiederli uno per uno al telefono è lento. */
    private static class Finestra { final FileChannel c; final long tot; final byte[] b; long da; int n; Finestra(FileChannel c,long tot){ this.c=c; this.tot=tot; b=new byte[(int)Math.max(1,Math.min(1<<19,tot))]; }
        void leggi(ByteBuffer o,long p,int q) throws IOException { o.clear(); while(q>0){ if(p<da||p>=da+n){ da=p; n=0; ByteBuffer w=ByteBuffer.wrap(b); int k=c.read(w,p); if(k<=0) throw new IOException("File interrotto"); n=k; } int k=(int)Math.min(q,da+n-p); o.put(b,(int)(p-da),k); p+=k; q-=k; } o.flip(); } }

    // ---- dentro il fotogramma ----
    /** Lunghezza del separatore in posizione i: 3, 4 oppure 0. */
    private static int sep(ByteBuffer b,int i){ int n=b.limit(); if(i+3<n&&b.get(i)==0&&b.get(i+1)==0){ if(b.get(i+2)==1) return 3; if(b.get(i+2)==0&&b.get(i+3)==1) return 4; } return 0; }
    private static boolean inizia(ByteBuffer b,int i){ return sep(b,i)>0; }
    private static int prossimo(ByteBuffer b,int i){ for(;i+3<b.limit();i++) if(sep(b,i)>0) return i; return b.limit(); }
    private void parametri(ByteBuffer b){ int s=sep(b,0); hevc=(b.get(s)>>1&63)==32; java.io.ByteArrayOutputStream a=new java.io.ByteArrayOutputStream(),pps=new java.io.ByteArrayOutputStream(); byte[] sps=null; boolean okP=false; for(int i=0;i<b.limit();){ int k=sep(b,i); if(k==0) break; int e=prossimo(b,i+k),t=hevc?b.get(i+k)>>1&63:b.get(i+k)&31; byte[] x=new byte[e-i-k]; for(int q=0;q<x.length;q++) x[q]=b.get(i+k+q); java.io.ByteArrayOutputStream o=hevc?(t>=32&&t<=34?a:null):t==7?a:t==8?pps:null; if(o!=null){ if((hevc?t==33:t==7)&&sps==null) sps=x; if(hevc?t==34:t==8) okP=true; o.write(0); o.write(0); o.write(0); o.write(1); o.write(x,0,x.length); } i=e; }
        if(sps==null||!okP) return; csd0=a.toByteArray(); if(!hevc) csd1=pps.toByteArray(); int[] m=misure(sps,hevc); w=m[0]; h=m[1]; }
    /** Posizione della prima parte di immagine, saltando i parametri già messi in testa al file MP4. */
    public static int immagine(ByteBuffer b,boolean hevc){ for(int i=0;i<b.limit();){ int k=sep(b,i); if(k==0) return 0; int t=hevc?b.get(i+k)>>1&63:b.get(i+k)&31; if(hevc?t<32:t>=1&&t<=5) return i; i=prossimo(b,i+k); } return 0; }
    /** Larghezza e altezza scritte nell'SPS. */
    static byte[] pulito(byte[] sps){ byte[] r=new byte[sps.length]; int n=0,z=0; for(byte x:sps){ if(z>=2&&x==3){ z=0; continue; } z=x==0?z+1:0; r[n++]=x; } return Arrays.copyOf(r,n); }
    /** Tipo di colore e bit in più per luminosità e colore, da un SPS ripulito. */
    static int[] formato(byte[] r,boolean hevc){ Bit b=new Bit(r); if(hevc){ b.u(16); b.u(4); int sub=b.u(3); b.u(1); b.salta(96); boolean[] p=new boolean[8],l=new boolean[8]; for(int i=0;i<sub;i++){ p[i]=b.u(1)==1; l[i]=b.u(1)==1; } if(sub>0) for(int i=sub;i<8;i++) b.u(2); for(int i=0;i<sub;i++){ if(p[i]) b.salta(88); if(l[i]) b.salta(8); } b.ue(); int cf=b.ue(); if(cf==3) b.u(1); b.ue(); b.ue(); if(b.u(1)==1) for(int i=0;i<4;i++) b.ue(); return new int[]{cf,b.ue(),b.ue()}; } b.u(32); b.ue(); int cf=b.ue(); if(cf==3) b.u(1); return new int[]{cf,b.ue(),b.ue()}; }
    static int[] misure(byte[] sps,boolean hevc){ Bit b=new Bit(pulito(sps));
        if(hevc){ b.u(16); b.u(4); int sub=b.u(3); b.u(1); b.salta(88); b.u(8); boolean[] p=new boolean[8],l=new boolean[8]; for(int i=0;i<sub;i++){ p[i]=b.u(1)==1; l[i]=b.u(1)==1; } if(sub>0) for(int i=sub;i<8;i++) b.u(2); for(int i=0;i<sub;i++){ if(p[i]) b.salta(88); if(l[i]) b.salta(8); } b.ue(); int cf=b.ue(); if(cf==3) b.u(1); int w=b.ue(),h=b.ue(); if(b.u(1)==1){ int cx=cf==1||cf==2?2:1,cy=cf==1?2:1,s=b.ue(),d=b.ue(),t=b.ue(),g=b.ue(); w-=cx*(s+d); h-=cy*(t+g); } return new int[]{w,h}; }
        b.u(8); int pr=b.u(8); b.u(16); b.ue(); int cf=1; if(pr==100||pr==110||pr==122||pr==244||pr==44||pr==83||pr==86||pr==118||pr==128){ cf=b.ue(); if(cf==3) b.u(1); b.ue(); b.ue(); b.u(1); if(b.u(1)==1) for(int i=0;i<(cf!=3?8:12);i++) if(b.u(1)==1){ int ul=8,nx=8; for(int j=0;j<(i<6?16:64);j++){ if(nx!=0) nx=(ul+b.se()+256)%256; if(nx!=0) ul=nx; } } }
        b.ue(); int poc=b.ue(); if(poc==0) b.ue(); else if(poc==1){ b.u(1); b.se(); b.se(); int k=b.ue(); for(int i=0;i<k;i++) b.se(); } b.ue(); b.u(1); int w=(b.ue()+1)*16,mh=b.ue()+1,fm=b.u(1),h=(2-fm)*mh*16; if(fm==0) b.u(1); b.u(1); if(b.u(1)==1){ int cx=cf==0||cf==3?1:2,cy=(cf==1?2:1)*(2-fm),s=b.ue(),d=b.ue(),t=b.ue(),g=b.ue(); w-=cx*(s+d); h-=cy*(t+g); } return new int[]{w,h}; }
    private static class Bit { final byte[] d; int p; Bit(byte[] d){ this.d=d; } int u(int n){ int v=0; for(;n>0;n--,p++) v=v<<1|(p>>3<d.length?d[p>>3]>>(7-(p&7))&1:0); return v; } void salta(int n){ p+=n; } int ue(){ int z=0; while(z<31&&u(1)==0) z++; return (1<<z)-1+u(z); } int se(){ int v=ue(); return (v&1)==1?(v+1)/2:-v/2; } }

    // ---- riprese ----
    /** File attaccati uno all'altro, senza tempo perso in mezzo. */
    public static class Ripresa { public final List<Registrazione> file=new ArrayList<>(); public long inizio(){ return file.get(0).inizio; } public long fine(){ return file.get(file.size()-1).fine; } public long durata(){ Registrazione u=file.get(file.size()-1); return (u.fine+u.sposta-inizio()+70)*1000; } public long byteTot(){ long s=0; for(Registrazione r:file) s+=r.byteTot; return s; } public boolean audio(){ for(Registrazione r:file) if(r.byteAudio>0) return true; return false; } }
    /** Ordina con l'ora scritta dentro, perché i nomi si ripetono da una cartella all'altra, e divide dove manca più di un secondo.
     *  L'orologio dei fotogrammi corre circa dell'1% e si riallinea ogni tanto: una piccola sovrapposizione è la stessa ripresa che continua. */
    public static List<Ripresa> riprese(List<Registrazione> l){ List<Registrazione> o=new ArrayList<>(l); o.sort((a,b)->Long.compare(a.inizio,b.inizio)); List<Ripresa> r=new ArrayList<>(); Set<String> visti=new HashSet<>();
        for(Registrazione x:o){ if(!visti.add(x.inizio+"/"+x.byteTot+"/"+Arrays.hashCode(x.csd0))) continue; x.sposta=0; Ripresa q=null; long m=Long.MAX_VALUE;
            for(Ripresa k:r){ Registrazione u=k.file.get(k.file.size()-1); long g=x.inizio-u.fine; if(g>1000||-g>1000+(u.fine-k.inizio())/40||x.inizio<=u.inizio||!stessa(x,u)) continue; if(Math.abs(g-70)<m){ m=Math.abs(g-70); q=k; } } // con due telecamere accese insieme, ogni file segue la sua
            if(q==null) r.add(q=new Ripresa()); else { Registrazione u=q.file.get(q.file.size()-1); x.sposta=u.sposta+(u.fine>=x.inizio?u.fine+70-x.inizio:0); } q.file.add(x); } return r; }
    private static boolean stessa(Registrazione a,Registrazione b){ return Arrays.equals(a.csd0,b.csd0)&&Arrays.equals(a.csd1,b.csd1); }
    /** Un blocco unico, in ordine di orario; con telecamere dal video diverso, un blocco per ciascuna. */
    public static List<List<Ripresa>> blocchi(List<Ripresa> r){ List<List<Ripresa>> g=new ArrayList<>(); for(Ripresa x:r){ List<Ripresa> q=null; for(List<Ripresa> k:g) if(stessa(k.get(0).file.get(0),x.file.get(0))) q=k; if(q==null) g.add(q=new ArrayList<>()); q.add(x); } return g; }
    public static boolean unibili(List<Ripresa> r){ for(Ripresa x:r) if(!Arrays.equals(x.file.get(0).csd0,r.get(0).file.get(0).csd0)||!Arrays.equals(x.file.get(0).csd1,r.get(0).file.get(0).csd1)) return false; return true; }

    // ---- audio ----
    /** Campioni al secondo, dalla quantità di byte arrivata nel tempo. */
    public static int campionamento(List<Ripresa> l){ for(Ripresa r:l) for(Registrazione x:r.file) if(x.fineAudio-x.inizioAudio>1000){ double v=x.byteAudio*1000d/(x.fineAudio-x.inizioAudio); return v<12000?8000:v<24000?16000:0; } return 0; }
    private static final short[][] LEGGI=new short[2][256]; static { for(int i=0;i<256;i++){ int a=i^0x55,s=(a&0x70)>>4,t=(a&15)<<4; t+=s==0?8:0x108; if(s>1) t<<=s-1; LEGGI[0][i]=(short)((a&0x80)!=0?t:-t); int u=~i&255,v=((u&15)<<3)+0x84; v<<=(u&0x70)>>4; LEGGI[1][i]=(short)((u&0x80)!=0?0x84-v:v-0x84); } }
    /** @param legge 0 A-law, 1 µ-law */
    public static void decodifica(ByteBuffer b,int legge,short[] o){ for(int i=0;i<b.limit();i++) o[i]=LEGGI[legge][b.get(i)&255]; }
    /** Quando il file .info manca: con la legge sbagliata il suono diventa molto più ruvido. */
    public static int legge(List<Ripresa> l) throws Exception { double[] e={1,1},d=new double[2]; int[] n={0}; for(Ripresa r:l) for(Registrazione x:r.file){ x.scorri(false,(t,ms,b)->{ for(int k=0;k<2;k++) for(int i=1;i<b.limit();i++){ double q=LEGGI[k][b.get(i)&255],w=LEGGI[k][b.get(i-1)&255]; e[k]+=q*q; d[k]+=(q-w)*(q-w); } return ++n[0]<400; }); if(n[0]>=400) break; } return d[1]/e[1]<d[0]/e[0]?1:0; }
    /** Porta l'audio a 48 kHz senza aggiungere fischi: interpolazione a 24 punti. */
    public static class Sale { final int L; final float[][] c; public final float[] s=new float[24]; public Sale(int da){ L=48000/da; c=new float[L][24]; for(int f=0;f<L;f++){ double t=0; for(int i=0;i<24;i++){ double x=i-11-f/(double)L,y=x==0?1:Math.sin(Math.PI*x*.94)/(Math.PI*x*.94),w=.5+.5*Math.cos(Math.PI*x/12.5); c[f][i]=(float)(y*w); t+=c[f][i]; } for(int i=0;i<24;i++) c[f][i]/=t; } }
        /** Ritardo di 12 campioni in ingresso: un millesimo e mezzo. */
        public int sali(short[] in,int n,short[] out){ int k=0; for(int q=0;q<n;q++){ System.arraycopy(s,1,s,0,23); s[23]=in[q]; for(int f=0;f<L;f++){ float v=0; for(int i=0;i<24;i++) v+=s[i]*c[f][i]; out[k++]=(short)Math.max(-32768,Math.min(32767,Math.round(v))); } } return k; } }
}
