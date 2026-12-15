package com.adblock.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Daftar domain iklan: bawaan, unduhan, dan buatan sendiri. */
final class Blocklist {
    static final class Cat {
        final String id, label, desc;
        final boolean def;
        final String[] domains;

        Cat(String id, String label, String desc, boolean def, String... domains) {
            this.id = id;
            this.label = label;
            this.desc = desc;
            this.def = def;
            this.domains = domains;
        }
    }

    static final class Source {
        final String id, label, url;

        Source(String label, String url) {
            this.label = label;
            this.url = url;
            this.id = Integer.toHexString(url.hashCode());
        }

        File file(Context c) {
            return new File(c.getFilesDir(), "src_" + id + ".txt");
        }
    }

    static final List<Cat> CATS = new ArrayList<>();

    static {
        CATS.add(new Cat("ads", "Jaringan iklan umum", "Iklan banner, video, dan aplikasi dari jaringan iklan besar", true,
                "doubleclick.net", "googleadservices.com", "googlesyndication.com", "adservice.google.com",
                "adnxs.com", "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "pubmatic.com",
                "rubiconproject.com", "openx.net", "adcolony.com", "applovin.com", "unityads.unity3d.com",
                "ads.mopub.com", "mopub.com", "inmobi.com", "vungle.com", "chartboost.com", "ironsrc.com",
                "supersonicads.com", "startappservice.com", "smaato.net", "mobfox.com", "amazon-adsystem.com",
                "advertising.com", "adsrvr.org", "moatads.com", "casalemedia.com", "contextweb.com",
                "adform.net", "bidswitch.net", "smartadserver.com", "teads.tv", "tapjoy.com", "fyber.com",
                "admob.com", "adsafeprotected.com", "serving-sys.com", "yieldmo.com", "mgid.com",
                "revcontent.com", "popads.net", "propellerads.com", "exoclick.com", "adcash.com"));
        CATS.add(new Cat("yt", "Iklan Google dan YouTube", "Server iklan yang dipakai YouTube dan aplikasi Google", true,
                "googleads.g.doubleclick.net", "pagead2.googlesyndication.com", "static.doubleclick.net",
                "ad.doubleclick.net", "securepubads.g.doubleclick.net", "tpc.googlesyndication.com",
                "adservice.google.co.id", "ads.youtube.com", "video-ad-stats.googlesyndication.com",
                "pubads.g.doubleclick.net", "partner.googleadservices.com", "www.googleadservices.com"));
        CATS.add(new Cat("track", "Pelacak dan analitik", "Pelacakan perilaku pengguna lintas aplikasi", true,
                "google-analytics.com", "analytics.google.com", "app-measurement.com", "flurry.com",
                "appsflyer.com", "adjust.com", "mixpanel.com", "segment.io", "amplitude.com", "hotjar.com",
                "scorecardresearch.com", "quantserve.com", "demdex.net", "krxd.net", "bluekai.com"));
        CATS.add(new Cat("meta", "Iklan dan pelacak Meta", "Audience Network dan pixel; feed Facebook sendiri tidak bisa diblokir lewat DNS", true,
                "an.facebook.com", "pixel.facebook.com", "analytics.facebook.com", "pixel.fbsbx.com"));
        CATS.add(new Cat("aggr", "Agresif", "Memblokir lebih banyak, tetapi bisa merusak sebagian aplikasi atau login", false,
                "imasdk.googleapis.com", "connect.facebook.net", "googletagmanager.com", "googletagservices.com",
                "firebaseinstallations.googleapis.com", "crashlytics.com", "settings.crashlytics.com"));
    }

    static final Source[] DEFAULT_SOURCES = {
            new Source("StevenBlack Hosts (iklan dan malware)", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"),
            new Source("AdGuard DNS Filter", "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt")};

    private static volatile Set<String> block = new HashSet<>();
    private static volatile Set<String> allow = new HashSet<>();
    private static volatile boolean loaded;

    static boolean loaded() {
        return loaded;
    }

    static int size() {
        return block.size();
    }

    static List<Source> sources(Context c) {
        List<Source> l = new ArrayList<>();
        for (Source s : DEFAULT_SOURCES) l.add(s);
        for (String u : Cfg.p(c).getStringSet("urls", new HashSet<>())) l.add(new Source(u, u));
        return l;
    }

    static boolean catOn(Context c, Cat k) {
        return Cfg.p(c).getBoolean("cat." + k.id, k.def);
    }

    static boolean srcOn(Context c, Source s) {
        return Cfg.p(c).getBoolean("src." + s.id, true);
    }

    static synchronized void reload(Context c) {
        Set<String> b = new HashSet<>();
        SharedPreferences sp = Cfg.p(c);
        for (Cat k : CATS) if (catOn(c, k)) for (String d : k.domains) b.add(d);
        for (Source s : sources(c)) {
            if (!srcOn(c, s)) continue;
            File f = s.file(c);
            if (!f.isFile()) continue;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String d = parseLine(line);
                    if (d != null) b.add(d);
                }
            } catch (Exception ignored) {
                // berkas rusak dilewati
            }
        }
        for (String line : sp.getString("customBlock", "").split("\n")) {
            String d = clean(line);
            if (d != null) b.add(d);
        }
        Set<String> a = new HashSet<>();
        for (String line : sp.getString("allow", "").split("\n")) {
            String d = clean(line);
            if (d != null) a.add(d);
        }
        block = b;
        allow = a;
        loaded = true;
    }

    private static String clean(String s) {
        String d = s.trim().toLowerCase(Locale.ROOT);
        return valid(d) ? d : null;
    }

    private static boolean valid(String d) {
        if (d == null || d.length() < 3 || d.length() > 253 || d.indexOf('.') < 0) return false;
        if (d.equals("localhost") || d.matches("[0-9.]+")) return false;
        for (int i = 0; i < d.length(); i++) {
            char ch = d.charAt(i);
            if (!(ch >= 'a' && ch <= 'z') && !(ch >= '0' && ch <= '9') && ch != '-' && ch != '.' && ch != '_') return false;
        }
        return true;
    }

    /** Mendukung format hosts, domain polos, dan sintaks AdGuard (||domain^). */
    static String parseLine(String line) {
        String s = line.trim();
        if (s.isEmpty() || s.startsWith("#") || s.startsWith("!") || s.startsWith("@@")) return null;
        int h = s.indexOf('#');
        if (h > 0) s = s.substring(0, h).trim();
        if (s.startsWith("||")) {
            String d = s.substring(2);
            int e = d.indexOf('^');
            if (e < 0) return null;
            String rest = d.substring(e + 1);
            if (!rest.isEmpty() && !rest.startsWith("$")) return null;
            return clean(d.substring(0, e));
        }
        String[] t = s.split("\\s+");
        if (t.length == 1) return clean(t[0]);
        if (t.length >= 2 && (t[0].equals("0.0.0.0") || t[0].equals("127.0.0.1"))) return clean(t[1]);
        return null;
    }

    private static boolean matches(Set<String> set, String name) {
        String n = name;
        while (true) {
            if (set.contains(n)) return true;
            int i = n.indexOf('.');
            if (i < 0) return false;
            n = n.substring(i + 1);
            if (n.indexOf('.') < 0) return false;
        }
    }

    static boolean isBlocked(String name) {
        if (name == null || name.isEmpty()) return false;
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".")) n = n.substring(0, n.length() - 1);
        if (matches(allow, n)) return false;
        return matches(block, n);
    }

    /** Mengunduh satu daftar. Mengembalikan jumlah baris yang berguna, atau -1 bila gagal. */
    static int download(Context c, Source s) {
        File tmp = new File(c.getFilesDir(), "src_" + s.id + ".tmp");
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(s.url).openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            con.setRequestProperty("User-Agent", "BlokIklan/1.0");
            if (con.getResponseCode() != 200) return -1;
            int n = 0;
            try (InputStream in = con.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int k;
                while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(tmp), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) if (parseLine(line) != null) n++;
            }
            if (n == 0) return -1;
            File f = s.file(c);
            if (f.exists()) f.delete();
            return tmp.renameTo(f) ? n : -1;
        } catch (Exception e) {
            return -1;
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }
}
