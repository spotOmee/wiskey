package com.akshaykadam.pixelboard.extension.wiskey.permission;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;

import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;

/**
 * Lightweight, transparent Activity to request runtime RECORD_AUDIO permission
 * directly over whatever app the user is in without kicking them to App Info / Settings.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WisPermissionActivity extends Activity {

    private static final String TAG = "WisPermissionActivity";
    private static final int REQ_CODE_RECORD_AUDIO = 101;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_CODE_RECORD_AUDIO);
                return;
            }
        }
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CODE_RECORD_AUDIO) {
            if (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.i(TAG, "RECORD_AUDIO permission granted by user via dialog");
                WiskeyHapticFeedback.confirmation(this);
            } else {
                Log.w(TAG, "RECORD_AUDIO permission denied by user");
                WiskeyHapticFeedback.rejection(this);
            }
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
