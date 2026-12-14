package org.example.mongoldictionary;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Swiss International Monochrome design system: calibrated achromatic grays, deep carbon ink, crisp hairlines. */
final class UiTheme {
    // Pure achromatic surfaces (R=G=B, zero warm/cool tint clash)
    static final int BG = 0xFFF6F6F6;
    static final int SURFACE = 0xFFFFFFFF;
    static final int SURFACE_SUBTLE = 0xFFEDEDED;
    static final int SURFACE_ACTIVE = 0xFF111111;

    // Crisp architectural strokes
    static final int BORDER = 0xFFE2E2E2;
    static final int BORDER_STRONG = 0xFF111111;
    static final int HAIRLINE = 0xFFECECEC;

    // Calibrated typographic ink hierarchy (WCAG AA compliant on white)
    static final int INK = 0xFF111111;
    static final int INK_BODY = 0xFF333333;
    static final int INK_SECONDARY = 0xFF555555;
    static final int INK_MUTED = 0xFF767676;
    static final int INK_FAINT = 0xFFA8A8A8;

    // Neutral monochrome touch ripples
    static final int RIPPLE = 0x16000000;
    static final int RIPPLE_ON_DARK = 0x29FFFFFF;

    // Unified corner radii
    static final int RADIUS_CARD = 12;
    static final int RADIUS_SHEET = 20;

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

    static int dpFloat(Context context, float value) {
        return Math.max(1, Math.round(value * context.getResources().getDisplayMetrics().density));
    }

    static GradientDrawable rounded(Context context, int fillColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(context, radiusDp));
        return d;
    }

    static GradientDrawable card(Context context, int fillColor, int strokeColor, int radiusDp) {
        return cardStroke(context, fillColor, strokeColor, 1f, radiusDp);
    }

    static GradientDrawable cardStroke(Context context, int fillColor, int strokeColor, float strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0) {
            d.setStroke(dpFloat(context, strokeDp), strokeColor);
        }
        return d;
    }

    static Drawable rippleCard(Context context, int fillColor, int strokeColor, int radiusDp, boolean onDark) {
        GradientDrawable content = card(context, fillColor, strokeColor, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(onDark ? RIPPLE_ON_DARK : RIPPLE), content, null);
    }

    static Drawable ripplePill(Context context, int fillColor, int strokeColor, int radiusDp, boolean onDark) {
        GradientDrawable content = strokeColor == 0
                ? rounded(context, fillColor, radiusDp)
                : card(context, fillColor, strokeColor, radiusDp);
        GradientDrawable mask = rounded(context, Color.BLACK, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(onDark ? RIPPLE_ON_DARK : RIPPLE), content, mask);
    }

    static Drawable rippleGhost(Context context, int radiusDp) {
        GradientDrawable mask = rounded(context, Color.BLACK, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, mask);
    }

    /** Clips child ripples cleanly to rounded card corners. */
    static void clipRounded(View view, int radiusDp) {
        final float radiusPx = dp(view.getContext(), radiusDp);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
            }
        });
        view.setClipToOutline(true);
    }

    static View hairline(Context context) {
        View line = new View(context);
        line.setBackgroundColor(HAIRLINE);
        line.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1))));
        return line;
    }

    /** Unified Swiss top-bar back control with vector chevron, aligned flush to content margin. */
    static LinearLayout backButton(Context context, String label, Runnable onClick) {
        LinearLayout btn = new LinearLayout(context);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setMinimumHeight(dp(context, 44));
        btn.setPadding(dp(context, 2), 0, dp(context, 12), 0);
        btn.setBackground(rippleGhost(context, 10));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(v -> onClick.run());

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_back);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20));
        iLp.rightMargin = dp(context, 4);
        btn.addView(icon, iLp);

        TextView text = new TextView(context);
        text.setText(label);
        text.setTextSize(15);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextColor(INK);
        btn.addView(text);

        return btn;
    }

    /** Unified 40dp architectural circular icon button for headers and toolbars. */
    static ImageView headerIcon(Context context, int drawableRes, String description, Runnable onClick) {
        ImageView btn = new ImageView(context);
        btn.setImageResource(drawableRes);
        btn.setScaleType(ImageView.ScaleType.CENTER);
        btn.setContentDescription(description);
        btn.setTooltipText(description);
        btn.setBackground(rippleGhost(context, 20));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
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
