package org.example.mongoldictionary;

import android.content.Context;
import android.widget.TextView;

/** Standard Android selectable TextView with native teardrop handles and magnifier. */
final class HorizontalSelection {
    static TextView create(Context context) {
        TextView text = new TextView(context);
        text.setTextIsSelectable(true);
        text.setHighlightColor((UiTheme.colors(context).INK & 0x00ffffff) | 0x1f000000);
        return text;
    }
}
