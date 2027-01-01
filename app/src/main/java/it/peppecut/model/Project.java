package it.peppecut.model;

import org.json.*;
import java.util.*;

/** Progetto completo. Tracce 0-2 video/audio, 3-4 solo audio. La traccia 0 è continua (le clip stanno in fila). */
public class Project {
    public static final int NV=3, NT=7;
    public static final String[] NOMI_TRACCE={"Video 1","Video 2","Video 3","Audio 1","Audio 2","Audio 3","Audio 4"};
    public static final int[][] FORMATI={{16,9},{4,3},{9,16},{4,5},{1,1}};
    public static final String[] NOMI_FORMATI={"Orizzontale 16:9: YouTube, Instagram, Facebook","Orizzontale 4:3: classico","Verticale 9:16: Reel, Storie, TikTok, Shorts","Verticale 4:5: post Instagram","Quadrato 1:1: post"};
    private static final Random RND=new Random();
    public static synchronized String nuovoId(){ return Long.toString(System.currentTimeMillis()&0xffffffffL,36)+Integer.toString(RND.nextInt(1<<24),36); }

    public static class Filigrana { public String uri=""; public float x=.40f,y=-.40f,dim=16,opacita=.7f; public boolean on=true; /** 0 automatica, 1 segue ogni dissolvenza, 2 sempre visibile */ public int modo=0; }
    /** Cosa si vede dove il video principale non copre il quadro: 0 nero, 1 copia sfocata. */ public int sfondo; /** Ha scelto di tenere le strisce nere: non chiederglielo più. */ public boolean bandeOk; /** Si apre solo col PIN. */ public boolean riservato;
    /** Volume generale del mixer. */ public float volume=1;
    /** Copertina: clip e istante sorgente da mostrare solo nel primo fotogramma. */ public String copClip=""; public long copUs;

    public String id=nuovoId(), nome="Progetto"; public long modificato=System.currentTimeMillis();
    public int aw=16, ah=9;
    public final Traccia[] tracce=new Traccia[NT];
    public final List<Titolo> titoli=new ArrayList<>();
    public Filigrana filigrana=new Filigrana();
    public long vIn,vOut,aIn,aOut; // dissolvenze generali

    public Project(){ for(int i=0;i<NT;i++) tracce[i]=new Traccia(); }

    public long durata(){
        long v=0,a=0; for(int i=0;i<NT;i++) for(Clip c:tracce[i].clip) if(i<NV) v=Math.max(v,c.fine()); else a=Math.max(a,c.fine());
        return v>0?v:a;
    }

    /** Rimette in fila la traccia principale ed evita sovrapposizioni sulle altre. */
    public void sistema(){
        List<Clip> l=tracce[0].clip; long t=0;
        for(int i=0;i<l.size();i++){
            Clip c=l.get(i);
            if(i==0){ c.start=0; }
            else { long td=transEffettiva(0,i); c.start=t-td; }
            t=c.fine();
        }
        for(int k=1;k<NT;k++){
            List<Clip> m=tracce[k].clip; Collections.sort(m,(a,b)->Long.compare(a.start,b.start)); long e=0;
            Clip pr=null; for(int i=0;i<m.size();i++){ Clip c=m.get(i); if(k<NV&&c.trans!=0){ if(pr!=null&&pr.id.equals(c.transCon)){ c.start=e-transEffettiva(k,i); pr=c; e=c.fine(); continue; } c.trans=0; c.transCon=""; } if(pr!=null&&c.start<e){ long mx=k>=NV?Math.min(pr.durata(),c.durata())/2:0; if(e-c.start>mx) c.start=e-mx; } pr=c; e=c.fine(); }
        }
        // audio legato al video con il lucchetto: lo segue mantenendo la distanza
        for(int k=NV;k<NT;k++) for(Clip a:tracce[k].clip) if(a.legato&&!a.gruppo.isEmpty()){ Clip v=video(a.gruppo); if(v!=null) a.start=Math.max(0,v.start+a.scarto); }
    }
    /** Durata reale della transizione d'ingresso della clip i (tracce video), al massimo metà delle due clip. */
    public long transEffettiva(int traccia,int i){
        if(traccia>=NV||i<=0) return 0; List<Clip> l=tracce[traccia].clip; Clip c=l.get(i); if(c.trans==0||traccia>0&&!l.get(i-1).id.equals(c.transCon)) return 0;
        return Math.max(0,Math.min(c.transDur,Math.min(c.durata(),l.get(i-1).durata())/2-1));
    }
    /** Vero se tra la clip i e quella prima può stare una transizione: su V1 sempre, sulle altre righe quando sono vicine. */
    public boolean giunto(int k,int i){ if(k<0||k>=NV||i<=0||i>=tracce[k].clip.size()) return false; List<Clip> l=tracce[k].clip; return k==0||l.get(i).trans!=0||l.get(i).start-l.get(i-1).fine()<=500_000; }
    public boolean haGiunti(){ for(int k=0;k<NV;k++) for(int i=1;i<tracce[k].clip.size();i++) if(giunto(k,i)) return true; return false; }
    /** Mette o cambia la transizione tra la clip i e quella prima. Audio e video si incrociano insieme. */
    public Clip raccorda(int k,int i,int tipo){ if(!giunto(k,i)) return null; List<Clip> l=tracce[k].clip; Clip c=l.get(i); if(c.trans==0||c.transDur<200_000) c.transDur=1_000_000; c.trans=tipo; c.transCon=k>0?l.get(i-1).id:""; sistema(); return c; }
    public void togliRaccordo(Clip c){ c.trans=0; c.transCon=""; sistema(); }
    /** Durata massima possibile: tre secondi oppure metà della clip più corta. */
    public long transMassima(Clip c){ int k=tracciaDi(c); if(k<0||k>=NV) return 0; List<Clip> l=tracce[k].clip; int i=l.indexOf(c); return i<=0?0:Math.min(3_000_000,Math.min(c.durata(),l.get(i-1).durata())/2-1); }
    /** Vuoto prima della clip, sulle righe dove può esserci. */
    public long vuotoPrima(Clip c){ int k=tracciaDi(c); if(k<1) return 0; List<Clip> l=tracce[k].clip; int i=l.indexOf(c); return i<=0?0:Math.max(0,c.start-l.get(i-1).fine()); }
    public void chiudiVuoto(Clip c){ c.start-=vuotoPrima(c); sistema(); }
    /** Sovrapposizione audio con la clip prima: transizione sulla traccia 1, incrocio sulle tracce audio. */
    public long incrocio(int k,int i){ if(i<=0) return 0; if(k<NV) return transEffettiva(k,i); List<Clip> l=tracce[k].clip; Clip a=l.get(i-1),b=l.get(i); return Math.max(0,Math.min(a.fine()-b.start,Math.min(a.durata(),b.durata()))); }
    public Clip video(String g){ if(!g.isEmpty()) for(int k=0;k<NV;k++) for(Clip c:tracce[k].clip) if(g.equals(c.gruppo)) return c; return null; }
    public List<Clip> audioDi(Clip v){ List<Clip> l=new ArrayList<>(); if(!v.gruppo.isEmpty()) for(int k=NV;k<NT;k++) for(Clip c:tracce[k].clip) if(v.gruppo.equals(c.gruppo)) l.add(c); return l; }
    public int audioLibera(Clip c){ for(int k=NV;k<NT;k++){ boolean ok=true; for(Clip x:tracce[k].clip) if(c.start<x.fine()&&c.fine()>x.start) ok=false; if(ok) return k; } return NT-1; }
    /** Apre il lucchetto: l'audio del video diventa un blocco a parte. */
    public Clip sgancia(Clip v){ if(v.gruppo.isEmpty()){ v.gruppo=nuovoId(); Clip a=v.copia(); a.id=nuovoId(); a.tipo=Clip.AUDIO; a.trans=0; a.legato=false; a.muto=false; a.vIn=a.vOut=0; tracce[audioLibera(a)].clip.add(a); v.muto=true; v.legato=false; sistema(); return a; } v.legato=false; for(Clip a:audioDi(v)) a.legato=false; return null; }
    /** Chiude il lucchetto tenendo l'audio dov'è: da qui in poi si muovono insieme. */
    public void lega(Clip v){ v.legato=true; for(Clip a:audioDi(v)){ a.legato=true; a.scarto=a.start-v.start; } }
    /** Chiude il lucchetto rimettendo l'audio dentro il video, allineato. */
    public void riallinea(Clip v){ List<Clip> l=audioDi(v); if(!l.isEmpty()){ v.volume=l.get(0).volume; v.aIn=l.get(0).aIn; v.aOut=l.get(l.size()-1).aOut; } for(int k=NV;k<NT;k++) tracce[k].clip.removeAll(l); v.gruppo=""; v.legato=false; v.muto=false; sistema(); }
    /** Dopo aver accorciato col dito un video legato al suo audio: l'audio resta in sincrono e si accorcia con lui. */
    public void dopoTaglio(Clip v,long oIn,long oOut){ if(!v.legato||tracciaDi(v)>=NV) return; long di=(long)((v.in-oIn)/(double)v.velocita),dv=v.durata(),dp=(long)((oOut-v.in)/(double)v.velocita);
        for(Clip a:audioDi(v)){ boolean finiva=Math.abs(a.scarto+a.durata()-(long)((oOut-oIn)/(double)v.velocita))<80_000; boolean dentro=a.scarto>=-1000; a.scarto-=di; if(dentro&&a.scarto<0){ long x=Math.min(-a.scarto,a.durata()-100_000); if(x>0){ a.in+=(long)(x*(double)a.velocita); a.scarto+=x; } } else if(di<0&&Math.abs(a.scarto+di)<1000){ long x=Math.min(a.scarto,(long)(a.in/(double)a.velocita)); a.in-=(long)(x*(double)a.velocita); a.scarto-=x; }
            if(finiva){ long f=dv-a.scarto; if(f>100_000) a.out=Math.min(a.durSorgente,a.in+(long)(f*(double)a.velocita)); } } }
    public void setVelocita(Clip c,float v){ float k=c.velocita/v; c.velocita=v; if(c.legato&&tracciaDi(c)<NV) for(Clip a:audioDi(c)){ a.velocita=v; a.scarto=(long)(a.scarto*(double)k); } }
    public void elimina(Clip c){ int k=tracciaDi(c); if(k<0) return; if(k<NV&&c.legato) for(Clip a:audioDi(c)) tracce[tracciaDi(a)].clip.remove(a); else if(k<NV) for(Clip a:audioDi(c)){ a.gruppo=""; a.legato=false; } tracce[k].clip.remove(c); }
    /** Istante del montaggio scelto come copertina, oppure -1. */
    public long copertina(){ Clip c=trova(copClip); if(c==null) return -1; long t=c.start+(long)((copUs-c.in)/(double)c.velocita); return t>=c.start&&t<c.fine()&&t<durata()?t:-1; }
    public void setCopertina(long t){ copClip=""; for(int k=0;k<NV;k++) for(Clip c:tracce[k].clip) if(t>=c.start&&t<c.fine()){ copClip=c.id; copUs=c.sorgente(t); return; } }

    /** Visibilità della filigrana all'istante t, da 0 a 1, secondo la modalità scelta. */
    public float alfaFiligrana(long t){
        if(filigrana.modo==2) return 1; float f=1; long d=durata(); if(vIn>0) f=Math.min(f,t/(float)vIn); if(vOut>0) f=Math.min(f,(d-t)/(float)vOut);
        List<Clip> l=tracce[0].clip; if(l.isEmpty()) return lim(f); Clip a=l.get(0),z=l.get(l.size()-1);
        if(a.nChiave.equals(a.chiaveNero())&&a.nIn1>a.nIn0){ long s=a.sorgente(t); if(t<a.fine()) f=Math.min(f,(s-a.nIn0)/(float)(a.nIn1-a.nIn0)); }
        if(z.nChiave.equals(z.chiaveNero())&&z.nOut1>z.nOut0&&t>=z.start) f=Math.min(f,(z.nOut1-z.sorgente(t))/(float)(z.nOut1-z.nOut0));
        for(int i=0;i<l.size();i++){ Clip c=l.get(i); if(t<c.start||t>=c.fine()) continue; boolean tutte=filigrana.modo==1; if(c.vIn>0&&(tutte||i==0)) f=Math.min(f,(t-c.start)/(float)c.vIn); if(c.vOut>0&&(tutte||i==l.size()-1)) f=Math.min(f,(c.fine()-t)/(float)c.vOut);
            if(tutte&&c.trans==Clip.T_NERO){ long td=transEffettiva(0,i); if(td>0&&t<c.start+td) f=Math.min(f,Math.abs((t-c.start)/(float)td*2-1)); } }
        return lim(f); }
    private static float lim(float x){ return Math.max(0,Math.min(1,x)); }
    /** Vero se il video principale ha proporzioni diverse dal formato, quindi avanzano bande oppure si tagliano i bordi. */
    public boolean proporzioniDiverse(){ for(Clip c:tracce[0].clip){ boolean g=(c.rotSorgente+c.rot)%180!=0; float w=c.w*(1-c.cl-c.cr),h=c.h*(1-c.ct-c.cb),r=g?h/w:w/h; if(Math.abs(r*ah/aw-1)>.003f) return true; } return false; }
    /** Strisce nere che resterebbero attorno a una clip di V1. */
    public static class Bande { public Clip clip; public int quante; /** Vero se sono sopra e sotto, falso se ai lati. */ public boolean sopra; /** Parte dello schermo occupata da ogni striscia, e parte di video persa per lato riempiendo. */ public float parte,taglio;
        public boolean grandi(){ return taglio>.05f; } }
    /** La striscia più grande, contando solo le clip lasciate come sono: chi ha spostato o ridimensionato l'ha fatto apposta. */
    public Bande bande(){ Bande b=null; int n=0; if(sfondo==0) for(Clip c:tracce[0].clip){ Bande x=bande(c); if(x==null) continue; n++; if(b==null||x.taglio>b.taglio) b=x; } if(b!=null) b.quante=n; return b; }
    public Bande bande(Clip c){ if(c.tipo==Clip.AUDIO||c.riempi||c.scala!=1||c.x!=0||c.y!=0||c.angolo!=0) return null; boolean g=(c.rotSorgente+c.rot)%180!=0; float w=c.w*(1-c.cl-c.cr),h=c.h*(1-c.ct-c.cb),q=(g?h/w:w/h)*ah/aw; if(!(q>0)||Math.abs(q-1)<=.003f) return null; Bande b=new Bande(); b.clip=c; b.quante=1; b.sopra=q>1; b.parte=b.taglio=(1-(q>1?1/q:q))/2; return b; }
    public void togliBande(){ for(Clip c:tracce[0].clip) if(c.scala==1&&c.x==0&&c.y==0&&c.angolo==0) c.riempi=true; }
    /** Per esempio: «è un po' più largo del 16:9». */
    public String confronto(Bande b){ return "è "+(b.grandi()?"molto":"un po'")+" più "+(b.sopra?"largo":"stretto")+(aw==1&&ah==1?" dell'1:1":" del "+aw+":"+ah); }
    /** 0 bande nere, 1 riempi, 2 sfondo sfocato. */
    public int riempimento(){ boolean t=!tracce[0].clip.isEmpty(); for(Clip c:tracce[0].clip) if(!c.riempi) t=false; return t?1:sfondo==1?2:0; }
    public void setRiempimento(int i){ for(Clip c:tracce[0].clip) c.riempi=i==1; sfondo=i==2?1:0; }
    public static String nomeFormato(int w,int h){ return (w>h?"Orizzontale ":w<h?"Verticale ":"Quadrato ")+w+":"+h; }
    public int tracciaDi(Clip c){ for(int i=0;i<NT;i++) for(Clip k:tracce[i].clip) if(k.id.equals(c.id)) return i; return -1; }
    public Clip trova(String id){ if(id!=null) for(Traccia t:tracce) for(Clip c:t.clip) if(c.id.equals(id)) return c; return null; }
    public Titolo trovaTitolo(String id){ if(id!=null) for(Titolo t:titoli) if(t.id.equals(id)) return t; return null; }

    /** Taglia la clip al tempo t. Ritorna la seconda parte oppure null. */
    public Clip taglia(Clip c,long t){
        int k=tracciaDi(c); if(k<0||t<=c.start+50_000||t>=c.fine()-50_000) return null;
        Clip b=c.duplica(); long s=c.tipo==Clip.IMMAGINE?c.in+(t-c.start):c.sorgente(t);
        boolean leg=k<NV&&c.legato; List<Clip> au=leg?audioDi(c):Collections.emptyList(); if(k<NV&&!c.gruppo.isEmpty()){ b.gruppo=nuovoId(); b.legato=leg; }
        for(Clip x:au){ int kx=tracciaDi(x); if(x.start>=t-50_000){ x.gruppo=b.gruppo; x.scarto=x.start-t; } else if(x.fine()>t+50_000){ Clip y=x.duplica(); y.in=x.sorgente(t); y.start=t; y.aIn=0; x.out=y.in; x.aOut=0; y.gruppo=b.gruppo; y.scarto=0; List<Clip> lx=tracce[kx].clip; lx.add(lx.indexOf(x)+1,y); } }
        if(k>=NV&&c.legato) b.scarto=c.scarto+(t-c.start);
        for(Clip x:tracce[k].clip) if(x.trans!=0&&c.id.equals(x.transCon)) x.transCon=b.id;
        b.in=s; b.start=t; b.trans=0; b.transCon=""; b.vIn=0; b.aIn=0; c.out=s; c.vOut=0; c.aOut=0;
        List<Clip> l=tracce[k].clip; l.add(l.indexOf(c)+1,b); sistema(); return b;
    }

    public JSONObject toJson(){
        try{
            JSONObject o=new JSONObject().put("v",1).put("id",id).put("nome",nome).put("mod",modificato).put("aw",aw).put("ah",ah).put("vi",vIn).put("vo",vOut).put("ai",aIn).put("ao",aOut);
            JSONArray ts=new JSONArray();
            for(Traccia t:tracce){ JSONArray cs=new JSONArray(),fs=new JSONArray(); for(Clip c:t.clip) cs.put(c.toJson()); for(Fx f:t.catena) fs.put(f.toJson());
                ts.put(new JSONObject().put("clip",cs).put("fx",fs).put("vol",(double)t.volume).put("muta",t.muta)); }
            o.put("tracce",ts); JSONArray tt=new JSONArray(); for(Titolo t:titoli) tt.put(t.toJson()); o.put("titoli",tt);
            o.put("fil",new JSONObject().put("uri",filigrana.uri).put("x",(double)filigrana.x).put("y",(double)filigrana.y).put("dim",(double)filigrana.dim).put("op",(double)filigrana.opacita).put("on",filigrana.on).put("modo",filigrana.modo)); o.put("volm",(double)volume).put("copc",copClip).put("copu",copUs).put("sfo",sfondo).put("bok",bandeOk).put("ris",riservato);
            return o;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public static Project from(String s){
        try{
            JSONObject o=new JSONObject(s); Project p=new Project(); p.id=o.optString("id",p.id); p.nome=o.optString("nome"); p.modificato=o.optLong("mod"); p.aw=o.optInt("aw",16); p.ah=o.optInt("ah",9);
            p.vIn=o.optLong("vi"); p.vOut=o.optLong("vo"); p.aIn=o.optLong("ai"); p.aOut=o.optLong("ao");
            JSONArray ts=o.optJSONArray("tracce");
            if(ts!=null) for(int i=0;i<ts.length()&&i<NT;i++){ JSONObject q=ts.getJSONObject(i); Traccia t=p.tracce[i]; t.volume=(float)q.optDouble("vol",1); t.muta=q.optBoolean("muta");
                JSONArray cs=q.optJSONArray("clip"),fs=q.optJSONArray("fx"); if(cs!=null) for(int j=0;j<cs.length();j++) t.clip.add(Clip.from(cs.getJSONObject(j))); if(fs!=null) for(int j=0;j<fs.length();j++) t.catena.add(Fx.from(fs.getJSONObject(j))); }
            JSONArray tt=o.optJSONArray("titoli"); if(tt!=null) for(int i=0;i<tt.length();i++) p.titoli.add(Titolo.from(tt.getJSONObject(i)));
            JSONObject f=o.optJSONObject("fil"); if(f!=null){ p.filigrana.uri=f.optString("uri"); p.filigrana.x=(float)f.optDouble("x",.4); p.filigrana.y=(float)f.optDouble("y",-.4); p.filigrana.dim=(float)f.optDouble("dim",16); p.filigrana.opacita=(float)f.optDouble("op",.7); p.filigrana.on=f.optBoolean("on",true); p.filigrana.modo=f.optInt("modo",0); }
            p.volume=(float)o.optDouble("volm",1); p.copClip=o.optString("copc",""); p.copUs=o.optLong("copu"); p.sfondo=o.optInt("sfo",0); p.bandeOk=o.optBoolean("bok"); p.riservato=o.optBoolean("ris");
            p.sistema(); return p;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public Project copia(){ return from(toJson().toString()); }
}
