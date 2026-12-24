package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import it.peppecut.model.Clip;

/** Piccolo esempio in movimento di una transizione: dal riquadro A al riquadro B. */
public class TransView extends View {
    private final int tipo; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private static final int A=0xFF5C656E; private final int B=Ui.ACC;
    public TransView(Context c,int tipo){ super(c); this.tipo=tipo; }
    @Override protected void onDraw(Canvas c){ float w=getWidth(),h=getHeight(),q=Math.max(0,Math.min(1,(SystemClock.uptimeMillis()%2400-600)/1100f)),e=q*q*(3-2*q); Path r=new Path(); float g=Ui.dp(getContext(),4); r.addRoundRect(0,0,w,h,g,g,Path.Direction.CW); c.save(); c.clipPath(r); c.drawColor(Color.BLACK);
        switch(tipo){ case Clip.T_DISSOLVENZA: box(c,A,0,0,w,h,1); box(c,B,0,0,w,h,q); break; case Clip.T_NERO: if(q<.5f) box(c,A,0,0,w,h,1-q*2); else box(c,B,0,0,w,h,q*2-1); break; case Clip.T_SCORRI: box(c,A,-e*w,0,w-e*w,h,1); box(c,B,w-e*w,0,2*w-e*w,h,1); break; case Clip.T_TENDINA: box(c,A,0,0,w,h,1); box(c,B,0,0,w*e,h,1); break;
            default: box(c,A,0,0,w,h,1); float z=(.35f+.65f*e)/2; box(c,B,w/2-w*z,h/2-h*z,w/2+w*z,h/2+h*z,q); }
        c.restore(); if(isShown()) postInvalidateDelayed(33); }
    private void box(Canvas c,int col,float l,float t,float r,float b,float a){ p.setColor(col); p.setAlpha(Math.round(255*a)); c.drawRect(l,t,r,b,p); }
}
