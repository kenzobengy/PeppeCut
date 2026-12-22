package it.peppecut.video;

import android.opengl.*;
import android.view.Surface;

/** Contesto OpenGL ES 3 con superficie di uscita (schermo, codificatore o nessuna). */
public class Egl {
    private final EGLDisplay d; private final EGLContext c; private final EGLConfig cfg; private EGLSurface s; private final EGLSurface pb;
    public Egl(){
        d=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); int[] v=new int[2]; if(!EGL14.eglInitialize(d,v,0,v,1)) throw new RuntimeException("EGL non disponibile");
        EGLConfig[] cs=new EGLConfig[1]; int[] n=new int[1];
        int[] a={EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,8,EGL14.EGL_RENDERABLE_TYPE,EGLExt.EGL_OPENGL_ES3_BIT_KHR,EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT|EGL14.EGL_PBUFFER_BIT,EGLExt.EGL_RECORDABLE_ANDROID,1,EGL14.EGL_NONE};
        if(!EGL14.eglChooseConfig(d,a,0,cs,0,1,n,0)||n[0]<1) throw new RuntimeException("Configurazione EGL non trovata"); cfg=cs[0];
        c=EGL14.eglCreateContext(d,cfg,EGL14.EGL_NO_CONTEXT,new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,3,EGL14.EGL_NONE},0); if(c==null||c==EGL14.EGL_NO_CONTEXT) throw new RuntimeException("Contesto OpenGL ES 3 non disponibile");
        pb=EGL14.eglCreatePbufferSurface(d,cfg,new int[]{EGL14.EGL_WIDTH,1,EGL14.EGL_HEIGHT,1,EGL14.EGL_NONE},0); s=pb; attiva();
    }
    public void attiva(){ if(!EGL14.eglMakeCurrent(d,s,s,c)) throw new RuntimeException("eglMakeCurrent "+EGL14.eglGetError()); }
    public void superficie(Surface w){
        EGL14.eglMakeCurrent(d,pb,pb,c); if(s!=pb) EGL14.eglDestroySurface(d,s); s=pb;
        if(w!=null){ EGLSurface q=EGL14.eglCreateWindowSurface(d,cfg,w,new int[]{EGL14.EGL_NONE},0); if(q==null||q==EGL14.EGL_NO_SURFACE) throw new RuntimeException("Superficie non creata"); s=q; attiva(); }
    }
    public boolean haSuperficie(){ return s!=pb; }
    public int larghezza(){ int[] v=new int[1]; EGL14.eglQuerySurface(d,s,EGL14.EGL_WIDTH,v,0); return v[0]; }
    public int altezza(){ int[] v=new int[1]; EGL14.eglQuerySurface(d,s,EGL14.EGL_HEIGHT,v,0); return v[0]; }
    public void tempo(long ns){ EGLExt.eglPresentationTimeANDROID(d,s,ns); }
    public boolean scambia(){ return EGL14.eglSwapBuffers(d,s); }
    public void chiudi(){ EGL14.eglMakeCurrent(d,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT); if(s!=pb) EGL14.eglDestroySurface(d,s); EGL14.eglDestroySurface(d,pb); EGL14.eglDestroyContext(d,c); EGL14.eglReleaseThread(); }
}
