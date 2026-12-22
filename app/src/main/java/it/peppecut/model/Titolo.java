package it.peppecut.model;

import org.json.*;

public class Titolo {
    public String id=Project.nuovoId(), testo="Titolo";
    public long start, dur=3_000_000, fade=400_000;
    public float x=0, y=.32f, dim=8, opacita=1; // posizione relativa al centro, dimensione in % dell'altezza
    public int colore=0xFFFFFFFF, sfondo=0; // sfondo 0 nessuno, 1 ombra, 2 riquadro scuro, 3 riquadro chiaro
    public int stile=1; // 0 normale 1 grassetto 2 graziato 3 monospazio
    public long fine(){ return start+dur; }
    public JSONObject toJson(){ try{ return new JSONObject().put("id",id).put("t",testo).put("s",start).put("d",dur).put("f",fade).put("x",(double)x).put("y",(double)y)
            .put("dim",(double)dim).put("op",(double)opacita).put("col",colore).put("sf",sfondo).put("st",stile); }catch(JSONException e){ throw new RuntimeException(e); } }
    public static Titolo from(JSONObject o){ Titolo t=new Titolo(); t.id=o.optString("id",t.id); t.testo=o.optString("t"); t.start=o.optLong("s"); t.dur=o.optLong("d",3_000_000); t.fade=o.optLong("f");
        t.x=(float)o.optDouble("x",0); t.y=(float)o.optDouble("y",0); t.dim=(float)o.optDouble("dim",8); t.opacita=(float)o.optDouble("op",1); t.colore=o.optInt("col",-1); t.sfondo=o.optInt("sf"); t.stile=o.optInt("st",1); return t; }
}
