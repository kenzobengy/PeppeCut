package it.peppecut;

import android.content.Context;
import it.peppecut.model.Project;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Salvataggio dei progetti (automatico, a ogni modifica). */
public class Archivio {
    static File dir(Context c){ File d=new File(c.getFilesDir(),"progetti"); d.mkdirs(); return d; }
    public static synchronized void salva(Context c,Project p){ scrivi(c,p.id,p.toJson().toString()); }
    public static synchronized void scrivi(Context c,String id,String json){ try{ File f=new File(dir(c),id+".json"),t=new File(dir(c),id+".tmp"); Files.write(t.toPath(),json.getBytes(StandardCharsets.UTF_8)); if(!t.renameTo(f)) throw new IOException(); }catch(IOException e){ throw new UncheckedIOException("Progetto non salvato",e); } }
    public static Project carica(Context c,String id){ try{ return Project.from(new String(Files.readAllBytes(new File(dir(c),id+".json").toPath()),StandardCharsets.UTF_8)); }catch(Exception e){ return null; } }
    public static void elimina(Context c,String id){ new File(dir(c),id+".json").delete(); }
    public static List<Project> tutti(Context c){ List<Project> l=new ArrayList<>(); String[] n=dir(c).list(); if(n!=null) for(String s:n) if(s.endsWith(".json")&&!s.equals("converti.json")&&!s.equals("verticale.json")){ Project p=carica(c,s.substring(0,s.length()-5)); if(p!=null) l.add(p); } l.sort((a,b)->Long.compare(b.modificato,a.modificato)); return l; }
}
