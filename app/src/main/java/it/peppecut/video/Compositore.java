package it.peppecut.video;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.opengl.*;
import android.text.*;
import it.peppecut.model.*;
import java.io.File;
import java.nio.*;
import java.util.*;

/** Disegna il montaggio a un certo istante. Lo stesso codice serve anteprima ed esportazione. */
public class Compositore {
    static final String VS="#version 300 es\nin vec2 p; uniform mat4 m; uniform vec4 uQ; out vec2 u; void main(){ u=uQ.xy+p*uQ.zw; gl_Position=m*vec4(p*2.-1.,0.,1.); }";
    static final String STAB="uniform vec4 uS; uniform float uZ,uR; vec2 st(vec2 u){ if(uZ==1.&&uS.x==0.&&uS.y==0.&&uS.z==0.) return u; vec2 q=vec2(u.x-.5,(.5-u.y)*uR)/uZ-uS.xy; float c=cos(uS.z),s=sin(uS.z); q=vec2(c*q.x+s*q.y,-s*q.x+c*q.y); return vec2(q.x+.5,.5-q.y/uR); }";
    static final String F_OES="#version 300 es\n#extension GL_OES_EGL_image_external_essl3 : require\nprecision highp float; in vec2 u; out vec4 o; uniform samplerExternalOES t; uniform mat4 tm; "+STAB+" void main(){ o=vec4(texture(t,(tm*vec4(st(u),0.,1.)).xy).rgb,1.); }";
    static final String F_2D="#version 300 es\nprecision highp float; in vec2 u; out vec4 o; uniform sampler2D t; uniform float uA; void main(){ o=texture(t,vec2(u.x,1.-u.y))*uA; }";
    static final String F_COL="#version 300 es\nprecision mediump float; in vec2 u; out vec4 o; uniform vec4 c; void main(){ o=c; }";
    static final String F_BLUR="#version 300 es\nprecision highp float; in vec2 u; out vec4 o; uniform sampler2D t; uniform vec2 d; void main(){ vec4 c=texture(t,u)*.227; c+=(texture(t,u+d*1.385)+texture(t,u-d*1.385))*.3162; c+=(texture(t,u+d*3.231)+texture(t,u-d*3.231))*.0703; o=c; }";
    static final String F_NR="#version 300 es\nprecision highp float; in vec2 u; out vec4 o; uniform sampler2D t,h; uniform vec2 px; uniform float l,k,hist;\n"
        +"vec3 yc(vec3 c){ float y=dot(c,vec3(.299,.587,.114)); return vec3(y,(c.b-y)*.564,(c.r-y)*.713); } vec3 rg(vec3 y){ return vec3(y.x+1.403*y.z,y.x-.344*y.y-.714*y.z,y.x+1.773*y.y); }\n"
        +"void main(){ vec4 s0=texture(t,u); vec3 c=yc(s0.rgb); float sy=.012+.10*l,sc=.02+.16*k; float a=0.,wy=0.; vec2 b=vec2(0.); float wc=0.;\n"
        +" for(int j=-2;j<=2;j++) for(int i=-2;i<=2;i++){ vec2 q=vec2(float(i),float(j)); vec3 s=yc(texture(t,u+q*px).rgb); float g=exp(-dot(q,q)*.22),e=(s.x-c.x)/sy; float w=g*exp(-e*e*.5); a+=s.x*w; wy+=w;\n"
        +"  if(k>0.){ s=yc(texture(t,u+q*px*2.5).rgb); vec2 f=(s.yz-c.yz)/sc; float z=(s.x-c.x)/.16; float v=g*exp(-dot(f,f)*.5-z*z*.5); b+=s.yz*v; wc+=v; } }\n"
        +" vec3 r=vec3(l>0.?mix(c.x,a/wy,min(1.,l*1.6)):c.x,k>0.?mix(c.yz,b/wc,min(1.,k*1.6)):c.yz);\n"
        +" if(hist>0.){ vec3 p=yc(texture(h,u).rgb); float df=0.; for(int i=0;i<4;i++){ vec2 q=px*1.5*vec2(i<2?-1.:1.,(i&1)==0?-1.:1.); df+=yc(texture(h,u+q).rgb).x-yc(texture(t,u+q).rgb).x; } df=abs(df)*.25+abs(p.x-r.x)*.35; float m=max(l,k)*.8*(1.-smoothstep(.012+.02*l,.035+.05*l,df)); r=mix(r,p,m); }\n"
        +" o=vec4(rg(r),s0.a); }";
    static final String F_LOOK="#version 300 es\nprecision highp float; in vec2 u; out vec4 o; uniform sampler2D t,b1,b2,cu; uniform float v[16]; uniform vec2 px; uniform float uA,uB; uniform int uG,uC;\n"
        +"float Y(vec3 c){ return dot(c,vec3(.2126,.7152,.0722)); } float hs(vec2 p){ return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453); }\n"
        +"vec3 look(vec3 c){\n"
        +" if(v[13]>0.){ vec3 n=(texture(t,u+vec2(px.x,0.)).rgb+texture(t,u-vec2(px.x,0.)).rgb+texture(t,u+vec2(0.,px.y)).rgb+texture(t,u-vec2(0.,px.y)).rgb)*.25; float d=Y(c)-Y(n); float w=smoothstep(.004,.03,abs(d)); c+=clamp(d*w*v[13]*2.6,-.18,.18); }\n"
        +" if(v[10]!=0.||v[11]!=0.||v[12]!=0.){ vec3 m1=texture(b1,u).rgb,m2=texture(b2,u).rgb; float y0=Y(texture(t,u).rgb),l1=Y(m1),l2=Y(m2); float d=(y0-l1)*v[10]*1.3; float md=1.-pow(abs(2.*l1-1.),3.); d+=(l1-l2)*v[11]*.9*md+(y0-l1)*v[11]*.35*md; c+=clamp(d,-.25,.25);\n"
        +"  if(v[12]>0.){ float dk=min(m2.r,min(m2.g,m2.b)); float tr=1.-.85*v[12]*dk; c=(c-.92)/max(tr,.3)+.92; float g=Y(c); c=mix(vec3(g),c,1.+.25*v[12]); } else if(v[12]<0.) c=mix(c,vec3(.86),-v[12]*.45*(1.-Y(c)*.5)); }\n"
        +" c=clamp(c,0.,1.);\n"
        +" vec3 wb=vec3(1.+.32*v[6]+.10*v[7],1.-.16*v[7],1.-.36*v[6]+.10*v[7]); wb/=Y(wb); c=pow(c,vec3(2.2))*pow(wb,vec3(1.6))*exp2(v[0]*2.); c=pow(c,vec3(1./2.2)); vec3 hi=.82+.18*tanh((c-.82)/.18); c=mix(c,hi,step(.82,c)*(v[0]>0.||v[6]!=0.||v[7]!=0.?1.:0.));\n"
        +" float bk=-.12*v[5],wh=1.-.25*v[4]; c=(c-bk)/(wh-bk); c=max(c,0.);\n"
        +" float y=clamp(Y(c),0.,1.),y2=y; y2+=v[3]*1.15*y*pow(1.-y,2.6)+v[3]*.02*(1.-y); y2+=v[2]*.24*smoothstep(.35,1.,y)*(v[2]>0.?(1.-y)*3.:1.); c*=y>1e-4?max(y2,0.)/y:1.;\n"
        +" c=clamp(c,0.,1.); if(v[1]>0.) c=mix(c,c*c*(3.-2.*c),v[1]*.9); else if(v[1]<0.) c=mix(c,.48+(c-.48)*.45,-v[1]);\n"
        +" float g=Y(c); float mx=max(c.r,max(c.g,c.b)),mn=min(c.r,min(c.g,c.b)),s=mx>0.?(mx-mn)/mx:0.; c=mix(vec3(g),c,max(0.,1.+v[8]+v[9]*(v[9]>0.?(1.-s)*1.1:.7))); c=clamp(c,0.,1.);\n"
        +" if(uC==1){ vec3 q=c*(255./256.)+.5/256.; c=vec3(texture(cu,vec2(q.r,.5)).r,texture(cu,vec2(q.g,.5)).g,texture(cu,vec2(q.b,.5)).b); }\n"
        +" return c+(hs(u*913.)-.5)/255.; }\n"
        +"void main(){ vec4 s=texture(t,u); if(uG==1&&s.a>0.) s.rgb=clamp(look(s.rgb/s.a),0.,1.)*s.a; o=vec4(s.rgb*uB,s.a)*uA; }";

    private final Context ctx; private final Map<String,Integer> prog=new HashMap<>(); private final Map<Long,Integer> loc=new HashMap<>(); private final int vao; private int cur;
    static class Tex { int tex,fbo,w,h; long uso; }
    private final Map<String,Tex> fbo=new HashMap<>(); private final Map<String,Decoder> dec=new HashMap<>(); private final Map<String,Tex> img=new HashMap<>();
    private final Map<String,long[]> storia=new HashMap<>(); private final Map<String,Moto> moto=new HashMap<>(); private final Map<String,String> curve=new HashMap<>();
    private final Map<String,long[]> guasti=new HashMap<>(); private int buoni; private final Set<String> attivi=new HashSet<>();
    /** Solo in anteprima: perché un video non si vede, e se vale la pena ridisegnare per riprovare. */ public String guasto; public boolean riprova; private long giro; public volatile String errore; public boolean anteprima;

    public Compositore(Context c){ ctx=c.getApplicationContext(); int[] a=new int[1]; GLES30.glGenVertexArrays(1,a,0); vao=a[0]; GLES30.glBindVertexArray(vao); GLES30.glGenBuffers(1,a,0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,a[0]);
        FloatBuffer b=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer(); b.put(new float[]{0,0,1,0,0,1,1,1}).position(0); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,32,b,GLES30.GL_STATIC_DRAW); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0,2,GLES30.GL_FLOAT,false,0,0); }

    // ---- attrezzi OpenGL ----
    private int comp(int t,String s){ int x=GLES30.glCreateShader(t); GLES30.glShaderSource(x,s); GLES30.glCompileShader(x); int[] k=new int[1]; GLES30.glGetShaderiv(x,GLES30.GL_COMPILE_STATUS,k,0); if(k[0]==0) throw new RuntimeException("Shader: "+GLES30.glGetShaderInfoLog(x)); return x; }
    private void usa(String f){ Integer p=prog.get(f); if(p==null){ int q=GLES30.glCreateProgram(); GLES30.glAttachShader(q,comp(GLES30.GL_VERTEX_SHADER,VS)); GLES30.glAttachShader(q,comp(GLES30.GL_FRAGMENT_SHADER,f)); GLES30.glBindAttribLocation(q,0,"p"); GLES30.glLinkProgram(q); int[] k=new int[1]; GLES30.glGetProgramiv(q,GLES30.GL_LINK_STATUS,k,0); if(k[0]==0) throw new RuntimeException("Program: "+GLES30.glGetProgramInfoLog(q)); prog.put(f,p=q); } cur=p; GLES30.glUseProgram(p); mat(ID); GLES30.glUniform4f(l("uQ"),0,0,1,1); }
    private int l(String n){ long k=((long)cur<<32)|(n.hashCode()&0xffffffffL); Integer v=loc.get(k); if(v==null) loc.put(k,v=GLES30.glGetUniformLocation(cur,n)); return v; }
    private static final float[] ID={1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};
    private void mat(float[] m){ GLES30.glUniformMatrix4fv(l("m"),1,false,m,0); }
    private void lega(int unit,int tex,String n){ GLES30.glActiveTexture(GLES30.GL_TEXTURE0+unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,tex); GLES30.glUniform1i(l(n),unit); }
    private void quad(){ GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4); }
    private static void param(int f){ GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,f); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE); }
    private Tex fbo(String nome,int w,int h){ String k=nome+w+"x"+h; Tex t=fbo.get(k); if(t==null){ t=new Tex(); t.w=w; t.h=h; int[] a=new int[1]; GLES30.glGenTextures(1,a,0); t.tex=a[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,t.tex); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D,1,GLES30.GL_RGBA8,w,h); param(GLES30.GL_LINEAR);
            GLES30.glGenFramebuffers(1,a,0); t.fbo=a[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,t.fbo); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,GLES30.GL_COLOR_ATTACHMENT0,GLES30.GL_TEXTURE_2D,t.tex,0); fbo.put(k,t); } t.uso=giro; return t; }
    private void su(Tex t){ GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,t.fbo); GLES30.glViewport(0,0,t.w,t.h); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_SCISSOR_TEST); }
    private static void libera(Tex t){ GLES30.glDeleteTextures(1,new int[]{t.tex},0); if(t.fbo!=0) GLES30.glDeleteFramebuffers(1,new int[]{t.fbo},0); }
    private Tex daBitmap(Bitmap b){ Tex t=new Tex(); t.w=b.getWidth(); t.h=b.getHeight(); int[] a=new int[1]; GLES30.glGenTextures(1,a,0); t.tex=a[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,t.tex); GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,b,0); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D); param(GLES30.GL_LINEAR_MIPMAP_LINEAR); return t; }

    public static Bitmap immagine(Context c,String uri,int max) throws java.io.IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),Uri.parse(uri)),(d,i,s)->{ d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE); int w=i.getSize().getWidth(),h=i.getSize().getHeight(),m=Math.max(w,h); if(m>max) d.setTargetSize(Math.max(1,(int)((long)w*max/m)),Math.max(1,(int)((long)h*max/m))); });
    }
    private Tex img(String uri){ Tex t=img.get(uri); if(t==null){ try{ Bitmap b=immagine(ctx,uri,anteprima?1920:3840); t=daBitmap(b); b.recycle(); }catch(Exception e){ errore="Immagine non leggibile: "+e.getMessage(); t=new Tex(); } img.put(uri,t); } t.uso=giro; return t.tex==0?null:t; }

    public static Bitmap bitmapTitolo(Titolo t,int W,int H){
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG); float ts=Math.max(6,H*t.dim/100f); p.setTextSize(ts); p.setColor(t.colore);
        p.setTypeface(t.stile==1?Typeface.create("sans-serif",Typeface.BOLD):t.stile==2?Typeface.create(Typeface.SERIF,Typeface.NORMAL):t.stile==3?Typeface.MONOSPACE:Typeface.create("sans-serif",Typeface.NORMAL));
        if(t.sfondo==1) p.setShadowLayer(ts*.14f,ts*.03f,ts*.05f,0xCC000000); String s=t.testo.isEmpty()?" ":t.testo;
        int max=(int)(W*.92f); float lw=0; for(String r:s.split("\n",-1)) lw=Math.max(lw,p.measureText(r)); int w=(int)Math.min(max,Math.ceil(lw)+2);
        StaticLayout l=StaticLayout.Builder.obtain(s,0,s.length(),p,w).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build(); int pad=(int)(ts*.35f);
        Bitmap b=Bitmap.createBitmap(w+pad*2,l.getHeight()+pad*2,Bitmap.Config.ARGB_8888); Canvas c=new Canvas(b);
        if(t.sfondo>=2){ Paint q=new Paint(Paint.ANTI_ALIAS_FLAG); q.setColor(t.sfondo==2?0xB3000000:0xD9FFFFFF); c.drawRoundRect(0,0,b.getWidth(),b.getHeight(),ts*.2f,ts*.2f,q); }
        c.translate(pad,pad); l.draw(c); return b;
    }

    // ---- composizione ----
    public static File fileMoto(Context c,String uri){ File d=new File(c.getFilesDir(),"moto"); d.mkdirs(); return new File(d,Media.chiave(uri)+".mot"); }
    public void ricaricaMoto(){ moto.clear(); }

    /** Dimensioni del riquadro della clip nel quadro W×H prima di scala e posizione. */
    public static float[] riquadro(Clip c,int W,int H){ return riquadro(c,W,H,c.riempi); }
    static float[] riquadro(Clip c,int W,int H,boolean riempi){ boolean g=((c.rotSorgente+c.rot)%180)!=0; float cw=c.w*(1-c.cl-c.cr),ch=c.h*(1-c.ct-c.cb),w=Math.max(1,g?ch:cw),h=Math.max(1,g?cw:ch); float s=riempi?Math.max(W/w,H/h):Math.min(W/w,H/h); return new float[]{w*s,h*s}; }

    /** Vero se la clip n, a transizione finita, copre tutto il riquadro di c. */
    private static boolean nasconde(Clip n,Clip c,int W,int H){ if(n.opacita<.99f||n.angolo!=0||c.angolo!=0) return false; float[] a=riquadro(n,W,H),b=riquadro(c,W,H); return dentro((.5f+c.x)*W,b[0]*c.scala/2,(.5f+n.x)*W,a[0]*n.scala/2,W)&&dentro((.5f+c.y)*H,b[1]*c.scala/2,(.5f+n.y)*H,a[1]*n.scala/2,H); }
    private static boolean dentro(float c,float m,float n,float r,int L){ return Math.max(0,c-m)>=n-r-2&&Math.min(L,c+m)<=n+r+2; }
    private float[] posa(float w,float h,float cx,float cy,float gradi,int W,int H){ double a=Math.toRadians(-gradi); float c=(float)Math.cos(a),s=(float)Math.sin(a); float[] m=new float[16]; m[0]=c*w/W; m[1]=s*w/H; m[4]=-s*h/W; m[5]=c*h/H; m[10]=1; m[12]=2*cx/W; m[13]=-2*cy/H; m[15]=1; return m; }
    private void fondi(int target,int W,int H){ GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,target); GLES30.glViewport(0,0,W,H); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA); }

    /** @param senzaLook id della clip da mostrare senza regolazioni (confronto prima/dopo), oppure null */
    public void disegna(Project p,long t,int target,int W,int H,String senzaLook){
        giro++; Set<String> vivi=new HashSet<>(); GLES30.glBindVertexArray(vao);
        for(int k=0;k<Project.NV;k++) for(Clip c:p.tracce[k].clip) if(c.tipo==Clip.VIDEO&&c.start<t+1_200_000&&c.fine()>t-300_000){ vivi.add(c.id); if(!dec.containsKey(c.id)&&c.start>t&&dec.size()<6) dec.put(c.id,new Decoder(ctx,c.uri)); }
        for(Iterator<Map.Entry<String,Decoder>> i=dec.entrySet().iterator();i.hasNext();){ Map.Entry<String,Decoder> e=i.next(); if(!vivi.contains(e.getKey())){ e.getValue().chiudi(); i.remove(); } }
        List<Object[]> strati=new ArrayList<>(); // clip, alfa, luminosità, spostamento x, zoom, ritaglio
        for(int k=0;k<Project.NV;k++){ List<Clip> l=p.tracce[k].clip;
            for(int i=0;i<l.size();i++){ Clip c=l.get(i); if(t<c.start||t>=c.fine()) continue; float al=c.opacita,lum=1,dx=0,zm=1,rit=1;
                long td=p.transEffettiva(k,i),tn=i+1<l.size()?p.transEffettiva(k,i+1):0;
                if(td>0&&t<c.start+td){ float q=(t-c.start)/(float)td; float e=q*q*(3-2*q); switch(c.trans){ case Clip.T_DISSOLVENZA: al*=q; break; case Clip.T_NERO: if(q<.5f) al=0; else lum=q*2-1; break; case Clip.T_SCORRI: dx=1-e; break; case Clip.T_TENDINA: rit=e; break; case Clip.T_ZOOM: al*=q; zm=.7f+.3f*e; break; } }
                if(tn>0&&t>=c.fine()-tn){ Clip n=l.get(i+1); float q=(t-n.start)/(float)tn; float e=q*q*(3-2*q); switch(n.trans){ case Clip.T_NERO: if(q<.5f) lum=1-q*2; else al=0; break; case Clip.T_SCORRI: dx=-e; break; case Clip.T_ZOOM: zm=1+.5f*e; break; } }
                if(tn>0&&t>=c.fine()-tn){ Clip n=l.get(i+1); if((n.trans==Clip.T_DISSOLVENZA||n.trans==Clip.T_ZOOM)&&!(k==0&&p.sfondo==1)&&!nasconde(n,c,W,H)){ float q=(t-n.start)/(float)tn; if(q>.5f) al*=2-2*q; } } // se la clip nuova non copre la vecchia, la vecchia sfuma invece di sparire di colpo
                float f=1; if(c.vIn>0) f=Math.min(f,(t-c.start)/(float)c.vIn); if(c.vOut>0) f=Math.min(f,(c.fine()-t)/(float)c.vOut); f=Math.max(0,Math.min(1,f)); if(k==0) lum*=f; else al*=f;
                if(al<=0) continue; strati.add(new Object[]{c,al,lum,dx,zm,rit}); } }
        // prima tutti i passaggi intermedi, poi la composizione finale: così il quadro di uscita non si interrompe
        int nPrimi=0; for(Object[] s:strati) if(p.tracce[0].clip.contains((Clip)s[0])) nPrimi++;
        attivi.clear(); for(Object[] s:strati) attivi.add(((Clip)s[0]).id);
        List<Tex> pronti=new ArrayList<>(); int n=0; for(Object[] s:strati){ Clip c=(Clip)s[0]; Tex x=null; try{ x=sorgente(c,t,W,H,c.id.equals(senzaLook),n++); }catch(RuntimeException e){ errore=e.getMessage(); } pronti.add(x); }
        // sfondo sfocato: una copia molto piccola e sfumata del video principale, ingrandita a riempire il quadro
        Tex[] sfondi=new Tex[strati.size()]; if(p.sfondo==1) for(int i=0;i<strati.size();i++){ Clip c=(Clip)strati.get(i)[0]; Tex x=pronti.get(i); if(x!=null&&i<nPrimi&&!copre(c,W,H)) sfondi[i]=sfondo(x,i); }
        fondi(target,W,H); GLES30.glDisable(GLES30.GL_SCISSOR_TEST); GLES30.glClearColor(0,0,0,1); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        for(int i=0;i<strati.size();i++){ Tex x=pronti.get(i); if(x==null) continue; Object[] s=strati.get(i); Clip c=(Clip)s[0]; float zm=(Float)s[4],dx=(Float)s[3],rit=(Float)s[5]; float[] r=riquadro(c,W,H); boolean g=((c.rotSorgente+c.rot)%180)!=0; float w=(g?r[1]:r[0])*c.scala*zm,h=(g?r[0]:r[1])*c.scala*zm;
            if(sfondi[i]!=null){ float[] z=riquadro(c,W,H,true); usa(F_LOOK); mat(posa((g?z[1]:z[0])*1.06f,(g?z[0]:z[1])*1.06f,dx*W,0,c.rotSorgente+c.rot,W,H)); GLES30.glUniform4f(l("uQ"),c.cl,c.cb,1-c.cl-c.cr,1-c.ct-c.cb); lookSfondo(c,!c.look.neutro()&&!c.id.equals(senzaLook),sfondi[i]); GLES30.glUniform1f(l("uA"),(Float)s[1]); GLES30.glUniform1f(l("uB"),(Float)s[2]*.72f); if(rit<1){ GLES30.glEnable(GLES30.GL_SCISSOR_TEST); GLES30.glScissor(0,0,Math.round(W*rit),H); } quad(); GLES30.glDisable(GLES30.GL_SCISSOR_TEST); }
            Look k=c.look; boolean gr=!k.neutro()&&!c.id.equals(senzaLook); usa(F_LOOK); mat(posa(w,h,(c.x+dx)*W,c.y*H,c.rotSorgente+c.rot+c.angolo,W,H)); GLES30.glUniform4f(l("uQ"),c.cl,c.cb,1-c.cl-c.cr,1-c.ct-c.cb); look(c,gr,x); GLES30.glUniform1f(l("uA"),(Float)s[1]); GLES30.glUniform1f(l("uB"),(Float)s[2]);
            if(rit<1){ GLES30.glEnable(GLES30.GL_SCISSOR_TEST); boolean pr=i<nPrimi; float sx=pr?0:(.5f+c.x)*W-r[0]*c.scala/2,sw=pr?W:r[0]*c.scala; GLES30.glScissor(Math.round(sx),0,Math.max(0,Math.round(sw*rit)),H); } quad(); GLES30.glDisable(GLES30.GL_SCISSOR_TEST); }
        for(Titolo q:p.titoli){ if(t<q.start||t>=q.fine()) continue; float a=q.opacita; if(q.fade>0) a*=Math.max(0,Math.min(1,Math.min((t-q.start)/(float)q.fade,(q.fine()-t)/(float)q.fade)));
            String key="t:"+q.testo+q.dim+q.colore+q.sfondo+q.stile+W+"x"+H; Tex x=img.get(key); if(x==null){ Bitmap b=bitmapTitolo(q,W,H); x=daBitmap(b); b.recycle(); img.put(key,x); } x.uso=giro;
            usa(F_2D); mat(posa(x.w,x.h,q.x*W,q.y*H,0,W,H)); lega(0,x.tex,"t"); GLES30.glUniform1f(l("uA"),a); quad(); }
        // la dissolvenza generale sta sotto la filigrana, che ha la sua regola
        float f=1; long d=p.durata(); if(copertina) f=1; else { if(p.vIn>0) f=Math.min(f,t/(float)p.vIn); if(p.vOut>0) f=Math.min(f,(d-t)/(float)p.vOut); } if(f<1){ usa(F_COL); GLES30.glUniform4f(l("c"),0,0,0,1-Math.max(0,f)); quad(); }
        if(p.filigrana.on&&!p.filigrana.uri.isEmpty()){ Tex x=img(p.filigrana.uri); if(x!=null){ float w=W*p.filigrana.dim/100f,h=w*x.h/x.w; usa(F_2D); mat(posa(w,h,p.filigrana.x*W,p.filigrana.y*H,0,W,H)); lega(0,x.tex,"t"); GLES30.glUniform1f(l("uA"),p.filigrana.opacita*(copertina?1:p.alfaFiligrana(t))); quad(); } }
        pulisci(); int e=GLES30.glGetError(); if(e!=0) errore="Errore grafico "+e;
    }
    /** Anteprima a risoluzione ridotta, ingrandita sullo schermo: la superficie non cambia mai dimensione. */
    public void disegnaRidotto(Project p,long t,int W,int H,float k,String senzaLook){
        if(t<33_000&&p.copertina()>=0){ // primo fotogramma: si vede la copertina, disegnata una volta sola per montaggio
            String id=W+"x"+H; Tex x=fbo("copertina",W,H); if(copDi!=p||!copId.equals(id)){ disegnaCopertina(p,x.fbo,W,H); copDi=p; copId=id; } GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0); GLES30.glViewport(0,0,W,H); GLES30.glDisable(GLES30.GL_BLEND); usa(F_BLUR); lega(0,x.tex,"t"); GLES30.glUniform2f(l("d"),0,0); quad(); return; }
        if(k>.97f){ disegna(p,t,0,W,H,senzaLook); return; } int w=Math.max(16,Math.round(W*k)),h=Math.max(16,Math.round(H*k)); disegna(p,t,fbo("ant",w,h).fbo,w,h,senzaLook);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0); GLES30.glViewport(0,0,W,H); GLES30.glDisable(GLES30.GL_BLEND); usa(F_BLUR); lega(0,fbo("ant",w,h).tex,"t"); GLES30.glUniform2f(l("d"),0,0); quad(); }
    /** Vero mentre si disegna la copertina: niente dissolvenza generale. */ private boolean copertina;
    public void disegnaCopertina(Project p,int target,int W,int H){ copertina=true; try{ disegna(p,p.copertina(),target,W,H,null); }finally{ copertina=false; } }
    private Project copDi; private String copId="";
    private void pulisci(){
        if(giro%60!=0) return; for(Iterator<Tex> i=fbo.values().iterator();i.hasNext();){ Tex t=i.next(); if(t.uso<giro-90&&!(copDi!=null&&t==fbo.get("copertina"+copId))){ libera(t); i.remove(); } } storia.keySet().removeIf(k->!dec.containsKey(k));
        for(Iterator<Tex> i=img.values().iterator();i.hasNext();){ Tex t=i.next(); if(t.uso<giro-600){ if(t.tex!=0) libera(t); i.remove(); } }
        curve.clear();
    }
    private int curvaTex(Clip c){ Tex t=fbo("curva"+c.id,256,1); StringBuilder f=new StringBuilder(); for(List<float[]> l:c.look.curve) for(float[] q:l) f.append(q[0]).append(',').append(q[1]).append(';'); String s=f.toString(); if(!s.equals(curve.get(c.id))){ curve.put(c.id,s); float[][] a=new float[4][]; for(int i=0;i<4;i++) a[i]=Look.tabella(c.look.curve[i]); ByteBuffer b=ByteBuffer.allocateDirect(1024); for(int i=0;i<256;i++){ float x=a[0][i]*255; int k=Math.min(254,(int)x); float z=x-k; for(int j=1;j<4;j++) b.put((byte)Math.round((a[j][k]*(1-z)+a[j][k+1]*z)*255)); b.put((byte)-1); } b.position(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,t.tex); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D,0,0,0,256,1,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,b); } return t.tex; }
    private void look(Clip c,boolean on,Tex x){
        lega(0,x.tex,"t"); GLES30.glUniform1i(l("uG"),on?1:0); boolean cv=on&&!c.look.curveNeutre(); int ct=x.tex; if(cv) ct=curvaTex(c); GLES30.glUniform1i(l("uC"),cv?1:0);
        boolean b=on&&sfoca(c.look); lega(1,b?fbo("m1"+c.id,Math.max(8,x.w/2),Math.max(8,x.h/2)).tex:x.tex,"b1"); lega(2,b?fbo("g1"+c.id,Math.max(8,x.w/8),Math.max(8,x.h/8)).tex:x.tex,"b2"); lega(3,ct,"cu");
        if(on){ float[] v=new float[16]; for(int i=0;i<16;i++) v[i]=c.look.v[i]/100f; GLES30.glUniform1fv(l("v"),16,v,0); GLES30.glUniform2f(l("px"),1f/x.w,1f/x.h); }
    }
    /** Colori della clip anche sullo sfondo, senza nitidezza e dettagli che su un'immagine sfocata non servono. */
    private void lookSfondo(Clip c,boolean on,Tex x){ lega(0,x.tex,"t"); lega(1,x.tex,"b1"); lega(2,x.tex,"b2"); boolean cv=on&&!c.look.curveNeutre(); lega(3,cv?curvaTex(c):x.tex,"cu"); GLES30.glUniform1i(l("uG"),on?1:0); GLES30.glUniform1i(l("uC"),cv?1:0); if(on){ float[] v=new float[16]; for(int i=0;i<10;i++) v[i]=c.look.v[i]/100f; GLES30.glUniform1fv(l("v"),16,v,0); GLES30.glUniform2f(l("px"),1f/x.w,1f/x.h); } }
    private static boolean copre(Clip c,int W,int H){ if(c.angolo!=0||c.opacita<1||Math.abs(c.x)>.001f||Math.abs(c.y)>.001f) return false; float[] r=riquadro(c,W,H); return r[0]*c.scala>=W-1.5f&&r[1]*c.scala>=H-1.5f; }
    private Tex sfondo(Tex x,int i){ float k=1f/Math.max(x.w,x.h); int w1=Math.max(8,Math.round(x.w*k*480)),h1=Math.max(8,Math.round(x.h*k*480)),w2=Math.max(8,Math.round(x.w*k*120)),h2=Math.max(8,Math.round(x.h*k*120)); Tex a=fbo("sa",w1,h1),b=fbo("sb",w2,h2),c=fbo("sc"+i,w2,h2); sf(x,a,1f/w1,1f/h1); sf(a,b,1f/w2,1f/h2); for(int j=0;j<3;j++){ sf(b,c,(1.2f+j*.5f)/w2,0); sf(c,b,0,(1.2f+j*.5f)/h2); } sf(b,c,1f/w2,1f/h2); return c; }
    private static boolean sfoca(Look l){ return l.v[Look.TEXTURE]!=0||l.v[Look.CHIAREZZA]!=0||l.v[Look.FOSCHIA]!=0; }

    /** Porta la sorgente in una texture, con stabilizzazione, antirumore e sfocature di servizio. */
    private Tex sorgente(Clip c,long t,int W,int H,boolean originale,int n){
        float[] r=riquadro(c,W,H); boolean g=((c.rotSorgente+c.rot)%180)!=0; float dw=(g?r[1]:r[0])*Math.max(.2f,c.scala),dh=(g?r[0]:r[1])*Math.max(.2f,c.scala); int sw=Math.max(16,c.w),sh=Math.max(16,c.h); dw/=Math.max(.02f,1-c.cl-c.cr); dh/=Math.max(.02f,1-c.ct-c.cb); float k=Math.min(1,Math.max(dw/sw,dh/sh)); int w=Math.max(8,Math.round(sw*k)),h=Math.max(8,Math.round(sh*k)); int mx=4096; if(Math.max(w,h)>mx){ float q=mx/(float)Math.max(w,h); w*=q; h*=q; }
        Tex a=fbo("a"+n,w,h); Decoder d=null;
        if(c.tipo==Clip.IMMAGINE){ Tex i=img(c.uri); if(i==null) return null; su(a); usa(F_2D); lega(0,i.tex,"t"); GLES30.glUniform1f(l("uA"),1); quad(); }
        else { d=dec.get(c.id); if(d==null) dec.put(c.id,d=new Decoder(ctx,c.uri)); long s=Math.max(c.in,Math.min(c.out-1,c.sorgente(t))); boolean ok=d.fotogramma(s);
            // il chip può togliere il decodificatore all'app in qualsiasi momento: si ricrea, subito con quello software
            if(!ok&&d.errore!=null){ long[] gu=guasti.get(c.id); if(gu==null) guasti.put(c.id,gu=new long[2]);
                while(!ok&&d.errore!=null&&gu[0]<8){ long ora=System.nanoTime(); if(ora<gu[1]){ if(anteprima) break; android.os.SystemClock.sleep((gu[1]-ora)/1_000_000+1); }
                    gu[0]++; for(Iterator<Map.Entry<String,Decoder>> it=dec.entrySet().iterator();it.hasNext();){ Map.Entry<String,Decoder> e=it.next(); if(e.getKey().equals(c.id)||!attivi.contains(e.getKey())){ e.getValue().chiudi(); it.remove(); } }
                    android.os.SystemClock.sleep(120); it.peppecut.Diario.scrivi("riprovo "+gu[0]+": "+c.nome); dec.put(c.id,d=new Decoder(ctx,c.uri,Decodifica.modo(ctx)==Decodifica.CHIP?0:gu[0]%2==1?1:0)); ok=d.fotogramma(s); gu[1]=System.nanoTime()+500_000_000L*gu[0]; if(anteprima) break; } }
            else if(ok&&guasti.containsKey(c.id)&&++buoni>120){ guasti.remove(c.id); buoni=0; }
            if(!ok){ if(d.errore!=null){ long[] gu=guasti.get(c.id); if(anteprima){ guasto=c.nome+": "+d.errore; riprova=gu!=null&&gu[0]<8; } else errore=c.nome+": "+d.errore; } return null; }
            su(a); usa(F_OES); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,d.tex); GLES30.glUniform1i(l("t"),0); GLES30.glUniformMatrix4fv(l("tm"),1,false,d.matrice,0); float[] q={0,0,0,1};
            if(c.stab){ Moto m=moto.get(c.id); if(m==null){ File f=fileMoto(ctx,c.uri); try{ m=f.exists()?Moto.carica(f):new Moto(); }catch(Exception e){ m=new Moto(); } moto.put(c.id,m); } m.prepara(c.stabForza); q=m.correzione(d.pts); }
            GLES30.glUniform4f(l("uS"),q[0],q[1],q[2],0); GLES30.glUniform1f(l("uZ"),q[3]); GLES30.glUniform1f(l("uR"),c.h/(float)Math.max(1,c.w)); quad(); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,0); }
        if(originale) return a; Look L=c.look; if(!L.curveNeutre()) curvaTex(c);
        if(L.v[Look.RUMORE]>0||L.v[Look.RUMORE_COLORE]>0){
            Tex h0=fbo("h0"+c.id,w,h),h1=fbo("h1"+c.id,w,h); long[] st=storia.get(c.id); if(st==null) storia.put(c.id,st=new long[]{0,-1,0}); long pts=d==null?0:d.pts; boolean uguale=st[1]==pts; 
            // se il fotogramma è lo stesso (pausa, cursori) si riparte dalla storia precedente, senza accumulare
            if(!uguale) st[0]^=1; Tex out=st[0]==0?h0:h1,old=st[0]==0?h1:h0; boolean ok=d!=null&&(uguale?st[2]==1:st[1]>=0&&pts>st[1]&&pts-st[1]<120_000); st[2]=ok?1:0; st[1]=pts;
            su(out); usa(F_NR); lega(0,a.tex,"t"); lega(1,old.tex,"h"); GLES30.glUniform2f(l("px"),1f/w,1f/h); GLES30.glUniform1f(l("l"),L.v[Look.RUMORE]/100f); GLES30.glUniform1f(l("k"),L.v[Look.RUMORE_COLORE]/100f); GLES30.glUniform1f(l("hist"),ok?1:0); quad(); a=out; }
        if(sfoca(L)){ int w2=Math.max(8,a.w/2),h2=Math.max(8,a.h/2),w8=Math.max(8,a.w/8),h8=Math.max(8,a.h/8); Tex m0=fbo("m0",w2,h2),m1=fbo("m1"+c.id,w2,h2),g0=fbo("g0",w8,h8),g1=fbo("g1"+c.id,w8,h8); sf(a,m0,1f/w2,0); sf(m0,m1,0,1f/h2); sf(m1,g0,1f/w8,0); sf(g0,g1,0,1f/h8); for(int i=0;i<2;i++){ sf(g1,g0,1.6f/w8,0); sf(g0,g1,0,1.6f/h8); } }
        return a;
    }
    private void sf(Tex a,Tex b,float x,float y){ su(b); usa(F_BLUR); lega(0,a.tex,"t"); GLES30.glUniform2f(l("d"),x,y); quad(); }

    /** Disegna il fotogramma attuale di un decodificatore in piccolo e lo legge in grigio (per lo stabilizzatore). */
    byte[] grigio(Decoder d,int w,int h){ giro++; GLES30.glBindVertexArray(vao); Tex a=fbo("an",w,h); su(a); usa(F_OES); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,d.tex); GLES30.glUniform1i(l("t"),0); GLES30.glUniformMatrix4fv(l("tm"),1,false,d.matrice,0); GLES30.glUniform4f(l("uS"),0,0,0,0); GLES30.glUniform1f(l("uZ"),1); GLES30.glUniform1f(l("uR"),1); quad();
        ByteBuffer b=ByteBuffer.allocateDirect(w*h*4); GLES30.glReadPixels(0,0,w,h,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,b); byte[] q=new byte[w*h*4],o=new byte[w*h]; b.get(q); for(int y=0;y<h;y++) for(int x=0;x<w;x++){ int i=((h-1-y)*w+x)*4; o[y*w+x]=(byte)(((q[i]&255)*77+(q[i+1]&255)*150+(q[i+2]&255)*29)>>8); } return o; }
    public Bitmap cattura(Project p,long t,int W,int H,String senza){ Tex x=fbo("cat",W,H); disegna(p,t,x.fbo,W,H,senza); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,x.fbo); ByteBuffer b=ByteBuffer.allocateDirect(W*H*4); GLES30.glReadPixels(0,0,W,H,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,b); Bitmap m=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888); m.copyPixelsFromBuffer(b); android.graphics.Matrix z=new android.graphics.Matrix(); z.setScale(1,-1); return Bitmap.createBitmap(m,0,0,W,H,z,false); }
    public void liberaDecoder(){ for(Decoder d:dec.values()) d.chiudi(); dec.clear(); storia.clear(); guasti.clear(); }
    public void chiudi(){ liberaDecoder(); for(Tex t:fbo.values()) libera(t); for(Tex t:img.values()) if(t.tex!=0) libera(t); fbo.clear(); img.clear(); }
}
