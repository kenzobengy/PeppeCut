package it.peppecut.model;

import org.json.*;
import java.util.*;

/** Un effetto della catena audio. */
public class Fx {
    public static final int FRUSCIO=0, EQ=1, COMP=2;
    public static final String[] NOMI={"Antifruscio","Equalizzatore","Compressore"};
    public static final int PEAK=0,LOWSHELF=1,HIGHSHELF=2,TAGLIABASSI=3,TAGLIAALTI=4;
    public static final String[] TIPI={"Campana","Bassi","Alti","Taglia bassi","Taglia alti"};
    public static class Banda { public int tipo; public float f,g,q; public boolean on=true; public Banda(int t,float f,float g,float q){ tipo=t; this.f=f; this.g=g; this.q=q; } }

    public String id=Project.nuovoId(); public int tipo; public boolean on=true;
    public float riduzione=12, sensibilita=50; public float[] profilo; // antifruscio: riduzione in dB; profilo del rumore per banda (dB)
    public List<Banda> bande=new ArrayList<>();
    public float soglia=-20, rapporto=3, attacco=10, rilascio=150, guadagno=0;

    public Fx(int tipo){ this.tipo=tipo; if(tipo==EQ) piatto(); }
    public void piatto(){ bande.clear(); bande.add(new Banda(TAGLIABASSI,30,0,.7f)); bande.get(0).on=false;
        bande.add(new Banda(LOWSHELF,110,0,.7f)); bande.add(new Banda(PEAK,350,0,1)); bande.add(new Banda(PEAK,1200,0,1)); bande.add(new Banda(PEAK,3500,0,1)); bande.add(new Banda(HIGHSHELF,9000,0,.7f)); }

    public static final String[] PRESET_EQ={"Piatto","Parlato","Live","Microfono cellulare"};
    public void presetEq(int i){
        piatto(); if(i==0) return; bande.get(0).on=true;
        if(i==1) set(90, 160,-2, 300,-3, 1100,0, 3200,3.5f, 9500,1.5f);
        if(i==2) set(40, 90,3, 320,-3.5f, 1000,-1, 3000,-1.5f, 9500,3);
        if(i==3) set(70, 140,5, 420,-2.5f, 1600,-1.5f, 3600,-2.5f, 8500,5);
    }
    private void set(float hp,float... a){ bande.get(0).f=hp; for(int i=0;i<5;i++){ bande.get(i+1).f=a[i*2]; bande.get(i+1).g=a[i*2+1]; } }

    public JSONObject toJson(){
        try{
            JSONObject o=new JSONObject().put("id",id).put("tipo",tipo).put("on",on);
            if(tipo==FRUSCIO){ o.put("rid",(double)riduzione).put("sen",(double)sensibilita); if(profilo!=null){ JSONArray a=new JSONArray(); for(float f:profilo) a.put(Math.round(f*10)/10.0); o.put("prof",a); } }
            if(tipo==EQ){ JSONArray a=new JSONArray(); for(Banda b:bande) a.put(new JSONObject().put("t",b.tipo).put("f",(double)b.f).put("g",(double)b.g).put("q",(double)b.q).put("on",b.on)); o.put("bande",a); }
            if(tipo==COMP) o.put("so",(double)soglia).put("ra",(double)rapporto).put("at",(double)attacco).put("ri",(double)rilascio).put("gu",(double)guadagno);
            return o;
        }catch(JSONException e){ throw new RuntimeException(e); }
    }
    public static Fx from(JSONObject o){
        Fx f=new Fx(o.optInt("tipo")); f.id=o.optString("id",f.id); f.on=o.optBoolean("on",true);
        f.riduzione=(float)o.optDouble("rid",12); f.sensibilita=(float)o.optDouble("sen",50);
        JSONArray p=o.optJSONArray("prof"); if(p!=null){ f.profilo=new float[p.length()]; for(int i=0;i<p.length();i++) f.profilo[i]=(float)p.optDouble(i); }
        JSONArray b=o.optJSONArray("bande"); if(b!=null){ f.bande.clear(); for(int i=0;i<b.length();i++){ JSONObject q=b.optJSONObject(i); Banda z=new Banda(q.optInt("t"),(float)q.optDouble("f"),(float)q.optDouble("g"),(float)q.optDouble("q")); z.on=q.optBoolean("on",true); f.bande.add(z); } }
        f.soglia=(float)o.optDouble("so",-20); f.rapporto=(float)o.optDouble("ra",3); f.attacco=(float)o.optDouble("at",10); f.rilascio=(float)o.optDouble("ri",150); f.guadagno=(float)o.optDouble("gu",0);
        return f;
    }
    public Fx copia(){ return from(toJson()); }
}
