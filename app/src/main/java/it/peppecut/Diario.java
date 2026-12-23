package it.peppecut;

import java.text.SimpleDateFormat;
import java.util.*;

/** Ultimi eventi del motore video, da copiare quando qualcosa non va. Resta sul dispositivo. */
public class Diario {
    private static final ArrayDeque<String> R=new ArrayDeque<>(); private static String ult=""; private static int volte;
    public static synchronized void scrivi(String s){ if(s.equals(ult)){ volte++; return; } if(volte>0) R.add("   ("+volte+" volte)"); volte=0; ult=s; R.add(new SimpleDateFormat("HH:mm:ss.SSS",Locale.ITALY).format(new Date())+" "+s); while(R.size()>90) R.poll(); android.util.Log.i("PEPPECUT",s); }
    public static synchronized String testo(){ StringBuilder b=new StringBuilder(); for(String s:R) b.append(s).append('\n'); if(volte>0) b.append("   (").append(volte).append(" volte)\n"); return b.toString(); }
}
