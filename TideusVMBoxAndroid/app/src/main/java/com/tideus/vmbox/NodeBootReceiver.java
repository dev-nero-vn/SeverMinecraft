package com.tideus.vmbox;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

public class NodeBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        try {
            NodeServerService.start(context.getApplicationContext());
            Log.i(NodeServerService.TAG, "Node restart requested after boot");
        } catch (Exception e) {
            Log.e(NodeServerService.TAG, "Could not restart Node after boot", e);
        }
    }
}
