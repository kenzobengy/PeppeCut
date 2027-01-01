package it.peppecut.audio;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;

/** Audio già decodificato: 48 kHz, stereo, 16 bit, letto direttamente dal file. */
public class Pcm {
    public final long frames; private final ShortBuffer b; public final byte[] picchi; public static final int PF=480; // un picco ogni 10 ms
    public Pcm(File f) throws IOException {
        try(RandomAccessFile r=new RandomAccessFile(f,"r")){ long len=Math.min(r.length(),Integer.MAX_VALUE-8L)&~3L; b=len==0?ShortBuffer.allocate(0):r.getChannel().map(FileChannel.MapMode.READ_ONLY,0,len).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); frames=len/4; }
        File p=new File(f.getPath()+".pk"); byte[] q=null;
        if(p.exists()&&p.length()==frames/PF+1){ q=new byte[(int)p.length()]; try(DataInputStream d=new DataInputStream(new FileInputStream(p))){ d.readFully(q); } }
        if(q==null){ q=new byte[(int)(frames/PF)+1]; short[] t=new short[PF*2]; for(int i=0;i<q.length;i++){ int o=i*PF*2,n=Math.min(t.length,(int)(frames*2-o)); int m=0; if(n>0){ ShortBuffer d=b.duplicate(); d.position(o); d.get(t,0,n); for(int k=0;k<n;k++) m=Math.max(m,Math.abs(t[k])); } q[i]=(byte)Math.min(127,m>>8); }
            try(FileOutputStream o=new FileOutputStream(p)){ o.write(q); } }
        picchi=q;
    }
    /** Per chi legge il file a pezzi. */
    protected Pcm(long frames,byte[] picchi){ this.frames=frames; this.picchi=picchi; b=null; }
    /** Vero nel filo che suona: meglio un attimo di silenzio che fermarsi ad aspettare. */
    public static final ThreadLocal<Boolean> SUBITO=ThreadLocal.withInitial(()->false);
    /** Perché un pezzo di audio non si è potuto leggere. */ public static volatile String guasto;
    /** Prepara l'audio da pos in poi; vero se c'è già. */ public boolean scalda(long pos,long n){ return true; }
    private final ThreadLocal<short[]> tmp=ThreadLocal.withInitial(()->new short[8192]);
    /** Legge n campioni stereo da pos (fuori dal file: silenzio). */
    public void read(long pos,float[] l,float[] r,int o,int n){
        while(n>0&&pos<0){ l[o]=r[o]=0; o++; pos++; n--; }
        short[] t=tmp.get(); ShortBuffer d=b.duplicate();
        while(n>0){ int m=(int)Math.min(Math.min(n,4096),frames-pos); if(m<=0){ while(n-->0){ l[o]=r[o]=0; o++; } return; }
            d.position((int)(pos*2)); d.get(t,0,m*2); for(int i=0;i<m;i++){ l[o+i]=t[i*2]/32768f; r[o+i]=t[i*2+1]/32768f; } o+=m; pos+=m; n-=m; }
    }
}
