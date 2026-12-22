package it.peppecut.model;

import org.json.*;
import java.util.*;

/** Regolazioni immagine di una clip: cursori (-100..100) e curve. */
public class Look {
    public static final int ESPOSIZIONE=0, CONTRASTO=1, LUCI=2, OMBRE=3, BIANCHI=4, NERI=5, TEMPERATURA=6, TINTA=7,
            SATURAZIONE=8, VIVIDEZZA=9, TEXTURE=10, CHIAREZZA=11, FOSCHIA=12, NITIDEZZA=13, RUMORE=14, RUMORE_COLORE=15, N=16;
    public static final String[] KEYS={"exp","con","hi","sh","wh","bl","temp","tint","sat","vib","tex","cla","deh","sha","nr","nrc"};
    public static final String[] NOMI={"Esposizione","Contrasto","Luci","Ombre","Bianchi","Neri","Temperatura","Tinta",
            "Saturazione","Vividezza","Texture","Chiarezza","Rimuovi foschia","Nitidezza","Rumore luminosità","Rumore colore"};

    public final float[] v=new float[N];
    /** Curve: 0=RGB, 1=rosso, 2=verde, 3=blu. Punti x,y in 0..1 ordinati per x. */
    @SuppressWarnings("unchecked")
    public final List<float[]>[] curve=new List[4];

    public Look(){ for(int i=0;i<4;i++) curve[i]=identita(); }
    public static List<float[]> identita(){ List<float[]> l=new ArrayList<>(); l.add(new float[]{0,0}); l.add(new float[]{1,1}); return l; }

    public static boolean solaPositiva(int i){ return i>=NITIDEZZA; }
    public boolean curvaNeutra(int c){ List<float[]> l=curve[c]; for(float[] p:l) if(Math.abs(p[0]-p[1])>0.002f) return false; return l.get(0)[0]<=0.002f && l.get(l.size()-1)[0]>=0.998f; }
    public boolean curveNeutre(){ for(int i=0;i<4;i++) if(!curvaNeutra(i)) return false; return true; }
    public boolean neutro(){ for(float f:v) if(f!=0) return false; return curveNeutre(); }

    public Look copy(){ return from(toJson()); }

    /** Miscela con il neutro: k=0 niente, k=1 tutto. */
    public Look scalato(float k){
        Look o=copy();
        for(int i=0;i<N;i++) o.v[i]=v[i]*k;
        for(int c=0;c<4;c++) for(float[] p:o.curve[c]) p[1]=p[0]+(p[1]-p[0])*k;
        return o;
    }

    public JSONObject toJson(){
        try{
            JSONObject o=new JSONObject();
            for(int i=0;i<N;i++) if(v[i]!=0) o.put(KEYS[i],(double)v[i]);
            for(int c=0;c<4;c++) if(!curvaNeutra(c)){ JSONArray a=new JSONArray(); for(float[] p:curve[c]){ a.put((double)p[0]); a.put((double)p[1]); } o.put("c"+c,a); }
            return o;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public static Look from(JSONObject o){
        Look l=new Look(); if(o==null) return l;
        for(int i=0;i<N;i++) l.v[i]=(float)o.optDouble(KEYS[i],0);
        for(int c=0;c<4;c++){ JSONArray a=o.optJSONArray("c"+c); if(a!=null&&a.length()>=4){ l.curve[c].clear(); for(int i=0;i+1<a.length();i+=2) l.curve[c].add(new float[]{(float)a.optDouble(i),(float)a.optDouble(i+1)}); } }
        return l;
    }

    /** Tabella a 256 valori di una curva, con interpolazione cubica monotona. */
    public static float[] tabella(List<float[]> pts){
        int n=pts.size(); float[] out=new float[256];
        float[] x=new float[n],y=new float[n]; for(int i=0;i<n;i++){ x[i]=pts.get(i)[0]; y[i]=pts.get(i)[1]; }
        float[] d=new float[Math.max(1,n-1)],m=new float[n];
        for(int i=0;i<n-1;i++) d[i]=(y[i+1]-y[i])/Math.max(1e-5f,x[i+1]-x[i]);
        m[0]=d[0]; m[n-1]=d[Math.max(0,n-2)];
        for(int i=1;i<n-1;i++) m[i]=d[i-1]*d[i]<=0?0:(d[i-1]+d[i])/2;
        for(int i=0;i<n-1;i++){ if(d[i]==0){ m[i]=0; m[i+1]=0; } else { float a=m[i]/d[i],b=m[i+1]/d[i],s=a*a+b*b; if(s>9){ float t=(float)(3/Math.sqrt(s)); m[i]=t*a*d[i]; m[i+1]=t*b*d[i]; } } }
        int k=0;
        for(int i=0;i<256;i++){
            float q=i/255f,r;
            if(q<=x[0]) r=y[0]; else if(q>=x[n-1]) r=y[n-1];
            else{ while(k<n-2&&q>x[k+1]) k++; float h=x[k+1]-x[k],t=(q-x[k])/h,t2=t*t,t3=t2*t;
                r=(2*t3-3*t2+1)*y[k]+(t3-2*t2+t)*h*m[k]+(-2*t3+3*t2)*y[k+1]+(t3-t2)*h*m[k+1]; }
            out[i]=Math.max(0,Math.min(1,r));
        }
        return out;
    }

    // ---- Preset ----
    public static final String[] PRESET={"Originale","Caldo","Freddo","Vivace","Cinema","Pellicola","Sbiadito","Tramonto","Notte live","Pastello","Bianco e nero","B/N contrastato"};
    public static Look preset(int i){
        Look l=new Look(); float[] v=l.v;
        switch(i){
            case 1: v[TEMPERATURA]=28; v[TINTA]=4; v[VIVIDEZZA]=18; v[LUCI]=-15; v[OMBRE]=12; break;
            case 2: v[TEMPERATURA]=-28; v[CONTRASTO]=10; v[SATURAZIONE]=-8; v[NERI]=-6; break;
            case 3: v[VIVIDEZZA]=40; v[SATURAZIONE]=10; v[CONTRASTO]=14; v[CHIAREZZA]=14; break;
            case 4: v[CONTRASTO]=16; v[SATURAZIONE]=-12; v[LUCI]=-20; l.curve[1]=pts(0,0,.25f,.21f,.75f,.79f,1,1); l.curve[3]=pts(0,.05f,.3f,.33f,.75f,.70f,1,.93f); break;
            case 5: v[CONTRASTO]=-4; v[SATURAZIONE]=-10; v[TEMPERATURA]=10; l.curve[0]=pts(0,.05f,.25f,.23f,.7f,.75f,1,.96f); break;
            case 6: v[SATURAZIONE]=-28; v[CONTRASTO]=-14; l.curve[0]=pts(0,.11f,.3f,.34f,.75f,.77f,1,.94f); break;
            case 7: v[TEMPERATURA]=42; v[TINTA]=12; v[VIVIDEZZA]=28; v[LUCI]=-25; v[OMBRE]=10; break;
            case 8: v[LUCI]=-40; v[OMBRE]=18; v[NERI]=-14; v[VIVIDEZZA]=18; v[CHIAREZZA]=16; v[RUMORE]=30; v[RUMORE_COLORE]=40; break;
            case 9: v[SATURAZIONE]=-16; v[OMBRE]=28; v[ESPOSIZIONE]=8; v[CONTRASTO]=-16; v[TINTA]=8; break;
            case 10: v[SATURAZIONE]=-100; break;
            case 11: v[SATURAZIONE]=-100; v[CONTRASTO]=36; v[CHIAREZZA]=24; v[NERI]=-14; break;
        }
        return l;
    }
    private static List<float[]> pts(float... a){ List<float[]> l=new ArrayList<>(); for(int i=0;i<a.length;i+=2) l.add(new float[]{a[i],a[i+1]}); return l; }

    /** Correzione automatica da campioni RGB (0xRRGGBB) di alcuni fotogrammi. */
    public static Look automatico(int[] px){
        Look l=new Look(); int n=px.length; if(n<100) return l;
        int[] h=new int[256]; double sr=0,sg=0,sb=0,sat=0; int ng=0;
        for(int p:px){
            int r=p>>16&255,g=p>>8&255,b=p&255; int y=(int)(.2126*r+.7152*g+.0722*b+.5); h[Math.min(255,y)]++;
            int mx=Math.max(r,Math.max(g,b)),mn=Math.min(r,Math.min(g,b)); sat+=mx==0?0:(mx-mn)/(double)mx;
            // solo zone medie e poco colorate: sono quelle che dovrebbero essere grigie
            if(y>40&&y<225&&(mx-mn)<mx*.38){ sr+=r; sg+=g; sb+=b; ng++; }
        }
        sat/=n;
        double p1=pct(h,n,.01),p50=pct(h,n,.5),p99=pct(h,n,.99);
        double med=Math.max(6,p50);
        double ev=Math.log(112/med)/Math.log(2)*1.1; ev=clamp(ev*.55,-1.1,1.3);
        if(p99>248&&ev>0) ev*=.45;                        // luci già al limite: si apre soprattutto con le ombre
        l.v[ESPOSIZIONE]=r(ev*50);
        double gain=Math.pow(2,ev/2.2); double q99=Math.min(255,p99*gain),q1=p1*gain;
        l.v[BIANCHI]=r(clamp((243-q99)*.55,-25,35));
        l.v[NERI]=r(clamp((8-q1)*.9,-35,12));
        l.v[LUCI]=r(p99>245?-28:-6);
        l.v[OMBRE]=r(clamp((70-p50)*.5+(p99>245?10:0),0,38));
        double range=q99-q1; l.v[CONTRASTO]=r(clamp((190-range)*.18,-5,20));
        if(ng>n*.08){
            sr/=ng; sg/=ng; sb/=ng; double m=(sr+sg+sb)/3;
            l.v[TEMPERATURA]=r(clamp((sb-sr)/m*150,-40,40));
            l.v[TINTA]=r(clamp((sg-(sr+sb)/2)/m*150,-30,30));
        }
        l.v[VIVIDEZZA]=r(clamp((.42-sat)*60,0,24));
        l.v[CHIAREZZA]=8; l.v[NITIDEZZA]=15;
        return l;
    }
    private static float r(double d){ return Math.round(d); }
    private static double clamp(double a,double lo,double hi){ return Math.max(lo,Math.min(hi,a)); }
    private static double pct(int[] h,int n,double q){ long t=(long)(n*q),c=0; for(int i=0;i<256;i++){ c+=h[i]; if(c>t) return i; } return 255; }
}
