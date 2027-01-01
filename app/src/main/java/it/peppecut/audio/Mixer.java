package it.peppecut.audio;

import it.peppecut.model.*;
import java.util.*;

/** Mescola le 5 tracce: volume, dissolvenze, velocità, catena effetti. Uguale in anteprima e in esportazione. */
public class Mixer {
    public interface Fonte { Pcm pcm(String uri); }
    public static final int FS=48000;
    private final Fonte fonte; private Project p; private final Rt[] rt=new Rt[Project.NT];
    private float[] tl=new float[0],tr=tl,cl=tl,cr=tl;
    /** Presa per lo spettro in tempo reale: traccia ascoltata, prima e dopo la catena. */
    public volatile int presa=-1; public final Anello pre=new Anello(),post=new Anello();
    /** Tracce in ascolto singolo, un bit per traccia; 0 = tutte. */ public volatile int solo=0;
    /** Picchi per il mixer: una voce per traccia più il generale. Chi legge azzera. */ public final float[] livelli=new float[Project.NT+1];

    public static class Anello { final float[] b=new float[8192]; volatile int p; void add(float[] l,float[] r,int n){ int q=p; for(int i=0;i<n;i++){ b[q&8191]=(l[i]+r[i])*.5f; q++; } p=q; }
        public void leggi(float[] o){ int q=p-o.length; for(int i=0;i<o.length;i++) o[i]=b[(q+i)&8191]; } }

    private static class Rt { final List<Effetto> fx=new ArrayList<>(); String firma=""; long next=Long.MIN_VALUE; int lat; final Map<String,Stretch> st=new HashMap<>(); }

    public Mixer(Fonte f){ fonte=f; for(int i=0;i<rt.length;i++) rt[i]=new Rt(); }

    public void setProject(Project q){
        p=q;
        for(int k=0;k<rt.length;k++){
            StringBuilder s=new StringBuilder(); List<Fx> on=new ArrayList<>(); for(Fx f:q.tracce[k].catena) if(f.on){ on.add(f); s.append(f.id).append(f.tipo).append(';'); }
            Rt r=rt[k];
            if(!s.toString().equals(r.firma)){ r.firma=s.toString(); r.fx.clear(); r.lat=0; for(Fx f:on){ Effetto e=Effetto.crea(f.tipo); r.fx.add(e); r.lat+=e.latenza(); } r.next=Long.MIN_VALUE; }
            for(int i=0;i<on.size();i++) r.fx.get(i).set(on.get(i));
            Set<String> ids=new HashSet<>(); for(Clip c:q.tracce[k].clip) ids.add(c.id); r.st.keySet().retainAll(ids);
        }
    }

    /** Fa arrivare in anticipo l'audio che servirà da pos in poi. Vero se c'è già tutto. */
    public boolean scalda(long pos,long n){ if(p==null) return true; boolean ok=true; for(Traccia t:p.tracce) for(Clip c:t.clip){ if(c.tipo==Clip.IMMAGINE||c.muto||!c.haAudio) continue; long a=c.start*FS/1_000_000,b=c.fine()*FS/1_000_000; if(b<=pos||a>=pos+n) continue; Pcm m=fonte.pcm(c.uri); if(m!=null) ok&=m.scalda(c.in*FS/1_000_000+(long)(Math.max(0,pos-a)*c.velocita),(long)(Math.min(n,b-pos)*c.velocita)); } return ok; }
    /** Traccia k senza catena effetti. */
    public void grezza(int k,long pos,float[] l,float[] r,int n){
        Arrays.fill(l,0,n,0); Arrays.fill(r,0,n,0); if(cl.length<n){ cl=new float[n]; cr=new float[n]; }
        List<Clip> cs=p.tracce[k].clip;
        for(int i=0;i<cs.size();i++){
            Clip c=cs.get(i); if(c.tipo==Clip.IMMAGINE||c.muto||!c.haAudio) continue;
            long a=c.start*FS/1_000_000,b=c.fine()*FS/1_000_000; if(b<=pos||a>=pos+n) continue;
            Pcm m=fonte.pcm(c.uri); if(m==null) continue;
            int o=(int)Math.max(0,a-pos),e=(int)Math.min(n,b-pos); if(e<=o) continue; long rel=pos+o-a,base=c.in*FS/1_000_000; int q=e-o;
            if(Math.abs(c.velocita-1)<1e-3) m.read(base+rel,cl,cr,0,q);
            else { Stretch s=rt[k].st.get(c.id); if(s==null) rt[k].st.put(c.id,s=new Stretch()); s.read(m,base,c.velocita,rel,cl,cr,0,q); }
            long len=b-a; long fi=Math.max(c.aIn,p.incrocio(k,i))*FS/1_000_000,fo=Math.max(c.aOut,i+1<cs.size()?p.incrocio(k,i+1):0)*FS/1_000_000;
            for(int j=0;j<q;j++){ long t=rel+j; float g=c.volume; if(t<fi) g*=curva(t/(float)fi); if(len-t<fo) g*=curva((len-t)/(float)fo); 
                if(t<96) g*=t/96f; if(len-t<96) g*=(len-t)/96f; // evita i "clic" sui tagli
                l[o+j]+=cl[j]*g; r[o+j]+=cr[j]*g; }
        }
    }
    private static float curva(float x){ return (float)Math.sin(x*Math.PI/2); }

    private void traccia(int k,long pos,float[] l,float[] r,int n){
        Rt t=rt[k]; if(t.fx.isEmpty()){ grezza(k,pos,l,r,n); if(presa==k){ pre.add(l,r,n); post.add(l,r,n); } return; }
        if(t.next!=pos){ // riparte: si riempie la memoria degli effetti
            for(Effetto e:t.fx) e.reset(); long q=pos-9600,end=pos+t.lat; float[] a=new float[1024],b=new float[1024];
            while(q<end){ int m=(int)Math.min(1024,end-q); grezza(k,q,a,b,m); for(Effetto e:t.fx) e.run(a,b,m); q+=m; } }
        grezza(k,pos+t.lat,l,r,n); if(presa==k) pre.add(l,r,n); for(Effetto e:t.fx) e.run(l,r,n); if(presa==k) post.add(l,r,n); t.next=pos+n;
    }

    /** Somma finale nella posizione pos (campioni a 48 kHz). */
    public void render(long pos,float[] l,float[] r,int n){
        Arrays.fill(l,0,n,0); Arrays.fill(r,0,n,0); if(p==null) return; if(tl.length<n){ tl=new float[n]; tr=new float[n]; }
        int s=solo;
        for(int k=0;k<Project.NT;k++){ Traccia t=p.tracce[k]; if(t.clip.isEmpty()||(s!=0?(s>>k&1)==0:t.muta)) continue; traccia(k,pos,tl,tr,n); float g=t.volume,m=0; for(int i=0;i<n;i++){ float x=tl[i]*g,y=tr[i]*g; l[i]+=x; r[i]+=y; m=Math.max(m,Math.max(Math.abs(x),Math.abs(y))); } livelli[k]=Math.max(livelli[k],m); }
        float vm=p.volume,mm=0;
        long d=p.durata()*FS/1_000_000,fi=p.aIn*FS/1_000_000,fo=p.aOut*FS/1_000_000;
        for(int i=0;i<n;i++){ long t=pos+i; float g=t>=d?0:1; if(t<fi) g*=t/(float)fi; if(d-t<fo&&t<d) g*=(d-t)/(float)fo; l[i]*=g*vm; r[i]*=g*vm; mm=Math.max(mm,Math.max(Math.abs(l[i]),Math.abs(r[i]))); l[i]=lim(l[i]); r[i]=lim(r[i]); }
        livelli[Project.NT]=Math.max(livelli[Project.NT],mm);
    }
    /** Protezione morbida: lineare fino a -1.9 dB, poi arrotonda senza superare 0 dB. */
    static float lim(float x){ float a=Math.abs(x); if(a<=.8f) return x; float y=.8f+.19f*(float)Math.tanh((a-.8f)/.19f); return x<0?-y:y; }
}
