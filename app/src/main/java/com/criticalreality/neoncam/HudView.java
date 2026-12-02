package com.criticalreality.neoncam;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Non-interactive overlay: corner brackets, crosshair, scan line and telemetry text. */
public class HudView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final long start = System.currentTimeMillis();

    public volatile String status = "";
    public volatile String sub = "";
    public volatile boolean faceLock = false;
    public volatile boolean showGrid = true;
    public volatile long recStartMs = 0; // 0 = not recording
    private float flash = 0f;

    public HudView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        line.setColor(Ui.CYAN);
        line.setStrokeWidth(2f * d);
        line.setStyle(Paint.Style.STROKE);
        faint.setColor(0x333DF5FF);
        faint.setStrokeWidth(1f * d);
        faint.setStyle(Paint.Style.STROKE);
        txt.setColor(Ui.CYAN);
        txt.setTypeface(Ui.MONO_B);
        txt.setTextSize(11f * d);
        txt.setLetterSpacing(0.12f);
        accent.setColor(Ui.MAGENTA);
        accent.setStyle(Paint.Style.FILL);
        setWillNotDraw(false);
    }

    public void flash() {
        flash = 1f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth(), h = getHeight();
        float t = (System.currentTimeMillis() - start) / 1000f;
        float m = 14 * d, L = 34 * d;
        float top = 64 * d, bot = h - 210 * d;

        // corner brackets
        path.reset();
        path.moveTo(m, top + L); path.lineTo(m, top); path.lineTo(m + L, top);
        path.moveTo(w - m - L, top); path.lineTo(w - m, top); path.lineTo(w - m, top + L);
        path.moveTo(m, bot - L); path.lineTo(m, bot); path.lineTo(m + L, bot);
        path.moveTo(w - m - L, bot); path.lineTo(w - m, bot); path.lineTo(w - m, bot - L);
        c.drawPath(path, line);

        if (showGrid) {
            // thirds
            for (int i = 1; i < 3; i++) {
                float x = w * i / 3f, y = top + (bot - top) * i / 3f;
                c.drawLine(x, top + 6 * d, x, bot - 6 * d, faint);
                c.drawLine(m + 6 * d, y, w - m - 6 * d, y, faint);
            }
            // crosshair
            float cx = w / 2f, cy = (top + bot) / 2f, r = 16 * d;
            c.drawCircle(cx, cy, r, faint);
            c.drawLine(cx - r * 1.6f, cy, cx - r * 0.6f, cy, line);
            c.drawLine(cx + r * 0.6f, cy, cx + r * 1.6f, cy, line);
            // scan line
            float sy = top + (bot - top) * ((t * 0.25f) % 1f);
            c.drawLine(m, sy, w - m, sy, faint);
        }

        // telemetry
        c.drawText(status, m + 4 * d, top - 8 * d, txt);
        txt.setColor(Ui.DIM);
        c.drawText(sub, m + 4 * d, bot + 16 * d, txt);
        txt.setColor(Ui.CYAN);
        // rec-style blinking dot
        if (((int) (t * 2)) % 2 == 0) c.drawCircle(w - m - 6 * d, top - 12 * d, 4 * d, accent);
        if (faceLock) {
            txt.setColor(Ui.MAGENTA);
            String s = "FACE LOCK";
            c.drawText(s, w - m - 16 * d - txt.measureText(s), top - 8 * d, txt);
            txt.setColor(Ui.CYAN);
        }

        if (recStartMs > 0) {
            long s = (System.currentTimeMillis() - recStartMs) / 1000;
            String r = String.format(java.util.Locale.US, "REC  %02d:%02d", s / 60, s % 60);
            txt.setColor(Ui.MAGENTA);
            txt.setTextSize(15f * d);
            float tw = txt.measureText(r);
            if (((int) (t * 2)) % 2 == 0) c.drawCircle(w / 2f - tw / 2f - 12 * d, top + 22 * d - 5 * d, 6 * d, accent);
            c.drawText(r, w / 2f - tw / 2f, top + 22 * d, txt);
            txt.setTextSize(11f * d);
            txt.setColor(Ui.CYAN);
        }

        if (flash > 0f) {
            c.drawColor(((int) (flash * 200) << 24) | 0xFFFFFF);
            flash -= 0.08f;
        }
        postInvalidateDelayed(flash > 0f ? 16 : 50);
    }
}
