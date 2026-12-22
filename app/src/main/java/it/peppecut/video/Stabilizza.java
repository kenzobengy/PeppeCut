package it.peppecut.video;

import android.content.Context;
import it.peppecut.model.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

/** Analisi del movimento di una clip, fatta una volta sola e salvata. */
public class Stabilizza {
    public static boolean pronta(Context c,Clip k){ try{ java.io.File f=Compositore.fileMoto(c,k.uri); if(!f.exists()) return false; Moto m=Moto.carica(f); int n=m.t.size(); return n>2&&m.t.get(0)[0]<=k.in+400_000&&m.t.get(n-1)[0]>=Math.min(k.out,k.durSorgente)-600_000; }catch(Exception e){ return false; } }
    public static void analizza(Context ctx,Project p,Clip c,IntConsumer prog,AtomicBoolean stop) throws Exception {
        long a=c.in,b=c.out; for(Traccia t:p.tracce) for(Clip k:t.clip) if(k.uri.equals(c.uri)){ a=Math.min(a,k.in); b=Math.max(b,k.out); }
        a=Math.max(0,a-300_000); b+=300_000; Egl e=new Egl(); Compositore q=new Compositore(ctx); Decoder d=new Decoder(ctx,c.uri); Moto m=new Moto(); int w=Moto.W,h=Math.max(64,Math.round(w*c.h/(float)c.w/2)*2); if(c.h>c.w){ h=Moto.W; w=Math.max(64,Math.round(h*c.w/(float)c.h/2)*2); }
        try{ while(!stop.get()&&d.avanti(a)){ if(d.pts<a) continue; if(d.pts>b) break; m.aggiungi(d.pts,q.grigio(d,w,h),w,h); prog.accept((int)Math.min(99,(d.pts-a)*100/Math.max(1,b-a))); }
            if(d.errore!=null) throw new Exception(d.errore); if(!stop.get()){ if(m.t.size()<3) throw new Exception("Nessun fotogramma letto"); m.salva(Compositore.fileMoto(ctx,c.uri)); }
        } finally { d.chiudi(); q.chiudi(); e.chiudi(); }
    }
}
