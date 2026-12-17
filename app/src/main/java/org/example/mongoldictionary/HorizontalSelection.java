package org.example.mongoldictionary;

import android.content.Context;
import android.graphics.PointF;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.view.ActionMode;
import android.view.ContextThemeWrapper;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;

/** Keep TextView's word selection, highlight and menu, replacing only its handles. */
final class HorizontalSelection extends SelectionHandles {
    private final TextView text;

    static TextView create(Context context) {
        TextView text = new TextView(new ContextThemeWrapper(context, R.style.CornerSelection));
        text.setTextIsSelectable(true);
        text.setHighlightColor((UiTheme.colors(context).INK & 0x00ffffff) | 0x1f000000);
        text.setCustomSelectionActionModeCallback(new HorizontalSelection(text));
        return text;
    }

    private HorizontalSelection(TextView text) {
        super(text, false);
        this.text = text;
    }

    @Override public boolean onCreateActionMode(ActionMode m, Menu menu) { return open(m); }
    @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) { return false; }
    @Override public boolean onActionItemClicked(ActionMode m, MenuItem item) { return false; }

    @Override public boolean onPreDraw() {
        if (text.getLayout() == null || !text.hasSelection()) return true;
        return super.onPreDraw();
    }

    @Override void position(boolean start, PointF anchor, PointF corner) {
        Layout layout = text.getLayout();
        int offset = start ? text.getSelectionStart() : text.getSelectionEnd();
        int line = layout.getLineForOffset(start ? offset : Math.max(0, offset - 1));
        float x = !start && layout.getLineForOffset(offset) != line
                ? layout.getLineRight(line) : layout.getPrimaryHorizontal(offset);
        x += text.getTotalPaddingLeft() - text.getScrollX();
        int y = text.getTotalPaddingTop() - text.getScrollY();
        int top = y + layout.getLineTop(line), bottom = y + layout.getLineBottom(line);
        anchor.set(x, (top + bottom) / 2f);
        corner.set(x, start ? top : bottom);
    }

    @Override boolean move(boolean start, float x, float y) {
        int from = text.getSelectionStart(), to = text.getSelectionEnd();
        int offset = text.getOffsetForPosition(x, y);
        if (start) offset = Math.min(offset, text.getLayout().getOffsetToLeftOf(to));
        else offset = Math.max(offset, text.getLayout().getOffsetToRightOf(from));
        if (offset == (start ? from : to)) return false;
        Selection.setSelection((Spannable)text.getText(), start ? offset : from, start ? to : offset);
        return true;
    }
}
