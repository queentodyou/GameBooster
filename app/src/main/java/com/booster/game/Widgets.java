package com.booster.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Komponen gambar kustom: gauge, grafik, dan tombol boost berputar. */
final class Widgets {
    static final int ACCENT = 0xFF00E5A8;
    static final int GRAY = 0xFF8A93A6;
    static final int TRACK = 0xFF232B40;

    /** frac 0 = bagus, 1 = buruk. */
    static int colorFor(float frac) {
        if (frac < 0.6f) return ACCENT;
        if (frac < 0.8f) return 0xFFFFC145;
        return 0xFFFF4D6D;
    }

    static class Gauge extends View {
        private final String label;
        private final boolean invert;
        private float value, shown;
        private String text = "-";
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Gauge(Context c, String label, boolean invert) {
            super(c);
            this.label = label;
            this.invert = invert;
        }

        void set(float frac, String text) {
            value = Math.max(0f, Math.min(1f, frac));
            this.text = text;
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            int s = MeasureSpec.getSize(w);
            setMeasuredDimension(s, s);
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth();
            float st = s * 0.09f;
            r.set(st, st, s - st, s - st);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(st);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(TRACK);
            c.drawArc(r, 135, 270, false, p);
            shown += (value - shown) * 0.15f;
            if (Math.abs(value - shown) > 0.003f) postInvalidateOnAnimation(); else shown = value;
            p.setColor(colorFor(invert ? 1 - shown : shown));
            if (shown > 0.001f) c.drawArc(r, 135, 270 * shown, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(s * 0.2f);
            c.drawText(text, s / 2, s / 2 + s * 0.04f, p);
            p.setTypeface(Typeface.DEFAULT);
            p.setColor(GRAY);
            p.setTextSize(s * 0.11f);
            c.drawText(label, s / 2, s * 0.86f, p);
        }
    }

    static class Graph extends View {
        private final ArrayList<Float> d = new ArrayList<>();
        private final int color;
        private final float lo, hi, minHi;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** hi <= lo berarti skala otomatis dengan batas atas minimal minHi. */
        Graph(Context c, int color, float lo, float hi, float minHi) {
            super(c);
            this.color = color;
            this.lo = lo;
            this.hi = hi;
            this.minHi = minHi;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(3f);
            line.setColor(color);
            line.setStrokeJoin(Paint.Join.ROUND);
        }

        void add(float v) {
            d.add(v);
            while (d.size() > 60) d.remove(0);
            invalidate();
        }

        void setAll(List<Float> l) {
            d.clear();
            d.addAll(l);
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            fill.setShader(new LinearGradient(0, 0, 0, h, (color & 0x00FFFFFF) | 0x66000000,
                    color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            int n = d.size();
            if (n < 2) return;
            float mn = lo, mx = hi;
            if (hi <= lo) {
                mn = 0;
                mx = minHi;
                for (float f : d) mx = Math.max(mx, f);
            }
            float w = getWidth(), h = getHeight(), step = w / 59f;
            Path l = new Path(), f = new Path();
            for (int i = 0; i < n; i++) {
                float x = w - (n - 1 - i) * step;
                float y = h - 3 - (Math.max(mn, Math.min(mx, d.get(i))) - mn) / (mx - mn) * (h - 6);
                if (i == 0) { l.moveTo(x, y); f.moveTo(x, h); f.lineTo(x, y); }
                else { l.lineTo(x, y); f.lineTo(x, y); }
            }
            f.lineTo(w, h);
            f.close();
            c.drawPath(f, fill);
            c.drawPath(l, line);
        }
    }

    static class Ring extends View {
        String top = "BOOST";
        String sub = "Ketuk untuk optimalkan";
        private boolean busy;
        private long t0;
        private Runnable end;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Ring(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        void play(Runnable onEnd) {
            if (busy) return;
            busy = true;
            t0 = SystemClock.uptimeMillis();
            end = onEnd;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f, cy = getHeight() / 2f, st = s * 0.05f, rad = s / 2f - st * 1.6f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF151B2B);
            p.setShadowLayer(s * 0.06f, 0, 0, 0x7700E5A8);
            c.drawCircle(cx, cy, rad, p);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(st);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(TRACK);
            c.drawCircle(cx, cy, rad, p);
            r.set(cx - rad, cy - rad, cx + rad, cy + rad);
            p.setColor(ACCENT);
            if (busy) {
                float t = (SystemClock.uptimeMillis() - t0) / 1500f;
                c.drawArc(r, -90, 360 * Math.min(1f, t), false, p);
                p.setStrokeWidth(st * 0.5f);
                p.setColor(0xFF7AF5D4);
                float in = st * 1.8f;
                r.inset(in, in);
                c.drawArc(r, t * 1080f, 70, false, p);
                if (t >= 1f) {
                    busy = false;
                    if (end != null) post(end);
                } else {
                    postInvalidateOnAnimation();
                }
            } else {
                c.drawArc(r, -90, 360, false, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(s * 0.17f);
            c.drawText(top, cx, cy + s * 0.02f, p);
            p.setTypeface(Typeface.DEFAULT);
            p.setColor(GRAY);
            p.setTextSize(s * 0.06f);
            c.drawText(sub, cx, cy + s * 0.13f, p);
        }
    }

    /** Reticle bidik dengan 7 bentuk. */
    static class Reticle extends View {
        static final int SHAPES = 7;
        final int size;
        private final int shape, thick, color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Reticle(Context c, int shape, int size, int thick, int color) {
            super(c);
            this.shape = shape;
            this.size = size;
            this.thick = thick;
            this.color = color;
        }

        static Reticle fromPrefs(Context c, float d) {
            android.content.SharedPreferences sp = Store.p(c);
            return new Reticle(c, sp.getInt("retShape", 1), Math.round(sp.getInt("crossSize", 40) * d),
                    Math.max(1, Math.round(sp.getInt("retThick", 2) * d)), sp.getInt("crossColor", 0xFF00FF00));
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(size, size);
        }

        @Override protected void onDraw(Canvas c) {
            float m = size / 2f, t = thick, e = t * 1.5f, gap = size * 0.18f;
            p.setColor(color);
            p.setStrokeWidth(t);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStyle(Paint.Style.STROKE);
            switch (shape) {
                case 0:
                case 1:
                    c.drawCircle(m, m, m - e, p);
                    break;
                case 2:
                    c.drawLine(e, e, size - e, size - e, p);
                    c.drawLine(size - e, e, e, size - e, p);
                    break;
                case 3:
                case 4:
                    for (int sx = -1; sx <= 1; sx += 2) {
                        for (int sy = -1; sy <= 1; sy += 2) {
                            c.drawLine(m + sx * gap, m + sy * gap, m + sx * (m - e), m + sy * (m - e), p);
                        }
                    }
                    break;
                case 5:
                    c.drawLine(e, m, m - gap, m, p);
                    c.drawLine(m + gap, m, size - e, m, p);
                    c.drawLine(m, e, m, m - gap, p);
                    c.drawLine(m, m + gap, m, size - e, p);
                    break;
                default:
                    break;
            }
            if (shape == 1 || shape == 4 || shape == 5 || shape == 6) {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(m, m, Math.max(t * 1.1f, 2f), p);
            }
        }
    }
}
