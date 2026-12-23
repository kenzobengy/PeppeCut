package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Cornice di ritaglio sopra l'immagine intera: si trascinano angoli, lati o tutta la cornice. */
public class RitaglioView extends View {
    public interface A { void cambiato(float l,float t,float r,float b); }
    private final A a; private final RectF im=new RectF(); private float[] r={0,0,1,1}; private float prop; /* larghezza/altezza in pixel, 0 = libero */ private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); private int presa; private float ox,oy; private float[] or;
    public RitaglioView(Context c,float aspetto,float[] r,A a){ super(c); this.a=a; this.asp=aspetto; this.r=r.clone(); setContentDescription("Ritaglio"); } private final float asp;
    public float[] get(){ return r; }
    /** Blocca le proporzioni e adatta la cornice attuale. */
    public void proporzioni(float q){ prop=q; if(q>0){ float cx=(r[0]+r[2])/2,cy=(r[1]+r[3])/2,w=1,h=asp/q; if(h>1){ w=q/asp; h=1; } cx=Math.max(w/2,Math.min(1-w/2,cx)); cy=Math.max(h/2,Math.min(1-h/2,cy)); r=new float[]{cx-w/2,cy-h/2,cx+w/2,cy+h/2}; } a.cambiato(r[0],r[1],r[2],r[3]); invalidate(); }
    public void intero(){ r=new float[]{0,0,1,1}; prop=0; a.cambiato(0,0,1,1); invalidate(); }
    private void misura(){ float W=getWidth(),H=getHeight(),w=W,h=W/asp; if(h>H){ h=H; w=H*asp; } im.set((W-w)/2,(H-h)/2,(W+w)/2,(H+h)/2); } private float X(float v){ return im.left+v*im.width(); } private float Y(float v){ return im.top+v*im.height(); }
    @Override protected void onDraw(Canvas c){ misura(); float l=X(r[0]),t=Y(r[1]),d=X(r[2]),b=Y(r[3]); p.setStyle(Paint.Style.FILL); p.setColor(0x99000000); c.drawRect(im.left,im.top,im.right,t,p); c.drawRect(im.left,b,im.right,im.bottom,p); c.drawRect(im.left,t,l,b,p); c.drawRect(d,t,im.right,b,p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(0x88FFFFFF); for(int i=1;i<3;i++){ c.drawLine(l+(d-l)*i/3,t,l+(d-l)*i/3,b,p); c.drawLine(l,t+(b-t)*i/3,d,t+(b-t)*i/3,p); } p.setStrokeWidth(Ui.dp(getContext(),2)); p.setColor(Ui.ACC); c.drawRect(l,t,d,b,p);
        p.setStyle(Paint.Style.FILL); float q=Ui.dp(getContext(),7); for(float x:new float[]{l,d}) for(float y:new float[]{t,b}) c.drawCircle(in(x,q,getWidth()),in(y,q,getHeight()),q,p); if(prop==0){ float s=Ui.dp(getContext(),14),e=Ui.dp(getContext(),3); c.drawRoundRect((l+d)/2-s,t-e,(l+d)/2+s,t+e,e,e,p); c.drawRoundRect((l+d)/2-s,b-e,(l+d)/2+s,b+e,e,e,p); c.drawRoundRect(l-e,(t+b)/2-s,l+e,(t+b)/2+s,e,e,p); c.drawRoundRect(d-e,(t+b)/2-s,d+e,(t+b)/2+s,e,e,p); } }
    private static float in(float v,float q,float m){ return Math.max(q,Math.min(m-q,v)); }
    @Override public boolean onTouchEvent(MotionEvent e){ float x=e.getX(),y=e.getY(); switch(e.getActionMasked()){
        case MotionEvent.ACTION_DOWN: { float z=Ui.dp(getContext(),28); float l=X(r[0]),t=Y(r[1]),d=X(r[2]),b=Y(r[3]); boolean L=Math.abs(x-l)<z,R=Math.abs(x-d)<z&&(!L||Math.abs(x-d)<Math.abs(x-l)),T=Math.abs(y-t)<z,Bo=Math.abs(y-b)<z&&(!T||Math.abs(y-b)<Math.abs(y-t)); if(R) L=false; if(Bo) T=false; boolean dx=x>l-z&&x<d+z,dy=y>t-z&&y<b+z; presa=!dx||!dy?0:(L?1:0)|(R?2:0)|(T?4:0)|(Bo?8:0); if(presa==0&&x>l&&x<d&&y>t&&y<b) presa=16; if(prop>0&&(presa==1||presa==2||presa==4||presa==8)) presa=16; ox=x; oy=y; or=r.clone(); return presa!=0; }
        case MotionEvent.ACTION_MOVE: { float dx=(x-ox)/im.width(),dy=(y-oy)/im.height(),m=.06f; float[] n=or.clone(); if(presa==16){ dx=Math.max(-or[0],Math.min(1-or[2],dx)); dy=Math.max(-or[1],Math.min(1-or[3],dy)); n[0]+=dx; n[2]+=dx; n[1]+=dy; n[3]+=dy; }
            else { if((presa&1)!=0) n[0]=Math.max(0,Math.min(or[2]-m,or[0]+dx)); if((presa&2)!=0) n[2]=Math.min(1,Math.max(or[0]+m,or[2]+dx)); if((presa&4)!=0) n[1]=Math.max(0,Math.min(or[3]-m,or[1]+dy)); if((presa&8)!=0) n[3]=Math.min(1,Math.max(or[1]+m,or[3]+dy));
                if(prop>0){ float w=n[2]-n[0],h=w*asp/prop; boolean su=(presa&4)!=0; float mh=su?or[3]:1-or[1]; if(h>mh){ h=mh; w=h*prop/asp; } if((presa&1)!=0) n[0]=n[2]-w; else n[2]=n[0]+w; if(su) n[1]=n[3]-h; else n[3]=n[1]+h; } }
            r=n; invalidate(); return true; }
        case MotionEvent.ACTION_UP: performClick(); case MotionEvent.ACTION_CANCEL: a.cambiato(r[0],r[1],r[2],r[3]); return true; } return true; }
    @Override public boolean performClick(){ return super.performClick(); }
}
