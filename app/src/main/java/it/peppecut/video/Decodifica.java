package it.peppecut.video;

import android.content.*;
import it.peppecut.*;

/** Sceglie tra il decodificatore del chip (veloce) e quello di Android (sicuro), e ricorda se su questo dispositivo il chip si blocca. */
public class Decodifica {
    public static final int AUTO=0,CHIP=1,SICURA=2; private static SharedPreferences sp(Context c){ return c.getSharedPreferences("decodifica",0); }
    public static int modo(Context c){ return sp(c).getInt("modo",AUTO); }
    public static void setModo(Context c,int m){ SharedPreferences.Editor e=sp(c).edit().clear(); e.putInt("modo",m).apply(); Diario.scrivi("decodifica impostata: "+m); }
    /** Vero dopo un passaggio automatico, per avvisare una volta. */ static volatile boolean cambiato;
    static boolean software(Context c,String mime){ int m=modo(c); return m==SICURA||m==AUTO&&sp(c).getLong("bloccato_"+mime,0)==Aggiorna.attuale(c); }
    /** Il chip si è bloccato: da qui in poi, per questo tipo di video, si parte già con quello sicuro. Si riprova con il chip alla prossima versione. */
    static boolean segnaBlocco(Context c,String mime){ if(modo(c)!=AUTO||mime.isEmpty()||software(c,mime)) return false; sp(c).edit().putLong("bloccato_"+mime,Aggiorna.attuale(c)).apply(); cambiato=true; Diario.scrivi("il chip si blocca con "+mime+": da ora decodifica sicura"); return true; }
}
