package it.peppecut;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import it.peppecut.audio.*;
import it.peppecut.model.*;
import it.peppecut.ui.*;
import it.peppecut.video.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Prove automatiche sull'emulatore: precisione dei fotogrammi, esportazioni reali, schermate. */
public class Prova extends Instrumentation {
    private Context c; private File out; private final StringBuilder log=new StringBuilder(); private int falliti; private String solo;
    @Override public void onCreate(Bundle b){ super.onCreate(b); solo=b.getString("solo","tutto"); start(); }
    private void d(String s){ log.append(s).append('\n'); android.util.Log.i("PROVA",s); try(FileWriter w=new FileWriter(new File(out,"esito_"+solo+".txt"))){ w.write(log.toString()); }catch(IOException ignored){} }
    interface T { void r() throws Throwable; }
    private void t(String n,T r){ long a=SystemClock.elapsedRealtime(); try{ r.r(); d("OK   "+n+" ("+(SystemClock.elapsedRealtime()-a)+" ms)"); }catch(Throwable e){ falliti++; StringWriter w=new StringWriter(); e.printStackTrace(new PrintWriter(w)); d("ERRORE "+n+": "+w); } }
    private void ver(boolean b,String s){ if(!b) throw new AssertionError(s); }
    private Uri file(String n) throws IOException { File f=new File(c.getFilesDir(),n); if(!f.exists()) try(InputStream i=getContext().getAssets().open(n);OutputStream o=new FileOutputStream(f)){ byte[] b=new byte[65536]; int k; while((k=i.read(b))>0) o.write(b,0,k); } return Uri.fromFile(f); }
    private Clip clip(String n) throws Exception { return Media.leggi(c,file(n),n.endsWith("mp3")); }
    private void salva(Bitmap b,String n) throws IOException { try(FileOutputStream o=new FileOutputStream(new File(out,n+".jpg"))){ b.compress(Bitmap.CompressFormat.JPEG,88,o); } }
    private int numero(Bitmap b){ int v=0; for(int k=0;k<8;k++) if(Color.green(b.getPixel((int)((k+.5)*b.getWidth()/8),(int)(b.getHeight()*.92)))>128) v|=1<<k; return v; }

    @Override public void onStart(){
        c=getTargetContext(); out=c.getExternalFilesDir("prove"); out.mkdirs();
        if(solo.equals("motore")){ motore(); } else schermate();
        Bundle b=new Bundle(); b.putString("stream",log+"\nFALLITI: "+falliti+"\n"); finish(falliti==0?-1:1,b);
    }
    private void attendiAudio(Project p) throws Exception { AudioStore s=AudioStore.get(c); s.prepara(p); long f=SystemClock.elapsedRealtime()+60000; while(!s.tuttoPronto(p)){ ver(SystemClock.elapsedRealtime()<f,"audio non pronto"); Thread.sleep(50); } for(Traccia t:p.tracce) for(Clip k:t.clip) ver(s.errore(k.uri)==null,k.nome+" "+s.errore(k.uri)); }

    private Project completo() throws Exception {
        Project p=new Project(); p.nome="Prova completa"; Clip a=clip("a.mp4"),b=clip("b.mp4"),s=clip("s.mp4"); p.tracce[0].clip.add(a); p.tracce[0].clip.add(b); p.tracce[0].clip.add(s); b.trans=Clip.T_DISSOLVENZA; b.transDur=1_000_000; s.trans=Clip.T_SCORRI; s.transDur=800_000; s.velocita=.5f;
        s.look.v[Look.RUMORE]=50; s.look.v[Look.RUMORE_COLORE]=50; s.look.v[Look.ESPOSIZIONE]=40; a.look=Look.preset(4);
        Clip o=clip("a.mp4"); o.start=1_000_000; o.out=2_500_000; o.scala=.35f; o.x=.3f; o.y=-.3f; o.angolo=8; o.muto=true; o.vIn=500_000; p.tracce[1].clip.add(o); Clip l=clip("logo.png"); l.start=2_000_000; l.out=2_000_000; l.scala=.3f; l.x=-.3f; p.tracce[2].clip.add(l);
        Clip m=clip("c.mp3"); m.volume=.4f; p.tracce[3].clip.add(m); Titolo t=new Titolo(); t.testo="Prova titolo\nseconda riga"; t.start=500_000; t.sfondo=2; p.titoli.add(t); p.filigrana.uri=file("logo.png").toString(); p.vIn=500_000; p.vOut=1_000_000; p.aIn=500_000; p.aOut=1_000_000;
        Fx e=new Fx(Fx.EQ); e.presetEq(1); p.tracce[0].catena.add(e); p.tracce[0].catena.add(new Fx(Fx.COMP)); p.tracce[0].catena.add(0,new Fx(Fx.FRUSCIO)); p.sistema(); return p; }

    private void motore(){
        t("fotogrammi esatti e colori",()->{ Egl e=new Egl(); Compositore q=new Compositore(c); Project p=new Project(); p.tracce[0].clip.add(clip("a.mp4")); p.sistema(); StringBuilder err=new StringBuilder();
            for(int i:new int[]{0,1,2,3,10,44,45,46,100,99,30,149,5}){ Bitmap b=q.cattura(p,i*1_000_000L/30+100,640,360,null); int n=numero(b); if(n!=i) err.append(i).append("->").append(n).append(' '); if(i==10){ salva(b,"fot10"); int r=b.getPixel(25,20),g=b.getPixel(75,20),z=b.getPixel(125,20),gr=b.getPixel(175,20); d("   rosso "+Integer.toHexString(r)+" verde "+Integer.toHexString(g)+" blu "+Integer.toHexString(z)+" grigio "+Integer.toHexString(gr)); ver(Math.abs(Color.red(r)-200)<12&&Math.abs(Color.green(g)-200)<12&&Math.abs(Color.blue(gr)-128)<8,"colori sbagliati"); } }
            q.chiudi(); e.chiudi(); ver(err.length()==0,"fotogrammi diversi: "+err); });
        t("rotazione dei metadati",()->{ Egl e=new Egl(); Compositore q=new Compositore(c); Project p=new Project(); p.aw=9; p.ah=16; Clip k=clip("b.mp4"); d("   rotazione letta "+k.rotSorgente); p.tracce[0].clip.add(k); p.sistema(); Bitmap b=q.cattura(p,100_000,360,640,null); salva(b,"ruotato"); int z=b.getPixel(k.rotSorgente==90?345:15,k.rotSorgente==90?15:625); q.chiudi(); e.chiudi(); ver(Color.red(z)>180&&Color.green(z)<70,"angolo "+Integer.toHexString(z)); });
        t("regolazioni immagine",()->{ Egl e=new Egl(); Compositore q=new Compositore(c); Project p=new Project(); Clip k=clip("a.mp4"); p.tracce[0].clip.add(k); p.sistema(); Bitmap f=Bitmap.createBitmap(1280,360*8,Bitmap.Config.ARGB_8888); Canvas g=new Canvas(f); Paint tx=new Paint(); tx.setColor(-1); tx.setTextSize(20); tx.setShadowLayer(3,0,0,0xff000000); for(int i=0;i<32;i++){ Look l=new Look(); String n; if(i<12){ l=Look.preset(i); n=Look.PRESET[i]; } else if(i<26){ l.v[i-12]=i-12==Look.NITIDEZZA?100:60; n=Look.NOMI[i-12]+" 60"; } else if(i<30){ int x=new int[]{0,2,5,12}[i-26]; l.v[x]=-60; n=Look.NOMI[x]+" -60"; } else if(i==30){ l.curve[0]=new ArrayList<>(Arrays.asList(new float[]{0,0},new float[]{.25f,.1f},new float[]{.75f,.9f},new float[]{1,1})); n="Curva S"; } else { l=Look.automatico(Media.campioni(c,k)); n="Auto "+l.toJson(); } k.look=l; Bitmap b=q.cattura(p,1_000_000,320,180,null); g.drawBitmap(b,null,new RectF(i%4*320,i/4*180,i%4*320+320,i/4*180+180),null); g.drawText(n,i%4*320+6,i/4*180+100,tx); } salva(Bitmap.createBitmap(f,0,0,1280,1440),"regolazioni"); String er=q.errore; q.chiudi(); e.chiudi(); ver(er==null,er); });
        t("stabilizzatore",()->{ Project p=new Project(); Clip k=clip("s.mp4"); p.tracce[0].clip.add(k); p.sistema(); Stabilizza.analizza(c,p,k,x->{},new AtomicBoolean()); ver(Stabilizza.pronta(c,k),"non pronta"); double[] r=new double[2]; for(int g=0;g<2;g++){ k.stab=g==1; k.stabForza=70; Egl e=new Egl(); Compositore q=new Compositore(c); Moto m=new Moto(); for(int i=0;i<85;i++){ Bitmap b=q.cattura(p,i*1_000_000L/30+100,320,180,null); int[] px=new int[320*180]; b.getPixels(px,0,320,0,0,320,180); byte[] y=new byte[px.length]; for(int j=0;j<y.length;j++) y[j]=(byte)Color.green(px[j]); m.aggiungi(i*33333L,y,320,180); } for(float[] v:m.d) r[g]+=Math.hypot(v[0],v[1])*640/85; q.chiudi(); e.chiudi(); } d("   movimento medio per fotogramma: prima "+r[0]+" px, dopo "+r[1]+" px"); ver(r[1]<r[0]*.3,"non stabilizza"); });
        t("esporta completo H.264 1080p",()->{ Project p=completo(); Clip s=p.tracce[0].clip.get(2); s.stab=true; attendiAudio(p); p.tracce[0].catena.get(0).profilo=Analisi.profiloDi(p,0,AudioStore.get(c)); Uscita u=new Uscita(); u.qualita(1); d("   stima "+u.peso(p.durata())+" durata "+p.durata()); File f=new File(out,"completo.mp4"); new Esportatore(c,p,u,f,new AtomicBoolean()).esegui(x->{}); d("   reale "+f.length()); });
        t("esporta sincronia e numeri",()->{ Project p=new Project(); Clip a=clip("a.mp4"); p.tracce[0].clip.add(a); p.sistema(); Uscita u=new Uscita(); u.w=1280; u.h=720; u.video=4_000_000; File f=new File(out,"numeri.mp4"); new Esportatore(c,p,u,f,new AtomicBoolean()).esegui(x->{}); });
        t("altri formati",()->{ d("   video "+Uscita.codecVideo()+" audio "+Uscita.codecAudio(false)+Uscita.codecAudio(true)); for(String v:Uscita.codecVideo()){ if(v.equals(Uscita.H264)) continue; Uscita u=new Uscita(); u.cv=v; u.w=480; u.h=270; u.video=900_000; List<String> au=Uscita.codecAudio(u.webm()); u.ca=au.get(au.size()-1); if(u.ca.equals(Uscita.HEAAC)) u.audio=64_000; Project p=new Project(); Clip a=clip("a.mp4"); a.out=2_000_000; p.tracce[0].clip.add(a); p.sistema(); String pb=u.problema(); if(pb!=null){ d("   "+v+": "+pb); continue; } File f=new File(out,"f_"+Uscita.nomeCodec(v).replaceAll("[^A-Za-z0-9]","")+"."+u.estensione()); new Esportatore(c,p,u,f,new AtomicBoolean()).esegui(x->{}); d("   "+f.getName()+" "+f.length()); } });
        t("transizioni",()->{ Egl e=new Egl(); Compositore q=new Compositore(c); Project p=new Project(); Clip a=clip("a.mp4"),b=clip("b.mp4"); b.riempi=true; b.transDur=1_000_000; p.tracce[0].clip.add(a); p.tracce[0].clip.add(b); Bitmap f=Bitmap.createBitmap(1280,900,Bitmap.Config.ARGB_8888); Canvas g=new Canvas(f); for(int i=1;i<6;i++){ b.trans=i; p.sistema(); for(int j=0;j<4;j++) g.drawBitmap(q.cattura(p,b.start+100_000+j*266_000,320,180,null),j*320,(i-1)*180,null); } salva(f,"transizioni"); q.chiudi(); e.chiudi(); });
        t("annulla esportazione",()->{ Project p=completo(); AtomicBoolean st=new AtomicBoolean(); File f=new File(out,"annullato.mp4"); new Esportatore(c,p,new Uscita(),f,st).esegui(x->{ if(x>=5) st.set(true); }); ver(!f.exists(),"file rimasto"); });
        t("salvataggio progetto",()->{ Project p=completo(); String a=p.toJson().toString(); ver(a.equals(Project.from(a).toJson().toString()),"il progetto cambia dopo il salvataggio"); });
    }

    private void foto(String n) throws Exception { Thread.sleep(1200); Bitmap b=getUiAutomation().takeScreenshot(); if(b!=null) salva(b.copy(Bitmap.Config.ARGB_8888,false),solo+"_"+n); }
    private Object chiama(Object o,String m,Object... a) throws Exception { for(Method x:o.getClass().getDeclaredMethods()) if(x.getName().equals(m)&&x.getParameterCount()==a.length){ x.setAccessible(true); Object[] r=new Object[1]; Throwable[] e=new Throwable[1]; runOnMainSync(()->{ try{ r[0]=x.invoke(o,a); }catch(InvocationTargetException t){ e[0]=t.getCause(); }catch(Throwable t){ e[0]=t; } }); if(e[0]!=null) throw new Exception(m,e[0]); return r[0]; } throw new NoSuchMethodException(m); }
    private Object campo(Object o,String n) throws Exception { Field f=o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); }
    private void schermate(){
        t("schermate",()->{ Project p=completo(); attendiAudio(p); Archivio.salva(c,p);
            Activity ho=startActivitySync(new Intent(c,HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); foto("01home");
            Activity e=startActivitySync(new Intent(c,EditorActivity.class).putExtra("id",p.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(2500); Anteprima an=(Anteprima)campo(e,"an"); runOnMainSync(()->an.vai(1_500_000)); foto("02editor");
            TimelineView tl=(TimelineView)campo(e,"tl"); Project q=(Project)campo(e,"p"); tl.sel=q.tracce[0].clip.get(0).id; chiama(e,"strumenti"); runOnMainSync(tl::invalidate); foto("03clip"); chiama(e,"pannelloLook",2); foto("04luce"); chiama(e,"pannelloLook",5); foto("05curve"); chiama(e,"pannelloLook",1); foto("06preset"); chiama(e,"pannelloVelocita"); foto("07velocita"); chiama(e,"chiudiPannello");
            chiama(e,"pannelloEffetti",0,1); runOnMainSync(an::parti); foto("08eq"); long t0=an.posizione(); Thread.sleep(1500); long t1=an.posizione(); d("   riproduzione: "+(t1-t0)/1000+" ms in circa 1500"); ver(t1-t0>900_000,"la riproduzione non avanza"); chiama(e,"analizzaAudio",0); foto("09analisi"); chiama(e,"chiudiPannello"); runOnMainSync(an::ferma);
            tl.sel=q.tracce[1].clip.get(0).id; runOnMainSync(()->an.vai(1_800_000)); chiama(e,"strumenti"); chiama(e,"pannelloPosizione"); foto("10posizione"); chiama(e,"chiudiPannello"); chiama(e,"pannelloFiligrana"); foto("11filigrana"); tl.sel=null; tl.selT=q.titoli.get(0).id; chiama(e,"pannelloTitolo"); foto("12titolo"); chiama(e,"chiudiPannello"); chiama(e,"commit"); chiama(e,"storico",-1);
            chiama(e,"esporta"); foto("13esporta"); });
        t("esportazione dal servizio",()->{ Project p=new Project(); Clip a=clip("a.mp4"); a.out=1_500_000; p.tracce[0].clip.add(a); p.sistema(); Archivio.salva(c,p); Uscita u=new Uscita(); u.w=640; u.h=360; u.video=1_000_000; startActivitySync(new Intent(c,EsportaActivity.class).putExtra("id",p.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); EsportaService.avvia(c,p.id,u,null,"Prova servizio"); long f=SystemClock.elapsedRealtime()+90000; while(EsportaService.attivo&&SystemClock.elapsedRealtime()<f) Thread.sleep(200); d("   "+EsportaService.esito+" / "+EsportaService.errore); ver(EsportaService.esito!=null,"non salvato: "+EsportaService.errore); });
    }
}
