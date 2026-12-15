package com.adblock.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF151B2B, ACCENT = 0xFF2ED47A, GRAY = 0xFF8A93A6, OFFC = 0xFF444B5E;
    private static final int REQ_VPN = 1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView[] nav = new TextView[3];
    private LinearLayout content;
    private int tab;
    private PowerView power;
    private TextView status, stats, recent;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (power != null) {
                power.on = AdVpn.running;
                power.invalidate();
                status.setText(AdVpn.running ? "Perlindungan aktif" : "Perlindungan mati");
                status.setTextColor(AdVpn.running ? ACCENT : GRAY);
                stats.setText(statsText());
                StringBuilder b = new StringBuilder();
                int n = 0;
                for (String s : AdVpn.recent) {
                    if (n++ >= 12) break;
                    b.append(s).append('\n');
                }
                recent.setText(b.length() == 0 ? "Belum ada yang diblokir." : b.toString().trim());
            }
            handler.postDelayed(this, 1000);
        }
    };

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
        String[] names = {"🛡\nBeranda", "📋\nDaftar", "📱\nAplikasi"};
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
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        new Thread(() -> Blocklist.reload(this)).start();
        handleStart(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleStart(i);
    }

    private void handleStart(Intent i) {
        if (i != null && i.getBooleanExtra("start", false) && !AdVpn.running) turnOn();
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
        power = null;
        for (int i = 0; i < nav.length; i++) nav[i].setTextColor(i == tab ? ACCENT : GRAY);
        if (tab == 0) home();
        else if (tab == 1) lists();
        else apps();
    }

    // ================= Beranda =================
    private void home() {
        title("🛡 Blok Iklan");
        power = new PowerView(this);
        power.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(170), dp(170));
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        pp.setMargins(0, dp(10), 0, dp(6));
        content.addView(power, pp);
        status = text("", 16);
        status.setGravity(Gravity.CENTER);
        content.addView(status, new LinearLayout.LayoutParams(-1, -2));
        stats = card("");
        recent = card("");
        recent.setTypeface(Typeface.MONOSPACE);
        recent.setTextSize(12);
        recent.setTextColor(0xFF7AF5D4);

        String pd = Settings.Global.getString(getContentResolver(), "private_dns_mode");
        if ("hostname".equals(pd)) {
            card("⚠ DNS Pribadi di HP Anda diatur ke nama server tertentu. Itu melewati pemblokir ini. "
                    + "Ubah ke 'Otomatis' atau 'Mati' di Pengaturan → Jaringan → DNS Pribadi.");
        }
        card("Cara kerja: aplikasi ini memblokir domain iklan lewat DNS untuk semua aplikasi. Iklan di dalam aplikasi YouTube dan Facebook "
                + "memakai server yang sama dengan videonya, jadi tidak bisa dihapus dengan cara ini. Untuk keduanya, pakai Browser Bersih di bawah.");

        button("Buka Browser Bersih (YouTube dan Facebook web)", v -> startActivity(new Intent(this, BrowserActivity.class)));
        int idx = Math.min(Cfg.p(this).getInt("dns", 0), Cfg.DNS.length - 1);
        button("Server DNS: " + Cfg.DNS[idx][0], v -> {
            String[] names = new String[Cfg.DNS.length];
            for (int i = 0; i < names.length; i++) names[i] = Cfg.DNS[i][0];
            new AlertDialog.Builder(this).setTitle("Server DNS").setItems(names, (d, w) -> {
                Cfg.p(this).edit().putInt("dns", w).apply();
                restartIfRunning();
                render();
            }).show();
        });
        Switch boot = new Switch(this);
        boot.setText("Nyalakan otomatis saat HP menyala");
        boot.setTextColor(Color.WHITE);
        boot.setChecked(Cfg.p(this).getBoolean("boot", false));
        boot.setPadding(0, dp(10), 0, dp(10));
        boot.setOnCheckedChangeListener((v, on) -> Cfg.p(this).edit().putBoolean("boot", on).apply());
        content.addView(boot);
        card("Tombol cepat: tarik panel notifikasi, ubah urutan tombol, lalu tambahkan 'Blok Iklan' untuk menyalakan atau mematikan dari sana.");
    }

    private String statsText() {
        long saved = Cfg.p(this).getLong("blockedAll", 0);
        long t = AdVpn.total.get(), b = AdVpn.blocked.get();
        int pct = t == 0 ? 0 : (int) (b * 100 / t);
        return String.format(Locale.US, "Diblokir sesi ini: %d (%d%% dari %d permintaan DNS)\nTotal diblokir sejak dipasang: %d\nDomain di daftar aktif: %d",
                b, pct, t, saved + (b % 25), Blocklist.size());
    }

    private void toggle() {
        if (AdVpn.running) {
            startService(new Intent(this, AdVpn.class).setAction(AdVpn.ACTION_STOP));
            toast("Pemblokir dimatikan");
        } else {
            turnOn();
        }
    }

    private void turnOn() {
        Intent i = VpnService.prepare(this);
        if (i != null) {
            startActivityForResult(i, REQ_VPN);
        } else {
            startForegroundService(new Intent(this, AdVpn.class));
            toast("Pemblokir dinyalakan");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN && res == RESULT_OK) {
            startForegroundService(new Intent(this, AdVpn.class));
            toast("Pemblokir dinyalakan");
        }
    }

    private void restartIfRunning() {
        if (AdVpn.running) startForegroundService(new Intent(this, AdVpn.class).setAction(AdVpn.ACTION_RESTART));
    }

    // ================= Daftar =================
    private void lists() {
        title("📋 Daftar blokir");
        card("Domain aktif di memori: " + Blocklist.size());
        for (Blocklist.Cat k : Blocklist.CATS) {
            Switch s = new Switch(this);
            s.setText(k.label + "\n" + k.desc);
            s.setTextColor(Color.WHITE);
            s.setChecked(Blocklist.catOn(this, k));
            s.setPadding(0, dp(8), 0, dp(8));
            s.setOnCheckedChangeListener((v, on) -> {
                Cfg.p(this).edit().putBoolean("cat." + k.id, on).apply();
                reloadAsync();
            });
            content.addView(s);
        }
        TextView h = text("DAFTAR UNDUHAN", 12);
        h.setTextColor(ACCENT);
        h.setPadding(dp(4), dp(14), 0, dp(2));
        content.addView(h);
        for (Blocklist.Source s : Blocklist.sources(this)) {
            File f = s.file(this);
            Switch sw = new Switch(this);
            sw.setText(s.label + "\n" + (f.isFile() ? "terunduh " + (f.length() / 1024) + " KB" : "belum diunduh"));
            sw.setTextColor(Color.WHITE);
            sw.setChecked(Blocklist.srcOn(this, s));
            sw.setPadding(0, dp(8), 0, dp(8));
            sw.setOnCheckedChangeListener((v, on) -> {
                Cfg.p(this).edit().putBoolean("src." + s.id, on).apply();
                reloadAsync();
            });
            content.addView(sw);
        }
        button("Unduh / perbarui daftar sekarang", v -> download());
        button("Tambah URL daftar sendiri", v -> {
            EditText e = new EditText(this);
            e.setHint("https://.../hosts.txt");
            new AlertDialog.Builder(this).setTitle("URL daftar (format hosts atau AdGuard)").setView(e)
                    .setPositiveButton("Tambah", (d, w) -> {
                        String u = e.getText().toString().trim();
                        if (!u.startsWith("https://")) { toast("URL harus diawali https://"); return; }
                        Set<String> set = new HashSet<>(Cfg.p(this).getStringSet("urls", new HashSet<>()));
                        set.add(u);
                        Cfg.p(this).edit().putStringSet("urls", set).apply();
                        render();
                    }).setNegativeButton("Batal", null).show();
        });
        button("Domain yang saya blokir sendiri", v -> editList("customBlock", "Satu domain per baris"));
        button("Domain yang selalu diizinkan", v -> editList("allow", "Satu domain per baris. Menang atas daftar blokir"));
        card("Jika sebuah aplikasi atau situs rusak, cari domainnya di 'Beranda' (daftar terakhir diblokir) lalu masukkan ke daftar izin.");
    }

    private void editList(String key, String hint) {
        EditText e = new EditText(this);
        e.setText(Cfg.p(this).getString(key, ""));
        e.setHint(hint);
        e.setMinLines(6);
        e.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this).setTitle(hint).setView(e)
                .setPositiveButton("Simpan", (d, w) -> {
                    Cfg.p(this).edit().putString(key, e.getText().toString()).apply();
                    reloadAsync();
                }).setNegativeButton("Batal", null).show();
    }

    private void reloadAsync() {
        new Thread(() -> {
            Blocklist.reload(this);
            handler.post(() -> { if (tab == 1) render(); });
        }).start();
    }

    private void download() {
        toast("Mengunduh...");
        new Thread(() -> {
            int ok = 0, fail = 0;
            for (Blocklist.Source s : Blocklist.sources(this)) {
                if (!Blocklist.srcOn(this, s)) continue;
                if (Blocklist.download(this, s) > 0) ok++; else fail++;
            }
            Blocklist.reload(this);
            final String msg = ok + " daftar berhasil" + (fail > 0 ? ", " + fail + " gagal (cek koneksi)" : "");
            handler.post(() -> { toast(msg); if (tab == 1) render(); });
        }).start();
    }

    // ================= Aplikasi =================
    private void apps() {
        title("📱 Aplikasi");
        card("Pilih aplikasi mana yang disaring. Dengan 'Hanya aplikasi terpilih', aplikasi lain tidak tersentuh sama sekali.");
        RadioGroup g = new RadioGroup(this);
        RadioButton all = new RadioButton(this);
        all.setText("Semua aplikasi");
        all.setTextColor(Color.WHITE);
        RadioButton sel = new RadioButton(this);
        sel.setText("Hanya aplikasi terpilih");
        sel.setTextColor(Color.WHITE);
        g.addView(all);
        g.addView(sel);
        boolean selected = "selected".equals(Cfg.p(this).getString("mode", "all"));
        (selected ? sel : all).setChecked(true);
        g.setOnCheckedChangeListener((grp, id) -> {
            Cfg.p(this).edit().putString("mode", id == sel.getId() ? "selected" : "all").apply();
            restartIfRunning();
        });
        content.addView(g);
        button("Pilih YouTube, Facebook, dan Chrome", v -> {
            Set<String> s = new HashSet<>(Cfg.p(this).getStringSet("apps", new HashSet<>()));
            for (String p : new String[]{"com.google.android.youtube", "com.facebook.katana", "com.facebook.lite",
                    "com.android.chrome", "com.facebook.orca"}) {
                try {
                    getPackageManager().getApplicationInfo(p, 0);
                    s.add(p);
                } catch (PackageManager.NameNotFoundException ignored) {
                    // tidak terpasang
                }
            }
            Cfg.p(this).edit().putStringSet("apps", s).putString("mode", "selected").apply();
            restartIfRunning();
            render();
        });
        PackageManager pm = getPackageManager();
        Set<String> chosen = Cfg.p(this).getStringSet("apps", new HashSet<>());
        List<ApplicationInfo> list = launchable();
        for (ApplicationInfo a : list) {
            Switch s = new Switch(this);
            s.setText(a.loadLabel(pm));
            s.setTextColor(Color.WHITE);
            s.setChecked(chosen.contains(a.packageName));
            s.setPadding(0, dp(6), 0, dp(6));
            s.setOnCheckedChangeListener((v, on) -> {
                Set<String> set = new HashSet<>(Cfg.p(this).getStringSet("apps", new HashSet<>()));
                if (on) set.add(a.packageName); else set.remove(a.packageName);
                Cfg.p(this).edit().putStringSet("apps", set).apply();
                restartIfRunning();
            });
            content.addView(s);
        }
    }

    private List<ApplicationInfo> launchable() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ApplicationInfo> out = new java.util.ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            ApplicationInfo a = r.activityInfo.applicationInfo;
            if (a.packageName.equals(getPackageName()) || !seen.add(a.packageName)) continue;
            out.add(a);
        }
        out.sort((x, y) -> x.loadLabel(pm).toString().compareToIgnoreCase(y.loadLabel(pm).toString()));
        return out;
    }

    // ================= Komponen UI =================
    private static final class PowerView extends View {
        boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        PowerView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f;
            float rad = s * 0.42f, st = s * 0.06f;
            int col = on ? ACCENT : OFFC;
            p.setStyle(Paint.Style.FILL);
            p.setColor(CARD);
            if (on) p.setShadowLayer(s * 0.08f, 0, 0, 0x882ED47A);
            c.drawCircle(cx, cy, rad, p);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(st);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(col);
            c.drawCircle(cx, cy, rad, p);
            float ir = rad * 0.5f;
            r.set(cx - ir, cy - ir, cx + ir, cy + ir);
            c.drawArc(r, -60, 300, false, p);
            c.drawLine(cx, cy - ir * 1.15f, cx, cy - ir * 0.1f, p);
        }
    }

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

    private TextView card(String s) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(16));
        l.setBackground(g);
        TextView t = text(s, 14);
        l.addView(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(6), 0, dp(6));
        content.addView(l, p);
        return t;
    }

    private void button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        content.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
