package com.ollie.pocket;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Shared look and small building blocks. */
abstract class Screen extends Activity {
 static final int BG=0xff0b101b,PANEL=0xff172435,LINE=0xff29384b,TEXT=0xfff2f5fb,MUTED=0xffa8b8cd,MINT=0xff95f2ce,AMBER=0xfff4cb87;
 private BroadcastReceiver receiver;
 int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 /** Called on the main thread whenever a note, recording or download changes. */
 void changed(){}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){changed();}};
  IntentFilter f=new IntentFilter(Notes.ACTION);if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
 }
 @Override protected void onDestroy(){unregisterReceiver(receiver);super.onDestroy();}
 GradientDrawable bg(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 Drawable ripple(Drawable d){return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),d,d==null?bg(0xffffffff,24):null);}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView t(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
 TextView button(String s,int color,int fill,Runnable run){TextView v=t(s,15,color,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(18),dp(12),dp(18),dp(12));v.setBackground(ripple(bg(fill,24)));v.setMinHeight(dp(48));v.setMinWidth(dp(48));v.setFocusable(true);v.setOnClickListener(w->run.run());return v;}
 ImageView icon(int image,String name,int color,Runnable run){ImageView v=new ImageView(this);v.setImageResource(image);v.setColorFilter(color);v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));v.setContentDescription(name);v.setTooltipText(name);v.setBackground(ripple(null));v.setFocusable(true);v.setOnClickListener(w->run.run());return v;}
 void gap(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
 static LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(0,-2,1);}
 /** A settings-style row: one clear name, one quiet line of explanation. */
 LinearLayout option(String name,String detail,Runnable run){
  LinearLayout l=col();l.setGravity(Gravity.CENTER_VERTICAL);l.setMinimumHeight(dp(56));l.setPadding(dp(20),dp(12),dp(20),dp(12));l.addView(t(name,17,TEXT,false));if(!detail.isEmpty()){TextView d=t(detail,14,MUTED,false);d.setPadding(0,dp(2),0,0);l.addView(d);}
  if(run!=null){l.setBackground(ripple(bg(0,0)));l.setFocusable(true);l.setOnClickListener(v->run.run());}return l;
 }
 LinearLayout titleBar(String title){LinearLayout l=row();l.setPadding(dp(4),dp(4),dp(8),dp(4));l.setMinimumHeight(dp(56));l.addView(icon(R.drawable.ic_back,"Back",TEXT,this::onBackPressed));TextView v=t(title,20,TEXT,true);v.setPadding(dp(8),0,0,0);l.addView(v,fill());return l;}
 /** Title bar plus a scrolling column. */
 LinearLayout page(String title){LinearLayout root=col();root.setBackgroundColor(BG);root.addView(titleBar(title));ScrollView s=new ScrollView(this);LinearLayout body=col();body.setPadding(0,dp(4),0,dp(24));s.addView(body);root.addView(s,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);return body;}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 AlertDialog.Builder ask(String title,String message){return new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null);}
 static String duration(AudioStore.Clip c){return String.format(Locale.ROOT,"%d:%02d",c.seconds()/60,c.seconds()%60);}
}
