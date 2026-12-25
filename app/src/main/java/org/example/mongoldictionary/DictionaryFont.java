package org.example.mongoldictionary;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;

final class DictionaryFont {
    private static Typeface mongolian;
    static Typeface get(Context context) {
        if (mongolian == null) mongolian = Typeface.createFromAsset(context.getAssets(), "fonts/MongolianBaiti.ttf");
        return mongolian;
    }
    static boolean part(char c) {
        return (c >= '\u1800' && c <= '\u18af') || c == '\u202f' || c == '\u200c' || c == '\u200d';
    }
    static CharSequence apply(Context context, String text) {
        return apply(context, text, 1f);
    }
    static CharSequence apply(Context context, String text, float monScale) {
        return applyHighlightedRange(context, text, monScale, -1, -1, 0, 0);
    }
    static CharSequence applyHighlightedRange(Context context, String text, float monScale, int matchStart, int matchEnd, int highlightTextColor, int highlightBgColor) {
        if (text == null || text.isEmpty()) return "";
        int first = -1;
        for (int i = 0; i < text.length(); i++) {
            if (part(text.charAt(i))) { first = i; break; }
        }
        boolean hasHighlight = matchStart >= 0 && matchEnd > matchStart && matchEnd <= text.length();
        if (first < 0 && !hasHighlight) return text;
        Typeface face = get(context);
        SpannableString result = new SpannableString(text);
        if (first >= 0) {
            for (int i = first; i < text.length();) {
                if (!part(text.charAt(i))) { i++; continue; }
                int start = i++;
                while (i < text.length() && part(text.charAt(i))) i++;
                result.setSpan(new FontSpan(face), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (Math.abs(monScale - 1f) > 0.01f) {
                    result.setSpan(new RelativeSizeSpan(monScale), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        if (hasHighlight) {
            if (highlightBgColor != 0) {
                result.setSpan(new BackgroundColorSpan(highlightBgColor), matchStart, matchEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (highlightTextColor != 0) {
                result.setSpan(new ForegroundColorSpan(highlightTextColor), matchStart, matchEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            // Bold only non-Mongolian matched segments so custom MongolianBaiti glyphs stay unaffected.
            for (int i = matchStart; i < matchEnd;) {
                if (part(text.charAt(i))) { i++; continue; }
                int start = i++;
                while (i < matchEnd && !part(text.charAt(i))) i++;
                result.setSpan(new StyleSpan(Typeface.BOLD), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return result;
    }
    private static final class FontSpan extends MetricAffectingSpan {
        private final Typeface face;
        FontSpan(Typeface face) { this.face = face; }
        @Override public void updateDrawState(TextPaint paint) { paint.setTypeface(face); }
        @Override public void updateMeasureState(TextPaint paint) { paint.setTypeface(face); }
    }
}
