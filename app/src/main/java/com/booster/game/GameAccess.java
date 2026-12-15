package com.booster.game;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/** Mengubah tombol gamepad menjadi ketukan layar dan melewati intro game dengan ketukan otomatis. */
public class GameAccess extends AccessibilityService {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SparseArray<float[]> map = new SparseArray<>();
    private final SparseArray<Runnable> turbo = new SparseArray<>();
    private String cacheKey = "";
    private String front;

    static int code(String k) {
        switch (k) {
            case "A": return KeyEvent.KEYCODE_BUTTON_A;
            case "B": return KeyEvent.KEYCODE_BUTTON_B;
            case "X": return KeyEvent.KEYCODE_BUTTON_X;
            case "Y": return KeyEvent.KEYCODE_BUTTON_Y;
            case "L1": return KeyEvent.KEYCODE_BUTTON_L1;
            case "R1": return KeyEvent.KEYCODE_BUTTON_R1;
            case "L2": return KeyEvent.KEYCODE_BUTTON_L2;
            case "R2": return KeyEvent.KEYCODE_BUTTON_R2;
            case "UP": return KeyEvent.KEYCODE_DPAD_UP;
            case "DOWN": return KeyEvent.KEYCODE_DPAD_DOWN;
            case "LEFT": return KeyEvent.KEYCODE_DPAD_LEFT;
            case "RIGHT": return KeyEvent.KEYCODE_DPAD_RIGHT;
            default: return -1;
        }
    }

    private final Runnable intro = new Runnable() {
        @Override public void run() {
            try {
                String pkg = Store.p(GameAccess.this).getString("session", null);
                if (pkg != null && Store.flag(GameAccess.this, pkg, "introOn", false) && pkg.equals(front)) {
                    long el = System.currentTimeMillis()
                            - Store.p(GameAccess.this).getLong("sessionStart", System.currentTimeMillis());
                    long max = Store.p(GameAccess.this).getInt("introSec", 10) * 1000L;
                    if (el > 1000 && el < max) tap(0.5f, 0.5f);
                }
            } catch (Exception ignored) {
                // lewati putaran ini
            }
            h.postDelayed(this, Math.max(300, Store.p(GameAccess.this).getInt("introMs", 700)));
        }
    };

    @Override protected void onServiceConnected() {
        h.post(intro);
    }

    @Override public boolean onUnbind(Intent i) {
        h.removeCallbacksAndMessages(null);
        return super.onUnbind(i);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.getPackageName() != null) {
            String p = e.getPackageName().toString();
            if (!p.equals(getPackageName()) && !p.equals("com.android.systemui")) front = p;
        }
    }

    @Override public void onInterrupt() { }

    private void load(String pkg) {
        String raw = Store.p(this).getString(pkg + ".pad", "");
        if (raw.equals(cacheKey)) return;
        cacheKey = raw;
        map.clear();
        for (String part : raw.split(";")) {
            String[] f = part.split(":");
            if (f.length < 4) continue;
            try {
                int c = code(f[0]);
                if (c > 0) map.put(c, new float[]{Float.parseFloat(f[1]), Float.parseFloat(f[2]), Float.parseFloat(f[3])});
            } catch (NumberFormatException ignored) {
                // baris rusak dilewati
            }
        }
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        String pkg = Store.p(this).getString("session", null);
        if (pkg == null || !Store.flag(this, pkg, "padOn", false)) return false;
        load(pkg);
        final int c = e.getKeyCode();
        final float[] pos = map.get(c);
        if (pos == null) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                tap(pos[0], pos[1]);
                if (pos[2] > 0.5f && turbo.get(c) == null) {
                    Runnable r = new Runnable() {
                        @Override public void run() {
                            tap(pos[0], pos[1]);
                            h.postDelayed(this, Math.max(40, Store.p(GameAccess.this).getInt("turboMs", 100)));
                        }
                    };
                    turbo.put(c, r);
                    h.postDelayed(r, Math.max(40, Store.p(this).getInt("turboMs", 100)));
                }
            }
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            Runnable r = turbo.get(c);
            if (r != null) {
                h.removeCallbacks(r);
                turbo.remove(c);
            }
        }
        return true;
    }

    private void tap(float fx, float fy) {
        int[] s = Sys.screen(this);
        Path path = new Path();
        path.moveTo(fx * s[0], fy * s[1]);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(path, 0, 40));
        try {
            dispatchGesture(b.build(), null, null);
        } catch (Exception ignored) {
            // layanan sedang berhenti
        }
    }
}
