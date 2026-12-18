package com.truedetector.sharefixture;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

public final class SenderActivity extends Activity {
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        String mode=getIntent().getStringExtra("mode");
        if(!"deny".equals(mode)&&!"extra".equals(mode)&&!"clip".equals(mode)){finish();return;}
        Uri note=Uri.parse("content://com.truedetector.sharefixture.notes/"+mode+"/sample.opus");
        Intent share=new Intent(Intent.ACTION_SEND).setClassName("com.truedetector.sharelab","com.truedetector.sharelab.ShareActivity");
        share.setType("audio/ogg");
        share.setClipData(ClipData.newRawUri("Synthetic public test audio",note));
        if(!"clip".equals(mode))share.putExtra(Intent.EXTRA_STREAM,note);
        if(!"deny".equals(mode))share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(share);
        Log.i("TDShareFixture","SENDER_STARTED_"+mode);
        finish();
    }
}
