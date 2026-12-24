package it.peppecut.ui;

import android.content.Context;
import android.graphics.*;
import android.util.LruCache;
import android.view.*;
import android.widget.OverScroller;
import it.peppecut.audio.Pcm;
import it.peppecut.model.*;
import it.peppecut.video.*;
import java.util.*;
import java.util.concurrent.*;

/** Linea del tempo. La riga di riproduzione resta ferma al centro e il montaggio scorre sotto. */
public class TimelineView extends View {
    public interface A { void scorri(long us); void scelto(String clip,String titolo); void traccia(int k); void modificato(); }
    private final A a; private Project p; private long pos; public String sel,selT; /** Transizione scelta: la clip che entra. */ public String selG; private float pxs; // pixel al secondo
    private final Paint q=new Paint(Paint.ANTI_ALIAS_FLAG); private final ScaleGestureDetector zoom; private final OverScroller sc; private VelocityTracker vt;
    private static final ExecutorService EX=Executors.newSingleThreadExecutor(r->{ Thread t=new Thread(r,"miniature"); t.setDaemon(true); return t; });
    private static final LruCache<String,Bitmap> MINI=new LruCache<String,Bitmap>(24<<20){ protected int sizeOf(String k,Bitmap b){ return b.getByteCount(); } }; private static final Set<String> CHIESTE=ConcurrentHashMap.newKeySet();
    private int[] ORDINE={-1,2,1,0,3,4}; // righe dall'alto: titoli, video 3, 2, 1, poi le tracce audio (ne compare sempre una libera)
    private static final int NIENTE=0,ATTESA=1,SCORRI=2,SPOSTA=3,TAGLIO_SX=4,TAGLIO_DX=5,ZOOM=6,DISS_SX=7,DISS_DX=8,TRANS_SX=9,TRANS_DX=10; private int modo; private float x0,y0,xu,yu; private long posIni; private Clip dc; private Titolo dt; private long oStart,oIn,oOut,oDur; private int oTr,dTr; private long dStart; private boolean cambiato;

    public TimelineView(Context c,A a){ super(c); this.a=a; pxs=d(46); sc=new OverScroller(c); setContentDescription("Linea del tempo");
        zoom=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){ public boolean onScale(ScaleGestureDetector g){ pxs=Math.max(d(1.2f),Math.min(d(500),pxs*g.getScaleFactor())); invalidate(); return true; } }); }
    private float d(float v){ return v*getResources().getDisplayMetrics().density; }
    private float testa(){ return d(46); } private float centro(){ return testa()+(getWidth()-testa())*.42f; }
    private float X(long us){ return centro()+(us-pos)/1e6f*pxs; } private long T(float x){ return pos+(long)((x-centro())/pxs*1e6); }
    private float regola(){ return d(20); } private float hr(int r){ float u=(getHeight()-regola())/(ORDINE.length+.6f); return ORDINE[r]==0?u*1.6f:u; } private float yr(int r){ float y=regola(); for(int i=0;i<r;i++) y+=hr(i); return y; } private int rigaDi(int tr){ for(int i=0;i<ORDINE.length;i++) if(ORDINE[i]==tr) return i; return 0; } private int rigaA(float y){ for(int i=0;i<ORDINE.length;i++) if(y<yr(i)+hr(i)) return i; return ORDINE.length-1; }
    /** Dissolvenza audio trascinabile: posizione della maniglia rotonda. */
    private float dx0(Clip z){ return X(z.start)+d(24)+z.aIn/1e6f*pxs; } private float dx1(Clip z){ return X(z.fine())-d(24)-z.aOut/1e6f*pxs; } private boolean spazio(Clip z){ return z.durata()/1e6f*pxs>d(90); }
    private void righe(){ int n=2; for(int k=Project.NV;k<Project.NT;k++) if(!p.tracce[k].clip.isEmpty()) n=Math.max(n,Math.min(Project.NT-Project.NV,k-Project.NV+2)); if(ORDINE.length!=4+n){ int[] o=new int[4+n]; o[0]=-1; o[1]=2; o[2]=1; o[3]=0; for(int i=0;i<n;i++) o[4+i]=Project.NV+i; ORDINE=o; } }
    public void set(Project p){ this.p=p; righe(); invalidate(); } public void posizione(long us){ pos=us; if(modo<SPOSTA) invalidate(); }
    public void adatta(){ if(p!=null&&p.durata()>0&&getWidth()>0) pxs=Math.max(d(1.2f),Math.min(d(60),(getWidth()-testa())*.55f/(p.durata()/1e6f))); invalidate(); }
    @Override protected void onMeasure(int w,int h){ int m=(int)d(236); setMeasuredDimension(MeasureSpec.getSize(w),MeasureSpec.getMode(h)==MeasureSpec.EXACTLY?MeasureSpec.getSize(h):MeasureSpec.getMode(h)==MeasureSpec.AT_MOST?Math.min(m,MeasureSpec.getSize(h)):m); }

    @Override protected void onDraw(Canvas c){
        c.drawColor(Ui.SFONDO); if(p==null) return; if(modo<SPOSTA) righe(); q.setStyle(Paint.Style.FILL);
        for(int r=0;r<ORDINE.length;r++){ q.setColor(0xFF1A1E22); c.drawRect(testa(),yr(r)+d(1.5f),getWidth(),yr(r)+hr(r)-d(1.5f),q); }
        c.save(); c.clipRect(testa(),0,getWidth(),getHeight()); float st=1; for(float s:new float[]{.1f,.2f,.5f,1,2,5,10,15,30,60,120,300,600}){ st=s; if(s*pxs>d(58)) break; }
        q.setTextSize(d(10)); q.setTextAlign(Paint.Align.LEFT); long i0=(long)Math.max(0,Math.floor(T(testa())/1e6/st)); for(long i=i0;;i++){ float x=X((long)(i*(double)st*1e6)); if(x>getWidth()) break; q.setColor(0xFF4A525A); c.drawRect(x,regola()-d(6),x+1,regola(),q); q.setColor(Ui.TENUE); int s=(int)(i*st); c.drawText(st<1?String.format(Locale.ITALY,"%.1f",i*st):s/60+":"+(s%60<10?"0":"")+s%60,x+d(3),regola()-d(6),q); }
        for(int k=0;k<Project.NT;k++){ int r=rigaDi(k); List<Clip> l=p.tracce[k].clip; for(int i=0;i<l.size();i++){ Clip z=l.get(i); if(z==dc&&modo==SPOSTA) continue; clip(c,z,z.start,r,p.tracce[k].muta||z.muto); } }
        for(int k=0;k<Project.NV;k++) for(int i=1;i<p.tracce[k].clip.size();i++) raccordo(c,k,i);
        Clip sc2=p.trova(sel); if(sc2!=null&&!(sc2==dc&&modo==SPOSTA)){ int r=rigaDi(p.tracciaDi(sc2)); bordo(c,X(sc2.start),X(sc2.fine()),yr(r)+d(2),yr(r)+hr(r)-d(2)); if(sc2.tipo==Clip.AUDIO&&spazio(sc2)) for(float x:new float[]{dx0(sc2),dx1(sc2)}){ float y=yr(r)+hr(r)/2; q.setColor(Ui.INCHIOSTRO); c.drawCircle(x,y,d(9),q); q.setColor(Ui.ACC); c.drawCircle(x,y,d(7),q); } }
        for(Titolo t:p.titoli){ long s=t==dt&&modo==SPOSTA?dStart:t.start; blocco(c,X(s),X(s+t.dur),0,Ui.TIT,t.testo.replace('\n',' '),t.id.equals(selT)); }
        if(dc!=null&&modo==SPOSTA){ q.setAlpha(255); clip(c,dc,dStart,rigaDi(dTr),false); if(dTr==0){ float x=X(inizioInserimento(indiceInserimento())); q.setColor(Ui.ACC); c.drawRect(x-d(2),yr(3),x+d(2),yr(3)+hr(3),q); } }
        c.restore();
        q.setColor(0xFF171A1E); c.drawRect(0,0,testa(),getHeight(),q); q.setTextAlign(Paint.Align.CENTER); for(int r=0;r<ORDINE.length;r++){ int k=ORDINE[r]; q.setColor(k>=0&&p.tracce[k].muta?Ui.ROSSO:Ui.TENUE); q.setTextSize(d(12)); float y=yr(r)+hr(r)/2+d(4); c.drawText(k<0?"T":k<3?"V"+(k+1):"A"+(k-2),testa()/2,k>=0&&!p.tracce[k].catena.isEmpty()?y-d(4):y,q); if(k>=0&&!p.tracce[k].catena.isEmpty()){ q.setColor(Ui.ACC); q.setTextSize(d(9)); c.drawText("effetti",testa()/2,y+d(6),q); } }
        q.setColor(Ui.TESTO); c.drawRect(centro()-d(1),0,centro()+d(1),getHeight(),q); q.setColor(Ui.TESTO); Path t=new Path(); t.moveTo(centro()-d(6),0); t.lineTo(centro()+d(6),0); t.lineTo(centro(),d(8)); t.close(); c.drawPath(t,q);
        if(p.durata()==0){ q.setColor(Ui.TENUE); q.setTextSize(d(14)); q.setTextAlign(Paint.Align.CENTER); c.drawText("Tocca «Importa» per cominciare",(getWidth()+testa())/2,yr(3)+hr(3)/2+d(5),q); }
        if(sc.computeScrollOffset()){ long n=(long)(sc.getCurrX()/pxs*1e6); a.scorri(Math.max(0,Math.min(n,p.durata()))); postInvalidateOnAnimation(); }
    }
    private void blocco(Canvas c,float x0,float x1,int r,int col,String s,boolean on){ if(x1<testa()||x0>getWidth()) return; float t=yr(r)+d(2),b=yr(r)+hr(r)-d(2); q.setStyle(Paint.Style.FILL); q.setColor(col); c.drawRoundRect(x0,t,Math.max(x0+2,x1-1),b,d(5),d(5),q); c.save(); c.clipRect(Math.max(x0,testa())+d(4),t,x1-d(4),b); q.setColor(Ui.TESTO); q.setTextSize(d(11)); q.setTextAlign(Paint.Align.LEFT); c.drawText(s,Math.max(x0,testa())+d(on?16:7),(t+b)/2+d(4),q); c.restore(); if(on) bordo(c,x0,x1,t,b); }
    private void bordo(Canvas c,float x0,float x1,float t,float b){ q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d(2)); q.setColor(Ui.ACC); c.drawRoundRect(x0,t,x1,b,d(5),d(5),q); q.setStyle(Paint.Style.FILL); c.drawRoundRect(x0-d(2),t,x0+d(10),b,d(4),d(4),q); c.drawRoundRect(x1-d(10),t,x1+d(2),b,d(4),d(4),q); q.setColor(Ui.INCHIOSTRO); float m=(t+b)/2; c.drawRect(x0+d(3.5f),m-d(6),x0+d(5),m+d(6),q); c.drawRect(x1-d(5),m-d(6),x1-d(3.5f),m+d(6),q); }
    private void clip(Canvas c,Clip z,long s,int r,boolean muto){
        float x0=X(s),x1=X(s+z.durata()); if(x1<testa()||x0>getWidth()) return; float t=yr(r)+d(2),b=yr(r)+hr(r)-d(2); boolean on=z.id.equals(sel); q.setStyle(Paint.Style.FILL); q.setColor(z.tipo==Clip.AUDIO?Ui.AUDIO:Ui.VIDEO); c.save(); Path cp=new Path(); cp.addRoundRect(x0,t,Math.max(x0+2,x1-1),b,d(5),d(5),Path.Direction.CW); c.clipPath(cp); c.drawPaint(q);
        float hv=z.tipo==Clip.AUDIO?0:ORDINE[r]==0&&z.haAudio&&z.gruppo.isEmpty()?(b-t)*.66f:b-t;
        if(hv>0){ boolean g=(z.rotSorgente%180)!=0; float ar=(g?z.h:z.w)/(float)Math.max(1,g?z.w:z.h); float w=Math.max(d(14),hv*ar); double sec=w/pxs*z.velocita; double q2=Math.pow(2,Math.ceil(Math.log(Math.max(.25,sec))/Math.log(2))); Rect sr=new Rect(); RectF ds=new RectF(); q.setAlpha(255);
            for(float x=x0+w*(float)Math.max(0,Math.floor((testa()-x0)/w));x<Math.min(x1,getWidth());x+=w){ long us=z.in+(long)((x-x0)/pxs*1e6*z.velocita); long uq=z.tipo==Clip.IMMAGINE?0:(long)(Math.floor(us/1e6/q2)*q2*1e6); Bitmap m=mini(z,uq); if(m!=null){ sr.set(0,0,m.getWidth(),m.getHeight()); ds.set(x,t,x+w,t+hv); c.drawBitmap(m,sr,ds,null); } } }
        if(z.haAudio&&z.tipo!=Clip.IMMAGINE&&(hv<b-t||z.tipo==Clip.AUDIO)){ float at=t+hv,ah=b-at; Pcm pc=AudioStore.get(getContext()).pcm(z.uri); if(pc!=null){ q.setColor(muto?0xFF6B737B:z.tipo==Clip.AUDIO?0xFFA9D3BE:0xFFB9CEE0); float px=Math.max(1,d(1)); for(float x=Math.max(x0,testa());x<Math.min(x1,getWidth());x+=px*1.5f){ long us=z.in+(long)((x-x0)/pxs*1e6*z.velocita),ue=us+(long)(px*1.5/pxs*1e6*z.velocita); int i=(int)(us/10_000),e=(int)(ue/10_000),m=0; for(int k=i;k<=e;k+=Math.max(1,(e-i)/12)) if(k>=0&&k<pc.picchi.length) m=Math.max(m,pc.picchi[k]); float h=ah*.92f*(float)Math.min(1,Math.sqrt(m/127f)*Math.min(1.3,z.volume)); c.drawRect(x,at+(ah-h)/2,x+px,at+(ah+h)/2,q); } }
            else { q.setColor(Ui.TESTO); q.setTextSize(d(10)); q.setTextAlign(Paint.Align.LEFT); String er=AudioStore.get(getContext()).errore(z.uri); Integer pr=AudioStore.get(getContext()).progresso.get(z.uri); c.drawText(er!=null?"audio non leggibile":"audio "+(pr==null?0:pr)+"%",Math.max(x0,testa())+d(14),at+ah/2+d(4),q); } }
        dissolvi(c,x0,x1,t,b,Math.max(z.vIn,z.aIn),Math.max(z.vOut,z.aOut)); StringBuilder e=new StringBuilder(); if(Math.abs(z.velocita-1)>.01) e.append(String.format(Locale.ITALY,"%.2g× ",z.velocita)); if(z.stab) e.append("stab "); if(!z.look.neutro()) e.append("colore "); if(muto&&(z.tipo==Clip.AUDIO||z.gruppo.isEmpty())) e.append("muto"); if(z.tipo==Clip.AUDIO) e.insert(0,z.nome+" "); if(e.length()>0){ q.setTextSize(d(10)); q.setTextAlign(Paint.Align.LEFT); float tx=Math.max(x0,testa())+d(on?15:6),w=q.measureText(e.toString()); q.setColor(0x99000000); c.drawRect(tx-d(3),t+d(2),tx+w+d(3),t+d(15),q); q.setColor(Ui.TESTO); c.drawText(e.toString(),tx,t+d(12),q); }
        if(!z.gruppo.isEmpty()&&!(on&&z.tipo==Clip.AUDIO)) lucchetto(c,Math.min(x1,getWidth())-d(on?26:15),t+d(9),z.legato);
        c.restore(); if(on) bordo(c,x0,x1,t,b);
    }
    /** Rettangolo della transizione tra la clip i e quella prima: {sinistra, destra}. Largo quanto dura, ma sempre abbastanza da toccarlo. */
    private float[] rettG(int k,int i){ Clip z=p.tracce[k].clip.get(i); long td=p.transEffettiva(k,i); float m=X(z.start+td/2),w=Math.max(d(13),td/2e6f*pxs); return new float[]{m-w,m+w}; }
    private void raccordo(Canvas c,int k,int i){ Clip z=p.tracce[k].clip.get(i); boolean cerca=mira>0&&p.giunto(k,i),qui=cerca&&k==miraK&&i==miraI; if(z.trans==0&&!cerca||modo==SPOSTA&&(z==dc||p.tracce[k].clip.get(i-1)==dc)) return; int r=rigaDi(k); float[] g=rettG(k,i); if(g[1]<testa()||g[0]>getWidth()) return; float t=yr(r)+d(2),b=yr(r)+hr(r)-d(2),m=(g[0]+g[1])/2; RectF f=new RectF(g[0],t,g[1],b);
        if(z.trans!=0){ q.setStyle(Paint.Style.FILL); q.setColor(Ui.TRANS); q.setAlpha(235); c.drawRoundRect(f,d(4),d(4),q); q.setColor(Ui.TESTO); float y=(t+b)/2,o=d(6); String n=Clip.TRANSIZIONI[Math.min(z.trans,5)]; q.setTextSize(d(11)); q.setTextAlign(Paint.Align.CENTER); boolean ampio=q.measureText(n)+d(12)<g[1]-g[0]; if(ampio) y-=d(6); Path x=new Path(); x.moveTo(m-o,y-o); x.lineTo(m+o,y+o); x.lineTo(m+o,y-o); x.lineTo(m-o,y+o); x.close(); c.drawPath(x,q); if(ampio) c.drawText(n,m,y+d(20),q); if(z.id.equals(selG)&&mira==0) bordo(c,g[0],g[1],t,b); }
        if(cerca){ if(qui) f.inset(-d(5),0); q.setStyle(Paint.Style.FILL); q.setColor(qui?Ui.ACC:Ui.TRANS); q.setAlpha(qui?235:150); c.drawRoundRect(f,d(5),d(5),q); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d(2)); q.setColor(Ui.TESTO); c.drawRoundRect(f,d(5),d(5),q); q.setStyle(Paint.Style.FILL); if(qui){ q.setColor(Ui.INCHIOSTRO); c.drawRect(m-d(6),(t+b)/2-d(1),m+d(6),(t+b)/2+d(1),q); c.drawRect(m-d(1),(t+b)/2-d(6),m+d(1),(t+b)/2+d(6),q); } } }
    private Clip transA(float x,int r){ int k=ORDINE[r]; if(k<0||k>=Project.NV) return null; for(int i=1;i<p.tracce[k].clip.size();i++) if(p.tracce[k].clip.get(i).trans!=0){ float[] g=rettG(k,i); if(x>=g[0]-d(4)&&x<=g[1]+d(4)) return p.tracce[k].clip.get(i); } return null; }

    // ---- trascinamento di una transizione dalla striscia ----
    private int mira,miraK=-1,miraI=-1; private float mx; private final Runnable corri=new Runnable(){ public void run(){ if(mira==0) return; float m=d(44),v=mx>getWidth()-m?1:mx>testa()&&mx<testa()+m?-1:0; if(v!=0) a.scorri(Math.max(0,Math.min(p.durata(),pos+(long)(v*d(5)/pxs*1e6)))); postOnAnimation(this); } };
    /** Il dito porta una transizione in (x,y), coordinate dello schermo. Ritorna vero se è sopra un raccordo valido. */
    public boolean mira(int tipo,float rx,float ry){ if(p==null) return false; int[] o=new int[2]; getLocationOnScreen(o); float x=rx-o[0],y=ry-o[1]; boolean prima=mira==0; mira=tipo; mx=y>0?x:-1; int pk=miraK,pi=miraI; miraK=miraI=-1; float best=d(46); if(y>-d(10)&&y<getHeight()+d(10)) for(int k=0;k<Project.NV;k++){ int r=rigaDi(k); float dy=Math.max(0,Math.abs(y-yr(r)-hr(r)/2)-hr(r)/2); if(dy>hr(r)*.6f) continue; for(int i=1;i<p.tracce[k].clip.size();i++) if(p.giunto(k,i)){ float[] g=rettG(k,i); float e=Math.max(0,Math.max(g[0]-x,x-g[1]))+dy*1.5f; if(e<best){ best=e; miraK=k; miraI=i; } } }
        if(miraK>=0&&(miraK!=pk||miraI!=pi)) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); if(prima) postOnAnimation(corri); invalidate(); return miraK>=0; }
    /** Fine del trascinamento: {riga, clip} del raccordo sotto il dito, oppure null. */
    public int[] lascia(){ int[] r=miraK<0?null:new int[]{miraK,miraI}; mira=0; miraK=miraI=-1; removeCallbacks(corri); invalidate(); return r; }
    private void lucchetto(Canvas c,float x,float y,boolean chiuso){ q.setStyle(Paint.Style.FILL); q.setColor(0xB3000000); c.drawCircle(x,y,d(8.5f),q); q.setColor(chiuso?Ui.ACC:Ui.TESTO); c.drawRect(x-d(3.6f),y-d(.5f),x+d(3.6f),y+d(4.6f),q); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d(1.4f)); float s=chiuso?0:d(2.6f); c.drawArc(x-d(2.4f)+s,y-d(4.6f),x+d(2.4f)+s,y+d(1),180,180,false,q); q.setStyle(Paint.Style.FILL); }
    private void dissolvi(Canvas c,float x0,float x1,float t,float b,long in,long out){ q.setColor(0x88000000); if(in>0){ float w=in/1e6f*pxs; Path z=new Path(); z.moveTo(x0,t); z.lineTo(x0+w,t); z.lineTo(x0,b); z.close(); c.drawPath(z,q); } if(out>0){ float w=out/1e6f*pxs; Path z=new Path(); z.moveTo(x1,t); z.lineTo(x1-w,t); z.lineTo(x1,b); z.close(); c.drawPath(z,q); } }
    private Bitmap mini(Clip z,long us){ String k=z.uri+"@"+us; Bitmap b=MINI.get(k); if(b==null&&CHIESTE.add(k)){ Clip c=z.copia(); int lato=(int)d(100); Context x=getContext().getApplicationContext(); EX.submit(()->{ Bitmap m=Media.fotogramma(x,c,us,lato); if(m!=null) MINI.put(k,m); if(m!=null||CHIESTE.size()>4000) CHIESTE.remove(k); postInvalidate(); }); } return b; }

    // ---- tocco ----
    private int indiceInserimento(){ long m=dStart+dc.durata()/2; int i=0; for(Clip c:p.tracce[0].clip){ if(c==dc) continue; if(m>c.start+c.durata()/2) i++; } return i; }
    private long inizioInserimento(int i){ int n=0; long e=0; for(Clip c:p.tracce[0].clip){ if(c==dc) continue; if(n++==i) return c.start; e=c.fine(); } return e; }
    private long aggancia(long s,long dur){ long lim=(long)(d(9)/pxs*1e6),best=lim+1,r=s; List<Long> g=new ArrayList<>(); g.add(0L); g.add(pos); for(Traccia t:p.tracce) for(Clip c:t.clip) if(c!=dc){ g.add(c.start); g.add(c.fine()); } for(Titolo t:p.titoli) if(t!=dt){ g.add(t.start); g.add(t.fine()); } for(long x:g){ if(Math.abs(s-x)<best){ best=Math.abs(s-x); r=x; } if(dur>0&&Math.abs(s+dur-x)<best){ best=Math.abs(s+dur-x); r=x-dur; } } return Math.max(0,r); }
    private Clip clipA(float x,int r){ int k=ORDINE[r]; if(k<0) return null; List<Clip> l=p.tracce[k].clip; for(int i=l.size()-1;i>=0;i--) if(x>=X(l.get(i).start)-d(3)&&x<=X(l.get(i).fine())+d(3)) return l.get(i); return null; }
    private Titolo titA(float x,int r){ if(r!=0) return null; for(int i=p.titoli.size()-1;i>=0;i--){ Titolo t=p.titoli.get(i); if(x>=X(t.start)&&x<=X(t.fine())) return t; } return null; }
    private final Runnable lunga=()->{ if(modo!=ATTESA) return; int r=rigaA(y0); dc=clipA(x0,r); dt=dc==null?titA(x0,r):null; if(dc==null&&dt==null) return; if(dc!=null&&dc.legato&&dc.tipo==Clip.AUDIO){ dc=null; Ui.toast(getContext(),"Questo audio è legato al suo video: apri il lucchetto per spostarlo"); return; } modo=SPOSTA; oStart=dStart=dc!=null?dc.start:dt.start; oTr=dTr=ORDINE[r]; sel=dc!=null?dc.id:null; selT=dt!=null?dt.id:null; selG=null; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); invalidate(); };

    @Override public boolean onTouchEvent(MotionEvent e){
        if(p==null) return false; zoom.onTouchEvent(e); float x=e.getX(),y=e.getY(); if(vt==null) vt=VelocityTracker.obtain(); vt.addMovement(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: sc.forceFinished(true); getParent().requestDisallowInterceptTouchEvent(true); x0=xu=x; y0=yu=y; posIni=pos; dc=null; dt=null; cambiato=false; modo=ATTESA; int r=rigaA(y);
                if(x>testa()){ Clip s=p.trova(sel),gz=p.trova(selG); if(gz!=null&&gz.trans!=0&&rigaDi(p.tracciaDi(gz))==r){ int k=p.tracciaDi(gz); float[] g=rettG(k,p.tracce[k].clip.indexOf(gz)); float a0=Math.abs(x-g[0]),a1=Math.abs(x-g[1]); if(Math.min(a0,a1)<d(18)){ dc=gz; modo=a0<a1?TRANS_SX:TRANS_DX; oDur=p.transEffettiva(k,p.tracce[k].clip.indexOf(gz)); return true; } } if(s!=null&&s.tipo==Clip.AUDIO&&rigaDi(p.tracciaDi(s))==r&&spazio(s)){ float a0=Math.abs(x-dx0(s)),a1=Math.abs(x-dx1(s)); if(Math.min(a0,a1)<d(13)){ dc=s; modo=a0<a1?DISS_SX:DISS_DX; oStart=modo==DISS_SX?s.aIn:s.aOut; } } if(modo==ATTESA&&s!=null&&rigaDi(p.tracciaDi(s))==r){ float a0=Math.abs(x-X(s.start)),a1=Math.abs(x-X(s.fine())); if(Math.min(a0,a1)<d(22)){ dc=s; modo=a0<a1?TAGLIO_SX:TAGLIO_DX; oStart=s.start; oIn=s.in; oOut=s.out; } }
                    Titolo t=p.trovaTitolo(selT); if(t!=null&&r==0){ float a0=Math.abs(x-X(t.start)),a1=Math.abs(x-X(t.fine())); if(Math.min(a0,a1)<d(22)){ dt=t; modo=a0<a1?TAGLIO_SX:TAGLIO_DX; oStart=t.start; oDur=t.dur; } }
                    if(modo==ATTESA) postDelayed(lunga,380); } return true;
            case MotionEvent.ACTION_POINTER_DOWN: removeCallbacks(lunga); if(modo==ATTESA||modo==SCORRI) modo=ZOOM; return true;
            case MotionEvent.ACTION_MOVE:
                if(modo==ATTESA&&Math.hypot(x-x0,y-y0)>d(8)){ removeCallbacks(lunga); modo=x0>testa()?SCORRI:NIENTE; xu=x; posIni=pos; x0=x; }
                long dd=(long)((x-x0)/pxs*1e6);
                if(modo==SCORRI) a.scorri(Math.max(0,Math.min(p.durata(),posIni-dd)));
                else if(modo==SPOSTA){ dStart=aggancia(Math.max(0,oStart+dd),dc!=null?dc.durata():dt.dur); if(dc!=null){ int k=ORDINE[Math.max(1,rigaA(y))]; boolean au=dc.tipo==Clip.AUDIO; dTr=au?(k<3?3:k):(k>=3?0:k); } invalidate(); }
                else if(modo==DISS_SX||modo==DISS_DX){ cambiato=true; long v=Math.max(0,Math.min(dc.durata()/2,oStart+(modo==DISS_SX?dd:-dd))); if(v<60_000) v=0; if(modo==DISS_SX) dc.aIn=v; else dc.aOut=v; invalidate(); }
                else if(modo==TRANS_SX||modo==TRANS_DX){ if(!cambiato&&Math.abs(x-x0)<d(4)) return true; cambiato=true; dc.transDur=Math.max(200_000,Math.min(p.transMassima(dc),oDur+(modo==TRANS_SX?-dd:dd))); p.sistema(); invalidate(); }
                else if(modo==TAGLIO_SX||modo==TAGLIO_DX){ if(!cambiato&&Math.abs(x-x0)<d(4)) return true; cambiato=true; if(dc!=null) taglia(dd); else if(modo==TAGLIO_SX){ long f=oStart+oDur,s=Math.min(f-200_000,aggancia(oStart+dd,0)); dt.start=s; dt.dur=f-s; } else dt.dur=Math.max(200_000,aggancia(oStart+oDur+dd,0)-dt.start); invalidate(); }
                return true;
            case MotionEvent.ACTION_CANCEL: case MotionEvent.ACTION_UP: removeCallbacks(lunga); int m=modo; modo=NIENTE; boolean su=e.getActionMasked()==MotionEvent.ACTION_UP;
                if((m==TAGLIO_SX||m==TAGLIO_DX)&&!cambiato&&su){ Clip g=transA(x,rigaA(y)); if(g!=null){ sel=selT=null; selG=g.id; a.scelto(null,null); } }
                else if(m==ATTESA&&su){ performClick(); int k=rigaA(y); if(x<=testa()){ if(ORDINE[k]>=0) a.traccia(ORDINE[k]); } else { Clip g=transA(x,k),c=g!=null?null:clipA(x,k); Titolo t=titA(x,k); selG=g!=null&&!g.id.equals(selG)?g.id:null; sel=c!=null&&!c.id.equals(sel)?c.id:null; selT=t!=null&&!t.id.equals(selT)?t.id:null; a.scelto(sel,selT); } }
                else if(m==SCORRI&&su){ vt.computeCurrentVelocity(1000); float v=-vt.getXVelocity(); if(Math.abs(v)>d(300)){ sc.fling((int)(pos/1e6*pxs),0,(int)v,0,0,(int)(p.durata()/1e6*pxs),0,0); postInvalidateOnAnimation(); } }
                else if(m==SPOSTA&&su){ if(dt!=null) dt.start=dStart; else { int ix=dTr==0?indiceInserimento():0; boolean mosso=dTr!=oTr||dStart!=oStart; if(mosso&&oTr>0&&oTr<Project.NV) for(Clip n:p.tracce[oTr].clip) if(n.trans!=0&&dc.id.equals(n.transCon)) n.trans=0; if(oTr!=0&&dTr==0) dc.trans=0; p.tracce[oTr].clip.remove(dc); if(dTr==0) p.tracce[0].clip.add(Math.min(ix,p.tracce[0].clip.size()),dc); else { dc.start=dStart; if(mosso) dc.trans=0; p.tracce[dTr].clip.add(dc); if(oTr==0) dc.start=dStart; } } p.sistema(); dc=null; Titolo z=dt; dt=null; a.scelto(sel,selT); a.modificato(); }
                else if((m==TAGLIO_SX||m==TAGLIO_DX||m==DISS_SX||m==DISS_DX||m==TRANS_SX||m==TRANS_DX)&&cambiato){ if(dc!=null&&(m==TAGLIO_SX||m==TAGLIO_DX)) p.dopoTaglio(dc,oIn,oOut); dc=null; dt=null; p.sistema(); a.modificato(); }
                dc=null; dt=null; if(vt!=null){ vt.recycle(); vt=null; } invalidate(); return true;
        } return true;
    }
    private void taglia(long dd){ long min=(long)(100_000*dc.velocita); int k=p.tracciaDi(dc); boolean img=dc.tipo==Clip.IMMAGINE;
        if(modo==TAGLIO_SX){ long f=oStart+(long)((oOut-oIn)/(double)dc.velocita); long s=k==0?oStart+dd:aggancia(oStart+dd,0); long in=oIn+(long)((s-oStart)*(double)dc.velocita); if(img){ if(k==0){ dc.out=oOut-Math.min(oOut-oIn-min,Math.max(-600_000_000L,dd)); return; } s=Math.min(f-100_000,Math.max(0,s)); dc.start=s; dc.out=oIn+(f-s); return; } in=Math.max(0,Math.min(oOut-min,in)); dc.in=in; if(k!=0){ dc.start=Math.max(0,oStart+(long)((in-oIn)/(double)dc.velocita)); if(dc.legato){ Clip v=p.video(dc.gruppo); if(v!=null&&v!=dc) dc.scarto=dc.start-v.start; } } else dc.start=oStart; }
        else { long f=aggancia(oStart+(long)((oOut-oIn)/(double)dc.velocita)+dd,0); long o=oIn+(long)((f-dc.start)*(double)dc.velocita); dc.out=Math.max(dc.in+min,Math.min(dc.durSorgente,o)); } if(k==0) p.sistema(); }
    @Override public boolean performClick(){ return super.performClick(); }
}
