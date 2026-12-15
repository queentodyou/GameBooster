package com.booster.game;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Store.p(c).getBoolean("autoWatch", false)) return;
        try {
            c.startForegroundService(new Intent(c, HudService.class));
        } catch (Exception ignored) {
            // sistem menolak memulai layanan dari boot
        }
    }
}
