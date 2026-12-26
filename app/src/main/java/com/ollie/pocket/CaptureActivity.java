package com.ollie.pocket;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
/** Dedicated launcher/quick tile/widget entry that opens the capture UI. */
public class CaptureActivity extends Activity {
 @Override public void onCreate(Bundle b){super.onCreate(b);startActivity(new Intent(this,MainActivity.class).putExtra("capture",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();}
}
