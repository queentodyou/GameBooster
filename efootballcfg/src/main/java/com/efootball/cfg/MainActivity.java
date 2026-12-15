package com.efootball.cfg;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF151B2B, ACCENT = 0xFF4DA3FF, GRAY = 0xFF8A93A6;
    private static final int REQ_TREE = 11, REQ_SAVE = 12, REQ_PERM = 13;
    private static final String DEFAULT_PKG = "jp.konami.pesam";

    private SharedPreferences sp;
    private LinearLayout content;
    private final TextView[] nav = new TextView[3];
    private int tab;
    private String log = "";
    private TextView logView;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("cfg", MODE_PRIVATE);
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
        String[] names = {"⚡\nPreset", "🎚\nEditor", "📲\nTerapkan"};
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
        render();
    }

    private void render() {
        content.removeAllViews();
        logView = null;
        for (int i = 0; i < nav.length; i++) nav[i].setTextColor(i == tab ? ACCENT : GRAY);
        if (tab == 0) presets();
        else if (tab == 1) editor();
        else apply();
    }

    // ================= Preset =================
    private void presets() {
        title("⚡ eFootball Config");
        card("Mengatur file Engine.ini Unreal Engine 4 untuk eFootball Mobile. Pilih preset, atur manual di tab Editor, lalu terapkan di tab Terapkan.");
        preset("🪶", "Hemat / FPS tinggi", "Resolusi dan efek diturunkan agar lebih lancar di HP menengah ke bawah", 0);
        preset("⚖", "Seimbang", "Kompromi antara kelancaran dan tampilan", 1);
        preset("💎", "Kualitas", "Tampilan lebih tajam, butuh HP kuat", 2);
        button("Kosongkan semua setelan", v -> {
            SharedPreferences.Editor e = sp.edit();
            for (Cvars.Def d : Cvars.ALL) e.putBoolean("on." + d.key, false);
            e.apply();
            toast("Semua setelan dinonaktifkan");
        });
        card("Penting: saya belum bisa menguji apakah eFootball membaca semua setelan ini. Sebagian game mengabaikan atau menimpa "
                + "Engine.ini, terutama setelah pembaruan. Pengaruhnya berbeda di tiap HP.");
    }

    private void preset(String icon, String name, String desc, int idx) {
        LinearLayout row = box();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = text(icon, 20);
        ic.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF232B40);
        ic.setBackground(g);
        row.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        col.addView(text(name, 16));
        TextView d = text(desc, 12);
        d.setTextColor(GRAY);
        col.addView(d);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        row.setOnClickListener(v -> {
            Cvars.applyPreset(sp, idx);
            toast("Preset '" + name + "' dipilih");
            tab = 1;
            render();
        });
    }

    // ================= Editor =================
    private void editor() {
        title("🎚 Editor");
        card("Centang setelan yang ingin ditulis. Menggeser slider otomatis mencentangnya.");
        String group = "";
        for (Cvars.Def d : Cvars.ALL) {
            if (!d.group.equals(group)) {
                group = d.group;
                TextView h = text(group.toUpperCase(), 12);
                h.setTextColor(ACCENT);
                h.setPadding(dp(4), dp(14), 0, dp(2));
                content.addView(h);
            }
            row(d);
        }
    }

    private void row(Cvars.Def d) {
        LinearLayout b = box();
        CheckBox cb = new CheckBox(this);
        cb.setText(d.label);
        cb.setTextColor(Color.WHITE);
        cb.setChecked(Cvars.enabled(sp, d));
        cb.setOnCheckedChangeListener((v, on) -> sp.edit().putBoolean("on." + d.key, on).apply());
        b.addView(cb);
        TextView info = text(d.desc + "\n" + d.key, 12);
        info.setTextColor(GRAY);
        b.addView(info);
        float cur = Math.max(d.min, Math.min(d.max, Cvars.value(sp, d)));
        TextView val = text(Cvars.fmt(d, cur), 15);
        val.setTextColor(ACCENT);
        val.setPadding(0, dp(6), 0, 0);
        b.addView(val);
        SeekBar s = new SeekBar(this);
        s.setMax(d.steps());
        s.setProgress(Math.round((cur - d.min) / d.step));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                float v = d.min + p * d.step;
                val.setText(Cvars.fmt(d, v));
                if (!user) return;
                sp.edit().putFloat("v." + d.key, v).putBoolean("on." + d.key, true).apply();
                cb.setChecked(true);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        b.addView(s);
    }

    // ================= Terapkan =================
    private void apply() {
        title("📲 Terapkan");
        String pkg = sp.getString("pkg", DEFAULT_PKG);
        LinearLayout pb = box();
        pb.addView(text("Paket game: " + pkg, 14));
        pb.addView(small("Ubah nama paket", v -> editPackage()));

        TextView pv = text(Cvars.build(sp), 12);
        pv.setTypeface(Typeface.MONOSPACE);
        pv.setTextColor(0xFF7AF5D4);
        box().addView(pv);
        button("Salin isi Engine.ini", v -> {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("Engine.ini", Cvars.build(sp)));
            toast("Disalin");
        });

        card(methodText());
        button("Terapkan ke game", v -> applyToGame(false));
        button("Simpan sebagai file Engine.ini", v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "Engine.ini");
            startActivityForResult(i, REQ_SAVE);
        });
        button("Kembalikan ke bawaan game", v -> applyToGame(true));
        logView = card(log.isEmpty() ? "Belum ada aktivitas." : log);
        card("Tutup game sepenuhnya (hapus dari aplikasi terbaru) sebelum menerapkan, lalu buka lagi. "
                + "Konami bisa menganggap perubahan file game sebagai pelanggaran syarat layanan; risikonya ada pada Anda.");
    }

    private String methodText() {
        if (Build.VERSION.SDK_INT <= 29) {
            return "Android " + Build.VERSION.RELEASE + ": aplikasi menulis langsung ke folder game. Izinkan akses penyimpanan saat diminta.";
        }
        if (Build.VERSION.SDK_INT <= 32) {
            return "Android " + Build.VERSION.RELEASE + ": pilih folder Android/data/" + sp.getString("pkg", DEFAULT_PKG)
                    + " lalu tekan 'Gunakan folder ini'. Jika sistem menolak folder itu, pakai 'Simpan sebagai file' dan salin manual.";
        }
        return "Android " + Build.VERSION.RELEASE + " melarang aplikasi biasa menulis ke Android/data. Pakai 'Simpan sebagai file Engine.ini', "
                + "lalu salin ke folder .../Android/data/" + sp.getString("pkg", DEFAULT_PKG)
                + "/files/UE4Game/(nama proyek)/(nama proyek)/Saved/Config/Android/ memakai file manager yang bisa membuka folder itu "
                + "(mis. yang mendukung Shizuku) atau lewat ADB dari komputer.";
    }

    private void editPackage() {
        EditText e = new EditText(this);
        e.setText(sp.getString("pkg", DEFAULT_PKG));
        new AlertDialog.Builder(this).setTitle("Nama paket game").setView(e)
                .setPositiveButton("Simpan", (d, w) -> {
                    String s = e.getText().toString().trim();
                    if (!s.isEmpty()) sp.edit().putString("pkg", s).remove("tree").apply();
                    render();
                }).setNegativeButton("Batal", null).show();
    }

    private void applyToGame(boolean remove) {
        final String pkg = sp.getString("pkg", DEFAULT_PKG);
        final Dir root;
        if (Build.VERSION.SDK_INT <= 29) {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
                setLog("Izinkan akses penyimpanan, lalu tekan tombol lagi.");
                return;
            }
            root = new FileDir(new File(Environment.getExternalStorageDirectory(), "Android/data/" + pkg));
        } else if (Build.VERSION.SDK_INT <= 32) {
            String t = sp.getString("tree", null);
            if (t == null) {
                pickTree(pkg);
                return;
            }
            root = SafDir.root(getContentResolver(), Uri.parse(t));
        } else {
            setLog("Android 13 ke atas tidak mengizinkan penulisan langsung. Gunakan 'Simpan sebagai file Engine.ini'.");
            return;
        }
        final String text = Cvars.build(sp);
        setLog("Memproses...");
        new Thread(() -> {
            String msg;
            try {
                Dir cfg = Finder.findConfig(root, pkg);
                if (remove) {
                    String bak = cfg.read("Engine.ini.bak");
                    if (bak != null) {
                        cfg.write("Engine.ini", bak);
                        cfg.delete("Engine.ini.bak");
                        msg = "Engine.ini asli dipulihkan.";
                    } else if (cfg.delete("Engine.ini")) {
                        msg = "Engine.ini dihapus. Game memakai setelan bawaan.";
                    } else {
                        msg = "Tidak ada Engine.ini yang perlu dihapus.";
                    }
                } else {
                    if (cfg.hasFile("Engine.ini") && !cfg.hasFile("Engine.ini.bak")) {
                        String old = cfg.read("Engine.ini");
                        if (old != null) cfg.write("Engine.ini.bak", old);
                    }
                    cfg.write("Engine.ini", text);
                    msg = "Berhasil menulis Saved/Config/Android/Engine.ini di folder " + pkg + ". Buka game ulang untuk mencoba.";
                }
            } catch (Exception e) {
                msg = "Gagal: " + e.getMessage() + "\nJika folder ditolak sistem, pakai 'Simpan sebagai file' lalu salin manual.";
            }
            final String out = msg;
            runOnUiThread(() -> setLog(out));
        }).start();
    }

    private void pickTree(String pkg) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Android/data/" + pkg));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_TREE);
            setLog("Pilih folder Android/data/" + pkg + " lalu tekan 'Gunakan folder ini'. Setelah itu tekan Terapkan lagi.");
        } catch (Exception e) {
            setLog("Pemilih folder tidak tersedia di HP ini.");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if (req == REQ_TREE) {
            try {
                getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {
                // izin sementara tetap cukup untuk sesi ini
            }
            sp.edit().putString("tree", u.toString()).apply();
            setLog("Folder dipilih. Tekan 'Terapkan ke game' lagi.");
        } else if (req == REQ_SAVE) {
            try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
                o.write(Cvars.build(sp).getBytes(StandardCharsets.UTF_8));
                setLog("Engine.ini tersimpan. Salin ke folder Saved/Config/Android milik game.");
            } catch (Exception e) {
                setLog("Gagal menyimpan: " + e.getMessage());
            }
        }
    }

    private void setLog(String s) {
        log = s;
        if (logView != null) logView.setText(s);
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

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
