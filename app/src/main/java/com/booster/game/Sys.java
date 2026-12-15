package com.booster.game;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Process;
import android.os.StatFs;
import android.view.Display;
import java.io.BufferedReader;
import java.io.FileReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pembacaan info perangkat dari sumber yang sama dengan aplikasi Pengaturan. */
final class Sys {
    static ActivityManager.MemoryInfo mem(Context c) {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        return m;
    }

    /** {total, tersedia} dalam byte, dari /proc/meminfo (MemAvailable) seperti Pengaturan. */
    static long[] memory(Context c) {
        long total = 0, avail = 0;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String l;
            while ((l = r.readLine()) != null) {
                if (l.startsWith("MemTotal:")) total = kb(l);
                else if (l.startsWith("MemAvailable:")) { avail = kb(l); break; }
            }
        } catch (Exception ignored) {
            // lanjut ke cadangan
        }
        if (total <= 0 || avail <= 0) {
            ActivityManager.MemoryInfo m = mem(c);
            return new long[]{m.totalMem, m.availMem};
        }
        return new long[]{total * 1024, avail * 1024};
    }

    private static long kb(String l) {
        return Long.parseLong(l.trim().split("\\s+")[1]);
    }

    static int ramPercent(Context c) {
        long[] m = memory(c);
        return (int) (100 - m[1] * 100 / m[0]);
    }

    static String gb(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0);
    }

    private static Intent battery(Context c) {
        return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    static float temp(Context c) {
        Intent i = battery(c);
        return i == null ? 0 : i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
    }

    static int batteryPercent(Context c) {
        Intent i = battery(c);
        if (i == null) return 0;
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, scale);
    }

    static boolean charging(Context c) {
        Intent i = battery(c);
        if (i == null) return false;
        int s = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL;
    }

    /** Arus baterai dalam mA (selalu positif; unit pabrikan bisa µA atau mA). */
    static int milliamps(Context c) {
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        long v = Math.abs(bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
        if (v > 20000) v /= 1000;
        return (int) v;
    }

    static float watts(Context c) {
        Intent i = battery(c);
        int mv = i == null ? 0 : i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        return milliamps(c) * mv / 1000000f;
    }

    static String thermal(Context c) {
        if (Build.VERSION.SDK_INT < 29) return "Tidak didukung";
        int s = ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).getCurrentThermalStatus();
        String[] n = {"Normal", "Hangat", "Sedang", "Panas", "Kritis", "Darurat", "Mati"};
        return s >= 0 && s < n.length ? n[s] : "?";
    }

    /** 1.0 = mulai dibatasi sistem. NaN bila HP tidak mendukung. */
    static float headroom(Context c) {
        if (Build.VERSION.SDK_INT < 30) return Float.NaN;
        return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).getThermalHeadroom(5);
    }

    static boolean powerSave(Context c) {
        return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode();
    }

    static float storageFreeFrac() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        return s.getAvailableBytes() / (float) s.getTotalBytes();
    }

    static String storage() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        return gb(s.getAvailableBytes()) + " kosong dari " + gb(s.getTotalBytes());
    }

    static int refreshHz(Context c) {
        Display d = ((DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        return d == null ? 60 : Math.round(d.getRefreshRate());
    }

    @SuppressWarnings("deprecation")
    static int[] screen(Context c) {
        Display d = ((DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        d.getRealMetrics(m);
        return new int[]{m.widthPixels, m.heightPixels};
    }

    static float maxHz(Context c) {
        Display d = ((DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        float best = 60;
        if (d != null) for (Display.Mode m : d.getSupportedModes()) best = Math.max(best, m.getRefreshRate());
        return best;
    }

    static String cpu() {
        int n = Runtime.getRuntime().availableProcessors();
        StringBuilder b = new StringBuilder(n + " inti");
        for (int i = 0; i < n; i++) {
            try (BufferedReader r = new BufferedReader(new FileReader(
                    "/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"))) {
                int mhz = Integer.parseInt(r.readLine().trim()) / 1000;
                b.append("\nInti ").append(i).append(": ").append(mhz).append(" MHz");
            } catch (Exception ignored) {
                // sebagian HP menutup akses ke file ini
            }
        }
        return b.toString();
    }

    /** Latensi koneksi TCP dalam ms, -1 bila gagal. Jangan dipanggil di thread UI. */
    static int ping(String host, int port) {
        long start = System.nanoTime();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), 2000);
            return (int) ((System.nanoTime() - start) / 1000000);
        } catch (Exception e) {
            return -1;
        }
    }

    // ---- aplikasi & game ----
    static List<ApplicationInfo> launchable(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ApplicationInfo> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            ApplicationInfo a = r.activityInfo.applicationInfo;
            if (a.packageName.equals(c.getPackageName()) || seen.contains(a.packageName)) continue;
            seen.add(a.packageName);
            out.add(a);
        }
        out.sort((x, y) -> x.loadLabel(pm).toString().compareToIgnoreCase(y.loadLabel(pm).toString()));
        return out;
    }

    @SuppressWarnings("deprecation")
    static boolean isGame(ApplicationInfo a) {
        return a.category == ApplicationInfo.CATEGORY_GAME || (a.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
    }

    static boolean gamePkg(Context c, String pkg) {
        if (Store.set(c, "hidden").contains(pkg)) return false;
        if (Store.set(c, "games").contains(pkg)) return true;
        try {
            return isGame(c.getPackageManager().getApplicationInfo(pkg, 0));
        } catch (Exception e) {
            return false;
        }
    }

    // ---- aplikasi yang sedang di layar ----
    static final class Fg {
        long last;
        String pkg;
    }

    @SuppressWarnings("deprecation")
    static boolean hasUsageAccess(Context c) {
        AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    /** Paket yang sedang tampil di layar, atau null (mis. di layar utama). */
    static String foreground(Context c, Fg s) {
        UsageStatsManager um = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        long from = s.last == 0 ? now - 3600000L : s.last - 2000;
        UsageEvents ev = um.queryEvents(from, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            int t = e.getEventType();
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) s.pkg = e.getPackageName();
            else if (t == UsageEvents.Event.ACTIVITY_PAUSED && e.getPackageName().equals(s.pkg)) s.pkg = null;
        }
        s.last = now;
        return s.pkg;
    }

    /** Menutup proses latar. Mengembalikan RAM yang dibebaskan (byte), atau -1 bila dilarang sistem. */
    static long boost(Context c) {
        if (Build.VERSION.SDK_INT >= 34) return -1;
        long before = memory(c)[1];
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (ApplicationInfo a : launchable(c)) {
            if (Store.isWhitelisted(c, a.packageName)) continue;
            am.killBackgroundProcesses(a.packageName);
        }
        return Math.max(0, memory(c)[1] - before);
    }
}
