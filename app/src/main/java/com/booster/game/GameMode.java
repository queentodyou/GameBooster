package com.booster.game;

import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.provider.Settings;

/** Menerapkan profil game lalu mengembalikan pengaturan semula. */
final class GameMode {
    static boolean active(Context c) {
        return Store.p(c).getString("session", null) != null;
    }

    static void start(Context c, String pkg) {
        if (active(c)) stop(c);
        SharedPreferences.Editor e = Store.p(c).edit();
        e.putString("session", pkg).putLong("sessionStart", System.currentTimeMillis());

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Store.flag(c, pkg, "dnd", false) && nm.isNotificationPolicyAccessGranted()) {
            e.putInt("oldDnd", nm.getCurrentInterruptionFilter());
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        }

        if (Settings.System.canWrite(c)) {
            ContentResolver r = c.getContentResolver();
            int brightness = Store.num(c, pkg, "brightness", 0);
            if (brightness > 0) {
                e.putInt("oldBrightMode", Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 1));
                e.putInt("oldBright", Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128));
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, brightness * 255 / 100);
            }
            if (Store.flag(c, pkg, "rotation", false)) {
                e.putInt("oldRotation", Settings.System.getInt(r, Settings.System.ACCELEROMETER_ROTATION, 1));
                Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, 0);
            }
        }

        int volume = Store.num(c, pkg, "volume", 0);
        if (volume > 0) {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            e.putInt("oldVolume", am.getStreamVolume(AudioManager.STREAM_MUSIC));
            am.setStreamVolume(AudioManager.STREAM_MUSIC,
                    am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * volume / 100, 0);
        }
        e.apply();
        Cooler.animStart(c);

        if (Store.flag(c, pkg, "clean", true)) Sys.boost(c);
        // layanan memantau layar, menampilkan HUD, dan mengakhiri sesi saat game ditutup
        c.startForegroundService(new Intent(c, HudService.class));
    }

    static void stop(Context c) {
        SharedPreferences p = Store.p(c);
        String pkg = p.getString("session", null);
        if (pkg == null) return;

        Cooler.restore(c);
        Cooler.animStop(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (p.contains("oldDnd") && nm.isNotificationPolicyAccessGranted()) {
            nm.setInterruptionFilter(p.getInt("oldDnd", NotificationManager.INTERRUPTION_FILTER_ALL));
        }
        if (Settings.System.canWrite(c)) {
            ContentResolver r = c.getContentResolver();
            if (p.contains("oldBright")) {
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, p.getInt("oldBright", 128));
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, p.getInt("oldBrightMode", 1));
            }
            if (p.contains("oldRotation")) {
                Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, p.getInt("oldRotation", 1));
            }
        }
        if (p.contains("oldVolume")) {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, p.getInt("oldVolume", 5), 0);
        }

        Store.addSession(c, pkg, (System.currentTimeMillis() - p.getLong("sessionStart", System.currentTimeMillis())) / 1000);
        p.edit().remove("session").remove("sessionStart").remove("oldDnd").remove("oldBright")
                .remove("oldBrightMode").remove("oldRotation").remove("oldVolume").apply();
        if (!p.getBoolean("autoWatch", false)) c.stopService(new Intent(c, HudService.class));
    }
}
