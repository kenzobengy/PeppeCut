package it.peppecut.model;

import org.json.*;

/** Un pezzo di video, immagine o audio sulla linea del tempo. Tempi in microsecondi. */
public class Clip {
    public static final int VIDEO=0, IMMAGINE=1, AUDIO=2;
    public static final int T_NESSUNA=0,T_DISSOLVENZA=1,T_NERO=2,T_SCORRI=3,T_TENDINA=4,T_ZOOM=5;
    public static final String[] TRANSIZIONI={"Nessuna","Dissolvenza","Passaggio al nero","Scorrimento","Tendina","Zoom"};

    public String id=Project.nuovoId(), uri="", nome="";
    public int tipo;
    public long durSorgente, in, out, start;
    public int w,h,rotSorgente; public float fps=30; public boolean haAudio;
    public float velocita=1, volume=1; public boolean muto;
    public int rot; public float angolo, scala=1, x, y, opacita=1; public boolean riempi;
    public long vIn,vOut,aIn,aOut;
    public int trans; public long transDur; /** Su V2 e V3: la clip con cui è raccordata. Se non è più quella prima, la transizione cade. */ public String transCon="";
    public Look look=new Look();
    /** Parte tolta dai bordi, in frazioni dell'immagine sorgente non ruotata. */
    public float cl,ct,cr,cb;
    /** Audio sganciato: video e pezzi audio hanno lo stesso gruppo. Con il lucchetto chiuso si muovono insieme. */
    public String gruppo=""; public boolean legato; public long scarto;
    /** Dissolvenza dal nero già dentro il video (tempi sorgente misurati), per la filigrana automatica. */
    public String nChiave=""; public long nIn0,nIn1,nOut0,nOut1;
    public boolean stab; public float stabForza=50;

    public long durata(){ return Math.max(1,(long)((out-in)/(double)velocita)); }
    public long fine(){ return start+durata(); }
    public long sorgente(long t){ return in+(long)((t-start)*(double)velocita); }

    public JSONObject toJson(){
        try{
            JSONObject o=new JSONObject();
            o.put("id",id).put("uri",uri).put("nome",nome).put("tipo",tipo).put("ds",durSorgente).put("in",in).put("out",out).put("start",start)
             .put("w",w).put("h",h).put("rs",rotSorgente).put("fps",(double)fps).put("ha",haAudio).put("vel",(double)velocita).put("vol",(double)volume).put("muto",muto)
             .put("rot",rot).put("ang",(double)angolo).put("sc",(double)scala).put("x",(double)x).put("y",(double)y).put("op",(double)opacita).put("rie",riempi)
             .put("vi",vIn).put("vo",vOut).put("ai",aIn).put("ao",aOut).put("tr",trans).put("td",transDur).put("look",look.toJson()).put("stab",stab).put("sf",(double)stabForza);
            if(!transCon.isEmpty()) o.put("tc",transCon);
            if(ritagliata()) o.put("cl",(double)cl).put("ct",(double)ct).put("cr",(double)cr).put("cb",(double)cb);
            if(!gruppo.isEmpty()) o.put("gr",gruppo).put("leg",legato).put("sca",scarto);
            if(!nChiave.isEmpty()) o.put("nk",nChiave).put("n0",nIn0).put("n1",nIn1).put("n2",nOut0).put("n3",nOut1);
            return o;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public static Clip from(JSONObject o){
        Clip c=new Clip();
        c.id=o.optString("id",c.id); c.uri=o.optString("uri"); c.nome=o.optString("nome"); c.tipo=o.optInt("tipo"); c.durSorgente=o.optLong("ds");
        c.in=o.optLong("in"); c.out=o.optLong("out"); c.start=o.optLong("start"); c.w=o.optInt("w"); c.h=o.optInt("h"); c.rotSorgente=o.optInt("rs");
        c.fps=(float)o.optDouble("fps",30); c.haAudio=o.optBoolean("ha"); c.velocita=(float)o.optDouble("vel",1); c.volume=(float)o.optDouble("vol",1); c.muto=o.optBoolean("muto");
        c.rot=o.optInt("rot"); c.angolo=(float)o.optDouble("ang",0); c.scala=(float)o.optDouble("sc",1); c.x=(float)o.optDouble("x",0); c.y=(float)o.optDouble("y",0);
        c.opacita=(float)o.optDouble("op",1); c.riempi=o.optBoolean("rie"); c.vIn=o.optLong("vi"); c.vOut=o.optLong("vo"); c.aIn=o.optLong("ai"); c.aOut=o.optLong("ao");
        c.trans=o.optInt("tr"); c.transDur=o.optLong("td"); c.transCon=o.optString("tc",""); c.look=Look.from(o.optJSONObject("look")); c.stab=o.optBoolean("stab"); c.stabForza=(float)o.optDouble("sf",50);
        c.cl=(float)o.optDouble("cl",0); c.ct=(float)o.optDouble("ct",0); c.cr=(float)o.optDouble("cr",0); c.cb=(float)o.optDouble("cb",0); c.gruppo=o.optString("gr",""); c.legato=o.optBoolean("leg"); c.scarto=o.optLong("sca");
        c.nChiave=o.optString("nk",""); c.nIn0=o.optLong("n0"); c.nIn1=o.optLong("n1"); c.nOut0=o.optLong("n2"); c.nOut1=o.optLong("n3");
        return c;
    }
    public boolean ritagliata(){ return cl>0||ct>0||cr>0||cb>0; }
    /** Ritaglio come si vede sullo schermo {sinistra, alto, destra, basso} in 0..1, tenendo conto della rotazione. */
    public float[] ritaglioVisto(){ switch(((rotSorgente+rot)%360+360)%360){ case 90: return new float[]{cb,cl,1-ct,1-cr}; case 180: return new float[]{cr,cb,1-cl,1-ct}; case 270: return new float[]{ct,cr,1-cb,1-cl}; default: return new float[]{cl,ct,1-cr,1-cb}; } }
    public void setRitaglioVisto(float l,float t,float r,float b){ switch(((rotSorgente+rot)%360+360)%360){ case 90: cb=l; cl=t; ct=1-r; cr=1-b; break; case 180: cr=l; cb=t; cl=1-r; ct=1-b; break; case 270: ct=l; cr=t; cb=1-r; cl=1-b; break; default: cl=l; ct=t; cr=1-r; cb=1-b; } }
    public String chiaveNero(){ return uri+"|"+in+"|"+out; }
    public Clip copia(){ return from(toJson()); }
    public Clip duplica(){ Clip c=copia(); c.id=Project.nuovoId(); return c; }
}
