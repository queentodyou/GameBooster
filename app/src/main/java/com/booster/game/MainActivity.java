package com.booster.game;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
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
    private final TextView[] nav = new TextView[4];
    private LinearLayout content;
    private int tab;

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
        String[] names = {"🏠\nBeranda", "🎮\nGame", "🛠\nAlat", "⚙\nSetelan"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = text(names[i], 12);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> { tab = n; render(); });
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
        for (int i = 0; i < nav.length; i++) nav[i].setTextColor(i == tab ? ACCENT : GRAY);
        if (tab == 0) home();
        else if (tab == 1) games();
        else if (tab == 2) tools();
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
