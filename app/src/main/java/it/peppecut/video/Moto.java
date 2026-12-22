package it.peppecut.video;

import java.io.*;
import java.util.*;

/** Movimento della camera misurato fotogramma per fotogramma, e correzione che lo rende fluido. Coordinate in frazioni della larghezza, y verso il basso. */
public class Moto {
    public static final int W=320;
    public final List<long[]> t=new ArrayList<>(); // tempi sorgente (us)
    public final List<float[]> d=new ArrayList<>(); // dx,dy,angolo rispetto al fotogramma prima
    public float rapporto=9/16f; // altezza/larghezza
    private float forza=-1; private long[] pt; private float[][] cor; private float zoom=1;

    // ---- Stima ----
    private byte[][] pyr; private int pw,ph;
    private static byte[] meta(byte[] a,int w,int h){ int W2=w/2,H2=h/2; byte[] o=new byte[W2*H2]; for(int y=0;y<H2;y++) for(int x=0;x<W2;x++){ int i=y*2*w+x*2; o[y*W2+x]=(byte)(((a[i]&255)+(a[i+1]&255)+(a[i+w]&255)+(a[i+w+1]&255)+2)>>2); } return o; }
    public void aggiungi(long us,byte[] g,int w,int h){
        byte[][] q={g,null,null,null}; int cw=w,ch=h; for(int i=1;i<4;i++){ q[i]=meta(q[i-1],cw,ch); cw/=2; ch/=2; }
        float[] m={0,0,0}; if(pyr!=null&&pw==w&&ph==h) m=stima(pyr,q,w,h);
        pyr=q; pw=w; ph=h; rapporto=h/(float)w; t.add(new long[]{us}); d.add(new float[]{m[0]/w,m[1]/w,m[2]}); forza=-1;
    }
    static float s(byte[] a,int w,float x,float y){ int i=(int)x,j=(int)y; float fx=x-i,fy=y-j; int p=j*w+i; return ((a[p]&255)*(1-fx)+(a[p+1]&255)*fx)*(1-fy)+((a[p+w]&255)*(1-fx)+(a[p+w+1]&255)*fx)*fy; }
    static float[] stima(byte[][] A,byte[][] B,int w,int h){
        List<float[]> m=new ArrayList<>(); int gx=14,gy=Math.max(6,gx*h/w); byte[] a=A[0];
        for(int j=0;j<gy;j++) for(int i=0;i<gx;i++){ // in ogni riquadro il punto più riconoscibile
            int x0=12+(w-24)*i/gx,x1=12+(w-24)*(i+1)/gx,y0=12+(h-24)*j/gy,y1=12+(h-24)*(j+1)/gy,bx=0,by=0; float bs=0;
            for(int y=y0;y<y1;y+=3) for(int x=x0;x<x1;x+=3){ float xx=0,yy=0,xy=0; for(int v=-2;v<=2;v++) for(int u=-2;u<=2;u++){ int p=(y+v)*w+x+u; float dx=(a[p+1]&255)-(a[p-1]&255),dy=(a[p+w]&255)-(a[p-w]&255); xx+=dx*dx; yy+=dy*dy; xy+=dx*dy; } float tr=(xx+yy)/2,e=tr-(float)Math.sqrt((xx-yy)*(xx-yy)/4+xy*xy); if(e>bs){ bs=e; bx=x; by=y; } }
            if(bs<900) continue; float[] f=lk(A,B,w,h,bx,by); if(f!=null) m.add(new float[]{bx-w/2f,by-h/2f,f[0],f[1]});
        }
        if(m.size()<8) return new float[3];
        Random r=new Random(7); int best=0; float[] bm=new float[3];
        for(int k=0;k<120;k++){ float[] p=m.get(r.nextInt(m.size())),q=m.get(r.nextInt(m.size())); float vx=q[0]-p[0],vy=q[1]-p[1]; if(vx*vx+vy*vy<900) continue; float ux=vx+q[2]-p[2],uy=vy+q[3]-p[3];
            float an=(float)Math.atan2(vx*uy-vy*ux,vx*ux+vy*uy); if(Math.abs(an)>.2f) continue; float c=(float)Math.cos(an),s=(float)Math.sin(an); float tx=(p[0]+p[2]+q[0]+q[2]-(c*(p[0]+q[0])-s*(p[1]+q[1])))/2,ty=(p[1]+p[3]+q[1]+q[3]-(s*(p[0]+q[0])+c*(p[1]+q[1])))/2;
            int n=0; for(float[] z:m) if(err(z,c,s,tx,ty)<1.5f) n++; if(n>best){ best=n; bm=new float[]{tx,ty,an}; } }
        if(best<6) return new float[3];
        float c=(float)Math.cos(bm[2]),s=(float)Math.sin(bm[2]); double mx=0,my=0,nx=0,ny=0; int n=0; List<float[]> in=new ArrayList<>();
        for(float[] z:m) if(err(z,c,s,bm[0],bm[1])<1.5f){ in.add(z); mx+=z[0]; my+=z[1]; nx+=z[0]+z[2]; ny+=z[1]+z[3]; n++; }
        mx/=n; my/=n; nx/=n; ny/=n; double sc=0,ss=0; for(float[] z:in){ double ax=z[0]-mx,ay=z[1]-my,bx=z[0]+z[2]-nx,by=z[1]+z[3]-ny; sc+=ax*bx+ay*by; ss+=ax*by-ay*bx; }
        double an=Math.atan2(ss,sc); float[] o={(float)(nx-(Math.cos(an)*mx-Math.sin(an)*my)),(float)(ny-(Math.sin(an)*mx+Math.cos(an)*my)),(float)an};
        for(int it=0;it<4;it++){ // rifinitura: i punti lontani dalla media contano sempre meno
            c=(float)Math.cos(o[2]); s=(float)Math.sin(o[2]); double sw=0; mx=my=nx=ny=0; double[] we=new double[in.size()]; int i=0;
            for(float[] z:in){ double e=err(z,c,s,o[0],o[1]),q=1/(1+e*e/.02); we[i++]=q; sw+=q; mx+=q*z[0]; my+=q*z[1]; nx+=q*(z[0]+z[2]); ny+=q*(z[1]+z[3]); }
            mx/=sw; my/=sw; nx/=sw; ny/=sw; sc=ss=0; i=0; for(float[] z:in){ double q=we[i++],ax=z[0]-mx,ay=z[1]-my,bx=z[0]+z[2]-nx,by=z[1]+z[3]-ny; sc+=q*(ax*bx+ay*by); ss+=q*(ax*by-ay*bx); }
            an=Math.atan2(ss,sc); o=new float[]{(float)(nx-(Math.cos(an)*mx-Math.sin(an)*my)),(float)(ny-(Math.sin(an)*mx+Math.cos(an)*my)),(float)an}; }
        return o;
    }
    private static float err(float[] z,float c,float s,float tx,float ty){ float ex=c*z[0]-s*z[1]+tx-z[0]-z[2],ey=s*z[0]+c*z[1]+ty-z[1]-z[3]; return (float)Math.sqrt(ex*ex+ey*ey); }
    private static float[] lk(byte[][] A,byte[][] B,int w,int h,float px,float py){
        float u=0,v=0; final int R=5; float res=0;
        for(int l=3;l>=0;l--){ int lw=w>>l,lh=h>>l; float x=px/(1<<l),y=py/(1<<l); u*=l==3?1:2; v*=l==3?1:2; if(x<R+2||y<R+2||x>lw-R-3||y>lh-R-3) continue;
            float xx=0,yy=0,xy=0; float[] I=new float[121],gx=new float[121],gy=new float[121]; int k=0;
            for(int j=-R;j<=R;j++) for(int i=-R;i<=R;i++,k++){ float X=x+i,Y=y+j; I[k]=s(A[l],lw,X,Y); gx[k]=(s(A[l],lw,X+1,Y)-s(A[l],lw,X-1,Y))/2; gy[k]=(s(A[l],lw,X,Y+1)-s(A[l],lw,X,Y-1))/2; xx+=gx[k]*gx[k]; yy+=gy[k]*gy[k]; xy+=gx[k]*gy[k]; }
            float det=xx*yy-xy*xy; if(det<1) continue;
            for(int it=0;it<8;it++){ float X=x+u,Y=y+v; if(X<R+1||Y<R+1||X>lw-R-2||Y>lh-R-2) return null; float bx=0,by=0; k=0; res=0; for(int j=-R;j<=R;j++) for(int i=-R;i<=R;i++,k++){ float e=I[k]-s(B[l],lw,X+i,Y+j); bx+=e*gx[k]; by+=e*gy[k]; res+=Math.abs(e); } float du=(yy*bx-xy*by)/det,dv=(xx*by-xy*bx)/det; u+=du; v+=dv; if(du*du+dv*dv<.0009f) break; } }
        return res/121>18?null:new float[]{u,v};
    }

    // ---- Correzione ----
    /** Calcola il percorso fluido. forza 0..100: più è alta, più la ripresa sembra ferma (e più si stringe l'inquadratura). */
    public synchronized void prepara(float f){
        if(f==forza) return; int n=t.size(); pt=new long[n]; cor=new float[n][3]; zoom=1; forza=f; if(n<3) return;
        float[][] p=new float[n][3]; for(int i=0;i<n;i++){ pt[i]=t.get(i)[0]; if(i>0) for(int k=0;k<3;k++) p[i][k]=p[i-1][k]+d.get(i)[k]; }
        double sig=.08+1.4*(f/100)*(f/100)+.4*f/100; sig*=1e6; 
        // retta pesata attorno a ogni istante: segue le panoramiche volute anche a inizio e fine
        for(int i=0;i<n;i++){ double w=0,wx=0,wxx=0; double[] y=new double[3],xy=new double[3];
            for(int dir=-1;dir<=1;dir+=2) for(int j=dir<0?i:i+1;j>=0&&j<n;j+=dir){ double z=(pt[j]-pt[i])/sig; if(z*z>9) break; double g=Math.exp(-z*z/2); w+=g; wx+=g*z; wxx+=g*z*z; for(int k=0;k<3;k++){ y[k]+=g*p[j][k]; xy[k]+=g*z*p[j][k]; } }
            double det=w*wxx-wx*wx; for(int k=0;k<3;k++) cor[i][k]=(float)((det>1e-9?(wxx*y[k]-wx*xy[k])/det:y[k]/w)-p[i][k]); }
        float max=1.08f+.22f*f/100, need=1;
        for(float[] c:cor) need=Math.max(need,serve(c)); zoom=Math.min(max,need);
        for(float[] c:cor){ float a=serve(c); if(a>zoom){ float lo=0,hi=1; for(int i=0;i<12;i++){ float m=(lo+hi)/2; if(serve(new float[]{c[0]*m,c[1]*m,c[2]*m})>zoom) hi=m; else lo=m; } c[0]*=lo; c[1]*=lo; c[2]*=lo; } }
    }
    private float serve(float[] c){ float a=Math.abs(c[2]),co=(float)Math.cos(a),si=(float)Math.sin(a); float rx=co+si*rapporto,ry=co+si/rapporto; float tx=2*Math.abs(c[0]),ty=2*Math.abs(c[1])/rapporto; return Math.max(rx/(Math.max(.2f,1-tx)),ry/(Math.max(.2f,1-ty))); }
    /** dx, dy (frazioni di larghezza), angolo, zoom per il tempo sorgente dato. */
    public synchronized float[] correzione(long us){
        if(pt==null||pt.length<3) return new float[]{0,0,0,1}; int i=Arrays.binarySearch(pt,us); if(i<0) i=-i-2; i=Math.max(0,Math.min(pt.length-1,i));
        return new float[]{cor[i][0],cor[i][1],cor[i][2],zoom};
    }
    public void salva(File f) throws IOException { File q=new File(f.getPath()+".tmp"); try(DataOutputStream o=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(q)))){ o.writeInt(1); o.writeFloat(rapporto); o.writeInt(t.size()); for(int i=0;i<t.size();i++){ o.writeLong(t.get(i)[0]); for(float x:d.get(i)) o.writeFloat(x); } } if(!q.renameTo(f)) throw new IOException("rename"); }
    public static Moto carica(File f) throws IOException { Moto m=new Moto(); try(DataInputStream i=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){ i.readInt(); m.rapporto=i.readFloat(); int n=i.readInt(); for(int k=0;k<n;k++){ m.t.add(new long[]{i.readLong()}); m.d.add(new float[]{i.readFloat(),i.readFloat(),i.readFloat()}); } } return m; }
}
