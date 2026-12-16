package com.booster.game;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

/** Tindakan otomatis saat HP panas: turunkan kecerahan, batasi refresh rate, hidupkan hemat baterai. */
final class Cooler {
    private static final String SECURE = "android.permission.WRITE_SECURE_SETTINGS";

    static boolean secure(Context c) {
        return c.checkSelfPermission(SECURE) == PackageManager.PERMISSION_GRANTED;
    }

    static int level(Context c) {
        return Store.p(c).getInt("coolLevel", 0);
    }

    /** Menaikkan tingkat pendinginan (1 = kecerahan dan Hz, 2 = ditambah hemat baterai). Mengembalikan true bila ada perubahan. */
    static boolean apply(Context c, int level) {
        SharedPreferences p = Store.p(c);
        int cur = level(c);
        if (level <= cur) return false;
        SharedPreferences.Editor e = p.edit();
        ContentResolver r = c.getContentResolver();
        try {
            if (Settings.System.canWrite(c)) {
                if (cur == 0) {
                    e.putInt("co.bright", Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128));
                    e.putInt("co.bmode", Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 1));
                    e.putFloat("co.peak", Settings.System.getFloat(r, "peak_refresh_rate", -1f));
                    e.putFloat("co.min", Settings.System.getFloat(r, "min_refresh_rate", -1f));
                    e.commit();
                    int b = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128);
                    Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                    Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, Math.min(b, 128));
                    if (p.getBoolean("coolHz", true)) {
                        if (p.getFloat("co.peak", -1f) > 0) Settings.System.putFloat(r, "peak_refresh_rate", 60f);
                        if (p.getFloat("co.min", -1f) > 0) Settings.System.putFloat(r, "min_refresh_rate", 60f);
                    }
                }
            }
            if (level >= 2 && cur < 2 && secure(c)) {
                e = p.edit();
                e.putInt("co.lp", Settings.Global.getInt(r, "low_power", 0)).commit();
                Settings.Global.putInt(r, "low_power", 1);
            }
        } catch (Exception ignored) {
            // vendor tidak mendukung salah satu setelan; sisanya tetap diterapkan
        }
        p.edit().putInt("coolLevel", level).apply();
        return true;
    }

    static void restore(Context c) {
        SharedPreferences p = Store.p(c);
        int lv = level(c);
        if (lv == 0) return;
        ContentResolver r = c.getContentResolver();
        try {
            if (Settings.System.canWrite(c) && p.contains("co.bright")) {
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, p.getInt("co.bright", 128));
                Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, p.getInt("co.bmode", 1));
                if (p.getFloat("co.peak", -1f) > 0) Settings.System.putFloat(r, "peak_refresh_rate", p.getFloat("co.peak", 60f));
                if (p.getFloat("co.min", -1f) > 0) Settings.System.putFloat(r, "min_refresh_rate", p.getFloat("co.min", 60f));
            }
            if (lv >= 2 && p.contains("co.lp") && secure(c)) {
                Settings.Global.putInt(r, "low_power", p.getInt("co.lp", 0));
            }
        } catch (Exception ignored) {
            // pengaturan tidak bisa dipulihkan; pengguna bisa mengubahnya manual
        }
        p.edit().putInt("coolLevel", 0).remove("co.bright").remove("co.bmode").remove("co.peak")
                .remove("co.min").remove("co.lp").apply();
    }

    private static final String[] ANIM = {"window_animation_scale", "transition_animation_scale", "animator_duration_scale"};

    static void animStart(Context c) {
        if (!Store.p(c).getBoolean("animScale", false) || !secure(c)) return;
        ContentResolver r = c.getContentResolver();
        SharedPreferences.Editor e = Store.p(c).edit();
        try {
            for (String k : ANIM) {
                e.putFloat("an." + k, Settings.Global.getFloat(r, k, 1f));
                Settings.Global.putFloat(r, k, 0.5f);
            }
            e.putBoolean("anSaved", true);
        } catch (Exception ignored) {
            // tidak didukung
        }
        e.apply();
    }

    static void animStop(Context c) {
        SharedPreferences p = Store.p(c);
        if (!p.getBoolean("anSaved", false) || !secure(c)) return;
        ContentResolver r = c.getContentResolver();
        SharedPreferences.Editor e = p.edit();
        try {
            for (String k : ANIM) {
                Settings.Global.putFloat(r, k, p.getFloat("an." + k, 1f));
                e.remove("an." + k);
            }
        } catch (Exception ignored) {
            // tidak bisa dipulihkan
        }
        e.putBoolean("anSaved", false).apply();
    }
}
