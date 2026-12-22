package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import it.peppecut.model.Look;
import java.util.*;

/** Editor della curva: tocca per aggiungere un punto, trascina per spostarlo, doppio tocco per toglierlo. */
public class CurveView extends View {
    public interface A { void cambiata(boolean fine); }
    private List<float[]> l; private int col=-1,att=-1; private final A a; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private long ultimo; private float ux,uy;
    public CurveView(Context c,A a){ super(c); this.a=a; setContentDescription("Curva dei toni"); }
    public void set(List<float[]> l,int col){ this.l=l; this.col=col; att=-1; invalidate(); }
    @Override protected void onMeasure(int w,int h){ int s=Math.min(MeasureSpec.getSize(w),Ui.dp(getContext(),300)); setMeasuredDimension(s,(int)(s*.8f)); }
    private float m(){ return Ui.dp(getContext(),14); } private float X(float x){ return m()+x*(getWidth()-2*m()); } private float Y(float y){ return getHeight()-m()-y*(getHeight()-2*m()); }
    @Override protected void onDraw(Canvas c){ p.setStyle(Paint.Style.FILL); p.setColor(0xFF181B1F); c.drawRect(X(0),Y(1),X(1),Y(0),p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(0xFF353B42); for(int i=0;i<=4;i++){ c.drawLine(X(i/4f),Y(0),X(i/4f),Y(1),p); c.drawLine(X(0),Y(i/4f),X(1),Y(i/4f),p); } c.drawLine(X(0),Y(0),X(1),Y(1),p);
        float[] t=Look.tabella(l); Path q=new Path(); for(int i=0;i<256;i+=3){ if(i==0) q.moveTo(X(0),Y(t[0])); else q.lineTo(X(i/255f),Y(t[i])); } p.setColor(col); p.setStrokeWidth(Ui.dp(getContext(),2)); c.drawPath(q,p);
        for(int i=0;i<l.size();i++){ p.setStyle(Paint.Style.FILL); p.setColor(i==att?Ui.ACC:col); c.drawCircle(X(l.get(i)[0]),Y(l.get(i)[1]),Ui.dp(getContext(),i==att?8:6),p); } }
    @Override public boolean onTouchEvent(MotionEvent e){ float x=(e.getX()-m())/(getWidth()-2*m()),y=1-(e.getY()-m())/(getHeight()-2*m()); x=Math.max(0,Math.min(1,x)); y=Math.max(0,Math.min(1,y));
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: getParent().requestDisallowInterceptTouchEvent(true); int v=-1; float d=Ui.dp(getContext(),26); for(int i=0;i<l.size();i++){ float q=(float)Math.hypot(X(l.get(i)[0])-e.getX(),Y(l.get(i)[1])-e.getY()); if(q<d){ d=q; v=i; } }
                boolean dop=e.getEventTime()-ultimo<320&&Math.hypot(e.getX()-ux,e.getY()-uy)<Ui.dp(getContext(),30); ultimo=dop?0:e.getEventTime(); ux=e.getX(); uy=e.getY();
                if(dop&&v>0&&v<l.size()-1){ l.remove(v); att=-1; a.cambiata(true); invalidate(); return false; }
                if(v<0&&l.size()<12){ int i=0; while(i<l.size()&&l.get(i)[0]<x) i++; if(i==0) v=0; else if(i==l.size()) v=l.size()-1; else { l.add(i,new float[]{x,y}); v=i; } } att=v; invalidate(); return true;
            case MotionEvent.ACTION_MOVE: if(att<0) return true; float lo=att==0?0:l.get(att-1)[0]+.02f,hi=att==l.size()-1?1:l.get(att+1)[0]-.02f; l.get(att)[0]=Math.max(lo,Math.min(hi,x)); l.get(att)[1]=y; a.cambiata(false); invalidate(); return true;
            case MotionEvent.ACTION_UP: performClick(); case MotionEvent.ACTION_CANCEL: a.cambiata(true); return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
}
