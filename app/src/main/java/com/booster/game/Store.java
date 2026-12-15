package com.booster.game;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

/** Penyimpanan lokal: daftar game, profil, statistik, pengaturan. */
final class Store {
    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("booster", Context.MODE_PRIVATE);
    }

    static Set<String> set(Context c, String key) {
        return new HashSet<>(p(c).getStringSet(key, new HashSet<>()));
    }

    static void toggle(Context c, String key, String value, boolean on) {
        Set<String> s = set(c, key);
        if (on) s.add(value); else s.remove(value);
        p(c).edit().putStringSet(key, s).apply();
    }

    static boolean isWhitelisted(Context c, String pkg) {
        return set(c, "whitelist").contains(pkg);
    }

    static boolean flag(Context c, String pkg, String name, boolean def) {
        return p(c).getBoolean(pkg + "." + name, def);
    }

    static void setFlag(Context c, String pkg, String name, boolean v) {
        p(c).edit().putBoolean(pkg + "." + name, v).apply();
    }

    static int num(Context c, String pkg, String name, int def) {
        return p(c).getInt(pkg + "." + name, def);
    }

    static void setNum(Context c, String pkg, String name, int v) {
        p(c).edit().putInt(pkg + "." + name, v).apply();
    }

    static long playSeconds(Context c, String pkg) {
        return p(c).getLong(pkg + ".time", 0);
    }

    static void addSession(Context c, String pkg, long seconds) {
        p(c).edit()
                .putLong(pkg + ".time", playSeconds(c, pkg) + seconds)
                .putInt(pkg + ".count", num(c, pkg, "count", 0) + 1)
                .apply();
    }
}
