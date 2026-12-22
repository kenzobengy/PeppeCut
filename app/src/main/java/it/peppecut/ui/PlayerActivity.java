package it.peppecut.ui;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public class PlayerActivity extends Activity {
    private VideoView v; private int pos;
    @Override protected void onCreate(Bundle b){ super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); FrameLayout f=new FrameLayout(this); f.setBackgroundColor(0xFF000000); v=new VideoView(this); f.addView(v,new FrameLayout.LayoutParams(Ui.MP,Ui.WC,Gravity.CENTER)); setContentView(f); MediaController m=new MediaController(this); m.setAnchorView(v); v.setMediaController(m); Uri u=getIntent().getData(); v.setOnErrorListener((p,w,e)->{ Ui.avviso(this,"Riproduzione","Questo video non si può riprodurre su questo dispositivo."); return true; }); v.setVideoURI(u); if(b!=null) pos=b.getInt("pos"); v.start(); }
    @Override protected void onPause(){ super.onPause(); pos=v.getCurrentPosition(); v.pause(); }
    @Override protected void onResume(){ super.onResume(); if(pos>0) v.seekTo(pos); }
    @Override protected void onSaveInstanceState(Bundle b){ super.onSaveInstanceState(b); b.putInt("pos",pos); }
}
