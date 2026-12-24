package it.peppecut.ui;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import it.peppecut.*;
import it.peppecut.model.*;
import it.peppecut.video.*;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;

public class HomeActivity extends Activity {
    private LinearLayout lista,avviso; private boolean aspetto; private Aggiorna.Versione nuova;
    @Override protected void onCreate(Bundle b){ super.onCreate(b); costruisci();
        if(App.errore(this).exists()) try{ String e=new String(Files.readAllBytes(App.errore(this).toPath())); App.errore(this).delete(); new AlertDialog.Builder(this).setTitle("L'app si era chiusa per un errore").setMessage(e.length()>1500?e.substring(0,1500):e).setPositiveButton("Copia errore",(d,i)->copia(e)).setNegativeButton("Chiudi",null).show(); }catch(Exception ignored){}
    }
    /** Tutta la schermata: si rifà da capo quando cambia il colore. */
    private void costruisci(){
        ScrollView s=new ScrollView(this); LinearLayout l=Ui.col(this); int p=Ui.dp(this,20); l.setPadding(p,Ui.dp(this,16),p,p); s.addView(l); setContentView(s);
        LinearLayout h=Ui.riga(this); TextView t=Ui.testo(this,"PeppeCut",28,Ui.TESTO); t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)); Ui.ellissi(t); h.addView(t,Ui.lp(0,Ui.WC,1)); TextView as=Ui.bottone(this,"Aspetto",false,()->{ aspetto=!aspetto; costruisci(); aggiorna(); }); as.setMinHeight(Ui.dp(this,40)); h.addView(as); h.addView(Ui.icona(this,R.drawable.ic_info,"Informazioni",this::info)); l.addView(h); if(aspetto) l.addView(colori(),Ui.m(this,Ui.lp(Ui.MP,Ui.WC,0),0,12,0,0)); avviso=Ui.col(this); l.addView(avviso);
        l.addView(Ui.bottone(this,"Nuovo montaggio",true,this::nuovo),Ui.m(this,Ui.lp(Ui.MP,Ui.dp(this,56),0),0,14,0,10));
        l.addView(Ui.bottone(this,"Converti o comprimi",false,()->scegli(2)));
        l.addView(Ui.sezione(this,"I tuoi montaggi"),Ui.m(this,Ui.lp(Ui.WC,Ui.WC,0),0,10,0,4)); lista=Ui.col(this); l.addView(lista);
    }
    /** Pallini dei colori: un tocco e l'app cambia subito. */
    private View colori(){ LinearLayout l=Ui.col(this); l.setBackground(Ui.sf(this,Ui.PIANO,12)); int q=Ui.dp(this,10); l.setPadding(q,q,q,q); l.addView(Ui.testo(this,"Colore dell'app",15,Ui.TESTO),Ui.m(this,Ui.lp(Ui.WC,Ui.WC,0),4,0,0,6)); int sel=Ui.accento(this); LinearLayout r=null;
        for(int i=0;i<8;i++){ if(i%4==0){ r=Ui.riga(this); l.addView(r); } LinearLayout c=Ui.col(this); if(i<Ui.NOMI_ACC.length){ int k=i; c.setGravity(Gravity.CENTER); c.setPadding(0,Ui.dp(this,6),0,Ui.dp(this,6)); android.graphics.drawable.GradientDrawable g=Ui.sf(this,Ui.COLORI_ACC[i],20); ImageView p=new ImageView(this); p.setBackground(g); if(i==sel){ p.setImageResource(R.drawable.ic_ok); p.setColorFilter(Ui.INCHIOSTRO); int z=Ui.dp(this,8); p.setPadding(z,z,z,z); } c.addView(p,new LinearLayout.LayoutParams(Ui.dp(this,40),Ui.dp(this,40))); TextView n=Ui.testo(this,Ui.NOMI_ACC[i],12,i==sel?Ui.TESTO:Ui.TENUE); n.setMaxLines(1); c.addView(n,Ui.m(this,Ui.lp(Ui.WC,Ui.WC,0),0,4,0,0)); c.setContentDescription("Colore "+Ui.NOMI_ACC[i]+(i==sel?", scelto":"")); c.setOnClickListener(v->{ Ui.setAccento(this,k); costruisci(); aggiorna(); mostraAvviso(); }); } r.addView(c,Ui.lp(0,Ui.WC,1)); }
        return l; }
    private void copia(String s){ getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("PeppeCut",s)); Ui.toast(this,"Copiato"); }
    @Override protected void onResume(){ super.onResume(); aggiorna(); if(ultimaRicerca==0||SystemClock.elapsedRealtime()-ultimaRicerca>120_000){ ultimaRicerca=SystemClock.elapsedRealtime(); cercaAggiornamento(false); } }
    private static long ultimaRicerca;
    private void cercaAggiornamento(boolean chiesto){ if(chiesto) Ui.toast(this,"Cerco aggiornamenti…"); new Thread(()->{ try{ Aggiorna.Versione v=Aggiorna.cerca(Aggiorna.attuale(this)); if(v!=null) runOnUiThread(()->{ nuova=v; mostraAvviso(); }); else if(chiesto) runOnUiThread(()->Ui.toast(this,"Hai già l'ultima versione")); }catch(Exception e){ if(chiesto) runOnUiThread(()->Ui.toast(this,"Non riesco a controllare: verifica la connessione")); } }).start(); }
    private void mostraAvviso(){ if(isDestroyed()||nuova==null) return; avviso.removeAllViews(); LinearLayout r=Ui.riga(this); r.setBackground(Ui.sf(this,Ui.PIANO,12)); r.setPadding(Ui.dp(this,14),Ui.dp(this,8),Ui.dp(this,8),Ui.dp(this,8)); r.addView(Ui.testo(this,"È disponibile la "+nuova.nome,15,Ui.TESTO),Ui.lp(0,Ui.WC,1)); r.addView(Ui.bottone(this,"Aggiorna",true,this::scaricaNuova)); avviso.addView(r,Ui.m(this,Ui.lp(Ui.MP,Ui.WC,0),0,12,0,0)); }
    private void scaricaNuova(){ if(nuova==null) return; try{ startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(nuova.url))); avviso.removeAllViews(); avviso.addView(Ui.nota(this,"La "+nuova.nome+" si sta scaricando nel browser. Quando ha finito, apri il file per installarla.")); avviso.addView(Ui.bottone(this,"Scarica di nuovo",false,this::scaricaNuova)); }catch(ActivityNotFoundException e){ Ui.avviso(this,"Aggiornamento","Non trovo un browser. Il file è qui:\n"+nuova.url); } }
    private void aggiorna(){ lista.removeAllViews(); List<Project> ps=Archivio.tutti(this); if(ps.isEmpty()) lista.addView(Ui.nota(this,"Qui trovi i montaggi salvati. Si salvano da soli a ogni modifica."));
        for(Project p:ps){ LinearLayout r=Ui.riga(this); r.setBackground(Ui.tocco(this,Ui.PIANO,12)); r.setPadding(Ui.dp(this,12),Ui.dp(this,10),0,Ui.dp(this,10)); ImageView im=new ImageView(this); im.setScaleType(ImageView.ScaleType.CENTER_CROP); im.setBackground(Ui.sf(this,Ui.PIANO2,8)); im.setClipToOutline(true); r.addView(im,new LinearLayout.LayoutParams(Ui.dp(this,72),Ui.dp(this,48)));
            Clip c=null; for(int k=0;k<3&&c==null;k++) if(!p.tracce[k].clip.isEmpty()) c=p.tracce[k].clip.get(0); if(c!=null){ Clip z=c; new Thread(()->{ android.graphics.Bitmap m=Media.fotogramma(getApplicationContext(),z,z.in,240); if(m!=null) runOnUiThread(()->im.setImageBitmap(m)); }).start(); }
            LinearLayout t=Ui.col(this); TextView n=Ui.testo(this,p.nome,16,Ui.TESTO); Ui.ellissi(n); t.addView(n); t.addView(Ui.testo(this,p.aw+":"+p.ah+"  "+Ui.tempo(p.durata())+"  "+new SimpleDateFormat("d MMM HH:mm",Locale.ITALY).format(new Date(p.modificato)),13,Ui.TENUE)); r.addView(t,Ui.m(this,Ui.lp(0,Ui.WC,1),12,0,4,0));
            r.addView(Ui.icona(this,R.drawable.ic_menu,"Altre azioni",()->azioni(p))); r.setOnClickListener(v->apri(p.id)); lista.addView(r,Ui.m(this,Ui.lp(Ui.MP,Ui.WC,0),0,4,0,4)); } }
    private void azioni(Project p){ new AlertDialog.Builder(this).setTitle(p.nome).setItems(new String[]{"Rinomina","Duplica","Elimina"},(d,i)->{ if(i==0) Ui.chiedi(this,"Nome del montaggio",p.nome,false,s->{ p.nome=s.trim().isEmpty()?p.nome:s.trim(); Archivio.salva(this,p); aggiorna(); }); else if(i==1){ Project q=p.copia(); q.id=Project.nuovoId(); q.nome=p.nome+" copia"; q.modificato=System.currentTimeMillis(); Archivio.salva(this,q); aggiorna(); } else new AlertDialog.Builder(this).setMessage("Eliminare «"+p.nome+"»? I video originali non vengono toccati.").setPositiveButton("Elimina",(x,y)->{ Archivio.elimina(this,p.id); aggiorna(); }).setNegativeButton("Annulla",null).show(); }).show(); }
    private void apri(String id){ startActivity(new Intent(this,EditorActivity.class).putExtra("id",id)); }
    private void nuovo(){ new AlertDialog.Builder(this).setTitle("Formato del video").setItems(Project.NOMI_FORMATI,(d,i)->{ Project p=new Project(); p.aw=Project.FORMATI[i][0]; p.ah=Project.FORMATI[i][1]; p.nome="Montaggio "+new SimpleDateFormat("d MMM HH.mm",Locale.ITALY).format(new Date()); Archivio.salva(this,p); apri(p.id); }).show(); }
    private void scegli(int c){ try{ startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*").addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),c); }catch(ActivityNotFoundException e){ Ui.toast(this,"Nessun selettore di file disponibile"); } }
    @Override protected void onActivityResult(int c,int r,Intent d){ if(r!=RESULT_OK||d==null||d.getData()==null) return; Uri u=d.getData(); try{ getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); }catch(SecurityException ignored){}
        new Thread(()->{ try{ Clip k=Media.leggi(this,u,false); Project p=new Project(); p.id="converti"; p.nome=k.nome.replaceAll("\\.[^.]*$",""); boolean g=k.rotSorgente%180!=0; p.aw=g?k.h:k.w; p.ah=g?k.w:k.h; p.tracce[0].clip.add(k); p.sistema(); Archivio.salva(this,p); runOnUiThread(()->startActivity(new Intent(this,EsportaActivity.class).putExtra("id",p.id))); }catch(Exception e){ runOnUiThread(()->Ui.avviso(this,"Video non leggibile",e.getMessage())); } }).start(); }
    static String dispositivo(Context c){ StringBuilder b=new StringBuilder("PeppeCut "+App.versione(c)+"\n"+Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+"\nCodec video in uscita: "); for(String m:Uscita.codecVideo()){ android.media.MediaCodecInfo i=Uscita.encoder(m,false); android.media.MediaCodecInfo.VideoCapabilities v=i.getCapabilitiesForType(m).getVideoCapabilities(); b.append("\n- ").append(Uscita.nomeCodec(m)).append(i.isHardwareAccelerated()?" (hardware)":" (software)").append(", fino a ").append(v.getSupportedWidths().getUpper()).append("×").append(v.getSupportedHeights().getUpper()); } return b.toString(); }
    private void info(){ String d=dispositivo(this); long[] n={0}; java.io.File[] f=AudioStore.cartella(this).listFiles(); if(f!=null) for(java.io.File x:f) n[0]+=x.length();
        LinearLayout l=Ui.col(this); int q=Ui.dp(this,22); l.setPadding(q,Ui.dp(this,10),q,Ui.dp(this,4)); l.addView(Ui.testo(this,d+"\n\nAudio preparato: "+Uscita.mb(n[0])+" (si può svuotare, si ricrea da solo)\n\nIdeazione: Giuseppe Madonia",14,Ui.TESTO)); ScrollView s=new ScrollView(this); s.addView(l); AlertDialog a=new AlertDialog.Builder(this).setTitle("Informazioni").setView(s).setNegativeButton("Chiudi",null).create();
        l.addView(Ui.bottone(this,"Cerca aggiornamenti",true,()->{ a.dismiss(); cercaAggiornamento(true); }),Ui.m(this,Ui.lp(Ui.MP,Ui.WC,0),0,16,0,8)); LinearLayout r=Ui.riga(this); r.addView(Ui.bottone(this,"Copia",false,()->copia(d)),Ui.lp(0,Ui.WC,1)); r.addView(Ui.bottone(this,"Svuota audio",false,()->{ AudioStore.get(this).svuota(); Ui.toast(this,"Audio svuotato"); a.dismiss(); }),Ui.m(this,Ui.lp(0,Ui.WC,1),8,0,0,0)); l.addView(r); a.show(); }
}
