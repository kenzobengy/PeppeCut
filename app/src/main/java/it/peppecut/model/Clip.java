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
    public int trans; public long transDur;
    public Look look=new Look();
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
        c.trans=o.optInt("tr"); c.transDur=o.optLong("td"); c.look=Look.from(o.optJSONObject("look")); c.stab=o.optBoolean("stab"); c.stabForza=(float)o.optDouble("sf",50);
        return c;
    }
    public Clip copia(){ return from(toJson()); }
    public Clip duplica(){ Clip c=copia(); c.id=Project.nuovoId(); return c; }
}
