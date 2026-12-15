package com.booster.game;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Panel melayang dan crosshair di atas game. */
public class HudService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private TextView hud;
    private View crosshair;
    private WindowManager.LayoutParams lp;
    private long start;
    private volatile int ping = -1;
    private volatile boolean pinging;
    private int ticks;
    private boolean expanded = true;
    private boolean warned;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            handler.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            GameMode.stop(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("hud", "Mode Game", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, HudService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "hud")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Mode Game aktif")
                .setContentText("Ketuk Akhiri untuk memulihkan pengaturan")
                .addAction(new Notification.Action.Builder(null, "Akhiri", stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        if (hud == null) show();
        return START_NOT_STICKY;
    }

    private WindowManager.LayoutParams params(int flags) {
        return new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | flags, PixelFormat.TRANSLUCENT);
    }

    @SuppressWarnings("deprecation")
    private void show() {
        wm = getSystemService(WindowManager.class);
        start = System.currentTimeMillis();

        hud = new TextView(this);
        hud.setTextColor(Color.parseColor("#00E5A8"));
        hud.setTextSize(11);
        hud.setPadding(20, 12, 20, 12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB0000000);
        bg.setCornerRadius(24);
        hud.setBackground(bg);

        int flags = 0;
        if (Store.p(this).getBoolean("keepOn", true)) flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        lp = params(flags);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 20;
        lp.y = 80;
        if (Store.p(this).getBoolean("highHz", false)) {
            float best = 60;
            for (Display.Mode m : wm.getDefaultDisplay().getSupportedModes()) best = Math.max(best, m.getRefreshRate());
            lp.preferredRefreshRate = best;
        }

        hud.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int ox, oy;
            boolean moved;

            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = e.getRawX();
                    dy = e.getRawY();
                    ox = lp.x;
                    oy = lp.y;
                    moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (Math.abs(e.getRawX() - dx) + Math.abs(e.getRawY() - dy) > 15) moved = true;
                    if (moved) {
                        lp.x = ox + (int) (e.getRawX() - dx);
                        lp.y = oy + (int) (e.getRawY() - dy);
                        wm.updateViewLayout(hud, lp);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    expanded = !expanded;
                    update();
                }
                return true;
            }
        });
        wm.addView(hud, lp);
        if (Store.p(this).getBoolean("crosshair", false)) addCrosshair();
        handler.post(tick);
    }

    private void addCrosshair() {
        final int color = Store.p(this).getInt("crossColor", Color.GREEN);
        final int size = Store.p(this).getInt("crossSize", 40);
        crosshair = new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas c) {
                float m = size / 2f;
                paint.setColor(color);
                paint.setStrokeWidth(4);
                c.drawLine(0, m, m - 6, m, paint);
                c.drawLine(m + 6, m, size, m, paint);
                c.drawLine(m, 0, m, m - 6, paint);
                c.drawLine(m, m + 6, m, size, paint);
                c.drawCircle(m, m, 2.5f, paint);
            }
        };
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.width = size;
        p.height = size;
        p.gravity = Gravity.CENTER;
        // Android 12+ memblokir sentuhan bila overlay terlalu pekat
        p.alpha = 0.8f;
        wm.addView(crosshair, p);
    }

    private void update() {
        if (ticks++ % 3 == 0 && !pinging) {
            pinging = true;
            new Thread(() -> {
                ping = Sys.ping("1.1.1.1", 443);
                pinging = false;
            }).start();
        }
        float t = Sys.temp(this);
        int limit = Store.p(this).getInt("tempLimit", 43);
        if (t >= limit && !warned) {
            warned = true;
            Toast.makeText(this, "HP panas (" + t + " °C). Istirahatkan sebentar.", Toast.LENGTH_LONG).show();
        } else if (t < limit - 2) {
            warned = false;
        }
        long s = (System.currentTimeMillis() - start) / 1000;
        String ms = ping < 0 ? "-" : ping + " ms";
        if (expanded) {
            hud.setText("RAM " + Sys.ramPercent(this) + "%\nSuhu " + t + " °C\nBaterai " + Sys.batteryPercent(this)
                    + "%\nPing " + ms + "\nMain " + String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
                    + "\nJam " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
        } else {
            hud.setText("⚡ " + ms);
        }
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        if (hud != null) wm.removeView(hud);
        if (crosshair != null) wm.removeView(crosshair);
        hud = null;
        crosshair = null;
        super.onDestroy();
    }
}
