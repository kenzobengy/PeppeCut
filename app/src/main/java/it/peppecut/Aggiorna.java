package it.peppecut;

import android.content.*;
import java.io.*;
import java.net.*;

/** Aggiornamento dall'app: cerca l'ultima versione pubblicata su GitHub, e la fa scaricare dal browser. */
public class Aggiorna {
    public static class Versione { public String nome,url; public int numero; }
    private static final String BASE="https://github.com/kenzobengy/PeppeCut/releases";
    public static long attuale(Context c){ try{ return c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode(); }catch(Exception e){ return Long.MAX_VALUE; } }

    /** La versione pubblicata, se è più nuova di quella indicata; altrimenti null. */
    public static Versione cerca(long attuale) throws Exception {
        // la pagina "latest" rimanda all'ultima versione: a differenza dell'API di GitHub non ha un limite di richieste
        HttpURLConnection h=(HttpURLConnection)new URL(BASE+"/latest").openConnection(); h.setInstanceFollowRedirects(false); h.setConnectTimeout(10000); h.setReadTimeout(20000); h.setRequestProperty("User-Agent","PeppeCut");
        try{ String l=h.getHeaderField("Location"); if(l==null||!l.contains("/tag/V")) throw new IOException("Risposta "+h.getResponseCode()); Versione v=new Versione(); v.nome=l.substring(l.lastIndexOf('/')+1); v.numero=Integer.parseInt(v.nome.replaceAll("\\D","")); v.url=BASE+"/download/"+v.nome+"/PeppeCut_"+v.nome+".apk"; return v.numero>attuale?v:null; } finally { h.disconnect(); }
    }
}
