package com.ollie.pocket;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public class CaptureWidget extends AppWidgetProvider{
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){
  PendingIntent p=PendingIntent.getActivity(c,0,new Intent(c,CaptureActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  for(int id:ids){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);v.setOnClickPendingIntent(R.id.widget,p);m.updateAppWidget(id,v);}
 }
}
