package com.adblock.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Tombol cepat di panel notifikasi untuk menyalakan atau mematikan pemblokir. */
public class AdTile extends TileService {
    @Override public void onStartListening() {
        update();
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(AdVpn.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Blok Iklan");
        t.updateTile();
    }

    @SuppressWarnings("deprecation")
    @Override public void onClick() {
        if (AdVpn.running) {
            startService(new Intent(this, AdVpn.class).setAction(AdVpn.ACTION_STOP));
            return;
        }
        Intent i = new Intent(this, MainActivity.class).putExtra("start", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
