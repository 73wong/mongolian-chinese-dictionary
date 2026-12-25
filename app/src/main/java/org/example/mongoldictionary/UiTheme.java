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
    static final class Palette {
        final int BG, SURFACE, SURFACE_SUBTLE, SURFACE_ACTIVE;
        final int BORDER, BORDER_STRONG, HAIRLINE;
        final int INK, INK_BODY, INK_SECONDARY, INK_MUTED, INK_FAINT;
        final int RIPPLE, RIPPLE_ON_DARK, MATCH_HIGHLIGHT;

        private Palette(boolean dark) {
            BG = dark ? 0xFF000000 : 0xFFF6F6F6;
            SURFACE = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
            SURFACE_SUBTLE = dark ? 0xFF2C2C2E : 0xFFEFEFF0;
            SURFACE_ACTIVE = dark ? 0xFFFFFFFF : 0xFF111111;
            BORDER = dark ? 0xFF38383A : 0xFFE5E5EA;
            BORDER_STRONG = dark ? 0xFFFFFFFF : 0xFF111111;
            HAIRLINE = dark ? 0xFF2C2C2E : 0xFFE5E5EA;
            INK = dark ? 0xFFFFFFFF : 0xFF111111;
            INK_BODY = dark ? 0xFFE5E5EA : 0xFF2C2C2E;
            INK_SECONDARY = dark ? 0xFFAEAEB2 : 0xFF555555;
            INK_MUTED = dark ? 0xFF8E8E93 : 0xFF767676;
            INK_FAINT = dark ? 0xFF636366 : 0xFFAEAEB2;
            RIPPLE = dark ? 0x29FFFFFF : 0x14000000;
            RIPPLE_ON_DARK = dark ? 0x26000000 : 0x29FFFFFF;
            MATCH_HIGHLIGHT = dark ? 0xFF3A3A3C : 0xFFE5E5EA;
        }
    }

    private static final Palette DAY = new Palette(false);
    private static final Palette NIGHT = new Palette(true);

    static Palette colors(Context context) {
        int mode = context.getResources().getConfiguration().uiMode;
        return (mode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES ? NIGHT : DAY;
    }

    // Unified Apple-calibrated corner radii
    static final int RADIUS_CARD = 14;
    static final int RADIUS_SHEET = 22;

    static void animateEnter(View view) {
        if (view == null) return;
        view.setAlpha(0.92f);
        view.setTranslationY(dp(view.getContext(), 8));
        view.animate().alpha(1f).translationY(0f).setDuration(170)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2.0f)).start();
    }

    private static Typeface serifFace;

    static Typeface serif(Context context) {
        if (serifFace == null) {
            serifFace = Typeface.createFromAsset(context.getAssets(), "fonts/CharisSIL-Regular.ttf");
        }
        return serifFace;
    }

    static android.text.style.MetricAffectingSpan serifSpan(Context context) {
        final Typeface face = serif(context);
        return new android.text.style.MetricAffectingSpan() {
            @Override public void updateDrawState(android.text.TextPaint paint) { paint.setTypeface(face); }
            @Override public void updateMeasureState(android.text.TextPaint paint) { paint.setTypeface(face); }
        };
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
        return new RippleDrawable(ColorStateList.valueOf(onDark ? colors(context).RIPPLE_ON_DARK : colors(context).RIPPLE), content, null);
    }

    static Drawable ripplePill(Context context, int fillColor, int strokeColor, int radiusDp, boolean onDark) {
        GradientDrawable content = strokeColor == 0
                ? rounded(context, fillColor, radiusDp)
                : card(context, fillColor, strokeColor, radiusDp);
        GradientDrawable mask = rounded(context, Color.BLACK, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(onDark ? colors(context).RIPPLE_ON_DARK : colors(context).RIPPLE), content, mask);
    }

    static Drawable rippleGhost(Context context, int radiusDp) {
        GradientDrawable mask = rounded(context, Color.BLACK, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(colors(context).RIPPLE), null, mask);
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
        line.setBackgroundColor(colors(context).HAIRLINE);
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
        icon.setColorFilter(UiTheme.colors(context).INK);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20));
        iLp.rightMargin = dp(context, 4);
        btn.addView(icon, iLp);

        TextView text = new TextView(context);
        text.setText(label);
        text.setTextSize(15);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextColor(colors(context).INK);
        btn.addView(text);

        return btn;
    }

    /** Unified 40dp architectural circular icon button for headers and toolbars. */
    static ImageView headerIcon(Context context, int drawableRes, String description, Runnable onClick) {
        ImageView btn = new ImageView(context);
        btn.setImageResource(drawableRes);
        btn.setColorFilter(UiTheme.colors(context).INK);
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
