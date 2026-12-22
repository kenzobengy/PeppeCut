package it.peppecut.audio;

/** Cambio di velocità senza cambiare tono (WSOLA). */
public class Stretch {
    static final int N=1920,H=960,S=480;
    private final float[] w=Fft.hann(N),al=new float[N],ar=new float[N],bl=new float[N+2*S],br=new float[N+2*S],tl=new float[N],tr=new float[N];
    private long next=Long.MIN_VALUE,k; private int av; private long prev=Long.MIN_VALUE; private float vel;
    /** Riempie n campioni dalla posizione di uscita pos; il campione sorgente è base+pos*velocità. */
    public void read(Pcm p,long base,float v,long pos,float[] l,float[] r,int o,int n){
        if(pos!=next||v!=vel){ vel=v; k=Math.floorDiv(pos,(long)H); prev=Long.MIN_VALUE; java.util.Arrays.fill(al,0); java.util.Arrays.fill(ar,0); k--; frame(p,base); shift(); frame(p,base); av=(int)(pos-(k-1)*H); }
        next=pos+n;
        while(n>0){ if(av>=H){ shift(); frame(p,base); av-=H; } int m=Math.min(n,H-av); System.arraycopy(al,av,l,o,m); System.arraycopy(ar,av,r,o,m); av+=m; o+=m; n-=m; }
    }
    private void shift(){ System.arraycopy(al,H,al,0,N-H); System.arraycopy(ar,H,ar,0,N-H); for(int i=N-H;i<N;i++) al[i]=ar[i]=0; }
    private void frame(Pcm p,long base){
        long id=base+(long)(k*H*(double)vel); long s=id;
        if(prev!=Long.MIN_VALUE){ // cerca l'aggancio migliore con la continuazione naturale del pezzo precedente
            p.read(prev+H,tl,tr,0,H); p.read(id-S,bl,br,0,N+2*S); int best=S; double bv=-1e30;
            for(int d=0;d<=2*S;d+=8){ double c=corr(d,8); if(c>bv){ bv=c; best=d; } }
            int b0=best; bv=-1e30; for(int d=Math.max(0,b0-8);d<=Math.min(2*S,b0+8);d++){ double c=corr(d,3); if(c>bv){ bv=c; best=d; } }
            s=id-S+best; for(int i=0;i<N;i++){ al[i]+=bl[best+i]*w[i]; ar[i]+=br[best+i]*w[i]; }
        } else { p.read(s,tl,tr,0,N); for(int i=0;i<N;i++){ al[i]+=tl[i]*w[i]; ar[i]+=tr[i]*w[i]; } }
        prev=s; k++;
    }
    private double corr(int d,int st){ double c=0,e=1e-6; for(int i=0;i<H;i+=st){ double x=bl[d+i]+br[d+i]; c+=x*(tl[i]+tr[i]); e+=x*x; } return c/Math.sqrt(e); }
}
