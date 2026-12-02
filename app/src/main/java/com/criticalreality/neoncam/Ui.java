package com.criticalreality.neoncam;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Tiny programmatic UI kit for the futuristic HUD look. */
public final class Ui {
    public static final int CYAN = 0xFF3DF5FF;
    public static final int MAGENTA = 0xFFFF2E88;
    public static final int VIOLET = 0xFF9A5BFF;
    public static final int AMBER = 0xFFFFB13D;
    public static final int TEXT = 0xFFE8F6FF;
    public static final int DIM = 0xFF7F8AB0;
    public static final int PANEL = 0xE60A0918;
    public static final int CARD = 0xB3151433;

    public static final Typeface MONO = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL);
    public static final Typeface MONO_B = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable frame(Context c, int stroke, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(dp(c, 1.2f), stroke);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    /** Chamfer-like look: sharp top-left/bottom-right, rounded others. */
    public static GradientDrawable chamfer(Context c, int stroke, int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(dp(c, 1.2f), stroke);
        float r = dp(c, 12);
        g.setCornerRadii(new float[]{0, 0, r, r, 0, 0, r, r});
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? MONO_B : MONO);
        t.setLetterSpacing(0.06f);
        return t;
    }

    public static TextView button(Context c, String label, int color, View.OnClickListener l) {
        TextView b = text(c, label, 12, color, true);
        b.setGravity(Gravity.CENTER);
        int ph = dp(c, 12), pv = dp(c, 8);
        b.setPadding(ph, pv, ph, pv);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, chamfer(c, color, (color & 0x00FFFFFF) | 0x55000000));
        s.addState(new int[]{}, chamfer(c, color, 0x99070612));
        b.setBackground(s);
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(l);
        return b;
    }

    public static TextView iconButton(Context c, String glyph, int color, View.OnClickListener l) {
        TextView b = button(c, glyph, color, l);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        int p = dp(c, 7);
        b.setPadding(p + dp(c, 3), p, p + dp(c, 3), p);
        return b;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams margins(Context c, int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static SeekBar slider(Context c, int color) {
        SeekBar s = new SeekBar(c);
        s.setMax(1000);
        s.setProgressTintList(ColorStateList.valueOf(color));
        s.setThumbTintList(ColorStateList.valueOf(color));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0x553D4A7A));
        return s;
    }

    public static String fmt(float v) {
        if (Math.abs(v - Math.round(v)) < 1e-4) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.2f", v);
    }
}
