package it.peppecut.video;

import android.media.*;
import android.os.Build;
import it.peppecut.model.Project;
import org.json.*;
import java.util.*;

/** Impostazioni di esportazione, codec disponibili su questo dispositivo, preset e stima del peso. */
public class Uscita {
    public static final String H264="video/avc",HEVC="video/hevc",AV1="video/av01",VP9="video/x-vnd.on2.vp9",VP8="video/x-vnd.on2.vp8",AAC="audio/mp4a-latm",HEAAC="aac-he",OPUS="audio/opus";
    public int w=1920,h=1080,fps=30,video=12_000_000,audio=192_000; public String cv=H264,ca=AAC; public boolean cbr; /** Fotogrammi copiati come sono, senza ricompressione. */ public boolean copia; public long pesoFisso;
    public boolean webm(){ return cv.equals(VP9)||cv.equals(VP8); } public String estensione(){ return webm()?"webm":"mp4"; } public String mime(){ return webm()?"video/webm":"video/mp4"; }
    public static String nomeCodec(String c){ switch(c){ case H264: return "H.264"; case HEVC: return "H.265 (HEVC)"; case AV1: return "AV1"; case VP9: return "VP9"; case VP8: return "VP8"; case AAC: return "AAC"; case HEAAC: return "HE-AAC"; case OPUS: return "Opus"; } return c; }
    public static MediaCodecInfo encoder(String mime,boolean hw){ MediaCodecInfo alt=null; for(MediaCodecInfo i:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) if(i.isEncoder()&&!i.isAlias()) for(String t:i.getSupportedTypes()) if(t.equalsIgnoreCase(mime)){ if(i.isHardwareAccelerated()) return i; if(alt==null) alt=i; } return hw?null:alt; }
    public static List<String> codecVideo(){ List<String> l=new ArrayList<>(); for(String m:new String[]{H264,HEVC,AV1,VP9,VP8}) if((!m.equals(AV1)||Build.VERSION.SDK_INT>=34)&&encoder(m,false)!=null) l.add(m); return l; }
    public static List<String> codecAudio(boolean webm){ List<String> l=new ArrayList<>(); if(webm){ if(encoder(OPUS,false)!=null) l.add(OPUS); } else { l.add(AAC); MediaCodecInfo i=encoder(AAC,false); if(i!=null) for(MediaCodecInfo.CodecProfileLevel p:i.getCapabilitiesForType(AAC).profileLevels) if(p.profile==MediaCodecInfo.CodecProfileLevel.AACObjectHE&&!l.contains(HEAAC)) l.add(HEAAC); } return l; }
    /** null se il dispositivo può codificare così, altrimenti il motivo. */
    public String problema(){ if(copia) return null; MediaCodecInfo i=encoder(cv,false); if(i==null) return "Questo dispositivo non ha il codec "+nomeCodec(cv); MediaCodecInfo.VideoCapabilities v=i.getCapabilitiesForType(cv).getVideoCapabilities(); if(w%2!=0||h%2!=0) return "Larghezza e altezza devono essere pari"; if(!v.isSizeSupported(w,h)) return nomeCodec(cv)+" su questo dispositivo non arriva a "+w+"×"+h; if(webm()&&!ca.equals(OPUS)) return "Con "+nomeCodec(cv)+" l'audio deve essere Opus"; if(!webm()&&ca.equals(OPUS)) return "L'audio Opus funziona solo con VP9 o VP8"; return null; }
    public String avviso(){ if(copia) return cv.equals(HEVC)?"Il video resta in H.265: su qualche computer vecchio non si apre.":null; MediaCodecInfo i=encoder(cv,false); if(i==null) return null; MediaCodecInfo.VideoCapabilities v=i.getCapabilitiesForType(cv).getVideoCapabilities(); if(!i.isHardwareAccelerated()) return "Codifica senza aiuto dell'hardware: sarà lenta."; try{ if(!v.areSizeAndRateSupported(w,h,fps)) return "Oltre il limite dichiarato a "+fps+" fps: potrebbe essere lenta o non riuscire."; }catch(IllegalArgumentException ignored){} return null; }
    public long peso(long us){ if(copia) return pesoFisso; return (long)((video+(double)audio)*us/8_000_000.0*1.01)+20_000; }
    public static String mb(long b){ return b>=1_000_000_000L?String.format(Locale.ITALY,"%.2f GB",b/1e9):String.format(Locale.ITALY,b>=100_000_000?"%.0f MB":"%.1f MB",b/1e6); }

    /** Dimensioni con lato corto dato e proporzioni del progetto, sempre pari. */
    public void lato(int corto,int aw,int ah){ if(aw>=ah){ h=corto; w=Math.round(corto*aw/(float)ah/2)*2; } else { w=corto; h=Math.round(corto*ah/(float)aw/2)*2; } }
    /** Bitrate consigliato: qualita 0 leggera, 1 normale, 2 alta, 3 massima. */
    public void qualita(int q){ double bpp=new double[]{.055,.10,.16,.26}[q]; double k=cv.equals(H264)?1:cv.equals(VP8)?1.1:cv.equals(AV1)?.55:.65; double f=Math.pow(fps/30.0,.75)*30; double r=w*(double)h*f*bpp*k; if(w*h<1000*600) r*=1.3; video=(int)Math.max(400_000,Math.min(120_000_000,Math.round(r/100_000)*100_000)); }

    /** Stesse misure, stesso tipo di video e più dati dell'originale, perché ricomprimere non si noti. */
    public static Uscita comeOriginale(Copia.Origine o,Project p,boolean h264){ Uscita u=new Uscita(); float q=o.w/(float)o.h*p.ah/p.aw; if(Math.abs(q-1)<=.003f){ u.w=o.w&~1; u.h=o.h&~1; } else u.lato(Math.min(o.w,o.h)&~1,p.aw,p.ah); int f=Math.round(o.fps); u.fps=o.fps<22||f<15?30:Math.min(60,f); boolean hevc=o.mime.equals(HEVC)&&!h264&&encoder(HEVC,false)!=null; u.cv=hevc?HEVC:H264; u.qualita(0); double k=1.5*(o.mime.equals(H264)||hevc?1:1.6); u.video=(int)Math.min(120_000_000,Math.max(u.video,o.bitrate*k)); u.audio=Math.max(128_000,Math.min(320_000,Math.max(192_000,o.audio))); return u; }
    public static Uscita senzaRicompressione(Copia.Piano r){ Uscita u=new Uscita(); u.copia=true; u.w=r.w; u.h=r.h; u.cv=r.mime; u.pesoFisso=r.byteTot+20_000; return u; }

    public static class Preset { public final String nome,nota; final int aw,ah,corto,fps,q; Preset(String n,String t,int aw,int ah,int c,int f,int q){ nome=n; nota=t; this.aw=aw; this.ah=ah; corto=c; fps=f; this.q=q; }
        public boolean adatto(Project p){ return aw==0||aw==p.aw&&ah==p.ah; } public Uscita crea(Project p){ Uscita u=new Uscita(); u.fps=fps; u.lato(corto,p.aw,p.ah); u.qualita(q); return u; } }
    public static final Preset[] PRESET={
        new Preset("YouTube 1080p","Buono per quasi tutto",16,9,1080,30,2), new Preset("YouTube 1080p 60","Movimento più fluido",16,9,1080,60,2), new Preset("YouTube 4K","Massimo dettaglio, file grande",16,9,2160,30,1), new Preset("Post Instagram","Orizzontale",16,9,1080,30,1),
        new Preset("Instagram Reel e Storie","Verticale a tutto schermo",9,16,1080,30,1), new Preset("TikTok","Verticale a tutto schermo",9,16,1080,30,1), new Preset("YouTube Shorts","Verticale, qualità alta",9,16,1080,30,2), new Preset("Facebook Reel","Verticale",9,16,1080,30,1),
        new Preset("Facebook 1080p","Orizzontale",16,9,1080,30,1), new Preset("Post Instagram","Quadrato",1,1,1080,30,1), new Preset("Post Instagram","Verticale 4:5",4,5,1080,30,1), new Preset("Post Facebook","Quadrato",1,1,1080,30,1),
        new Preset("Classico 4:3","1440×1080",4,3,1080,30,2), new Preset("Leggero 720p","Per WhatsApp ed email",0,0,720,30,0) };

    public JSONObject toJson(){ try{ return new JSONObject().put("w",w).put("h",h).put("fps",fps).put("v",video).put("a",audio).put("cv",cv).put("ca",ca).put("cbr",cbr).put("cp",copia).put("pf",pesoFisso); }catch(JSONException e){ throw new RuntimeException(e); } }
    public static Uscita from(String s){ Uscita u=new Uscita(); try{ JSONObject o=new JSONObject(s); u.w=o.getInt("w"); u.h=o.getInt("h"); u.fps=o.getInt("fps"); u.video=o.getInt("v"); u.audio=o.getInt("a"); u.cv=o.getString("cv"); u.ca=o.getString("ca"); u.cbr=o.optBoolean("cbr"); u.copia=o.optBoolean("cp"); u.pesoFisso=o.optLong("pf"); }catch(JSONException ignored){} return u; }
}
