package com.booster.game;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import java.io.BufferedReader;
import java.io.FileReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pembacaan info perangkat. */
final class Sys {
    static ActivityManager.MemoryInfo mem(Context c) {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        return m;
    }

    static int ramPercent(Context c) {
        ActivityManager.MemoryInfo m = mem(c);
        return (int) (100 - m.availMem * 100 / m.totalMem);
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

    static String thermal(Context c) {
        if (Build.VERSION.SDK_INT < 29) return "Tidak didukung";
        int s = ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).getCurrentThermalStatus();
        String[] n = {"Normal", "Hangat", "Sedang", "Panas", "Kritis", "Darurat", "Mati"};
        return s >= 0 && s < n.length ? n[s] : "?";
    }

    static boolean powerSave(Context c) {
        return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode();
    }

    static String storage() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        return gb(s.getAvailableBytes()) + " kosong dari " + gb(s.getTotalBytes());
    }

    static String cpu() {
        int n = Runtime.getRuntime().availableProcessors();
        StringBuilder b = new StringBuilder(n + " inti");
        for (int i = 0; i < n; i++) {
            try (BufferedReader r = new BufferedReader(new FileReader(
                    "/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"))) {
                int mhz = Integer.parseInt(r.readLine().trim()) / 1000;
                b.append("\nInti ").append(i).append(": ").append(mhz).append(" MHz");
            } catch (Exception e) {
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

    /** Menutup proses latar. Android 14+ hanya mengizinkan proses milik sendiri. */
    static String boost(Context c) {
        if (Build.VERSION.SDK_INT >= 34) {
            return "Android 14+ melarang aplikasi menutup aplikasi lain. RAM tersedia: " + gb(mem(c).availMem);
        }
        long before = mem(c).availMem;
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        int n = 0;
        for (ApplicationInfo a : launchable(c)) {
            if (Store.isWhitelisted(c, a.packageName)) continue;
            am.killBackgroundProcesses(a.packageName);
            n++;
        }
        long freed = Math.max(0, mem(c).availMem - before);
        return n + " aplikasi diproses, RAM bertambah " + (freed / 1048576) + " MB";
    }
}
