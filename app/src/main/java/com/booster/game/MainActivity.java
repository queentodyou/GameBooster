package com.booster.game;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF151B2B, ACCENT = Widgets.ACCENT, GRAY = Widgets.GRAY;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Float> ramHist = new ArrayList<>(), tempHist = new ArrayList<>();
    private final TextView[] nav = new TextView[5];
    private LinearLayout content;
    private int tab;
    private String page;
    private LinearLayout shapeRow;
    private FrameLayout previewBox;

    private Widgets.Gauge gRam, gTemp, gBat;
    private Widgets.Graph grRam, grTemp;
    private TextView info, scoreNum, scoreTips;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            int ram = Sys.ramPercent(MainActivity.this);
            float t = Sys.temp(MainActivity.this);
            push(ramHist, ram);
            push(tempHist, t);
            if (tab == 0 && gRam != null) updateHome(ram, t);
            handler.postDelayed(this, 1000);
        }
    };

    private static void push(ArrayList<Float> l, float v) {
        l.add(v);
        while (l.size() > 60) l.remove(0);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        String[] names = {"🏠\nBeranda", "🎮\nGame", "✨\nFitur Pro", "🛠\nAlat", "⚙\nSetelan"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = text(names[i], 12);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> { tab = n; page = null; render(); });
            nav[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(bar);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
        handler.post(refresh);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }

    private void render() {
        content.removeAllViews();
        gRam = gTemp = gBat = null;
        shapeRow = null;
        previewBox = null;
        for (int i = 0; i < nav.length; i++) nav[i].setTextColor(i == tab ? ACCENT : GRAY);
        if (tab == 0) home();
        else if (tab == 1) games();
        else if (tab == 2) features();
        else if (tab == 3) tools();
        else settings();
    }

    // ================= Beranda =================
    private void home() {
        title("⚡ GAME BOOSTER");
        String session = Store.p(this).getString("session", null);
        if (session != null) {
            card("🟢 Sesi game aktif: " + label(session));
            button("Akhiri sesi & pulihkan pengaturan", v -> { GameMode.stop(this); render(); });
        }

        final Widgets.Ring ring = new Widgets.Ring(this);
        ring.setOnClickListener(v -> ring.play(() -> {
            long freed = Sys.boost(this);
            if (freed < 0) {
                ring.sub = "Android 14+: terbatas";
                toast("Android 14+ melarang aplikasi menutup aplikasi lain. Gunakan Mode Game agar HP lebih siap main.");
            } else {
                ring.sub = "+" + freed / 1048576 + " MB RAM";
            }
            ring.invalidate();
        }));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(dp(220), dp(220));
        rp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(ring, rp);

        LinearLayout row = new LinearLayout(this);
        gRam = new Widgets.Gauge(this, "RAM", false);
        gTemp = new Widgets.Gauge(this, "SUHU", false);
        gBat = new Widgets.Gauge(this, "BATERAI", true);
        for (Widgets.Gauge g : new Widgets.Gauge[]{gRam, gTemp, gBat}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            row.addView(g, p);
        }
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout score = box();
        TextView h = text("KESIAPAN MAIN", 12);
        h.setTextColor(GRAY);
        score.addView(h);
        scoreNum = text("-", 40);
        scoreNum.setTypeface(Typeface.DEFAULT_BOLD);
        score.addView(scoreNum);
        scoreTips = text("", 13);
        scoreTips.setTextColor(GRAY);
        score.addView(scoreTips);

        LinearLayout graphs = box();
        TextView g1 = text("RAM terpakai, 60 detik terakhir", 12);
        g1.setTextColor(GRAY);
        graphs.addView(g1);
        grRam = new Widgets.Graph(this, ACCENT, 0, 100, 100);
        graphs.addView(grRam, new LinearLayout.LayoutParams(-1, dp(70)));
        TextView g2 = text("Suhu baterai, 60 detik terakhir", 12);
        g2.setTextColor(GRAY);
        g2.setPadding(0, dp(10), 0, 0);
        graphs.addView(g2);
        grTemp = new Widgets.Graph(this, 0xFFFFC145, 20, 55, 55);
        graphs.addView(grTemp, new LinearLayout.LayoutParams(-1, dp(70)));

        info = card("");
        updateHome(Sys.ramPercent(this), Sys.temp(this));
    }

    private void updateHome(int ram, float t) {
        int bat = Sys.batteryPercent(this);
        gRam.set(ram / 100f, ram + "%");
        gTemp.set((t - 20f) / 35f, String.format(Locale.US, "%.0f°", t));
        gBat.set(bat / 100f, bat + "%");
        grRam.setAll(ramHist);
        grTemp.setAll(tempHist);

        int score = 100;
        List<String> tips = new ArrayList<>();
        if (ram > 85) { score -= 25; tips.add("• RAM hampir penuh, tutup aplikasi yang tidak dipakai"); }
        else if (ram > 70) score -= 10;
        if (t >= 42) { score -= 25; tips.add("• Suhu tinggi, lepas casing atau berhenti mengisi daya"); }
        else if (t >= 38) score -= 10;
        if (Sys.powerSave(this)) { score -= 15; tips.add("• Hemat baterai aktif, matikan agar performa penuh"); }
        if (Sys.storageFreeFrac() < 0.1f) { score -= 10; tips.add("• Penyimpanan hampir penuh"); }
        if (bat < 20 && !Sys.charging(this)) { score -= 10; tips.add("• Baterai rendah"); }
        score = Math.max(0, score);
        scoreNum.setText(score + " / 100");
        scoreNum.setTextColor(Widgets.colorFor(1 - score / 100f));
        scoreTips.setText(tips.isEmpty() ? "HP siap untuk bermain." : String.join("\n", tips));

        float hr = Sys.headroom(this);
        String heat = Float.isNaN(hr) ? "-" : Math.round(hr * 100) + "% dari batas";
        info.setText("Layar: " + Sys.refreshHz(this) + " Hz\nStatus termal: " + Sys.thermal(this)
                + "\nBeban panas: " + heat
                + "\nDaya: " + (Sys.charging(this) ? "mengisi " : "terpakai ") + String.format(Locale.US, "%.1f W", Sys.watts(this))
                + " (" + Sys.milliamps(this) + " mA)"
                + "\nRAM tersedia: " + Sys.gb(Sys.memory(this)[1]) + " dari " + Sys.gb(Sys.memory(this)[0])
                + "\nPenyimpanan: " + Sys.storage());
    }

    // ================= Game =================
    private void games() {
        title("🎮 Game Saya");
        globalSwitch("Aktifkan otomatis saat game dibuka dari mana saja", "autoWatch", false, on -> {
            if (!on) {
                if (!GameMode.active(this)) stopService(new Intent(this, HudService.class));
            } else if (!Sys.hasUsageAccess(this)) {
                toast("Izinkan 'Akses penggunaan' untuk Game Booster");
                open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } else {
                startForegroundService(new Intent(this, HudService.class));
            }
        });
        button("+ Tambah / hapus game", v -> pickApps("Pilih game", "games"));

        PackageManager pm = getPackageManager();
        Set<String> added = Store.set(this, "games");
        Set<String> hidden = Store.set(this, "hidden");
        int shown = 0;
        for (ApplicationInfo a : Sys.launchable(this)) {
            String pkg = a.packageName;
            if (!(added.contains(pkg) || (Sys.isGame(a) && !hidden.contains(pkg)))) continue;
            shown++;
            LinearLayout box = box();
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(a.loadIcon(pm));
            row.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
            long s = Store.playSeconds(this, pkg);
            TextView t = text(a.loadLabel(pm) + "\n" + (s / 3600) + " j " + (s % 3600 / 60) + " m · "
                    + Store.num(this, pkg, "count", 0) + " sesi", 15);
            t.setPadding(dp(12), 0, 0, 0);
            row.addView(t);
            box.addView(row);
            LinearLayout actions = new LinearLayout(this);
            actions.addView(small("▶ Main", v -> launch(pkg)), new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(small("⚙ Profil", v -> profile(pkg, a.loadLabel(pm).toString())), new LinearLayout.LayoutParams(0, -2, 1));
            box.addView(actions);
        }
        if (shown == 0) card("Belum ada game terdeteksi. Tambahkan lewat tombol di atas.");
    }

    private String label(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { toast("Aplikasi tidak bisa dibuka"); return; }
        GameMode.start(this, pkg);
        startActivity(i);
    }

    private void profile(String pkg, String name) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(8), dp(20), dp(8));
        check(l, "Bersihkan RAM sebelum main", Store.flag(this, pkg, "clean", true), v -> Store.setFlag(this, pkg, "clean", v));
        check(l, "Tampilkan HUD dan panel game", Store.flag(this, pkg, "hud", true), v -> Store.setFlag(this, pkg, "hud", v));
        check(l, "Jangan Ganggu (blokir notifikasi)", Store.flag(this, pkg, "dnd", false), v -> Store.setFlag(this, pkg, "dnd", v));
        check(l, "Kunci rotasi otomatis", Store.flag(this, pkg, "rotation", false), v -> Store.setFlag(this, pkg, "rotation", v));
        slider(l, "Kecerahan % (0 = tidak diubah)", 100, Store.num(this, pkg, "brightness", 0), v -> Store.setNum(this, pkg, "brightness", v));
        slider(l, "Volume media % (0 = tidak diubah)", 100, Store.num(this, pkg, "volume", 0), v -> Store.setNum(this, pkg, "volume", v));
        ScrollView s = new ScrollView(this);
        s.addView(l);
        new AlertDialog.Builder(this).setTitle(name).setView(s)
                .setPositiveButton("Selesai", null)
                .setNegativeButton("Hapus dari daftar", (d, w) -> {
                    Store.toggle(this, "games", pkg, false);
                    Store.toggle(this, "hidden", pkg, true);
                    render();
                }).show();
    }

    private void pickApps(String heading, String key) {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = Sys.launchable(this);
        CharSequence[] names = new CharSequence[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        Set<String> selected = Store.set(this, key);
        Set<String> hidden = Store.set(this, "hidden");
        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo a = apps.get(i);
            names[i] = a.loadLabel(pm);
            checked[i] = selected.contains(a.packageName)
                    || (key.equals("games") && Sys.isGame(a) && !hidden.contains(a.packageName));
        }
        new AlertDialog.Builder(this).setTitle(heading)
                .setMultiChoiceItems(names, checked, (d, i, on) -> {
                    String pkg = apps.get(i).packageName;
                    Store.toggle(this, key, pkg, on);
                    if (key.equals("games")) Store.toggle(this, "hidden", pkg, !on);
                })
                .setPositiveButton("Selesai", (d, w) -> render()).show();
    }

    // ================= Alat =================
    private void tools() {
        title("🛠 Alat");
        TextView net = card("Tes ping belum dijalankan");
        button("Tes ping & jitter", v -> pingTest(net));
        button("Info CPU", v -> dialog("CPU", Sys.cpu()));
        button("Tips game port (emulator Windows/Android)", v -> dialog("Tips game berat",
                "• Turunkan resolusi render di emulator/launcher game, ini penghemat panas terbesar.\n"
                + "• Batasi FPS ke 30 atau 60 bila game tidak butuh lebih.\n"
                + "• Pilih driver grafis dan preset sesuai chipset HP, ikuti dokumentasi emulatornya.\n"
                + "• Lepas casing tebal dan jangan main sambil mengisi daya; pakai kipas pendingin eksternal bila ada.\n"
                + "• Tutup aplikasi lain dan matikan sinkronisasi latar.\n"
                + "• Pakai Mode Dingin otomatis di Setelan agar kecerahan dan refresh rate turun sebelum HP terlalu panas.\n\n"
                + "Aplikasi ini tidak bisa menaikkan performa CPU/GPU atau mendinginkan HP secara fisik; ia hanya mengurangi beban di luar game."));
        button("Info perangkat & layar", v -> dialog("Perangkat", deviceInfo()));
        button("Tes multi-sentuh", v -> touchTest());
        button("Daftar pengecualian boost", v -> pickApps("Jangan ditutup saat boost", "whitelist"));
        button("Pengaturan jaringan (DNS privat)", v -> open(new Intent(Settings.ACTION_WIRELESS_SETTINGS)));
        button("Optimasi baterai", v -> open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        button("Pengaturan layar / refresh rate", v -> open(new Intent(Settings.ACTION_DISPLAY_SETTINGS)));
        button("Opsi pengembang (animasi, GPU)", v -> open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        button("Kelola penyimpanan", v -> open(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));
    }

    private void pingTest(TextView out) {
        out.setText("Menguji...");
        new Thread(() -> {
            String[][] hosts = {{"Cloudflare", "1.1.1.1"}, {"Google DNS", "8.8.8.8"}, {"Quad9", "9.9.9.9"}};
            StringBuilder b = new StringBuilder();
            for (String[] h : hosts) {
                List<Integer> r = new ArrayList<>();
                for (int i = 0; i < 6; i++) {
                    int ms = Sys.ping(h[1], 443);
                    if (ms >= 0) r.add(ms);
                }
                if (r.isEmpty()) { b.append(h[0]).append(": gagal\n"); continue; }
                int sum = 0, jitter = 0;
                for (int i = 0; i < r.size(); i++) {
                    sum += r.get(i);
                    if (i > 0) jitter += Math.abs(r.get(i) - r.get(i - 1));
                }
                b.append(h[0]).append(": ").append(sum / r.size()).append(" ms, jitter ")
                        .append(jitter / Math.max(1, r.size() - 1)).append(" ms, gagal ")
                        .append(6 - r.size()).append("/6\n");
            }
            handler.post(() -> out.setText(b.toString().trim()));
        }).start();
    }

    @SuppressWarnings("deprecation")
    private String deviceInfo() {
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        return Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nChipset: " + Build.HARDWARE
                + "\nLayar: " + m.widthPixels + " x " + m.heightPixels + ", " + m.densityDpi + " dpi"
                + "\nRefresh rate: " + Sys.refreshHz(this) + " Hz (maks " + Math.round(Sys.maxHz(this)) + " Hz)"
                + "\nRAM total: " + Sys.gb(Sys.memory(this)[0]);
    }

    private void touchTest() {
        View pad = new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            MotionEvent last;
            int max;

            @Override public boolean onTouchEvent(MotionEvent e) {
                if (last != null) last.recycle();
                last = MotionEvent.obtain(e);
                max = Math.max(max, e.getPointerCount());
                invalidate();
                return true;
            }

            @Override protected void onDraw(Canvas c) {
                c.drawColor(Color.BLACK);
                paint.setColor(Color.WHITE);
                paint.setTextSize(dp(16));
                c.drawText("Jari maksimum terdeteksi: " + max, dp(16), dp(48), paint);
                if (last == null || last.getActionMasked() == MotionEvent.ACTION_UP) return;
                paint.setColor(ACCENT);
                for (int i = 0; i < last.getPointerCount(); i++) c.drawCircle(last.getX(i), last.getY(i), dp(40), paint);
            }
        };
        new AlertDialog.Builder(this, android.R.style.Theme_Material_NoActionBar_Fullscreen).setView(pad).create().show();
        toast("Tekan tombol kembali untuk keluar");
    }

    // ================= Setelan =================
    private void settings() {
        title("⚙ Setelan & Izin");
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Uri me = Uri.parse("package:" + getPackageName());
        permission("Tampil di atas aplikasi lain", "Untuk HUD, panel samping, dan crosshair",
                Settings.canDrawOverlays(this), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me));
        permission("Akses penggunaan", "Untuk tahu game mana yang sedang terbuka (HUD hanya muncul saat game aktif)",
                Sys.hasUsageAccess(this), new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        permission("Ubah setelan sistem", "Untuk kecerahan dan kunci rotasi",
                Settings.System.canWrite(this), new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, me));
        permission("Akses Jangan Ganggu", "Untuk memblokir notifikasi saat main",
                nm.isNotificationPolicyAccessGranted(), new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));

        globalSwitch("Mode Dingin otomatis saat HP panas", "cool", true, null);
        globalSwitch("Batasi refresh rate 60 Hz saat panas", "coolHz", true, null);
        globalSwitch("Kurangi animasi sistem saat main (perlu izin khusus)", "animScale", false, null);
        LinearLayout sec = box();
        boolean ok = Cooler.secure(this);
        TextView st = text((ok ? "✔ " : "✖ ") + "Izin khusus (hemat baterai otomatis dan animasi)", 15);
        st.setTextColor(ok ? ACCENT : 0xFFFF4D6D);
        sec.addView(st);
        TextView sw = text("Tanpa izin ini, Mode Dingin hanya menurunkan kecerahan dan refresh rate. Izin diberikan sekali lewat ADB dari komputer:\n"
                + "adb shell pm grant " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS", 12);
        sw.setTextColor(GRAY);
        sec.addView(sw);
        if (!ok) sec.addView(small("Salin perintah", v -> {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("adb",
                    "adb shell pm grant " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS"));
            toast("Perintah disalin");
        }));
        globalSwitch("Layar tetap menyala saat main", "keepOn", true, null);
        globalSwitch("Minta refresh rate tertinggi (tergantung HP)", "highHz", false, null);
        globalSwitch("Crosshair di tengah layar", "crosshair", false, null);

        LinearLayout l = box();
        slider(l, "Ukuran crosshair (dp)", 120, Store.p(this).getInt("crossSize", 40),
                v -> Store.p(this).edit().putInt("crossSize", Math.max(20, v)).apply());
        slider(l, "Peringatan suhu (°C)", 55, Store.p(this).getInt("tempLimit", 43),
                v -> Store.p(this).edit().putInt("tempLimit", Math.max(35, v)).apply());
        slider(l, "Pengingat istirahat (menit, 0 = mati)", 180, Store.p(this).getInt("breakMin", 0),
                v -> Store.p(this).edit().putInt("breakMin", v).apply());
        slider(l, "Akhiri sesi setelah game ditinggalkan (detik)", 120, Store.p(this).getInt("awaySec", 30),
                v -> Store.p(this).edit().putInt("awaySec", Math.max(5, v)).apply());
        button("Warna crosshair", v -> {
            String[] names = {"Hijau", "Merah", "Cyan", "Kuning", "Putih"};
            int[] colors = {Color.GREEN, Color.RED, Color.CYAN, Color.YELLOW, Color.WHITE};
            new AlertDialog.Builder(this).setTitle("Warna")
                    .setItems(names, (d, i) -> Store.p(this).edit().putInt("crossColor", colors[i]).apply()).show();
        });
        card("Tanpa root, aplikasi tidak bisa menaikkan clock CPU/GPU atau FPS game secara paksa, dan tidak bisa "
                + "membaca FPS game. Crosshair dianggap curang oleh sebagian game online; cek aturannya.");
    }

    private void permission(String name, String why, boolean granted, Intent i) {
        LinearLayout b = box();
        TextView t = text((granted ? "✔ " : "✖ ") + name, 15);
        t.setTextColor(granted ? ACCENT : 0xFFFF4D6D);
        b.addView(t);
        TextView w = text(why, 12);
        w.setTextColor(GRAY);
        b.addView(w);
        if (!granted) b.addView(small("Izinkan", v -> open(i)));
    }

    private void globalSwitch(String label, String key, boolean def, Consumer<Boolean> extra) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(Color.WHITE);
        s.setChecked(Store.p(this).getBoolean(key, def));
        s.setPadding(0, dp(10), 0, dp(10));
        s.setOnCheckedChangeListener((v, on) -> {
            Store.p(this).edit().putBoolean(key, on).apply();
            if (extra != null) extra.accept(on);
        });
        content.addView(s);
    }

    // ================= Fitur Pro =================
    private static final int[] RET_COLORS = {0xFF00FF00, 0xFFFF3B30, 0xFF00E5FF, 0xFFFFD60A, 0xFFFFFFFF, 0xFFFF2DAA};

    @Override public void onBackPressed() {
        if (tab == 2 && page != null) { page = null; render(); } else super.onBackPressed();
    }

    private boolean accessOn() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName()) && s.contains("GameAccess");
    }

    private GradientDrawable shape(int color, int radiusDp, boolean oval) {
        GradientDrawable g = new GradientDrawable();
        if (oval) g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private void setPref(String k, int v) {
        Store.p(this).edit().putInt(k, v).apply();
    }

    private void features() {
        if (page == null) {
            title("✨ Fitur Pro");
            featureCard("🎮", 0xFF3A7BFF, "Gamepad ke sentuhan", "Petakan tombol gamepad ke posisi tombol di layar game", () -> page = "pad");
            featureCard("🧠", 0xFF7A5CFF, "CPU dan GPU", "Info CPU dan cara mengaktifkan Mode Performa Android", () -> page = "cpu");
            featureCard("🏷", 0xFFFF4D9D, "Kategori game", "Ubah aplikasi menjadi game atau sebaliknya", () -> pickApps("Pilih game", "games"));
            featureCard("🎯", 0xFFFF8A3D, "Bantuan bidik", "Tampilkan reticle di tengah layar game", () -> page = "aim");
            featureCard("⏩", 0xFF1E88E5, "Lewati intro otomatis", "Ketuk layar otomatis agar intro game cepat lewat", () -> page = "intro");
            return;
        }
        switch (page) {
            case "pad": padPage(); break;
            case "cpu": cpuPage(); break;
            case "aim": aimPage(); break;
            default: introPage(); break;
        }
    }

    private void featureCard(String icon, int color, String name, String desc, Runnable r) {
        LinearLayout row = box();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = text(icon, 20);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(shape(color, 0, true));
        row.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        col.addView(text(name, 16));
        TextView d = text(desc, 12);
        d.setTextColor(GRAY);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.setOnClickListener(v -> { r.run(); render(); });
    }

    private void subHeader(String name) {
        TextView t = text("←   " + name, 20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, dp(8), 0, dp(12));
        t.setOnClickListener(v -> { page = null; render(); });
        content.addView(t);
    }

    private void accessCard() {
        boolean ok = accessOn();
        LinearLayout b = box();
        TextView t = text(ok ? "✔ Layanan aksesibilitas aktif" : "✖ Layanan aksesibilitas belum aktif", 15);
        t.setTextColor(ok ? ACCENT : 0xFFFF4D6D);
        b.addView(t);
        TextView w = text("Dipakai untuk membaca tombol gamepad dan membuat ketukan di layar. Aplikasi tidak membaca isi layar.", 12);
        w.setTextColor(GRAY);
        b.addView(w);
        if (!ok) b.addView(small("Buka pengaturan aksesibilitas", v -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
    }

    private void gameSwitches(String flag) {
        PackageManager pm = getPackageManager();
        LinearLayout b = box();
        int n = 0;
        for (ApplicationInfo a : Sys.launchable(this)) {
            String pkg = a.packageName;
            if (!Sys.gamePkg(this, pkg)) continue;
            n++;
            Switch s = new Switch(this);
            s.setText(a.loadLabel(pm));
            s.setTextColor(Color.WHITE);
            s.setChecked(Store.flag(this, pkg, flag, false));
            s.setPadding(0, dp(6), 0, dp(6));
            s.setOnCheckedChangeListener((v, on) -> Store.setFlag(this, pkg, flag, on));
            b.addView(s);
        }
        if (n == 0) b.addView(text("Belum ada game. Tambahkan lewat Kategori game.", 13));
    }

    private void padPage() {
        subHeader("Gamepad ke sentuhan");
        accessCard();
        card("Cara pakai:\n1. Aktifkan layanan aksesibilitas di atas.\n2. Nyalakan game di bawah.\n"
                + "3. Buka game dari tab Game dengan gamepad terhubung, ketuk garis hijau di tepi kiri layar, lalu pilih 'Atur tombol gamepad'.\n"
                + "4. Seret lingkaran ke posisi tombol di layar game, lalu Simpan.");
        gameSwitches("padOn");
        LinearLayout l = box();
        slider(l, "Kecepatan turbo (ms antar ketukan)", 300, Store.p(this).getInt("turboMs", 100),
                v -> setPref("turboMs", Math.max(40, v)));
        card("Batasan: tombol gamepad diubah menjadi ketukan layar, jadi stik analog tidak didukung dan tombol tidak bisa "
                + "ditahan (gunakan turbo). Jangan menyentuh layar sambil memakai gamepad, karena Android membatalkan sentuhan lain "
                + "saat ada ketukan buatan. L2/R2 hanya terbaca bila gamepad mengirimnya sebagai tombol. Menukar tombol gamepad ke "
                + "tombol gamepad lain tidak bisa dilakukan tanpa akses sistem.");
    }

    private void cpuPage() {
        subHeader("CPU dan GPU");
        card(Sys.cpu());
        button("Segarkan", v -> render());
        card("Aplikasi biasa tidak bisa mengubah clock CPU atau GPU. Yang tersedia di Android 12 ke atas adalah Mode Game bawaan sistem, "
                + "yang bisa diatur lewat ADB. Salin perintahnya lalu jalankan dari komputer (USB debugging) atau terminal ADB nirkabel. "
                + "Perintah ini belum saya uji di HP Anda. Untuk mengembalikan, ganti 'performance' dengan 'standard'.");
        if (Build.VERSION.SDK_INT < 31) {
            card("HP Anda memakai Android " + Build.VERSION.RELEASE + ", Mode Game belum tersedia.");
            return;
        }
        PackageManager pm = getPackageManager();
        for (ApplicationInfo a : Sys.launchable(this)) {
            if (!Sys.gamePkg(this, a.packageName)) continue;
            button("Salin perintah: " + a.loadLabel(pm), v -> {
                ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(
                        ClipData.newPlainText("adb", "adb shell cmd game mode performance " + a.packageName));
                toast("Perintah disalin");
            });
        }
    }

    private void aimPage() {
        subHeader("Bantuan bidik");
        globalSwitch("Tampilkan reticle saat main", "crosshair", false, null);
        previewBox = new FrameLayout(this);
        previewBox.setBackground(shape(0xFF1B2A1F, 16, false));
        content.addView(previewBox, new LinearLayout.LayoutParams(-1, dp(160)));
        refreshPreview();

        LinearLayout sb = box();
        TextView st = text("Bentuk", 13);
        st.setTextColor(GRAY);
        sb.addView(st);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        shapeRow = new LinearLayout(this);
        hs.addView(shapeRow);
        sb.addView(hs);
        buildShapes();

        LinearLayout l = box();
        slider(l, "Ukuran (dp)", 120, Store.p(this).getInt("crossSize", 40), v -> { setPref("crossSize", Math.max(20, v)); refreshPreview(); });
        slider(l, "Ketebalan garis (dp)", 8, Store.p(this).getInt("retThick", 2), v -> { setPref("retThick", Math.max(1, v)); refreshPreview(); });
        slider(l, "Kepekatan %", 100, Store.p(this).getInt("retAlpha", 80), v -> { setPref("retAlpha", Math.max(20, v)); refreshPreview(); });
        slider(l, "Geser kiri/kanan (dp, 100 = tengah)", 200, Store.p(this).getInt("retDx", 0) + 100, v -> { setPref("retDx", v - 100); refreshPreview(); });
        slider(l, "Geser atas/bawah (dp, 100 = tengah)", 200, Store.p(this).getInt("retDy", 0) + 100, v -> { setPref("retDy", v - 100); refreshPreview(); });

        LinearLayout cb = box();
        TextView ct = text("Warna", 13);
        ct.setTextColor(GRAY);
        cb.addView(ct);
        LinearLayout colors = new LinearLayout(this);
        for (int c : RET_COLORS) {
            View dot = new View(this);
            dot.setBackground(shape(c, 0, true));
            dot.setOnClickListener(v -> { setPref("crossColor", c); refreshPreview(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
            lp.setMargins(dp(4), dp(6), dp(4), 0);
            colors.addView(dot, lp);
        }
        cb.addView(colors);
        card("Perubahan terlihat di game saat sesi berikutnya dimulai. Reticle dianggap curang oleh sebagian game online; cek aturannya.");
    }

    private void buildShapes() {
        shapeRow.removeAllViews();
        int cur = Store.p(this).getInt("retShape", 1);
        for (int i = 0; i < Widgets.Reticle.SHAPES; i++) {
            final int n = i;
            FrameLayout f = new FrameLayout(this);
            f.setBackground(shape(i == cur ? 0xFF1E5F4F : 0xFF232B40, 10, false));
            f.addView(new Widgets.Reticle(this, i, dp(32), dp(2), Color.WHITE), new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(56));
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            f.setOnClickListener(v -> { setPref("retShape", n); buildShapes(); refreshPreview(); });
            shapeRow.addView(f, lp);
        }
    }

    private void refreshPreview() {
        if (previewBox == null) return;
        previewBox.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        Widgets.Reticle r = Widgets.Reticle.fromPrefs(this, d);
        r.setTranslationX(dp(Store.p(this).getInt("retDx", 0)));
        r.setTranslationY(dp(Store.p(this).getInt("retDy", 0)));
        r.setAlpha(Store.p(this).getInt("retAlpha", 80) / 100f);
        previewBox.addView(r, new FrameLayout.LayoutParams(r.size, r.size, Gravity.CENTER));
    }

    private void introPage() {
        subHeader("Lewati intro otomatis");
        accessCard();
        card("Setelah game dibuka dari Game Booster, layar diketuk otomatis di tengah selama beberapa detik agar intro dan layar 'ketuk untuk mulai' cepat lewat.");
        gameSwitches("introOn");
        LinearLayout l = box();
        slider(l, "Lama mengetuk (detik)", 30, Store.p(this).getInt("introSec", 10), v -> setPref("introSec", Math.max(3, v)));
        slider(l, "Jeda antar ketukan (ms)", 2000, Store.p(this).getInt("introMs", 700), v -> setPref("introMs", Math.max(300, v)));
        card("Fitur ini bersifat percobaan. Ketukan otomatis bisa mengenai iklan atau tombol di tengah layar, jadi nyalakan hanya untuk game yang aman.");
    }

    // ================= Komponen UI =================
    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        return t;
    }

    private void title(String s) {
        TextView t = text(s, 22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, dp(8), 0, dp(8));
        content.addView(t);
    }

    private LinearLayout box() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(16));
        l.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(6), 0, dp(6));
        content.addView(l, p);
        return l;
    }

    private TextView card(String s) {
        TextView t = text(s, 14);
        box().addView(t);
        return t;
    }

    private Button small(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void button(String label, View.OnClickListener l) {
        content.addView(small(label, l), new LinearLayout.LayoutParams(-1, -2));
    }

    private void check(ViewGroup parent, String label, boolean value, Consumer<Boolean> onChange) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(value);
        c.setOnCheckedChangeListener((v, on) -> onChange.accept(on));
        parent.addView(c);
    }

    private void slider(ViewGroup parent, String label, int max, int value, IntConsumer onChange) {
        TextView t = text(label + ": " + value, 13);
        t.setPadding(0, dp(10), 0, 0);
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int v, boolean user) {
                t.setText(label + ": " + v);
                if (user) onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(t);
        parent.addView(s);
    }

    private void dialog(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("Tutup", null).show();
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            toast("Menu ini tidak tersedia di HP Anda");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
