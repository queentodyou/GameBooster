package com.adblock.app;

import android.content.Context;
import android.content.SharedPreferences;

final class Cfg {
    static final String[][] DNS = {
            {"AdGuard DNS (blok iklan tambahan)", "94.140.14.14", "94.140.15.15"},
            {"Cloudflare", "1.1.1.1", "1.0.0.1"},
            {"Google", "8.8.8.8", "8.8.4.4"},
            {"Quad9", "9.9.9.9", "149.112.112.112"}};

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }
}
