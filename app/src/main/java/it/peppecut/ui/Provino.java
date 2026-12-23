package it.peppecut.ui;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import it.peppecut.R;
import it.peppecut.model.Clip;
import it.peppecut.video.Compositore;
import java.util.*;
import java.util.function.Consumer;

/** Anteprima con audio dei file scelti, prima di metterli nel montaggio: si ascoltano, si accorciano, si aggiungono o si scartano. */
public class Provino extends Dialog {
    private final Activity a; private final List<Clip> cs; private final List<Clip> buoni=new ArrayList<>(); private final Consumer<List<Clip>> fine; private int i; private final FrameLayout quadro; private final TextView nome,tempi; private final ImageView play; private final Tratto tratto; private final LinearLayout altri; private VideoView v; private boolean pronto,finito; private MediaPlayer mp;
    public Provino(Activity a,List<Clip> cs,Consumer<List<Clip>> fine){ super(a,android.R.style.Theme_Material_NoActionBar); this.a=a; this.cs=cs; this.fine=fine; LinearLayout l=Ui.col(a); l.setBackgroundColor(Ui.SFONDO); nome=Ui.testo(a,"",16,Ui.TESTO); Ui.ellissi(nome); nome.setPadding(Ui.dp(a,16),Ui.dp(a,14),Ui.dp(a,16),Ui.dp(a,10)); l.addView(nome); quadro=new FrameLayout(a); quadro.setBackgroundColor(0xFF0C0E10); l.addView(quadro,Ui.lp(Ui.MP,0,1));
        LinearLayout r=Ui.riga(a); play=Ui.icona(a,R.drawable.ic_play,"Riproduci",this::suona); r.addView(play); tratto=new Tratto(a); r.addView(tratto,Ui.lp(0,Ui.dp(a,56),1)); r.setPadding(Ui.dp(a,4),0,Ui.dp(a,14),0); l.addView(r); tempi=Ui.testo(a,"",13,Ui.TENUE); tempi.setGravity(Gravity.CENTER); l.addView(tempi,Ui.lp(Ui.MP,Ui.WC,0));
        LinearLayout b=Ui.riga(a); b.setPadding(Ui.dp(a,14),Ui.dp(a,12),Ui.dp(a,14),Ui.dp(a,8)); b.addView(Ui.bottone(a,"Scarta",false,()->avanti(false)),Ui.lp(0,Ui.WC,1)); b.addView(Ui.bottone(a,"Aggiungi",true,()->avanti(true)),Ui.m(a,Ui.lp(0,Ui.WC,1),10,0,0,0)); l.addView(b); altri=Ui.col(a); altri.setPadding(Ui.dp(a,14),0,Ui.dp(a,14),Ui.dp(a,14)); l.addView(altri); setContentView(l); getWindow().setLayout(Ui.MP,Ui.MP); setOnDismissListener(d->{ ferma(); if(!finito){ finito=true; fine.accept(buoni); } }); }
    @Override protected void onStart(){ super.onStart(); mostra(); }
    private Clip c(){ return cs.get(i); }
    private void mostra(){ ferma(); Clip c=c(); nome.setText((cs.size()>1?(i+1)+" di "+cs.size()+"   ":"")+c.nome); altri.removeAllViews(); if(cs.size()-i>1) altri.addView(Ui.bottone(a,"Aggiungi tutti i "+(cs.size()-i)+" rimasti",false,()->{ while(i<cs.size()) buoni.add(cs.get(i++)); dismiss(); })); quadro.removeAllViews(); boolean im=c.tipo==Clip.IMMAGINE; play.setVisibility(im?View.INVISIBLE:View.VISIBLE); tratto.setVisibility(im?View.INVISIBLE:View.VISIBLE); tempi.setText(im?"Immagine: 4 secondi, la durata si cambia nel montaggio":""); pronto=false;
        if(im){ ImageView v=new ImageView(a); v.setScaleType(ImageView.ScaleType.FIT_CENTER); quadro.addView(v); new Thread(()->{ try{ Bitmap b=Compositore.immagine(a,c.uri,1280); a.runOnUiThread(()->v.setImageBitmap(b)); }catch(Exception ignored){} }).start(); return; }
        tratto.set(c); v=new VideoView(a); v.setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); quadro.addView(v,new FrameLayout.LayoutParams(Ui.MP,Ui.WC,Gravity.CENTER)); if(c.tipo==Clip.AUDIO){ ImageView n=new ImageView(a); n.setImageResource(R.drawable.ic_audio); n.setColorFilter(Ui.TENUE); quadro.addView(n,new FrameLayout.LayoutParams(Ui.dp(a,96),Ui.dp(a,96),Gravity.CENTER)); }
        v.setOnPreparedListener(m->{ mp=m; pronto=true; m.seekTo(c.in/1000,MediaPlayer.SEEK_CLOSEST); suona(); }); v.setOnCompletionListener(m->stato()); v.setOnErrorListener((m,w,e)->{ pronto=false; tempi.setText("Anteprima non disponibile per questo file. Puoi aggiungerlo lo stesso."); return true; }); v.setOnClickListener(x->suona()); v.setVideoURI(Uri.parse(c.uri)); aggiornaTempi(); }
    private void suona(){ if(!pronto||v==null) return; if(v.isPlaying()) v.pause(); else { long t=v.getCurrentPosition()*1000L; if(t>=c().out-80_000||t<c().in-80_000) mp.seekTo(c().in/1000,MediaPlayer.SEEK_CLOSEST); v.start(); } stato(); quadro.post(giro); }
    private void stato(){ boolean s=v!=null&&pronto&&v.isPlaying(); play.setImageResource(s?R.drawable.ic_pausa:R.drawable.ic_play); play.setContentDescription(s?"Pausa":"Riproduci"); }
    private final Runnable giro=new Runnable(){ public void run(){ if(v==null||!pronto||!isShowing()) return; tratto.pos=v.getCurrentPosition()*1000L; if(v.isPlaying()&&tratto.pos>=c().out){ v.pause(); } tratto.invalidate(); stato(); if(v.isPlaying()) quadro.postDelayed(this,40); } };
    private void aggiornaTempi(){ Clip c=c(); tempi.setText("Da "+Ui.tempo(c.in)+" a "+Ui.tempo(c.out)+"   durata "+Ui.tempo(c.out-c.in)); }
    private void avanti(boolean si){ if(si) buoni.add(c()); if(++i>=cs.size()) dismiss(); else mostra(); }
    private void ferma(){ if(v!=null){ try{ v.stopPlayback(); }catch(RuntimeException ignored){} v=null; mp=null; pronto=false; } }
    void pausa(){ if(v!=null&&pronto&&v.isPlaying()){ v.pause(); stato(); } }

    /** Barra con inizio, fine e punto di ascolto. */
    private class Tratto extends View { Clip c; long pos; int presa; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); Tratto(Context x){ super(x); setContentDescription("Inizio e fine del pezzo da usare"); } void set(Clip c){ this.c=c; pos=c.in; invalidate(); }
        float d(float v){ return Ui.dp(getContext(),v); } float X(long t){ return d(14)+(getWidth()-d(28))*t/(float)Math.max(1,c.durSorgente); } long T(float x){ return (long)(Math.max(0,Math.min(1,(x-d(14))/(getWidth()-d(28))))*c.durSorgente); }
        @Override protected void onDraw(Canvas k){ if(c==null) return; float t=d(16),b=getHeight()-d(16); p.setColor(Ui.PIANO2); k.drawRoundRect(X(0),t,X(c.durSorgente),b,d(4),d(4),p); p.setColor(Ui.VIDEO); k.drawRect(X(c.in),t,X(c.out),b,p); p.setColor(Ui.ACC); k.drawRoundRect(X(c.in)-d(9),t-d(4),X(c.in)+d(1),b+d(4),d(3),d(3),p); k.drawRoundRect(X(c.out)-d(1),t-d(4),X(c.out)+d(9),b+d(4),d(3),d(3),p); p.setColor(Ui.TESTO); k.drawRect(X(pos)-d(1),t-d(6),X(pos)+d(1),b+d(6),p); }
        @Override public boolean onTouchEvent(MotionEvent e){ if(c==null) return false; long t=T(e.getX()); switch(e.getActionMasked()){ case MotionEvent.ACTION_DOWN: float a0=Math.abs(e.getX()-X(c.in)+d(5)),a1=Math.abs(e.getX()-X(c.out)-d(5)); presa=Math.min(a0,a1)<d(20)?(a0<a1?1:2):3; case MotionEvent.ACTION_MOVE: long m=Math.min(200_000,c.durSorgente/2); if(presa==1) pos=c.in=Math.max(0,Math.min(c.out-m,t)); else if(presa==2) pos=c.out=Math.min(c.durSorgente,Math.max(c.in+m,t)); else pos=t; if(pronto&&mp!=null) mp.seekTo(pos/1000,presa==3?MediaPlayer.SEEK_CLOSEST_SYNC:MediaPlayer.SEEK_CLOSEST); aggiornaTempi(); invalidate(); return true; case MotionEvent.ACTION_UP: performClick(); return true; } return true; }
        @Override public boolean performClick(){ return super.performClick(); } }
}
