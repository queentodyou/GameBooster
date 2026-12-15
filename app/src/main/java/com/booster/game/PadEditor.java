package com.booster.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.Locale;

/** Layar penuh untuk menyeret tombol gamepad ke posisi tombol di game. */
final class PadEditor extends FrameLayout {
    interface Done { void done(String data); }

    static final String[] KEYS = {"A", "B", "X", "Y", "L1", "R1", "L2", "R2", "UP", "DOWN", "LEFT", "RIGHT"};
    private static final float[][] DEF = {
            {0.88f, 0.72f}, {0.95f, 0.59f}, {0.81f, 0.59f}, {0.88f, 0.46f},
            {0.08f, 0.12f}, {0.92f, 0.12f}, {0.08f, 0.26f}, {0.92f, 0.26f},
            {0.15f, 0.46f}, {0.15f, 0.72f}, {0.08f, 0.59f}, {0.22f, 0.59f}};

    private final float[][] pos = new float[KEYS.length][2];
    private final boolean[] on = new boolean[KEYS.length];
    private final boolean[] turbo = new boolean[KEYS.length];
    private final int sw, sh;
    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] loc = new int[2];
    private int sel = -1;
    private float downX, downY;
    private long downT;
    private boolean moved;

    PadEditor(Context c, String saved, int sw, int sh, Done done) {
        super(c);
        this.sw = sw;
        this.sh = sh;
        d = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setBackgroundColor(0x99000000);
        for (int i = 0; i < KEYS.length; i++) {
            pos[i] = DEF[i].clone();
            on[i] = saved == null || saved.isEmpty();
        }
        if (saved != null && !saved.isEmpty()) {
            for (String part : saved.split(";")) {
                String[] f = part.split(":");
                if (f.length < 4) continue;
                for (int i = 0; i < KEYS.length; i++) {
                    if (!KEYS[i].equals(f[0])) continue;
                    try {
                        pos[i][0] = Float.parseFloat(f[1]);
                        pos[i][1] = Float.parseFloat(f[2]);
                        turbo[i] = Float.parseFloat(f[3]) > 0.5f;
                        on[i] = true;
                    } catch (NumberFormatException ignored) {
                        // pakai posisi bawaan
                    }
                }
            }
        }

        LinearLayout bar = new LinearLayout(c);
        Button save = new Button(c);
        save.setText("Simpan");
        save.setAllCaps(false);
        save.setOnClickListener(v -> done.done(toData()));
        Button cancel = new Button(c);
        cancel.setText("Batal");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> done.done(null));
        bar.addView(cancel);
        bar.addView(save);
        addView(bar, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));
    }

    private String toData() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < KEYS.length; i++) {
            if (!on[i]) continue;
            if (b.length() > 0) b.append(';');
            b.append(String.format(Locale.US, "%s:%.4f:%.4f:%d", KEYS[i], pos[i][0], pos[i][1], turbo[i] ? 1 : 0));
        }
        return b.toString();
    }

    @Override protected void onDraw(Canvas c) {
        getLocationOnScreen(loc);
        p.setTextAlign(Paint.Align.LEFT);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        p.setTextSize(13 * d);
        p.setTypeface(Typeface.DEFAULT);
        c.drawText("Seret lingkaran ke tombol di game.", 16 * d, 28 * d, p);
        c.drawText("Ketuk = aktif/nonaktif   Tahan = turbo", 16 * d, 48 * d, p);
        p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < KEYS.length; i++) {
            float cx = pos[i][0] * sw - loc[0], cy = pos[i][1] * sh - loc[1];
            p.setStyle(Paint.Style.FILL);
            p.setColor(!on[i] ? 0x66888888 : turbo[i] ? 0xDDFFC145 : 0xDD00E5A8);
            c.drawCircle(cx, cy, 24 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setColor(Color.WHITE);
            c.drawCircle(cx, cy, 24 * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.BLACK);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(11 * d);
            c.drawText((turbo[i] ? "⚡" : "") + KEYS[i], cx, cy + 4 * d, p);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        getLocationOnScreen(loc);
        float rx = e.getX() + loc[0], ry = e.getY() + loc[1];
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                sel = -1;
                float best = 36 * d;
                for (int i = 0; i < KEYS.length; i++) {
                    float dist = (float) Math.hypot(pos[i][0] * sw - rx, pos[i][1] * sh - ry);
                    if (dist < best) { best = dist; sel = i; }
                }
                downX = rx;
                downY = ry;
                downT = System.currentTimeMillis();
                moved = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (sel >= 0) {
                    if (Math.hypot(rx - downX, ry - downY) > 8 * d) moved = true;
                    if (moved) {
                        pos[sel][0] = Math.max(0, Math.min(1, rx / sw));
                        pos[sel][1] = Math.max(0, Math.min(1, ry / sh));
                        invalidate();
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
                if (sel >= 0 && !moved) {
                    if (System.currentTimeMillis() - downT > 500) turbo[sel] = !turbo[sel];
                    else on[sel] = !on[sel];
                    invalidate();
                }
                sel = -1;
                break;
            default:
                break;
        }
        return true;
    }
}
