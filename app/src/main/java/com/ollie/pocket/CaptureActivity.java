package com.ollie.pocket;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
/** Widget, quick tile and watch complication share the same recorder. */
public class CaptureActivity extends Activity {
 @Override public void onCreate(Bundle b){super.onCreate(b);startActivity(new Intent(this,RecorderActivity.class));finish();}
}
