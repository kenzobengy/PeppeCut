package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import it.peppecut.audio.Mixer;
import it.peppecut.model.Project;
import java.util.function.*;

/** Un canale del mixer: cursore verticale e livello in movimento. canale = Project.NT è il volume generale. */
public class MixerView extends View {
    private final int k; private final Mixer m; private final Supplier<Float> leggi; private final BiConsumer<Float,Boolean> scrivi; private final BooleanSupplier suona; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private float liv=-60,picco=-60; private int fermo; private float oy,ov; private long ultimo;
    public MixerView(Context c,int canale,String nome,Mixer m,Supplier<Float> l,BiConsumer<Float,Boolean> s,BooleanSupplier suona){ super(c); k=canale; this.m=m; leggi=l; scrivi=s; this.suona=suona; setContentDescription("Volume "+nome); }
    private float d(float v){ return Ui.dp(getContext(),v); }
    // posizione 0..1: 0,75 = 0 dB, in alto +6 dB
    static float pos(float vol){ if(vol<=.001f) return 0; double db=20*Math.log10(vol); return (float)Math.max(0,Math.min(1,db>=-20?.35+(db+20)/26*.65:.35*Math.pow(10,(db+20)/20))); }
    static float vol(float x){ if(x<=.01f) return 0; double db=x>=.35?-20+(x-.35)/.65*26:-20+20*Math.log10(x/.35); return (float)Math.min(2,Math.pow(10,db/20)); }
    private float Y(float x){ return getHeight()-d(12)-x*(getHeight()-d(24)); }
    @Override protected void onDraw(Canvas c){
        float v=m.livelli[k]; m.livelli[k]=0; float db=(float)(20*Math.log10(v+1e-4)); if(!suona.getAsBoolean()) db=-60; liv=Math.max(db,liv-1.8f); if(db>=picco){ picco=db; fermo=0; } else if(++fermo>30) picco=Math.max(-60,picco-1.5f);
        float x=getWidth()/2f; p.setColor(0xFF14171A); c.drawRoundRect(x-d(3),Y(1),x+d(3),Y(0),d(3),d(3),p); for(int t:new int[]{6,0,-6,-12,-20,-40}){ float y=Y(pos((float)Math.pow(10,t/20.0))); p.setColor(t==0?Ui.TENUE:0xFF454D55); c.drawRect(x-d(13),y,x-d(6),y+d(1),p); }
        float mx=x+d(16); p.setColor(0xFF14171A); c.drawRect(mx,Y(1),mx+d(7),Y(0),p); float y0=Y(0),yl=Y(liv(liv)); p.setColor(0xFF6FAF87); c.drawRect(mx,yl,mx+d(7),y0,p); if(liv>-6){ p.setColor(Ui.ACC); c.drawRect(mx,yl,mx+d(7),Math.max(yl,Y(liv(-6))),p); } if(liv>-.5f){ p.setColor(Ui.ROSSO); c.drawRect(mx,yl,mx+d(7),Math.max(yl,Y(liv(-.5f))),p); } p.setColor(picco>-.5f?Ui.ROSSO:Ui.TESTO); if(picco>-55) c.drawRect(mx,Y(liv(picco)),mx+d(7),Y(liv(picco))+d(1.5f),p);
        float yk=Y(pos(leggi.get())); p.setColor(k==Project.NT?Ui.ACC:Ui.TESTO); c.drawRoundRect(x-d(12),yk-d(10),x+d(12),yk+d(10),d(4),d(4),p); p.setColor(0xFF14171A); c.drawRect(x-d(8),yk-d(1),x+d(8),yk+d(1),p);
        if(isAttachedToWindow()) postInvalidateDelayed(suona.getAsBoolean()?33:250); }
    private static float liv(float db){ return pos((float)Math.pow(10,Math.min(6,db)/20)); }
    @Override public boolean onTouchEvent(MotionEvent e){ switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: getParent().requestDisallowInterceptTouchEvent(true); if(e.getEventTime()-ultimo<300){ ultimo=0; scrivi.accept(1f,true); oy=-1; invalidate(); return true; } ultimo=e.getEventTime(); oy=e.getY(); ov=pos(leggi.get()); return true;
        case MotionEvent.ACTION_MOVE: if(oy<0) return true; float x=Math.max(0,Math.min(1,ov+(oy-e.getY())/(getHeight()-d(24)))); if(Math.abs(x-pos(1))<.02f) x=pos(1); if(Math.abs(e.getY()-oy)>d(3)){ scrivi.accept(vol(x),false); invalidate(); } return true;
        case MotionEvent.ACTION_UP: performClick(); case MotionEvent.ACTION_CANCEL: if(oy>=0&&Math.abs(e.getY()-oy)>d(3)) scrivi.accept(leggi.get(),true); return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
    static String db(float v){ return v<=.001f?"-∞":String.format(java.util.Locale.ITALY,"%+.1f",20*Math.log10(v)); }
}
