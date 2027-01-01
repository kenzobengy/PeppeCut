package it.peppecut.ui;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Size;
import android.view.*;
import android.widget.*;
import it.peppecut.R;
import it.peppecut.model.Clip;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Galleria interna. Resta aperta sotto l'anteprima, così tornando indietro ci si ritrova esattamente nello stesso punto. */
public class Galleria extends Dialog {
    public static final int PERMESSO=8;
    public static class Voce { public Uri uri; public String nome="",cartella=""; long cid,durata,data; int tipo; int aggiunta; public Voce(Uri u,String n){ uri=u; nome=n; } }
    private static final ExecutorService EX=Executors.newFixedThreadPool(3,r->{ Thread t=new Thread(r,"galleria"); t.setDaemon(true); return t; });
    private static final LruCache<Uri,Bitmap> MINI=new LruCache<Uri,Bitmap>(24<<20){ protected int sizeOf(Uri k,Bitmap b){ return b.getByteCount(); } };
    private final Activity a; private final boolean audio; private final Consumer<Clip> metti; private final Runnable altri,telecamera; private final List<Voce> tutte=new ArrayList<>(),vis=new ArrayList<>(); private final GridView griglia; private final LinearLayout filtri; private final TextView fine,vuoto; private final LinearLayout avviso; private int genere; private long cartella=-1; private Uri vista; private int messi; private Provino prov; private boolean chiesto; private final SimpleDateFormat fd=new SimpleDateFormat("d MMM yyyy, HH:mm",Locale.ITALY);

    public Galleria(Activity a,int dove,Consumer<Clip> metti,Runnable altri,Runnable telecamera){ 
        super(a,android.R.style.Theme_Material_NoActionBar); this.a=a; this.telecamera=telecamera; audio=dove==3; this.metti=metti; this.altri=altri; LinearLayout l=Ui.col(a); l.setBackgroundColor(Ui.SFONDO); LinearLayout t=Ui.riga(a); t.addView(Ui.icona(a,R.drawable.ic_indietro,"Torna al montaggio",this::dismiss)); t.addView(Ui.testo(a,dove==3?"Importa audio":dove==1?"Sovrapponi":"Importa",18,Ui.TESTO),Ui.lp(0,Ui.WC,1)); TextView al=Ui.bottone(a,"Altri file",false,altri); al.setMinHeight(Ui.dp(a,38)); t.addView(al); fine=Ui.bottone(a,"Fine",true,this::dismiss); fine.setMinHeight(Ui.dp(a,38)); t.addView(fine,Ui.m(a,Ui.lp(Ui.WC,Ui.WC,0),8,6,10,6)); l.addView(t);
        filtri=Ui.col(a); filtri.setPadding(Ui.dp(a,10),0,0,0); l.addView(filtri); avviso=Ui.col(a); avviso.setPadding(Ui.dp(a,14),0,Ui.dp(a,14),Ui.dp(a,8)); l.addView(avviso); FrameLayout f=new FrameLayout(a); griglia=new GridView(a); griglia.setNumColumns(audio?1:GridView.AUTO_FIT); if(!audio) griglia.setColumnWidth(Ui.dp(a,112)); griglia.setStretchMode(GridView.STRETCH_COLUMN_WIDTH); int s=Ui.dp(a,6); griglia.setHorizontalSpacing(s); griglia.setVerticalSpacing(s); griglia.setPadding(s,s,s,s); griglia.setClipToPadding(false); griglia.setSelector(new android.graphics.drawable.ColorDrawable(0)); griglia.setFastScrollEnabled(true); griglia.setAdapter(ad); griglia.setOnItemClickListener((p,v,i,id)->apri(i)); f.addView(griglia); vuoto=Ui.nota(a,""); vuoto.setGravity(Gravity.CENTER); f.addView(vuoto,new FrameLayout.LayoutParams(Ui.MP,Ui.WC,Gravity.CENTER)); l.addView(f,Ui.lp(Ui.MP,0,1)); setContentView(l); getWindow().setLayout(Ui.MP,Ui.MP);
    }
    @Override protected void onStart(){ super.onStart(); if(permesso()||parziale()) carica(); else if(!chiesto){ chiesto=true; a.requestPermissions(servono(),PERMESSO); } else negato(); }

    // ---- permesso ----
    private String[] servono(){ if(Build.VERSION.SDK_INT<33) return new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}; List<String> l=new ArrayList<>(); l.add(android.Manifest.permission.READ_MEDIA_VIDEO); if(audio) l.add(android.Manifest.permission.READ_MEDIA_AUDIO); else { l.add(android.Manifest.permission.READ_MEDIA_IMAGES); if(Build.VERSION.SDK_INT>=34) l.add(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); } return l.toArray(new String[0]); }
    private boolean ha(String s){ return a.checkSelfPermission(s)==android.content.pm.PackageManager.PERMISSION_GRANTED; }
    private boolean permesso(){ if(Build.VERSION.SDK_INT<33) return ha(android.Manifest.permission.READ_EXTERNAL_STORAGE); return audio?ha(android.Manifest.permission.READ_MEDIA_AUDIO):ha(android.Manifest.permission.READ_MEDIA_VIDEO); }
    private boolean parziale(){ return !audio&&Build.VERSION.SDK_INT>=34&&!permesso()&&ha(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); }
    /** Chiamata dall'attività dopo la risposta al permesso, o tornando dalle impostazioni. */
    void riprova(){ if(!isShowing()) return; if(permesso()||parziale()) carica(); else negato(); }
    private void negato(){ avviso.removeAllViews(); vuoto.setText(""); avviso.addView(Ui.nota(a,"Per mostrare i tuoi file qui serve il permesso di vedere foto, video e audio. Senza permesso puoi usare «Altri file».")); avviso.addView(Ui.bottone(a,"Apri i permessi dell'app",true,this::impostazioni)); if(!audio&&filtri.getChildCount()==0) filtri.addView(tasto()); }
    private void impostazioni(){ a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName()))); }

    // ---- elenco ----
    private void carica(){ avviso.removeAllViews(); if(parziale()){ avviso.addView(Ui.nota(a,"Hai consentito solo alcuni file. Per vederli tutti scegli «Consenti tutto» nei permessi.")); avviso.addView(Ui.bottone(a,"Apri i permessi dell'app",false,this::impostazioni)); } if(tutte.isEmpty()) vuoto.setText("Cerco i file…");
        new Thread(()->{ List<Voce> l=new ArrayList<>(); Uri base=MediaStore.Files.getContentUri("external"); String mt=MediaStore.Files.FileColumns.MEDIA_TYPE; int V=MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO,I=MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,A=MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO; String[] col={"_id","_display_name","duration","date_modified","bucket_display_name","bucket_id",mt,"date_added"};
            try(Cursor c=a.getContentResolver().query(base,col,mt+" IN ("+V+","+(audio?A:I)+")",null,"date_modified DESC, _id DESC")){ while(c!=null&&c.moveToNext()){ int m=c.getInt(6); Uri t=m==V?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:m==I?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; String n=c.getString(1); Voce v=new Voce(ContentUris.withAppendedId(t,c.getLong(0)),n==null?"file":n); v.durata=c.getLong(2); v.data=(c.getLong(3)>0?c.getLong(3):c.getLong(7))*1000; v.cartella=c.getString(4)==null?"Memoria":c.getString(4); v.cid=c.getLong(5); v.tipo=m==V?Clip.VIDEO:m==I?Clip.IMMAGINE:Clip.AUDIO; l.add(v); } }catch(RuntimeException e){ a.runOnUiThread(()->vuoto.setText("Elenco non disponibile: usa «Altri file».")); return; }
            a.runOnUiThread(()->{ if(!isShowing()) return; Map<Uri,Integer> g=new HashMap<>(); for(Voce v:tutte) if(v.aggiunta>0) g.put(v.uri,v.aggiunta); for(Voce v:l) if(g.containsKey(v.uri)) v.aggiunta=g.get(v.uri); boolean uguale=l.size()==tutte.size(); if(uguale) for(int i=0;i<l.size();i++) if(!l.get(i).uri.equals(tutte.get(i).uri)) uguale=false; if(uguale&&!l.isEmpty()) return; tutte.clear(); tutte.addAll(l); filtri(); filtra(); }); }).start(); }
    private boolean delGenere(Voce v){ return genere==0||(genere==1?v.tipo==(audio?Clip.AUDIO:Clip.VIDEO):v.tipo==(audio?Clip.VIDEO:Clip.IMMAGINE)); }
    private void filtri(){ filtri.removeAllViews(); LinearLayout pr=Ui.riga(a); filtri.addView(pr); pr.addView(Ui.opzioni(a,audio?new String[]{"Tutti","Audio","Suono dei video"}:new String[]{"Tutti","Video","Foto"},genere,i->{ genere=i; cartella=-1; filtri(); filtra(); }),Ui.lp(0,Ui.WC,1)); if(!audio) pr.addView(tasto()); LinkedHashMap<Long,String> c=new LinkedHashMap<>(); for(Voce v:tutte) if(delGenere(v)) c.putIfAbsent(v.cid,v.cartella); if(c.size()<2) return; List<Long> id=new ArrayList<>(c.keySet()); String[] n=new String[id.size()+1]; n[0]="Tutte le cartelle"; int s=0; for(int i=0;i<id.size();i++){ n[i+1]=c.get(id.get(i)); if(id.get(i)==cartella) s=i+1; } filtri.addView(Ui.opzioni(a,n,s,i->{ cartella=i==0?-1:id.get(i-1); filtra(); })); }
    private View tasto(){ TextView t=Ui.bottone(a,"Telecamera (.media)",false,telecamera); t.setMinHeight(Ui.dp(a,38)); t.setLayoutParams(Ui.m(a,Ui.lp(Ui.WC,Ui.WC,0),6,0,10,0)); return t; }
    private void filtra(){ vis.clear(); for(Voce v:tutte) if(delGenere(v)&&(cartella==-1||v.cid==cartella)) vis.add(v); ad.notifyDataSetChanged(); griglia.setSelection(0); vuoto.setText(vis.isEmpty()?"Qui non ci sono file.":""); }

    // ---- anteprima ----
    private void apri(int i){ if(prov!=null) return; List<Voce> l=new ArrayList<>(vis); prov=new Provino(a,l,i,audio,false,new Provino.A(){ public void guarda(int k){ vista=l.get(k).uri; } public void aggiungi(int k,Clip c){ l.get(k).aggiunta++; messi++; fine.setText("Fine ("+messi+")"); metti.accept(c); Ui.toast(a,"Aggiunto al montaggio"); } public void chiuso(int k){ prov=null; ad.notifyDataSetChanged(); // la griglia non si è mossa; si sposta solo se con le frecce si è usciti dalla parte visibile
                if(k<griglia.getFirstVisiblePosition()||k>griglia.getLastVisiblePosition()) griglia.setSelection(Math.max(0,k-griglia.getNumColumns())); } }); prov.show(); }
    void pausa(){ if(prov!=null) prov.pausa(); }

    private final BaseAdapter ad=new BaseAdapter(){
        public int getCount(){ return vis.size(); } public Object getItem(int i){ return vis.get(i); } public long getItemId(int i){ return i; }
        class H { ImageView im; TextView dur,nome,data; }
        public View getView(int i,View c,ViewGroup g){ H h; if(c==null){ h=new H(); LinearLayout l=audio?Ui.riga(a):Ui.col(a); int p=Ui.dp(a,3); l.setPadding(p,p,p,p); FrameLayout q=audio?new FrameLayout(a):new FrameLayout(a){ @Override protected void onMeasure(int w,int k){ super.onMeasure(w,MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w),MeasureSpec.EXACTLY)); } }; h.im=new ImageView(a); h.im.setBackgroundColor(Ui.PIANO2); q.addView(h.im,new FrameLayout.LayoutParams(Ui.MP,Ui.MP)); h.dur=Ui.testo(a,"",12,Ui.TESTO); h.dur.setPadding(Ui.dp(a,5),Ui.dp(a,1),Ui.dp(a,5),Ui.dp(a,1)); h.dur.setBackground(Ui.sf(a,0xB3000000,4)); h.nome=Ui.testo(a,"",audio?15:12,Ui.TESTO); h.data=Ui.testo(a,"",audio?13:11,Ui.TENUE); Ui.ellissi(h.data); if(audio) Ui.ellissi(h.nome); else { h.nome.setSingleLine(); h.nome.setEllipsize(TextUtils.TruncateAt.MIDDLE); }
                if(audio){ l.addView(q,new LinearLayout.LayoutParams(Ui.dp(a,52),Ui.dp(a,52))); LinearLayout t=Ui.col(a); t.addView(h.nome); t.addView(h.data); l.addView(t,Ui.m(a,Ui.lp(0,Ui.WC,1),12,0,8,0)); h.dur.setBackground(null); l.addView(h.dur); } else { FrameLayout.LayoutParams z=new FrameLayout.LayoutParams(Ui.WC,Ui.WC,Gravity.END|Gravity.BOTTOM); int m=Ui.dp(a,4); z.setMargins(m,m,m,m); q.addView(h.dur,z); l.addView(q); l.addView(h.nome); l.addView(h.data); } c=l; c.setTag(h); } else h=(H)c.getTag();
            Voce v=vis.get(i); h.nome.setText((v.aggiunta>0?"✓ ":"")+v.nome); h.nome.setTextColor(v.aggiunta>0?Ui.ACC:Ui.TESTO); h.data.setText(fd.format(new Date(v.data))); String d=v.durata>0?Ui.tempo(v.durata*1000).replaceAll(",.*",""):""; h.dur.setText(d); h.dur.setVisibility(d.isEmpty()?View.GONE:View.VISIBLE); boolean qui=v.uri.equals(vista); c.setBackground(qui?bordo():null); c.setContentDescription(v.nome+(v.aggiunta>0?", già aggiunto":""));
            Bitmap b=v.tipo==Clip.AUDIO?null:MINI.get(v.uri); h.im.setTag(v.uri); if(v.tipo==Clip.AUDIO||b==null){ h.im.setScaleType(ImageView.ScaleType.CENTER); h.im.setColorFilter(Ui.TENUE); h.im.setImageResource(v.tipo==Clip.AUDIO?R.drawable.ic_audio:R.drawable.ic_video); } else mini(h.im,b);
            if(v.tipo!=Clip.AUDIO&&b==null){ ImageView im=h.im; Uri u=v.uri; EX.submit(()->{ if(!u.equals(im.getTag())) return; try{ Bitmap x=a.getContentResolver().loadThumbnail(u,new Size(240,240),null); MINI.put(u,x); im.post(()->{ if(u.equals(im.getTag())) mini(im,x); }); }catch(Exception ignored){} }); } return c; }
        private void mini(ImageView i,Bitmap b){ i.setColorFilter(null); i.setScaleType(ImageView.ScaleType.CENTER_CROP); i.setImageBitmap(b); }
        private android.graphics.drawable.Drawable bordo(){ android.graphics.drawable.GradientDrawable g=Ui.sf(a,Ui.velo(0x33),6); g.setStroke(Ui.dp(a,2),Ui.ACC); return g; }
    };
}
