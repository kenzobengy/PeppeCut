package it.peppecut.audio;

import it.peppecut.model.*;
import java.util.*;

/** Analizzatore: ascolta la traccia e propone correzioni. Decide sempre l'utente. */
public class Analisi {
    public static class Consiglio { public String titolo,spiegazione; public boolean attivo=true; int cosa; float a,b; Consiglio(int c,String t,String s,float a,float b){ cosa=c; titolo=t; spiegazione=s; this.a=a; this.b=b; } }
    static final int FRUSCIO=0,RONZIO=1,RIMBOMBO=2,CUPO=3,ASPRO=4,SPENTO=5,DINAMICA=6,VOLUME=7;
    public final List<Consiglio> consigli=new ArrayList<>(); public float[] profilo; public String riassunto=""; public boolean vuota;
    public double rms,picco,fondo; public int saturi;

    public static Analisi esegui(Project p,int traccia,Mixer.Fonte fonte){
        Analisi a=new Analisi(); Mixer m=new Mixer(fonte); m.setProject(p);
        long tot=0; for(Clip c:p.tracce[traccia].clip) tot=Math.max(tot,c.fine()); tot=tot*48/1000;
        final int N=2048; if(tot<N*8){ a.vuota=true; a.riassunto="Audio troppo corto da analizzare."; return a; }
        int blocchi=(int)Math.min(tot/N,2400); double passo=(tot-N)/(double)Math.max(1,blocchi-1);
        float[] l=new float[N],r=new float[N],re=new float[N],im=new float[N],w=Fft.hann(N); Fft f=new Fft(N); double[] sp=new double[N/2]; Effetto.Profilo pr=new Effetto.Profilo();
        List<Double> liv=new ArrayList<>(); double pk=0; int sat=0;
        List<double[]> righe=new ArrayList<>();
        for(int b=0;b<blocchi;b++){
            m.grezza(traccia,(long)(b*passo),l,r,N); double e=0; int run=0;
            for(int i=0;i<N;i++){ double x=(l[i]+r[i])*.5; e+=(l[i]*l[i]+r[i]*r[i])*.5; double q=Math.max(Math.abs(l[i]),Math.abs(r[i])); pk=Math.max(pk,q); if(q>.985){ if(++run==3) sat++; } else run=0; re[i]=(float)x*w[i]; im[i]=0; }
            double db=10*Math.log10(e/N+1e-12); if(db<-85) continue; liv.add(db); pr.add(l,r,0); f.run(re,im,false); double[] s=new double[N/2]; for(int k=0;k<N/2;k++) s[k]=re[k]*re[k]+im[k]*im[k]; righe.add(s);
        }
        if(liv.size()<8){ a.vuota=true; a.riassunto="In questa traccia non c'è audio da analizzare."; return a; }
        List<Double> o=new ArrayList<>(liv); Collections.sort(o); double p10=o.get(o.size()/10),p50=o.get(o.size()/2),p95=o.get((int)(o.size()*.95));
        // spettro medio dei momenti in cui c'è segnale
        int nb=0; for(int i=0;i<righe.size();i++) if(liv.get(i)>=p50-3){ nb++; double[] s=righe.get(i); for(int k=0;k<N/2;k++) sp[k]+=s[k]; }
        for(int k=0;k<N/2;k++) sp[k]/=Math.max(1,nb);
        a.rms=p50; a.picco=20*Math.log10(pk+1e-9); a.fondo=p10; a.saturi=sat; a.profilo=pr.calcola();
        double corpo=banda(sp,500,2000),bassi=banda(sp,25,70),basso=banda(sp,80,200),medi=banda(sp,220,450),pres=banda(sp,2500,5000),alti=banda(sp,7000,14000);
        // fruscio: alti presenti anche nei momenti silenziosi
        double hf=0; if(a.profilo!=null){ int c=0; for(int b=0;b<Effetto.Profilo.B;b++) if(Effetto.Profilo.fc(b)>3000&&Effetto.Profilo.fc(b)<12000){ hf+=a.profilo[b]; c++; } hf/=c; }
        double sc=p95-p10;
        if(a.profilo!=null&&sc>12&&hf>-42) a.consigli.add(new Consiglio(FRUSCIO,"Fruscio di fondo","Nei momenti silenziosi resta un soffio sugli alti. Metto l'antifruscio come primo effetto.",hf>-28?16:11,50));
        if(bassi>corpo+4&&basso<bassi) a.consigli.add(new Consiglio(RONZIO,"Rimbombo o vento sotto i 70 Hz","C'è energia molto bassa che non serve (vento, passi, vibrazioni). Metto un taglia bassi.",80,0));
        if(medi>corpo+9) a.consigli.add(new Consiglio(RIMBOMBO,"Suono inscatolato","Troppa energia tra 220 e 450 Hz: tipico delle stanze che rimbombano. La abbasso.",310,(float)-Math.min(6,(medi-corpo-6)*.6)));
        if(pres>corpo+1) a.consigli.add(new Consiglio(ASPRO,"Suono aspro","Le frequenze tra 2,5 e 5 kHz sono molto forti e stancano. Le abbasso.",3500,(float)-Math.min(6,2+(pres-corpo)*.5)));
        else if(pres<corpo-17) a.consigli.add(new Consiglio(CUPO,"Suono cupo","Manca presenza tra 2,5 e 5 kHz: voce e strumenti sembrano lontani. La alzo.",3500,(float)Math.min(5,(corpo-pres-14)*.5)));
        if(alti<corpo-30) a.consigli.add(new Consiglio(SPENTO,"Alti deboli",alti<corpo-55?"Sopra i 7 kHz non c'è quasi niente: quello che il microfono non ha registrato non si recupera, posso solo dare un po' d'aria.":"Sopra i 7 kHz il suono è debole, tipico del microfono del cellulare. Li compenso.",8500,alti<corpo-55?2:(float)Math.min(6,(corpo-alti-26)*.35)));
        if(p95-p50>9||a.picco-p95>17) a.consigli.add(new Consiglio(DINAMICA,"Volume irregolare","Ci sono grandi differenze tra parti piano e parti forti. Metto un compressore leggero.",(float)Math.max(-40,p95-6),3));
        else if(p50<-30) a.consigli.add(new Consiglio(VOLUME,"Volume basso","L'audio è registrato piano. Lo alzo con il compressore, tenendo sotto controllo i picchi.",(float)Math.max(-45,p95-3),2.5f));
        a.riassunto=String.format(Locale.ITALY,"Livello medio %.0f dB, picco %.0f dB, fondo %.0f dB.",p50,a.picco,p10)+(sat>3?" Attenzione: in "+sat+" punti l'audio è saturo (distorto) già in registrazione, questo non si può riparare del tutto.":"");
        return a;
    }
    private static double banda(double[] s,double lo,double hi){ int a=Math.max(1,(int)(lo*2048/48000)),b=(int)(hi*2048/48000); double t=0; for(int k=a;k<=b;k++) t+=s[k]; return 10*Math.log10(t/(b-a+1)+1e-12); }

    /** Nuova catena con le sole correzioni attive, messe davanti a quelle che c'erano già. */
    public List<Fx> applica(List<Fx> base){
        List<Fx> out=new ArrayList<>(); Fx eq=null,co=null,nr=null;
        for(Consiglio c:consigli) if(c.attivo) switch(c.cosa){
            case FRUSCIO: nr=new Fx(Fx.FRUSCIO); nr.riduzione=c.a; nr.sensibilita=c.b; nr.profilo=profilo; break;
            case DINAMICA: case VOLUME: co=new Fx(Fx.COMP); co.soglia=Math.round(c.a); co.rapporto=c.b; co.attacco=12; co.rilascio=180; co.guadagno=(float)Math.round(Math.max(0,Math.min(18,c.cosa==VOLUME?-20-rms:Math.min(6,-3-picco+4)))); break;
            default: if(eq==null) eq=new Fx(Fx.EQ);
                switch(c.cosa){ case RONZIO: eq.bande.get(0).on=true; eq.bande.get(0).f=c.a; break; case RIMBOMBO: b(eq,2,c); break; case CUPO: case ASPRO: b(eq,4,c); break; case SPENTO: b(eq,5,c); break; }
        }
        if(nr!=null) out.add(nr); 
        for(Fx f:base) if(!(nr!=null&&f.tipo==Fx.FRUSCIO)) out.add(f.copia());
        int pos=nr!=null?1:0; if(nr==null) while(pos<out.size()&&out.get(pos).tipo==Fx.FRUSCIO) pos++;
        if(eq!=null) out.add(pos++,eq); if(co!=null) out.add(co);
        return out;
    }
    private static void b(Fx eq,int i,Consiglio c){ eq.bande.get(i).f=c.a; eq.bande.get(i).g=Math.round(c.b*2)/2f; }

    /** Solo il profilo del fruscio di una traccia. */
    public static float[] profiloDi(Project p,int k,Mixer.Fonte fonte){
        Mixer m=new Mixer(fonte); m.setProject(p); long tot=0; for(Clip c:p.tracce[k].clip) tot=Math.max(tot,c.fine()); tot=tot*48/1000; if(tot<2048*8) return null;
        int n=(int)Math.min(tot/2048,2400); double st=(tot-2048)/(double)Math.max(1,n-1); float[] l=new float[2048],r=new float[2048]; Effetto.Profilo q=new Effetto.Profilo();
        for(int i=0;i<n;i++){ m.grezza(k,(long)(i*st),l,r,2048); q.add(l,r,0); } return q.calcola();
    }
}
