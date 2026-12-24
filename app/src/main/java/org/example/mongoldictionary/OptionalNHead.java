package org.example.mongoldictionary;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Two intact, separately shaped words stacked in one slim vertical rail column. */
final class OptionalNHead extends LinearLayout {
    final int desiredWidth;

    OptionalNHead(MainActivity host, OptionalNForms forms) {
        this(host, forms, 36, 56);
    }

    OptionalNHead(MainActivity host, OptionalNForms forms, int textSizeSp, int minCellDp) {
        super(host);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        String[] words = {forms.plain, forms.nasal};
        String[] labels = {UiText.get(host, "不带 n"), UiText.get(host, "带 n")};
        VerticalTextView[] glyphs = new VerticalTextView[2];
        int cellWidth = UiTheme.dp(host, minCellDp);
        for (int i = 0; i < 2; i++) {
            glyphs[i] = new VerticalTextView(host, words[i], textSizeSp, 1, false).setCenterVertically(true);
            cellWidth = Math.max(cellWidth, (int) Math.ceil(glyphs[i].getContentWidth()));
        }
        TextView measure = new TextView(host);
        measure.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        measure.setTextSize(11.5f);
        for (String label : labels) {
            cellWidth = Math.max(cellWidth, (int) Math.ceil(measure.getPaint().measureText(label)) + UiTheme.dp(host, 8));
        }

        for (int i = 0; i < 2; i++) {
            String word = words[i];
            LinearLayout cell = new LinearLayout(host);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            VerticalTextView glyph = glyphs[i];
            glyph.setContentDescription(labels[i] + " " + word);
            cell.setOnLongClickListener(v -> glyph.selectWord(glyph.getWidth() / 2f, glyph.getHeight() / 2f));
            cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(glyph, new LayoutParams(-1, -2));

            TextView caption = new TextView(host);
            caption.setText(labels[i]);
            caption.setTextColor(UiTheme.colors(host).INK_SECONDARY);
            caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            caption.setTextSize(11.5f);
            caption.setGravity(Gravity.CENTER);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams capLp = new LayoutParams(-1, -2);
            capLp.topMargin = -UiTheme.dp(host, 2);
            cell.addView(caption, capLp);

            LayoutParams cellLp = new LayoutParams(cellWidth, -2);
            if (i == 0) cellLp.bottomMargin = UiTheme.dp(host, 10);
            addView(cell, cellLp);

            if (i == 0) {
                View sep = UiTheme.hairline(host);
                LayoutParams sepLp = new LayoutParams(UiTheme.dp(host, 28), UiTheme.dp(host, 1));
                sepLp.bottomMargin = UiTheme.dp(host, 8);
                addView(sep, sepLp);
            }
        }
        desiredWidth = cellWidth;
    }
}
