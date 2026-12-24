package it.peppecut.video;

import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import it.peppecut.model.Project;
import java.io.*;

/** Salva la copertina come foto in galleria, per i social che la fanno caricare a parte. */
public class Copertina {
    /** Un solo fotogramma del montaggio, per farlo vedere in piccolo. */
    public static Bitmap prova(Context c,Project p,long t,int w,int h){ Egl e=new Egl(); Compositore q=new Compositore(c); try{ return q.cattura(p,t,w,h,null); } finally { q.chiudi(); e.chiudi(); } }
    public static Uri salva(Context c,Project p) throws Exception {
        long t=p.copertina(); if(t<0) throw new Exception("Scegli prima il fotogramma"); Uscita u=new Uscita(); u.lato(1080,p.aw,p.ah); p.vIn=p.vOut=0; Egl e=new Egl(); Compositore q=new Compositore(c); Bitmap b; try{ b=q.cattura(p,t,u.w,u.h,null); if(q.errore!=null) throw new Exception(q.errore); } finally { q.chiudi(); e.chiudi(); }
        ContentValues v=new ContentValues(); v.put(MediaStore.Images.Media.DISPLAY_NAME,"Copertina "+p.nome.replaceAll("[\\\\/:*?\"<>|]"," ").trim()+".jpg"); v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg"); v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/PeppeCut"); Uri x=c.getContentResolver().insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v); if(x==null) throw new Exception("La galleria non accetta la foto");
        try(OutputStream o=c.getContentResolver().openOutputStream(x)){ b.compress(Bitmap.CompressFormat.JPEG,94,o); } return x;
    }
}
