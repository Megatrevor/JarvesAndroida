package com.jarves.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class TaskerReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String command = intent != null ? intent.getStringExtra("command") : null;

        if (command == null || command.trim().isEmpty()) {
            return;
        }

        Intent serviceIntent = new Intent(context, JarvesService.class);
        serviceIntent.setAction("TASKER_COMMAND");
        serviceIntent.putExtra("command", command.trim());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            context.startService(serviceIntent);
        }
    }
}
