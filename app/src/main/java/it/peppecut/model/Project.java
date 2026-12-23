package it.peppecut.model;

import org.json.*;
import java.util.*;

/** Progetto completo. Tracce 0-2 video/audio, 3-4 solo audio. La traccia 0 è continua (le clip stanno in fila). */
public class Project {
    public static final int NV=3, NT=5;
    public static final String[] NOMI_TRACCE={"Video 1","Video 2","Video 3","Audio 1","Audio 2"};
    public static final int[][] FORMATI={{16,9},{4,3},{9,16},{4,5},{1,1}};
    public static final String[] NOMI_FORMATI={"Orizzontale 16:9: YouTube, Facebook","Orizzontale 4:3: classico","Verticale 9:16: Reel, Storie, Shorts","Verticale 4:5: post Instagram","Quadrato 1:1: post"};
    private static final Random RND=new Random();
    public static synchronized String nuovoId(){ return Long.toString(System.currentTimeMillis()&0xffffffffL,36)+Integer.toString(RND.nextInt(1<<24),36); }

    public static class Filigrana { public String uri=""; public float x=.40f,y=-.40f,dim=16,opacita=.7f; public boolean on=true; }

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
            for(Clip c:m){ if(c.start<e) c.start=e; e=c.fine(); }
        }
    }
    /** Durata reale della transizione d'ingresso della clip i (solo traccia 0), al massimo metà delle due clip. */
    public long transEffettiva(int traccia,int i){
        if(traccia!=0||i<=0) return 0; List<Clip> l=tracce[0].clip; Clip c=l.get(i); if(c.trans==0) return 0;
        return Math.max(0,Math.min(c.transDur,Math.min(c.durata(),l.get(i-1).durata())/2-1));
    }
    public int tracciaDi(Clip c){ for(int i=0;i<NT;i++) for(Clip k:tracce[i].clip) if(k.id.equals(c.id)) return i; return -1; }
    public Clip trova(String id){ if(id!=null) for(Traccia t:tracce) for(Clip c:t.clip) if(c.id.equals(id)) return c; return null; }
    public Titolo trovaTitolo(String id){ if(id!=null) for(Titolo t:titoli) if(t.id.equals(id)) return t; return null; }

    /** Taglia la clip al tempo t. Ritorna la seconda parte oppure null. */
    public Clip taglia(Clip c,long t){
        int k=tracciaDi(c); if(k<0||t<=c.start+50_000||t>=c.fine()-50_000) return null;
        Clip b=c.duplica(); long s=c.tipo==Clip.IMMAGINE?c.in+(t-c.start):c.sorgente(t);
        b.in=s; b.start=t; b.trans=0; b.vIn=0; b.aIn=0; c.out=s; c.vOut=0; c.aOut=0;
        List<Clip> l=tracce[k].clip; l.add(l.indexOf(c)+1,b); sistema(); return b;
    }

    public JSONObject toJson(){
        try{
            JSONObject o=new JSONObject().put("v",1).put("id",id).put("nome",nome).put("mod",modificato).put("aw",aw).put("ah",ah).put("vi",vIn).put("vo",vOut).put("ai",aIn).put("ao",aOut);
            JSONArray ts=new JSONArray();
            for(Traccia t:tracce){ JSONArray cs=new JSONArray(),fs=new JSONArray(); for(Clip c:t.clip) cs.put(c.toJson()); for(Fx f:t.catena) fs.put(f.toJson());
                ts.put(new JSONObject().put("clip",cs).put("fx",fs).put("vol",(double)t.volume).put("muta",t.muta)); }
            o.put("tracce",ts); JSONArray tt=new JSONArray(); for(Titolo t:titoli) tt.put(t.toJson()); o.put("titoli",tt);
            o.put("fil",new JSONObject().put("uri",filigrana.uri).put("x",(double)filigrana.x).put("y",(double)filigrana.y).put("dim",(double)filigrana.dim).put("op",(double)filigrana.opacita).put("on",filigrana.on));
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
            JSONObject f=o.optJSONObject("fil"); if(f!=null){ p.filigrana.uri=f.optString("uri"); p.filigrana.x=(float)f.optDouble("x",.4); p.filigrana.y=(float)f.optDouble("y",-.4); p.filigrana.dim=(float)f.optDouble("dim",16); p.filigrana.opacita=(float)f.optDouble("op",.7); p.filigrana.on=f.optBoolean("on",true); }
            p.sistema(); return p;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public Project copia(){ return from(toJson().toString()); }
}
