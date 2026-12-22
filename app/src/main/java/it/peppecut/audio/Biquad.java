package it.peppecut.audio;

import it.peppecut.model.Fx;

/** Filtro del secondo ordine stereo (formule RBJ). */
public class Biquad {
    double b0=1,b1,b2,a1,a2, xl1,xl2,yl1,yl2,xr1,xr2,yr1,yr2;
    public void set(int tipo,double f,double g,double q,double fs){
        f=Math.max(10,Math.min(fs*.49,f)); q=Math.max(.1,q);
        double w=2*Math.PI*f/fs,c=Math.cos(w),s=Math.sin(w),al=s/(2*q),A=Math.pow(10,g/40),a0;
        switch(tipo){
            case Fx.LOWSHELF: { double k=2*Math.sqrt(A)*al; b0=A*((A+1)-(A-1)*c+k); b1=2*A*((A-1)-(A+1)*c); b2=A*((A+1)-(A-1)*c-k); a0=(A+1)+(A-1)*c+k; a1=-2*((A-1)+(A+1)*c); a2=(A+1)+(A-1)*c-k; break; }
            case Fx.HIGHSHELF: { double k=2*Math.sqrt(A)*al; b0=A*((A+1)+(A-1)*c+k); b1=-2*A*((A-1)+(A+1)*c); b2=A*((A+1)+(A-1)*c-k); a0=(A+1)-(A-1)*c+k; a1=2*((A-1)-(A+1)*c); a2=(A+1)-(A-1)*c-k; break; }
            case Fx.TAGLIABASSI: b0=(1+c)/2; b1=-(1+c); b2=(1+c)/2; a0=1+al; a1=-2*c; a2=1-al; break;
            case Fx.TAGLIAALTI: b0=(1-c)/2; b1=1-c; b2=(1-c)/2; a0=1+al; a1=-2*c; a2=1-al; break;
            default: b0=1+al*A; b1=-2*c; b2=1-al*A; a0=1+al/A; a1=-2*c; a2=1-al/A;
        }
        b0/=a0; b1/=a0; b2/=a0; a1/=a0; a2/=a0;
    }
    public void reset(){ xl1=xl2=yl1=yl2=xr1=xr2=yr1=yr2=0; }
    public void run(float[] l,float[] r,int o,int n){
        for(int i=o;i<o+n;i++){
            double x=l[i],y=b0*x+b1*xl1+b2*xl2-a1*yl1-a2*yl2; xl2=xl1; xl1=x; yl2=yl1; yl1=y+1e-20; l[i]=(float)y;
            x=r[i]; y=b0*x+b1*xr1+b2*xr2-a1*yr1-a2*yr2; xr2=xr1; xr1=x; yr2=yr1; yr1=y+1e-20; r[i]=(float)y;
        }
    }
    /** Risposta in dB alla frequenza f. */
    public double db(double f,double fs){
        double w=2*Math.PI*f/fs,c1=Math.cos(w),s1=Math.sin(w),c2=Math.cos(2*w),s2=Math.sin(2*w);
        double nr=b0+b1*c1+b2*c2,ni=-(b1*s1+b2*s2),dr=1+a1*c1+a2*c2,di=-(a1*s1+a2*s2);
        return 10*Math.log10((nr*nr+ni*ni)/(dr*dr+di*di)+1e-12);
    }
    public static double rispostaDb(java.util.List<Fx.Banda> bande,double f,double fs){ double t=0; Biquad q=new Biquad(); for(Fx.Banda b:bande) if(b.on){ q.set(b.tipo,b.f,b.g,b.q,fs); t+=q.db(f,fs); } return t; }
}
