package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Sopra l'anteprima: trascina e pizzica l'elemento scelto (clip sovrapposta, titolo, filigrana). */
public class QuadroView extends View {
    public interface O { float[] rett(); /* cx,cy,w,h,angolo in pixel; null = niente */ void muovi(float dx,float dy,float scala,boolean fine); void tocco(float x,float y); }
    private final O o; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private final ScaleGestureDetector z; private float x,y,sx,sy; private boolean mosso,attivo; private float sc=1;
    public QuadroView(Context c,O o){ super(c); this.o=o; z=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){ public boolean onScale(ScaleGestureDetector g){ sc*=g.getScaleFactor(); return true; } }); setContentDescription("Anteprima"); }
    @Override protected void onDraw(Canvas c){ float[] r=o.rett(); if(r==null) return; c.save(); c.translate(r[0],r[1]); c.rotate(r[4]); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Ui.dp(getContext(),1.6f)); p.setColor(Ui.ACC); c.drawRect(-r[2]/2,-r[3]/2,r[2]/2,r[3]/2,p); p.setStyle(Paint.Style.FILL); float q=Ui.dp(getContext(),5); for(int i=0;i<4;i++) c.drawCircle((i%2==0?-1:1)*r[2]/2,(i<2?-1:1)*r[3]/2,q,p); c.restore(); }
    @Override public boolean onTouchEvent(MotionEvent e){ attivo=o.rett()!=null; z.onTouchEvent(e); switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: sx=x=e.getX(); sy=y=e.getY(); mosso=false; sc=1; return true;
        case MotionEvent.ACTION_POINTER_DOWN: mosso=true; return true;
        case MotionEvent.ACTION_POINTER_UP: { int i=e.getActionIndex()==0?1:0; x=e.getX(i); y=e.getY(i); return true; }
        case MotionEvent.ACTION_MOVE: if(!mosso&&Math.hypot(e.getX()-sx,e.getY()-sy)<Ui.dp(getContext(),8)) return true; if(!mosso){ mosso=true; x=e.getX(); y=e.getY(); return true; } if(attivo){ if(e.getPointerCount()==1) o.muovi(e.getX()-x,e.getY()-y,1,false); else if(sc!=1) o.muovi(0,0,sc,false); sc=1; x=e.getX(); y=e.getY(); invalidate(); } return true;
        case MotionEvent.ACTION_UP: if(!mosso){ performClick(); o.tocco(e.getX(),e.getY()); } else if(attivo) o.muovi(0,0,1,true); return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
}
