package it.peppecut.ui;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.*;
import android.os.*;
import android.security.keystore.*;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.PBEKeySpec;

/** Il PIN per i montaggi riservati, con l'impronta come alternativa: lo stesso sistema di FotoLuce. Si richiude appena si torna alla prima schermata o si esce. */
public final class Blocco {
    private Blocco(){}
    // ----- aperto o chiuso -----
    private static boolean sbloccato,nostra; private static int davanti; private static long uscita,esco=-100_000;
    /** Stiamo aprendo noi un'altra app (scelta di un file, condivisione): al ritorno non si richiede. */
    static void esco(){ esco=SystemClock.elapsedRealtime(); }
    public static void entra(){ if(davanti++==0){ if(!nostra||SystemClock.elapsedRealtime()-uscita>600_000) sbloccato=false; nostra=false; } }
    public static void esce(){ davanti=Math.max(0,davanti-1); if(davanti==0){ uscita=SystemClock.elapsedRealtime(); nostra=uscita-esco<4000; if(!nostra) sbloccato=false; } }
    public static boolean aperto(){ return sbloccato; } public static void apri(){ sbloccato=true; } public static void chiudi(){ sbloccato=false; }

    // ----- PIN: si conserva solo la sua impronta, mai il PIN -----
    public static SharedPreferences pr(Context c){ return c.getSharedPreferences("blocco",0); }
    public static boolean esiste(Context c){ return pr(c).contains("pin"); }
    private static String esa(byte[] b){ StringBuilder s=new StringBuilder(); for(byte x:b) s.append(String.format("%02x",x)); return s.toString(); }
    private static byte[] byt(String s){ byte[] b=new byte[s.length()/2]; for(int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16); return b; }
    private static byte[] deriva(String pin,byte[] sale){ try{ return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pin.toCharArray(),sale,150_000,256)).getEncoded(); }catch(GeneralSecurityException e){ throw new IllegalStateException(e); } }
    /** Lento apposta: va chiamato fuori dal filo dell'interfaccia. */
    public static void metti(Context c,String pin){ byte[] s=new byte[16]; new SecureRandom().nextBytes(s); pr(c).edit().putString("sale",esa(s)).putString("pin",esa(deriva(pin,s))).putInt("errori",0).putInt("falliti",0).remove("attesa").commit(); Impronta.crea(); }
    /** Vero se è giusto. Conta gli errori, allunga le attese. */
    public static boolean prova(Context c,String pin){ if(attesa(c)>0) return false; boolean ok=MessageDigest.isEqual(deriva(pin,byt(pr(c).getString("sale",""))),byt(pr(c).getString("pin",""))); if(ok){ pr(c).edit().putInt("errori",0).remove("attesa").commit(); if(!Impronta.pronta()) Impronta.crea(); return true; }
        int n=pr(c).getInt("errori",0)+1; SharedPreferences.Editor e=pr(c).edit().putInt("errori",n).putInt("falliti",pr(c).getInt("falliti",0)+1).putLong("ultimo",System.currentTimeMillis()); if(n>=5) e.putLong("attesa",Math.min(3_600_000L,30_000L<<Math.min(10,n-5))).putLong("da",SystemClock.elapsedRealtime()); e.commit(); return false; }
    /** Millisecondi da aspettare. Dopo un riavvio l'attesa riparte da capo. */
    public static long attesa(Context c){ long a=pr(c).getLong("attesa",0),da=pr(c).getLong("da",0),ora=SystemClock.elapsedRealtime(); if(a==0) return 0; if(ora<da){ pr(c).edit().putLong("da",ora).apply(); return a; } return Math.max(0,a-(ora-da)); }
    static int falliti(Context c){ return pr(c).getInt("falliti",0); }
    private static void racconta(Activity a,int prima){ long t=pr(a).getLong("ultimo",0); pr(a).edit().putInt("falliti",0).apply(); if(prima>0) Ui.avviso(a,"Qualcuno ha provato a entrare",(prima==1?"C'è stato 1 PIN sbagliato":"Ci sono stati "+prima+" PIN sbagliati")+". L'ultimo il "+quando(t)+"."); }
    static String quando(long t){ return new SimpleDateFormat("d MMMM 'alle' HH:mm",Locale.ITALY).format(new Date(t)); }

    // ----- richieste -----
    static void chiedi(Activity a,Runnable fatto){ chiedi(a,fatto,null); }
    static void chiedi(Activity a,Runnable fatto,Runnable no){ if(sbloccato){ fatto.run(); return; } if(!esiste(a)){ crea(a,()->{ sbloccato=true; fatto.run(); }); return; } int f=falliti(a); new PinSchermo(a).apri("Riservato","Metti il PIN di PeppeCut",true,()->{ sbloccato=true; fatto.run(); racconta(a,f); },no); }
    /** Il PIN si chiede comunque, anche se è già aperto, e l'impronta non basta. */
    static void conferma(Activity a,String perche,Runnable fatto){ int f=falliti(a); new PinSchermo(a).apri("Il tuo PIN",perche,false,()->{ fatto.run(); racconta(a,f); },null); }
    static void crea(Activity a,Runnable fatto){ new PinSchermo(a).crea("Crea il PIN di PeppeCut",Impronta.possibile(a)?"Da 4 a 8 cifre. Puoi aprire anche con l'impronta.":"Da 4 a 8 cifre. Questo dispositivo non ha l'impronta: se dimentichi il PIN, i montaggi riservati non si aprono più.",fatto); }
    static void cambia(Activity a){ conferma(a,"Metti quello attuale",()->new PinSchermo(a).crea("PIN nuovo","Da 4 a 8 cifre",()->Ui.toast(a,"PIN cambiato"))); }
    /** Rientro di chi ha dimenticato il PIN: basta un'impronta già registrata quando il PIN è stato messo. */
    static void dimenticato(Activity a,Runnable fatto){ Impronta.chiedi(a,"Metti l'impronta per scegliere un PIN nuovo",()->new PinSchermo(a).crea("PIN nuovo","Da 4 a 8 cifre",()->{ Ui.toast(a,"PIN cambiato"); fatto.run(); }),null); }
    private static java.lang.ref.WeakReference<Activity> guardata;
    /** Da chiamare quando una schermata torna davanti: se il montaggio è riservato e nel frattempo si è richiuso, chiede il PIN; chi rinuncia esce. */
    static void guardia(Activity a,boolean riservato){ if(!riservato) return; if(Build.VERSION.SDK_INT>=33) a.setRecentsScreenshotEnabled(false); else a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE); if(sbloccato||guardata!=null&&guardata.get()==a) return; guardata=new java.lang.ref.WeakReference<>(a); chiedi(a,()->guardata=null,()->{ guardata=null; a.finish(); }); }

    /** L'impronta vale solo se è fra quelle che c'erano quando è stato messo il PIN: aggiungerne una nuova non basta per entrare. */
    static final class Impronta { private static final String N="peppecut_impronta";
        @SuppressWarnings("deprecation") static boolean possibile(Context c){ BiometricManager m=c.getSystemService(BiometricManager.class); if(m==null) return false; return (Build.VERSION.SDK_INT>=30?m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG):m.canAuthenticate())==BiometricManager.BIOMETRIC_SUCCESS; }
        static void crea(){ try{ KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore"); g.init(new KeyGenParameterSpec.Builder(N,KeyProperties.PURPOSE_ENCRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).build()); g.generateKey(); }catch(Exception e){ android.util.Log.i("PeppeCut","senza impronta: "+e.getMessage()); } }
        private static Cipher cifra() throws Exception { KeyStore k=KeyStore.getInstance("AndroidKeyStore"); k.load(null); Key s=k.getKey(N,null); if(s==null) return null; Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,s); return c; }
        static boolean pronta(){ try{ return cifra()!=null; }catch(Exception e){ return false; } }
        static void chiedi(Activity a,String testo,Runnable fatto,Runnable no){ Cipher c; try{ c=cifra(); }catch(Exception e){ c=null; } if(c==null){ Ui.toast(a,"Le impronte del dispositivo sono cambiate: serve il PIN"); return; } BiometricPrompt.Builder b=new BiometricPrompt.Builder(a).setTitle("PeppeCut").setDescription(testo).setNegativeButton("Usa il PIN",a.getMainExecutor(),(d,i)->{ if(no!=null) no.run(); }); if(Build.VERSION.SDK_INT>=30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
            b.build().authenticate(new BiometricPrompt.CryptoObject(c),new CancellationSignal(),a.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){ @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){ try{ r.getCryptoObject().getCipher().doFinal(new byte[]{1}); }catch(Exception e){ Ui.toast(a,"Impronta non accettata: usa il PIN"); return; } if(!a.isDestroyed()) fatto.run(); } @Override public void onAuthenticationError(int k,CharSequence s){ if(k!=BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED&&k!=BiometricPrompt.BIOMETRIC_ERROR_CANCELED&&!a.isDestroyed()) Ui.toast(a,""+s); } }); } }
}
