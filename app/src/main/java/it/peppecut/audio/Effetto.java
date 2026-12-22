package it.peppecut.audio;

import it.peppecut.model.Fx;
import java.util.*;

/** Versione "in funzione" di un effetto della catena. */
public abstract class Effetto {
    public static final int FS=48000;
    abstract void set(Fx f); abstract void run(float[] l,float[] r,int n); abstract void reset(); int latenza(){ return 0; }

    static Effetto crea(int tipo){ return tipo==Fx.FRUSCIO?new Fruscio():tipo==Fx.EQ?new Eq():new Comp(); }

    static class Eq extends Effetto {
        Biquad[] q=new Biquad[0]; boolean[] on=new boolean[0];
        void set(Fx f){ int n=f.bande.size(); if(q.length!=n){ q=new Biquad[n]; for(int i=0;i<n;i++) q[i]=new Biquad(); on=new boolean[n]; }
            for(int i=0;i<n;i++){ Fx.Banda b=f.bande.get(i); on[i]=b.on; q[i].set(b.tipo,b.f,b.g,b.q,FS); } }
        void run(float[] l,float[] r,int n){ for(int i=0;i<q.length;i++) if(on[i]) q[i].run(l,r,0,n); }
        void reset(){ for(Biquad b:q) b.reset(); }
    }

    static class Comp extends Effetto {
        float th,ra,mk; double at,re,env;
        void set(Fx f){ th=f.soglia; ra=Math.max(1,f.rapporto); mk=f.guadagno; at=Math.exp(-1/(FS*Math.max(.1,f.attacco)/1000)); re=Math.exp(-1/(FS*Math.max(5,f.rilascio)/1000)); }
        void reset(){ env=0; }
        void run(float[] l,float[] r,int n){
            for(int i=0;i<n;i++){
                double p=Math.max(Math.abs(l[i]),Math.abs(r[i])),db=20*Math.log10(p+1e-7),o=db-th,k=6,gr;
                if(o<=-k/2) gr=0; else if(o>=k/2) gr=o*(1-1/ra); else { double z=o+k/2; gr=z*z/(2*k)*(1-1/ra); }
                env=gr>env?at*env+(1-at)*gr:re*env+(1-re)*gr;
                float g=(float)Math.pow(10,(mk-env)/20); l[i]*=g; r[i]*=g;
            }
        }
    }

    /** Riduzione del fruscio nel dominio delle frequenze, con profilo del rumore. */
    static class Fruscio extends Effetto {
        static final int N=2048,H=512;
        final Fft fft=new Fft(N); final float[] w=new float[N]; final float[] il=new float[N],ir=new float[N],ol=new float[N],or=new float[N],re=new float[N],im=new float[N];
        final float[] g=new float[N/2+1],g2=new float[N/2+1],noise=new float[N/2+1]; int p; float floor=.25f,over=2; boolean attivo;
        Fruscio(){ float[] h=Fft.hann(N); for(int i=0;i<N;i++) w[i]=(float)Math.sqrt(h[i]); reset(); }
        int latenza(){ return N; }
        void set(Fx f){
            floor=(float)Math.pow(10,-f.riduzione/20); over=1.2f+f.sensibilita/100f*5; attivo=f.profilo!=null&&f.profilo.length==Profilo.B;
            if(attivo) for(int k=0;k<=N/2;k++) noise[k]=(float)Math.pow(10,Profilo.interp(f.profilo,k*(double)FS/N)/10);
        }
        void reset(){ Arrays.fill(il,0); Arrays.fill(ir,0); Arrays.fill(ol,0); Arrays.fill(or,0); Arrays.fill(g,1); p=0; }
        void run(float[] l,float[] r,int n){
            for(int i=0;i<n;i++){
                int q=N-H+p; float a=l[i],b=r[i]; l[i]=ol[p]; r[i]=or[p]; il[q]=a; ir[q]=b;
                if(++p==H){ p=0; frame(); }
            }
        }
        void frame(){
            for(int i=0;i<N;i++){ re[i]=il[i]*w[i]; im[i]=ir[i]*w[i]; }
            fft.run(re,im,false);
            if(attivo){
                for(int k=0;k<=N/2;k++){
                    int j=(N-k)&(N-1); float pw=(re[k]*re[k]+im[k]*im[k]+re[j]*re[j]+im[j]*im[j])*.25f; // media dei due canali
                    float t=1-over*noise[k]/(pw+1e-12f); t=t<0?0:t; t=floor+(1-floor)*(float)Math.sqrt(t);
                    g[k]=t>g[k]?g[k]*.35f+t*.65f:g[k]*.78f+t*.22f;
                }
                for(int k=0;k<=N/2;k++){ float s=g[k]*2; int c=2; for(int d=1;d<=2;d++){ if(k-d>=0){ s+=g[k-d]; c++; } if(k+d<=N/2){ s+=g[k+d]; c++; } } g2[k]=s/c; }
                for(int k=0;k<=N/2;k++){ re[k]*=g2[k]; im[k]*=g2[k]; if(k>0&&k<N/2){ re[N-k]*=g2[k]; im[N-k]*=g2[k]; } }
            }
            fft.run(re,im,true);
            System.arraycopy(ol,H,ol,0,N-H); System.arraycopy(or,H,or,0,N-H); Arrays.fill(ol,N-H,N,0); Arrays.fill(or,N-H,N,0);
            for(int i=0;i<N;i++){ ol[i]+=re[i]*w[i]*.5f; or[i]+=im[i]*w[i]*.5f; }
            System.arraycopy(il,H,il,0,N-H); System.arraycopy(ir,H,ir,0,N-H);
        }
    }

    /** Profilo del rumore di fondo: 48 bande logaritmiche, potenza per bin (finestra radice di Hann, N=2048) in dB. */
    public static class Profilo {
        public static final int B=48; static final double F0=40,F1=20000;
        static double fc(int b){ return F0*Math.pow(F1/F0,b/(double)(B-1)); }
        static double interp(float[] p,double f){ if(f<=F0) return p[0]; if(f>=F1) return p[B-1]; double x=Math.log(f/F0)/Math.log(F1/F0)*(B-1); int i=Math.min(B-2,(int)x); double t=x-i; return p[i]*(1-t)+p[i+1]*t; }
        final List<float[]> righe=new ArrayList<>(); final Fft fft=new Fft(2048); final float[] w=Fft.hann(2048),re=new float[2048],im=new float[2048];
        public Profilo(){ for(int i=0;i<w.length;i++) w[i]=(float)Math.sqrt(w[i]); }
        public void add(float[] l,float[] r,int o){
            double e=0; for(int i=0;i<2048;i++){ e+=Math.abs(l[o+i])+Math.abs(r[o+i]); re[i]=l[o+i]*w[i]; im[i]=r[o+i]*w[i]; }
            if(e/4096<2e-5) return; // silenzio digitale: non è fruscio
            fft.run(re,im,false); float[] out=new float[B];
            for(int b=0;b<B;b++){ double lo=fc(b)/1.07,hi=fc(b)*1.07; int a=Math.max(1,(int)Math.round(lo*2048/FS)),z=Math.min(1023,Math.max(a,(int)Math.round(hi*2048/FS))); double s=0; for(int k=a;k<=z;k++){ int j=2048-k; s+=(re[k]*re[k]+im[k]*im[k]+re[j]*re[j]+im[j]*im[j])*.25; } out[b]=(float)(10*Math.log10(s/(z-a+1)+1e-12)); }
            righe.add(out);
        }
        public float[] calcola(){
            if(righe.size()<8) return null; float[] p=new float[B],c=new float[righe.size()];
            for(int b=0;b<B;b++){ for(int i=0;i<c.length;i++) c[i]=righe.get(i)[b]; Arrays.sort(c); p[b]=c[(int)(c.length*.10)]+(b<16?4:2); }
            return p;
        }
    }
}
