package com.booster.game;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.TrafficStats;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Memantau aplikasi di layar. HUD, panel samping, dan crosshair hanya tampil saat game
 * benar-benar terbuka, dan sesi berakhir otomatis setelah game ditutup.
 */
public class HudService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Sys.Fg fg = new Sys.Fg();
    private Context ui;
    private WindowManager wm;
    private float density;
    private boolean editing;
    private int panelHeight;
    private View editor;
    private boolean running, hudShown, handleShown, crossShown, panelShown, expanded = true;
    private LinearLayout hud;
    private TextView hudText;
    private Widgets.Graph pingGraph;
    private View handle, crosshair, panel;
    private WindowManager.LayoutParams hudLp;
    private long lastFocus, lastBreak, rxPrev, txPrev, tPrev, down, up;
    private volatile int ping = -1;
    private volatile boolean pinging;
    private int ticks;
    private boolean warned;
    private int coolOk;
    private String suppressed;
    private float headroom = Float.NaN;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            try {
                step();
            } catch (Exception ignored) {
                // satu putaran gagal tidak boleh mematikan pemantauan
            }
            if (running) handler.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        wm = getSystemService(WindowManager.class);
        ui = new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault);
        density = getResources().getDisplayMetrics().density;
    }

    private boolean watch() {
        return Store.p(this).getBoolean("autoWatch", false);
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            suppressed = Store.p(this).getString("session", null);
            GameMode.stop(this);
            if (!watch()) {
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        foreground();
        if (!running) {
            running = true;
            handler.post(tick);
        }
        return watch() ? START_STICKY : START_NOT_STICKY;
    }

    private void foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("hud", "Mode Game", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, HudService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "hud")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Game Booster aktif")
                .setContentText(watch() ? "Memantau game Anda" : "Sesi game berjalan")
                .addAction(new Notification.Action.Builder(null, "Akhiri sesi", stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    // ---------- satu putaran per detik ----------
    private void step() {
        boolean watch = watch();
        boolean usage = Sys.hasUsageAccess(this);
        String front = usage ? Sys.foreground(this, fg) : null;
        if (suppressed != null && !suppressed.equals(front)) suppressed = null;

        String session = Store.p(this).getString("session", null);
        if (session == null) {
            hideAll();
            if (!watch) {
                running = false;
                stopSelf();
                return;
            }
            if (usage && front != null && !front.equals(suppressed) && Sys.gamePkg(this, front)) {
                GameMode.start(this, front);
                session = front;
                lastFocus = System.currentTimeMillis();
            } else {
                return;
            }
        }

        long now = System.currentTimeMillis();
        long begin = Store.p(this).getLong("sessionStart", now);
        if (lastFocus < begin) lastFocus = now;
        if (lastBreak < begin) lastBreak = begin;

        boolean focused = !usage || session.equals(front);
        if (focused) lastFocus = now;
        if (editing) {
            if (focused) return;
            closeEditor();
        }

        if (!focused) {
            hideAll();
            int away = Store.p(this).getInt("awaySec", 30);
            if (usage && now - lastFocus > away * 1000L) {
                GameMode.stop(this);
                if (!watch) {
                    running = false;
                    stopSelf();
                }
            }
            return;
        }

        int breakMin = Store.p(this).getInt("breakMin", 0);
        if (breakMin > 0 && now - lastBreak > breakMin * 60000L) {
            lastBreak = now;
            Toast.makeText(this, "Sudah " + breakMin + " menit bermain. Istirahat sebentar.", Toast.LENGTH_LONG).show();
        }

        float t = Sys.temp(this);
        int limit = Store.p(this).getInt("tempLimit", 43);
        if (t >= limit && !warned) {
            warned = true;
            Toast.makeText(this, "HP panas (" + t + " °C). Istirahatkan sebentar.", Toast.LENGTH_LONG).show();
        } else if (t < limit - 2) {
            warned = false;
        }

        if (Store.p(this).getBoolean("cool", true)) {
            if (t >= limit + 3) {
                if (Cooler.apply(this, 2)) Toast.makeText(this, "Mode Dingin: tingkat 2 aktif", Toast.LENGTH_SHORT).show();
                coolOk = 0;
            } else if (t >= limit) {
                if (Cooler.apply(this, 1)) Toast.makeText(this, "Mode Dingin: kecerahan dan refresh rate diturunkan", Toast.LENGTH_SHORT).show();
                coolOk = 0;
            } else if (t < limit - 3 && Cooler.level(this) > 0) {
                if (++coolOk >= 30) {
                    Cooler.restore(this);
                    coolOk = 0;
                    Toast.makeText(this, "Suhu turun, pengaturan dipulihkan", Toast.LENGTH_SHORT).show();
                }
            } else {
                coolOk = 0;
            }
        }

        if (!Settings.canDrawOverlays(this) || !Store.flag(this, session, "hud", true)) return;
        showAll();
        updateHud(now, t, begin);
    }

    // ---------- HUD ----------
    private void updateHud(long now, float temp, long begin) {
        if (ticks++ % 3 == 0) {
            if (!pinging) {
                pinging = true;
                new Thread(() -> {
                    ping = Sys.ping("1.1.1.1", 443);
                    pinging = false;
                }).start();
            }
            headroom = Sys.headroom(this);
        }
        pingGraph.add(Math.max(0, ping));

        long rx = TrafficStats.getTotalRxBytes(), tx = TrafficStats.getTotalTxBytes();
        if (tPrev != 0 && rx != TrafficStats.UNSUPPORTED) {
            double dt = Math.max(0.5, (now - tPrev) / 1000.0);
            down = Math.max(0, (long) ((rx - rxPrev) / dt));
            up = Math.max(0, (long) ((tx - txPrev) / dt));
        }
        rxPrev = rx;
        txPrev = tx;
        tPrev = now;

        long s = (now - begin) / 1000;
        String pingText = ping < 0 ? "-" : ping + " ms";
        if (expanded) {
            String heat = Float.isNaN(headroom) ? "" : String.format(Locale.US, "  (batas %d%%)", Math.round(headroom * 100));
            hudText.setText(String.format(Locale.US,
                    "Layar   %d Hz\nRAM     %d%%\nSuhu    %.1f °C%s\nDaya    %s%.1f W\nUnduh   %s\nUnggah  %s\nPing    %s\nMain    %02d:%02d   %s",
                    Sys.refreshHz(this), Sys.ramPercent(this), temp, heat,
                    Sys.charging(this) ? "+" : "-", Sys.watts(this), speed(down), speed(up), pingText,
                    s / 60, s % 60, new SimpleDateFormat("HH:mm", Locale.US).format(new Date())));
            pingGraph.setVisibility(View.VISIBLE);
        } else {
            hudText.setText(pingText + " · " + Math.round(temp) + "°");
            pingGraph.setVisibility(View.GONE);
        }
    }

    private static String speed(long bps) {
        return bps > 1048576 ? String.format(Locale.US, "%.1f MB/s", bps / 1048576.0)
                : (bps / 1024) + " KB/s";
    }

    private WindowManager.LayoutParams overlay(int flags) {
        return new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | flags, PixelFormat.TRANSLUCENT);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private void buildHud() {
        hud = new LinearLayout(ui);
        hud.setOrientation(LinearLayout.VERTICAL);
        hud.setPadding(dp(10), dp(8), dp(10), dp(8));
        hud.setBackground(rounded(0xB8000000, 12));
        hudText = new TextView(ui);
        hudText.setTextColor(Widgets.ACCENT);
        hudText.setTextSize(11);
        hudText.setTypeface(Typeface.MONOSPACE);
        hud.addView(hudText);
        pingGraph = new Widgets.Graph(ui, Widgets.ACCENT, 0, 0, 60);
        hud.addView(pingGraph, new LinearLayout.LayoutParams(dp(150), dp(26)));

        int flags = Store.p(this).getBoolean("keepOn", true) ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0;
        hudLp = overlay(flags);
        hudLp.gravity = Gravity.TOP | Gravity.START;
        hudLp.x = Store.p(this).getInt("hudX", dp(24));
        hudLp.y = Store.p(this).getInt("hudY", dp(60));
        if (Store.p(this).getBoolean("highHz", false)) hudLp.preferredRefreshRate = Sys.maxHz(this);

        hud.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int ox, oy;
            boolean moved;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX();
                        dy = e.getRawY();
                        ox = hudLp.x;
                        oy = hudLp.y;
                        moved = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - dx) + Math.abs(e.getRawY() - dy) > dp(6)) moved = true;
                        if (moved) {
                            hudLp.x = ox + (int) (e.getRawX() - dx);
                            hudLp.y = oy + (int) (e.getRawY() - dy);
                            wm.updateViewLayout(hud, hudLp);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            Store.p(HudService.this).edit().putInt("hudX", hudLp.x).putInt("hudY", hudLp.y).apply();
                        } else {
                            expanded = !expanded;
                        }
                        break;
                    default:
                        break;
                }
                return true;
            }
        });

        handle = new View(ui);
        handle.setBackground(rounded(0xAA00E5A8, 6));
        handle.setOnClickListener(v -> togglePanel());
    }

    private void showAll() {
        if (hud == null) buildHud();
        try {
            if (!hudShown) { wm.addView(hud, hudLp); hudShown = true; }
            if (!handleShown) {
                WindowManager.LayoutParams hp = overlay(0);
                hp.width = dp(12);
                hp.height = dp(90);
                hp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
                wm.addView(handle, hp);
                handleShown = true;
            }
            boolean cross = Store.p(this).getBoolean("crosshair", false);
            if (cross && !crossShown) addCrosshair();
            else if (!cross && crossShown) removeCrosshair();
        } catch (Exception ignored) {
            // izin overlay dicabut saat berjalan
        }
    }

    private void hideAll() {
        tPrev = 0;
        try {
            if (hudShown) { wm.removeView(hud); hudShown = false; }
            if (handleShown) { wm.removeView(handle); handleShown = false; }
            if (panelShown) { wm.removeView(panel); panelShown = false; }
            if (crossShown) removeCrosshair();
        } catch (Exception ignored) {
            // view sudah dilepas sistem
        }
    }

    private void addCrosshair() {
        android.content.SharedPreferences sp = Store.p(this);
        Widgets.Reticle r = Widgets.Reticle.fromPrefs(ui, density);
        crosshair = r;
        WindowManager.LayoutParams p = overlay(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.width = r.size;
        p.height = r.size;
        p.gravity = Gravity.CENTER;
        p.x = dp(sp.getInt("retDx", 0));
        p.y = dp(sp.getInt("retDy", 0));
        // Android 12+ memblokir sentuhan bila overlay lebih pekat dari 0,8
        p.alpha = Math.min(0.8f, sp.getInt("retAlpha", 80) / 100f);
        wm.addView(crosshair, p);
        crossShown = true;
    }

    private void removeCrosshair() {
        try {
            wm.removeView(crosshair);
        } catch (Exception ignored) {
            // sudah dilepas
        }
        crossShown = false;
    }

    // ---------- panel samping ----------
    private void togglePanel() {
        try {
            if (panelShown) {
                wm.removeView(panel);
                panelShown = false;
                return;
            }
            panel = buildPanel();
            WindowManager.LayoutParams p = overlay(0);
            p.width = dp(270);
            p.height = panelHeight;
            p.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            p.x = dp(16);
            wm.addView(panel, p);
            panelShown = true;
        } catch (Exception ignored) {
            // overlay tidak tersedia
        }
    }

    private TextView label(String s) {
        TextView t = new TextView(ui);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(13);
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    private View buildPanel() {
        LinearLayout l = new LinearLayout(ui);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        l.setBackground(rounded(0xF0151B2B, 16));

        TextView title = label("PANEL GAME");
        title.setTextColor(Widgets.ACCENT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(title);

        NotificationManager nm = getSystemService(NotificationManager.class);
        Switch dnd = new Switch(ui);
        dnd.setText("Jangan Ganggu");
        dnd.setTextColor(Color.WHITE);
        dnd.setChecked(nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL);
        dnd.setOnCheckedChangeListener((v, on) -> {
            if (!nm.isNotificationPolicyAccessGranted()) {
                Toast.makeText(this, "Beri akses Jangan Ganggu di Setelan aplikasi", Toast.LENGTH_SHORT).show();
                return;
            }
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    : NotificationManager.INTERRUPTION_FILTER_ALL);
        });
        l.addView(dnd);

        Switch cross = new Switch(ui);
        cross.setText("Crosshair");
        cross.setTextColor(Color.WHITE);
        cross.setChecked(Store.p(this).getBoolean("crosshair", false));
        cross.setOnCheckedChangeListener((v, on) -> {
            Store.p(this).edit().putBoolean("crosshair", on).apply();
            try {
                if (on && !crossShown) addCrosshair();
                else if (!on && crossShown) removeCrosshair();
            } catch (Exception ignored) {
                // overlay tidak tersedia
            }
        });
        l.addView(cross);

        ContentResolver cr = getContentResolver();
        l.addView(label("Kecerahan"));
        SeekBar bright = new SeekBar(ui);
        bright.setMax(100);
        bright.setProgress(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255);
        bright.setOnSeekBarChangeListener(new Seek(v -> {
            if (!Settings.System.canWrite(this)) {
                Toast.makeText(this, "Beri izin ubah setelan sistem di aplikasi", Toast.LENGTH_SHORT).show();
                return;
            }
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, v * 255 / 100));
        }));
        l.addView(bright);

        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        l.addView(label("Volume media"));
        SeekBar vol = new SeekBar(ui);
        vol.setMax(100);
        vol.setProgress(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / Math.max(1, maxVol));
        vol.setOnSeekBarChangeListener(new Seek(v -> am.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol * v / 100, 0)));
        l.addView(vol);

        Button boost = new Button(ui);
        boost.setText("Bersihkan RAM");
        boost.setAllCaps(false);
        boost.setOnClickListener(v -> {
            long freed = Sys.boost(this);
            Toast.makeText(this, freed < 0 ? "Android 14+ tidak mengizinkan menutup aplikasi lain"
                    : "RAM bertambah " + freed / 1048576 + " MB", Toast.LENGTH_SHORT).show();
        });
        l.addView(boost);

        Button pad = new Button(ui);
        pad.setText("Atur tombol gamepad");
        pad.setAllCaps(false);
        pad.setOnClickListener(v -> { togglePanel(); openEditor(); });
        l.addView(pad);

        Button end = new Button(ui);
        end.setText("Akhiri sesi");
        end.setAllCaps(false);
        end.setOnClickListener(v -> startService(new Intent(this, HudService.class).setAction("STOP")));
        l.addView(end);

        Button close = new Button(ui);
        close.setText("Tutup panel");
        close.setAllCaps(false);
        close.setOnClickListener(v -> togglePanel());
        l.addView(close);
        l.measure(View.MeasureSpec.makeMeasureSpec(dp(270), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        panelHeight = Math.min(l.getMeasuredHeight(), (int) (Sys.screen(this)[1] * 0.85f));
        android.widget.ScrollView sv = new android.widget.ScrollView(ui);
        sv.setBackground(rounded(0xF0151B2B, 16));
        l.setBackground(null);
        sv.addView(l);
        return sv;
    }

    private void openEditor() {
        final String session = Store.p(this).getString("session", null);
        if (session == null) return;
        hideAll();
        editing = true;
        int[] sc = Sys.screen(this);
        editor = new PadEditor(ui, Store.p(this).getString(session + ".pad", ""), sc[0], sc[1], data -> {
            if (data != null) {
                Store.p(this).edit().putString(session + ".pad", data).apply();
                Store.setFlag(this, session, "padOn", true);
                Toast.makeText(this, "Tombol gamepad disimpan", Toast.LENGTH_SHORT).show();
            }
            closeEditor();
        });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        try {
            wm.addView(editor, p);
        } catch (Exception e) {
            editing = false;
        }
    }

    private void closeEditor() {
        try {
            if (editor != null) wm.removeView(editor);
        } catch (Exception ignored) {
            // sudah dilepas
        }
        editor = null;
        editing = false;
    }

    private static final class Seek implements SeekBar.OnSeekBarChangeListener {
        private final java.util.function.IntConsumer onChange;

        Seek(java.util.function.IntConsumer onChange) {
            this.onChange = onChange;
        }

        @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
            if (user) onChange.accept(v);
        }
        @Override public void onStartTrackingTouch(SeekBar b) { }
        @Override public void onStopTrackingTouch(SeekBar b) { }
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        closeEditor();
        hideAll();
        super.onDestroy();
    }
}
