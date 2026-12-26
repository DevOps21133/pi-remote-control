package app.piremotecontrol;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours (from Pi's dark theme) and small view helpers shared by all screens. */
final class Ui {
    static final int BG = 0xFF14151A;
    static final int PANEL = 0xFF1C1D24;
    static final int PANEL_HI = 0xFF262832;
    static final int LINE = 0xFF30323D;
    static final int TEXT = 0xFFE1E2E5;
    static final int MUTED = 0xFFA4A7B2;
    static final int DIM = 0xFF7F8390;
    static final int VIOLET = 0xFFC792D8;
    static final int BLUE = 0xFF8E9FEA;
    static final int GREEN = 0xFF5FD3A4;
    static final int RED = 0xFFF08B6C;
    static final int YELLOW = 0xFFD0C45A;
    static final int USER_BG = 0xFF2A3358;
    static final int TOOL_BG = 0xFF24262E;

    static final Typeface MONO = Typeface.MONOSPACE;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable box(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable outline(int fill, int stroke, float radiusPx, int strokePx) {
        GradientDrawable g = box(fill, radiusPx);
        g.setStroke(strokePx, stroke);
        return g;
    }

    static RippleDrawable ripple(GradientDrawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, content);
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    static TextView mono(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(MONO);
        return t;
    }

    /** A pill button: filled when primary, outlined otherwise. */
    static TextView button(Context c, String label, boolean primary) {
        TextView b = mono(c, label, 15, primary ? BG : TEXT);
        b.setTypeface(MONO, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        int r = dp(c, 12);
        b.setBackground(ripple(primary ? box(VIOLET, r) : outline(PANEL, LINE, r, dp(c, 1))));
        b.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    /** Top bar: optional back arrow, title, optional right-hand view. */
    static LinearLayout topBar(final Activity a, String title, boolean back, View right) {
        LinearLayout bar = row(a);
        bar.setPadding(dp(a, back ? 6 : 18), dp(a, 10), dp(a, 12), dp(a, 10));
        if (back) {
            TextView arrow = mono(a, "\u2039", 30, MUTED);
            arrow.setPadding(dp(a, 12), 0, dp(a, 12), dp(a, 4));
            arrow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.finish();
                }
            });
            bar.addView(arrow);
        }
        TextView t = mono(a, title, 18, TEXT);
        t.setTypeface(MONO, Typeface.BOLD);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(t, lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (right != null) bar.addView(right);
        return bar;
    }

    /** Keeps content clear of the status bar, navigation bar and keyboard (Android 15 draws edge to edge). */
    static void fitSystemBars(final View root) {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int l, t, r, b;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    l = i.left; t = i.top; r = i.right; b = i.bottom;
                } else {
                    l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop();
                    r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
                }
                v.setPadding(l, t, r, b);
                return in;
            }
        });
        root.requestApplyInsets();
    }
}
