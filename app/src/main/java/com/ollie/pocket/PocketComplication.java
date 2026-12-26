package com.ollie.pocket;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import androidx.wear.watchface.complications.data.*;
import androidx.wear.watchface.complications.datasource.*;

/** Stateless tap-to-capture complication: no periodic updates or note text on the watch face. */
public final class PocketComplication extends ComplicationDataSourceService {
 private ComplicationData make(ComplicationType type,boolean preview) {
  PlainComplicationText description=new PlainComplicationText.Builder("Capture a Pocket voice note").build();
  PlainComplicationText shortLabel=new PlainComplicationText.Builder("Pocket").build();
  MonochromaticImage image=new MonochromaticImage.Builder(Icon.createWithResource(this,R.drawable.ic_mic)).build();
  PendingIntent capture=preview?null:PendingIntent.getActivity(this,171,new Intent(this,CaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  switch(type){
   case SHORT_TEXT: {
    ShortTextComplicationData.Builder b=new ShortTextComplicationData.Builder(shortLabel,description).setMonochromaticImage(image);if(capture!=null)b.setTapAction(capture);return b.build();
   }
   case LONG_TEXT: {
    LongTextComplicationData.Builder b=new LongTextComplicationData.Builder(new PlainComplicationText.Builder("Voice note").build(),description).setMonochromaticImage(image);if(capture!=null)b.setTapAction(capture);return b.build();
   }
   case MONOCHROMATIC_IMAGE: {
    MonochromaticImageComplicationData.Builder b=new MonochromaticImageComplicationData.Builder(image,description);if(capture!=null)b.setTapAction(capture);return b.build();
   }
   default:return null;
  }
 }
 @Override public ComplicationData getPreviewData(ComplicationType type){return make(type,true);}
 @Override public void onComplicationRequest(ComplicationRequest request,ComplicationRequestListener listener){try {listener.onComplicationData(make(request.getComplicationType(),false));} catch(android.os.RemoteException ignored) {}}
}
