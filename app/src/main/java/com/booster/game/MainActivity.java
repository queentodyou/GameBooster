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
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    private static final int ACCENT = 0xFF00E5A8;
    private static final int CARD = 0xFF151B2B;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout content;
    private int tab;
    private TextView live;
    private boolean leftForGame;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (live != null) live.setText(deviceText());
            handler.postDelayed(this, 1500);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        String[] names = {"Beranda", "Game", "Alat", "Setelan"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            Button btn = new Button(this, null, android.R.attr.borderlessButtonStyle);
            btn.setText(names[i]);
            btn.setAllCaps(false);
            btn.setOnClickListener(v -> { tab = n; render(); });
            nav.addView(btn, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(nav);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        if (leftForGame && Store.p(this).getBoolean("autoEnd", true)) GameMode.stop(this);
        leftForGame = false;
        render();
        handler.post(refresh);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }

    private void render() {
        content.removeAllViews();
        live = null;
        if (tab == 0) home();
        else if (tab == 1) games();
        else if (tab == 2) tools();
        else settings();
    }

    // ---------- Beranda ----------
    private void home() {
        title("⚡ Game Booster");
        if (GameMode.active(this)) {
            button("Akhiri sesi game & pulihkan pengaturan", v -> { GameMode.stop(this); render(); });
        }
        live = card(deviceText());
        button("BOOST SEKARANG", v -> { toast(Sys.boost(this)); render(); });
        if (Sys.powerSave(this)) card("⚠ Hemat baterai aktif. Performa game bisa turun.");
        if (Sys.temp(this) >= 40) card("⚠ Suhu baterai tinggi. Lepas casing atau hentikan pengisian daya.");
    }

    private String deviceText() {
        return "RAM terpakai: " + Sys.ramPercent(this) + "% (sisa " + Sys.gb(Sys.mem(this).availMem) + ")"
                + "\nSuhu baterai: " + Sys.temp(this) + " °C"
                + "\nStatus termal: " + Sys.thermal(this)
                + "\nBaterai: " + Sys.batteryPercent(this) + "%"
                + "\nPenyimpanan: " + Sys.storage();
    }

    // ---------- Daftar game ----------
    private void games() {
        title("Game Saya");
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
            row.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            long s = Store.playSeconds(this, pkg);
            TextView t = text(a.loadLabel(pm) + "\nDimainkan " + (s / 3600) + "j " + (s % 3600 / 60) + "m · "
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

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { toast("Aplikasi tidak bisa dibuka"); return; }
        GameMode.start(this, pkg);
        leftForGame = true;
        startActivity(i);
    }

    private void profile(String pkg, String name) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(8), dp(20), dp(8));
        check(l, "Bersihkan RAM sebelum main", Store.flag(this, pkg, "clean", true), v -> Store.setFlag(this, pkg, "clean", v));
        check(l, "Panel melayang (HUD)", Store.flag(this, pkg, "hud", true), v -> Store.setFlag(this, pkg, "hud", v));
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

    // ---------- Alat ----------
    private void tools() {
        title("Alat");
        TextView net = card("Tes ping belum dijalankan");
        button("Tes ping & jitter", v -> pingTest(net));
        button("Info CPU", v -> dialog("CPU", Sys.cpu()));
        button("Info perangkat & layar", v -> dialog("Perangkat", deviceInfo()));
        button("Tes multi-sentuh", v -> setContentViewForTouchTest());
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
                + "\nRefresh rate: " + Math.round(getWindowManager().getDefaultDisplay().getRefreshRate()) + " Hz"
                + "\nRAM total: " + Sys.gb(Sys.mem(this).totalMem);
    }

    private void setContentViewForTouchTest() {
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
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
                .setView(pad).create();
        d.show();
        toast("Tekan tombol kembali untuk keluar");
    }

    // ---------- Setelan ----------
    private void settings() {
        title("Setelan & Izin");
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Uri me = Uri.parse("package:" + getPackageName());
        permission("Tampil di atas aplikasi lain (HUD)", Settings.canDrawOverlays(this),
                new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me));
        permission("Ubah setelan sistem (kecerahan, rotasi)", Settings.System.canWrite(this),
                new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, me));
        permission("Akses Jangan Ganggu", nm.isNotificationPolicyAccessGranted(),
                new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));

        globalSwitch("Akhiri sesi saat kembali ke aplikasi ini", "autoEnd", true);
        globalSwitch("Layar tetap menyala (perlu HUD)", "keepOn", true);
        globalSwitch("Minta refresh rate tertinggi (tergantung HP)", "highHz", false);
        globalSwitch("Crosshair di tengah layar (perlu HUD)", "crosshair", false);
        LinearLayout l = box();
        slider(l, "Ukuran crosshair", 120, Store.p(this).getInt("crossSize", 40),
                v -> Store.p(this).edit().putInt("crossSize", Math.max(20, v)).apply());
        slider(l, "Peringatan suhu (°C)", 55, Store.p(this).getInt("tempLimit", 43),
                v -> Store.p(this).edit().putInt("tempLimit", Math.max(35, v)).apply());
        button("Warna crosshair", v -> {
            String[] names = {"Hijau", "Merah", "Cyan", "Kuning", "Putih"};
            int[] colors = {Color.GREEN, Color.RED, Color.CYAN, Color.YELLOW, Color.WHITE};
            new AlertDialog.Builder(this).setTitle("Warna")
                    .setItems(names, (d, i) -> Store.p(this).edit().putInt("crossColor", colors[i]).apply()).show();
        });
        card("Catatan: tanpa root, aplikasi tidak bisa menaikkan clock CPU/GPU atau FPS game secara paksa. "
                + "Crosshair bisa dianggap curang oleh sebagian game online, cek aturannya.");
    }

    private void permission(String name, boolean granted, Intent i) {
        button((granted ? "✔ " : "✖ ") + name, v -> open(i));
    }

    private void globalSwitch(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setChecked(Store.p(this).getBoolean(key, def));
        s.setPadding(0, dp(10), 0, dp(10));
        s.setOnCheckedChangeListener((v, on) -> Store.p(this).edit().putBoolean(key, on).apply());
        content.addView(s);
    }

    // ---------- Komponen UI ----------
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
        TextView t = text(s, 24);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, 0, 0, dp(12));
        content.addView(t);
    }

    private LinearLayout box() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(14));
        l.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(6), 0, dp(6));
        content.addView(l, p);
        return l;
    }

    private TextView card(String s) {
        TextView t = text(s, 15);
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
        TextView t = text(label + ": " + value, 14);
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
