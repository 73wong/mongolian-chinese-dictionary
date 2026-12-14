package org.example.mongoldictionary;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Western academic publishing design system: crisp archival neutral canvas, carbon ink, burnished amber accent. */
final class UiTheme {
    static final int BG = 0xFFF7F7F5;
    static final int SURFACE = 0xFFFFFFFF;
    static final int SURFACE_SUBTLE = 0xFFF0EFEA;
    static final int BORDER = 0xFFE4E3DD;
    static final int HAIRLINE = 0xFFECEBE6;

    static final int INK = 0xFF141414;
    static final int INK_SECONDARY = 0xFF52565E;
    static final int INK_MUTED = 0xFF8A8E96;

    static final int AMBER = 0xFFB4690E;
    static final int AMBER_TEXT = 0xFF8C4F08;
    static final int AMBER_TINT = 0xFFFDF3E3;
    static final int AMBER_BORDER = 0xFFEBD2A6;
    static final int RIPPLE = 0x1FB4690E;
    static final int RIPPLE_NEUTRAL = 0x14141414;

    private static Typeface serifFace;

    static Typeface serif(Context context) {
        if (serifFace == null) {
            serifFace = Typeface.createFromAsset(context.getAssets(), "fonts/LiberationSerif-Regular.ttf");
        }
        return serifFace;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rounded(Context context, int fillColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(context, radiusDp));
        return d;
    }

    static GradientDrawable card(Context context, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(context, radiusDp));
        d.setStroke(Math.max(1, dp(context, 1)), strokeColor);
        return d;
    }

    static Drawable rippleCard(Context context, int fillColor, int strokeColor, int radiusDp, boolean amberRipple) {
        GradientDrawable content = card(context, fillColor, strokeColor, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(amberRipple ? RIPPLE : RIPPLE_NEUTRAL), content, null);
    }

    static Drawable ripplePill(Context context, int fillColor, int strokeColor, int radiusDp, boolean amberRipple) {
        GradientDrawable content = strokeColor == 0
                ? rounded(context, fillColor, radiusDp)
                : card(context, fillColor, strokeColor, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(amberRipple ? RIPPLE : RIPPLE_NEUTRAL), content, null);
    }

    static View hairline(Context context) {
        View line = new View(context);
        line.setBackgroundColor(HAIRLINE);
        line.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1))));
        return line;
    }

    static View amberRule(Context context, int widthDp) {
        View rule = new View(context);
        rule.setBackground(rounded(context, AMBER, 2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(context, widthDp), dp(context, 2));
        rule.setLayoutParams(lp);
        return rule;
    }

    /** Adaptive shell: full width on phones, centered 680dp editorial column on tablets/wide screens. */
    static LinearLayout wrapResponsive(Context context, ViewGroup host) {
        int screenWidthDp = context.getResources().getConfiguration().screenWidthDp;
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        if (screenWidthDp >= 720) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(context, 680), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
            host.addView(column, lp);
        } else {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            host.addView(column, lp);
        }
        return column;
    }
}
