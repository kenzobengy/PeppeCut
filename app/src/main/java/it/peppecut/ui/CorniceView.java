package it.peppecut.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Contorno del quadro: fuori è grigio, così si capisce dove finisce il video. Al cambio di formato il contorno si trasforma. */
public class CorniceView extends View {
    public static final int FUORI=0xFF343A41;
    private final RectF q=new RectF(),da=new RectF(),a=new RectF(); private float k=1; private ValueAnimator an; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private boolean prossima;
    public CorniceView(Context c){ super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    /** Il prossimo cambio di misura viene animato. */ public void anima(){ prossima=true; }
    public void quadro(float l,float t,float r,float b){ if(a.left==l&&a.top==t&&a.right==r&&a.bottom==b) return; boolean mossa=prossima&&!a.isEmpty(); prossima=false; if(an!=null) an.cancel(); da.set(mossa?(k<1?q:a):new RectF(l,t,r,b)); a.set(l,t,r,b); if(!mossa){ k=1; q.set(a); invalidate(); return; }
        k=0; an=ValueAnimator.ofFloat(0,1); an.setDuration(550); an.setInterpolator(new DecelerateInterpolator(1.6f)); an.addUpdateListener(v->{ k=(Float)v.getAnimatedValue(); q.set(m(da.left,a.left),m(da.top,a.top),m(da.right,a.right),m(da.bottom,a.bottom)); invalidate(); }); an.start(); }
    private float m(float x,float y){ return x+(y-x)*k; }
    @Override protected void onDraw(Canvas c){ if(a.isEmpty()) return; float w=getWidth(),h=getHeight(); p.setStyle(Paint.Style.FILL);
        if(k<1){ c.save(); c.clipOutRect(a); p.setColor(0xFF000000); c.drawRect(q,p); c.restore(); p.setColor(FUORI); c.drawRect(0,0,w,q.top,p); c.drawRect(0,q.bottom,w,h,p); c.drawRect(0,q.top,q.left,q.bottom,p); c.drawRect(q.right,q.top,w,q.bottom,p); }
        float s=Ui.dp(getContext(),k<1?3:1.2f); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s); p.setColor(k<1?Ui.ACC:0xFF8B949D); c.drawRect(Math.max(s/2,q.left-s/2),Math.max(s/2,q.top-s/2),Math.min(w-s/2,q.right+s/2),Math.min(h-s/2,q.bottom+s/2),p); }
}
