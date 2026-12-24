package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import it.peppecut.model.Fx;
import java.util.List;

/** Catena degli effetti: rettangoli da toccare (scegliere) e trascinare (cambiare ordine). */
public class CatenaView extends View {
    public interface A { void scelto(int i); void ordine(); }
    private final List<Fx> l; private final A a; public int sel; private int dr=-1; private float dx,x0,ox; private boolean mosso; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    public CatenaView(Context c,List<Fx> l,int sel,A a){ super(c); this.l=l; this.a=a; this.sel=sel; setContentDescription("Catena degli effetti"); }
    private float bw(){ return Ui.dp(getContext(),118); } private float gap(){ return Ui.dp(getContext(),22); }
    @Override protected void onMeasure(int w,int h){ setMeasuredDimension((int)(l.size()*(bw()+gap())),Ui.dp(getContext(),60)); }
    @Override protected void onDraw(Canvas c){ for(int i=0;i<l.size();i++) if(i!=dr) box(c,i,i*(bw()+gap())); if(dr>=0) box(c,dr,dx-ox); }
    private void box(Canvas c,int i,float x){ Fx f=l.get(i); float t=Ui.dp(getContext(),4),h=getHeight()-t; p.setStyle(Paint.Style.FILL); p.setColor(i==dr?0xFF3A4149:Ui.SFONDO); float r=Ui.dp(getContext(),10); c.drawRoundRect(x,t,x+bw(),h,r,r,p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(getResources().getDisplayMetrics().density*(i==sel?1.6f:1)); p.setColor(i==sel?Ui.ACC:Ui.LINEA); c.drawRoundRect(x+2,t+2,x+bw()-2,h-2,r,r,p); p.setStyle(Paint.Style.FILL);
        p.setColor(f.on?Ui.TESTO:0xFF78818A); p.setTextSize(Ui.dp(getContext(),14)); p.setTextAlign(Paint.Align.CENTER); c.drawText(Fx.NOMI[f.tipo],x+bw()/2,getHeight()/2f+(f.on?Ui.dp(getContext(),5):-1),p); if(!f.on){ p.setTextSize(Ui.dp(getContext(),11)); c.drawText("spento",x+bw()/2,getHeight()/2f+Ui.dp(getContext(),15),p); }
        if(i<l.size()-1&&i!=dr){ p.setColor(Ui.TENUE); p.setStrokeWidth(Ui.dp(getContext(),2)); float y=getHeight()/2f,s=x+bw()+Ui.dp(getContext(),5),e=x+bw()+gap()-Ui.dp(getContext(),5); c.drawLine(s,y,e,y,p); c.drawLine(e-Ui.dp(getContext(),4),y-Ui.dp(getContext(),4),e,y,p); c.drawLine(e-Ui.dp(getContext(),4),y+Ui.dp(getContext(),4),e,y,p); } }
    @Override public boolean onTouchEvent(MotionEvent e){ int n=(int)(e.getX()/(bw()+gap())); switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: if(n<0||n>=l.size()) return false; dr=n; ox=e.getX()-n*(bw()+gap()); dx=x0=e.getX(); mosso=false; getParent().requestDisallowInterceptTouchEvent(true); invalidate(); return true;
        case MotionEvent.ACTION_MOVE: dx=e.getX(); if(Math.abs(dx-x0)>Ui.dp(getContext(),10)) mosso=true; if(mosso&&dr>=0){ int q=Math.max(0,Math.min(l.size()-1,Math.round((dx-ox)/(bw()+gap())))); if(q!=dr){ Fx s=l.get(sel); Fx f=l.remove(dr); l.add(q,f); dr=q; sel=l.indexOf(s); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); } } invalidate(); return true;
        case MotionEvent.ACTION_UP: performClick(); case MotionEvent.ACTION_CANCEL: int d=dr; dr=-1; invalidate(); if(mosso) a.ordine(); else if(d>=0){ sel=d; a.scelto(d); } return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
}
