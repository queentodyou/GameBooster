package com.efootball.cfg;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Daftar variabel konsol Unreal Engine 4 yang umum dipakai untuk grafis mobile. */
final class Cvars {
    static final float OFF = Float.NaN;

    static final class Def {
        final String group, key, label, desc;
        final float min, max, step;
        final boolean isInt;
        final float[] preset; // hemat, seimbang, kualitas; NaN = tidak ditulis

        Def(String group, String key, String label, String desc, float min, float max, float step,
            boolean isInt, float low, float bal, float high) {
            this.group = group;
            this.key = key;
            this.label = label;
            this.desc = desc;
            this.min = min;
            this.max = max;
            this.step = step;
            this.isInt = isInt;
            this.preset = new float[]{low, bal, high};
        }

        int steps() {
            return Math.round((max - min) / step);
        }

        float defaultValue() {
            for (int i : new int[]{1, 0, 2}) if (!Float.isNaN(preset[i])) return preset[i];
            return min;
        }
    }

    static final List<Def> ALL = new ArrayList<>();

    private static void add(String g, String k, String l, String d, float mn, float mx, float st,
                            boolean i, float lo, float ba, float hi) {
        ALL.add(new Def(g, k, l, d, mn, mx, st, i, lo, ba, hi));
    }

    static {
        String r = "Resolusi";
        add(r, "r.ScreenPercentage", "Skala resolusi render (%)", "Lebih rendah = FPS naik, gambar lebih buram.", 50, 100, 5, true, 70, OFF, 100);
        add(r, "r.MobileContentScaleFactor", "Skala konten mobile", "0,5 sampai 2,0. Lebih rendah = lebih ringan.", 0.5f, 2f, 0.1f, false, 0.8f, OFF, OFF);
        add(r, "sg.ResolutionQuality", "Kualitas resolusi (%)", "Grup skalabilitas resolusi.", 50, 100, 5, true, 70, 85, 100);
        String q = "Kualitas";
        add(q, "sg.ViewDistanceQuality", "Jarak pandang", "0 terendah, 3 tertinggi.", 0, 3, 1, true, 1, 2, 3);
        add(q, "sg.ShadowQuality", "Kualitas bayangan", "0 terendah, 3 tertinggi.", 0, 3, 1, true, 0, 2, 3);
        add(q, "sg.PostProcessQuality", "Pasca-proses", "0 terendah, 3 tertinggi.", 0, 3, 1, true, 0, 2, 3);
        add(q, "sg.TextureQuality", "Kualitas tekstur", "Tekstur tinggi memakai lebih banyak RAM.", 0, 3, 1, true, 1, 2, 3);
        add(q, "sg.EffectsQuality", "Kualitas efek", "0 terendah, 3 tertinggi.", 0, 3, 1, true, 0, 2, 3);
        add(q, "sg.FoliageQuality", "Kualitas rumput/tanaman", "0 terendah, 3 tertinggi.", 0, 3, 1, true, 0, 2, 3);
        add(q, "r.MaxAnisotropy", "Anisotropic filtering", "Tekstur tetap tajam dari sudut miring. 0 = mati.", 0, 16, 2, true, 0, 4, 8);
        String e = "Efek";
        add(e, "r.ShadowQuality", "Bayangan (detail)", "0 mematikan bayangan dinamis.", 0, 5, 1, true, 0, 2, 4);
        add(e, "r.PostProcessAAQuality", "Anti-aliasing", "0 mati. Lebih tinggi = tepi lebih halus, lebih berat.", 0, 6, 1, true, 0, 3, 4);
        add(e, "r.MotionBlurQuality", "Motion blur", "0 mematikan blur gerakan.", 0, 4, 1, true, 0, 0, 2);
        add(e, "r.DepthOfFieldQuality", "Depth of field", "0 mematikan blur kedalaman.", 0, 4, 1, true, 0, 0, 2);
        add(e, "r.BloomQuality", "Bloom (cahaya berpendar)", "0 mati.", 0, 5, 1, true, 1, 3, 4);
        add(e, "r.LensFlareQuality", "Lens flare", "0 mati.", 0, 3, 1, true, 0, 0, 2);
        add(e, "r.SSR.Quality", "Pantulan layar (SSR)", "0 mati. Tidak semua game memakainya.", 0, 4, 1, true, 0, 0, 2);
        String p = "Performa";
        add(p, "t.MaxFPS", "FPS maksimum", "Batas FPS yang diminta. Game bisa memakai batasnya sendiri.", 30, 120, 10, true, 60, 60, OFF);
        add(p, "r.Streaming.PoolSize", "Kolam streaming tekstur (MB)", "Terlalu besar bisa membuat game tertutup sendiri.", 100, 1500, 50, true, 400, 700, 1000);
        add(p, "r.VSync", "VSync", "0 mematikan sinkronisasi layar.", 0, 1, 1, true, 0, OFF, OFF);
        add(p, "r.SkeletalMeshLODBias", "Detail model pemain", "Lebih tinggi = model pemain lebih kasar tapi ringan.", 0, 4, 1, true, 1, OFF, OFF);
    }

    static String fmt(Def d, float v) {
        return d.isInt ? String.valueOf(Math.round(v)) : String.format(Locale.US, "%.1f", v);
    }

    static float value(SharedPreferences sp, Def d) {
        return sp.getFloat("v." + d.key, d.defaultValue());
    }

    static boolean enabled(SharedPreferences sp, Def d) {
        return sp.getBoolean("on." + d.key, false);
    }

    static void applyPreset(SharedPreferences sp, int idx) {
        SharedPreferences.Editor e = sp.edit();
        for (Def d : ALL) {
            float v = d.preset[idx];
            e.putBoolean("on." + d.key, !Float.isNaN(v));
            if (!Float.isNaN(v)) e.putFloat("v." + d.key, v);
        }
        e.apply();
    }

    static String build(SharedPreferences sp) {
        StringBuilder b = new StringBuilder("; Dibuat oleh eFootball Config\n[SystemSettings]\n");
        int n = 0;
        for (Def d : ALL) {
            if (!enabled(sp, d)) continue;
            b.append(d.key).append('=').append(fmt(d, value(sp, d))).append('\n');
            n++;
        }
        if (n == 0) b.append("; (belum ada setelan yang diaktifkan)\n");
        return b.toString();
    }
}
