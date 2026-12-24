package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import it.peppecut.audio.*;
import it.peppecut.model.Fx;
import java.util.function.Consumer;

/** Grafico dell'equalizzatore: spettro dal vivo prima (grigio) e dopo (ambra), curva e punti trascinabili. */
public class EqView extends View {
    private final Fx f; private final Mixer m; private final Consumer<Boolean> cb; public int sel=1; public Runnable scelta; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private final Fft fft=new Fft(4096); private final float[] w=Fft.hann(4096),re=new float[4096],im=new float[4096]; private final float[] a=new float[120],b=new float[120]; private boolean vivo; public java.util.function.BooleanSupplier suona=()->false;
    public EqView(Context c,Fx f,Mixer m,Consumer<Boolean> cb){ super(c); this.f=f; this.m=m; this.cb=cb; java.util.Arrays.fill(a,-90); java.util.Arrays.fill(b,-90); setContentDescription("Grafico equalizzatore"); }
    @Override protected void onMeasure(int x,int y){ int s=MeasureSpec.getSize(x); setMeasuredDimension(s,Math.max(Ui.dp(getContext(),170),Math.min(Ui.dp(getContext(),260),s*45/100))); }
    private static final double L0=Math.log(20),L1=Math.log(20000); private float X(double hz){ return (float)((Math.log(hz)-L0)/(L1-L0)*getWidth()); } private double F(float x){ return Math.exp(L0+(L1-L0)*x/getWidth()); }
    private float Y(double db){ return (float)(getHeight()*(.5-db/40)); }
    private void sp(Mixer.Anello r,float[] o){ r.leggi(re); for(int i=0;i<4096;i++){ re[i]*=w[i]; im[i]=0; } fft.run(re,im,false); for(int i=0;i<o.length;i++){ double f0=Math.exp(L0+(L1-L0)*i/o.length),f1=Math.exp(L0+(L1-L0)*(i+1)/o.length); int k0=Math.max(1,(int)(f0*4096/48000)),k1=Math.max(k0,(int)(f1*4096/48000)); double s=0; for(int k=k0;k<=k1&&k<2048;k++) s=Math.max(s,re[k]*re[k]+im[k]*im[k]); double hz=(f0+f1)/2; float d=(float)(10*Math.log10(s/(1024.0*1024)+1e-10)+3*Math.log(hz/1000)/Math.log(2)); o[i]=d>o[i]?d:Math.max(-90,o[i]-1.6f); } }
    private void spettro(Canvas c,float[] o,int col,boolean pieno){ Path q=new Path(); for(int i=0;i<o.length;i++){ float x=getWidth()*(i+.5f)/o.length,y=getHeight()*(1-Math.max(0,Math.min(1,(o[i]+80)/75))); if(i==0) q.moveTo(0,y); q.lineTo(x,y); } if(pieno){ q.lineTo(getWidth(),getHeight()); q.lineTo(0,getHeight()); q.close(); p.setStyle(Paint.Style.FILL); } else { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Ui.dp(getContext(),1.2f)); } p.setColor(col); c.drawPath(q,p); }
    @Override protected void onDraw(Canvas c){
        c.drawColor(0xFF181B1F); if(suona.getAsBoolean()){ sp(m.pre,a); sp(m.post,b); } spettro(c,a,0xFF3A4149,true); spettro(c,b,Ui.velo(0x99),false);
        p.setStyle(Paint.Style.FILL); p.setTextSize(Ui.dp(getContext(),10)); for(int hz:new int[]{50,100,200,500,1000,2000,5000,10000}){ p.setColor(0xFF2B3036); c.drawRect(X(hz),0,X(hz)+1,getHeight(),p); p.setColor(Ui.TENUE); c.drawText(hz>=1000?hz/1000+"k":""+hz,X(hz)+4,getHeight()-6,p); }
        for(int d=-12;d<=12;d+=6){ p.setColor(d==0?0xFF4A525A:0xFF2B3036); c.drawRect(0,Y(d),getWidth(),Y(d)+1,p); p.setColor(Ui.TENUE); if(d!=0) c.drawText((d>0?"+":"")+d,4,Y(d)-3,p); }
        Path q=new Path(); for(int x=0;x<=getWidth();x+=Math.max(2,getWidth()/200)){ float y=Y(Math.max(-24,Math.min(24,Biquad.rispostaDb(f.bande,F(x),48000)))); if(x==0) q.moveTo(x,y); else q.lineTo(x,y); } p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Ui.dp(getContext(),2.2f)); p.setColor(Ui.TESTO); c.drawPath(q,p);
        for(int i=0;i<f.bande.size();i++){ Fx.Banda z=f.bande.get(i); p.setStyle(Paint.Style.FILL); p.setColor(!z.on?0xFF6B737B:i==sel?Ui.ACC:Ui.TESTO); float y=Y(z.tipo>=Fx.TAGLIABASSI?0:z.g); c.drawCircle(X(z.f),y,Ui.dp(getContext(),i==sel?11:9),p); p.setColor(0xFF14171A); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(Ui.dp(getContext(),11)); c.drawText(""+(i+1),X(z.f),y+Ui.dp(getContext(),4),p); p.setTextAlign(Paint.Align.LEFT); }
        if(isAttachedToWindow()) postInvalidateDelayed(suona.getAsBoolean()?33:200); }
    @Override public boolean onTouchEvent(MotionEvent e){ switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: { float d=Ui.dp(getContext(),32); int v=-1; for(int i=0;i<f.bande.size();i++){ Fx.Banda z=f.bande.get(i); float q=(float)Math.hypot(X(z.f)-e.getX(),Y(z.tipo>=Fx.TAGLIABASSI?0:z.g)-e.getY()); if(q<d){ d=q; v=i; } } if(v<0) return false; getParent().requestDisallowInterceptTouchEvent(true); sel=v; vivo=false; if(scelta!=null) scelta.run(); return true; }
        case MotionEvent.ACTION_MOVE: { Fx.Banda z=f.bande.get(sel); if(!z.on) z.on=true; z.f=(float)Math.max(20,Math.min(20000,F(e.getX()))); if(z.tipo<Fx.TAGLIABASSI){ float g=(.5f-e.getY()/getHeight())*40; g=Math.max(-18,Math.min(18,g)); z.g=Math.abs(g)<.4f?0:Math.round(g*2)/2f; } vivo=true; cb.accept(false); return true; }
        case MotionEvent.ACTION_UP: performClick(); case MotionEvent.ACTION_CANCEL: if(vivo) cb.accept(true); if(scelta!=null) scelta.run(); return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
}
