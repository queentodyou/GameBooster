package com.adblock.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Cfg.p(c).getBoolean("boot", false)) return;
        if (VpnService.prepare(c) != null) return; // izin VPN belum diberikan
        try {
            c.startForegroundService(new Intent(c, AdVpn.class));
        } catch (Exception ignored) {
            // sistem menolak memulai layanan dari boot
        }
    }
}
