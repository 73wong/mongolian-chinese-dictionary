package org.example.mongoldictionary;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Two intact, separately shaped words. The shorter one leaves space below its tail. */
final class OptionalNHead extends LinearLayout {
    final int desiredWidth;

    OptionalNHead(MainActivity host, OptionalNForms forms) {
        super(host);
        setOrientation(HORIZONTAL);
        setBaselineAligned(false);
        String[] words = {forms.plain, forms.nasal};
        String[] labels = {UiText.get(host, "不带 n"), UiText.get(host, "带 n")};
        VerticalTextView[] glyphs = new VerticalTextView[2];
        int tallest = 0;
        int cellWidth = UiTheme.dp(host, 68);
        for (int i = 0; i < 2; i++) {
            glyphs[i] = new VerticalTextView(host, words[i], 36, 1, false).setCenterVertically(true);
            tallest = Math.max(tallest, (int)Math.ceil(glyphs[i].getContentHeight()));
            cellWidth = Math.max(cellWidth, (int)Math.ceil(glyphs[i].getContentWidth()));
        }
        int pad = Math.max(0, (UiTheme.dp(host, 112) - tallest) / 2);
        for (int i = 0; i < 2; i++) {
            String word = words[i];
            LinearLayout cell = new LinearLayout(host);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            VerticalTextView glyph = glyphs[i];
            glyph.setContentDescription(labels[i] + " " + word);
            cell.setOnLongClickListener(v -> glyph.selectWord(glyph.getWidth()/2f, glyph.getHeight()/2f));
            cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            // Each word measures its natural height. Equalize the *space below* instead
            // of stretching the smaller view, which would center its glyph vertically.
            LayoutParams mon = new LayoutParams(-1, -2);
            mon.topMargin = pad;
            mon.bottomMargin = tallest - (int)Math.ceil(glyph.getContentHeight()) + pad;
            cell.addView(glyph, mon);
            TextView caption = new TextView(host);
            caption.setText(labels[i]);
            caption.setTextColor(UiTheme.colors(host).INK_SECONDARY);
            caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            caption.setTextSize(12);
            caption.setGravity(Gravity.CENTER);
            caption.setMinHeight(UiTheme.dp(host, 26));
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cellWidth = Math.max(cellWidth, (int)Math.ceil(caption.getPaint().measureText(labels[i])) + UiTheme.dp(host, 6));
            cell.addView(caption, new LayoutParams(-1, -2));
            addView(cell, new LayoutParams(0, -2, 1));
        }
        desiredWidth = 2 * cellWidth;
    }
}
