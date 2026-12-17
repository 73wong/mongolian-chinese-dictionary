package org.example.mongoldictionary;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Android's floating selection menu with vertical caret geometry for a Canvas view. */
final class VerticalSelection extends SelectionHandles {
    private final VerticalTextView view;
    private final VerticalTextRange range;
    private final Paint highlight = new Paint();
    private final Rect bounds = new Rect();
    private float touchX, touchY;
    private boolean possibleTap;

    VerticalSelection(VerticalTextView view) {
        super(view, true);
        this.view = view;
        range = new VerticalTextRange(view);
        highlight.setColor(UiTheme.colors(view.getContext()).INK);
        highlight.setAlpha(31);
    }

    void finish() { if (active()) mode.finish(); }
    void draw(Canvas canvas) {
        range.bounds(bounds, canvas, highlight);
    }

    static VerticalSelection current(Activity host) {
        return (VerticalSelection)host.getWindow().getDecorView().getTag(R.id.vertical_selection);
    }

    static boolean dismiss(Activity host) {
        VerticalSelection s = current(host);
        if (s == null) return false;
        s.finish();
        return true;
    }

    static void observeTouch(Activity host, MotionEvent e) {
        VerticalSelection s = current(host);
        if (s == null) return;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                s.touchX = e.getX();
                s.touchY = e.getY();
                s.possibleTap = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX()-s.touchX, e.getY()-s.touchY)
                        > ViewConfiguration.get(host).getScaledTouchSlop()) s.possibleTap = false;
                break;
            case MotionEvent.ACTION_UP:
                if (s.possibleTap) s.finish();
                s.possibleTap = false;
                break;
            default: s.possibleTap = false;
        }
    }

    boolean selectWord(float x, float y) {
        return range.word(x, y) && show();
    }

    private boolean show() {
        possibleTap = false;
        if (!active()) {
            View root = view.getRootView();
            VerticalSelection old = (VerticalSelection)root.getTag(R.id.vertical_selection);
            if (old != null) old.finish();
            if (!open(view.startActionMode(this, ActionMode.TYPE_FLOATING))) return false;
            root.setTag(R.id.vertical_selection, this);
        }
        update();
        return true;
    }

    @Override void update() {
        super.update();
        view.invalidate();
        view.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED);
    }

    void copy() {
        TextCopy.copy(view.getContext(), range.selected());
        finish();
    }

    void describe(AccessibilityNodeInfo info) {
        info.setTextSelection(range.start().start, range.end().end);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_COPY);
    }

    boolean accessibleRange(Bundle args) {
        if (args == null) { finish(); return true; }
        int a = args.getInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, -1);
        int b = args.getInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, -1);
        if (a == b) { finish(); return true; }
        return range.select(a, b) && show();
    }

    @Override public boolean onCreateActionMode(ActionMode m, Menu menu) {
        menu.add(Menu.NONE, android.R.id.copy, 0, android.R.string.copy)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(Menu.NONE, android.R.id.selectAll, 1, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
    }

    @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) { return false; }

    @Override public boolean onActionItemClicked(ActionMode m, MenuItem item) {
        if (item.getItemId() == android.R.id.copy) copy();
        else if (item.getItemId() == android.R.id.selectAll) {
            range.select(0, view.source.length());
            update();
        } else return false;
        return true;
    }

    @Override public void onGetContentRect(ActionMode m, View origin, Rect out) {
        range.bounds(out, null, null);
        out.inset(0, -dp(17));
        if (view.getLocalVisibleRect(visible) && out.intersect(visible)) return;
        out.setEmpty();
    }

    @Override public void onDestroyActionMode(ActionMode m) {
        super.onDestroyActionMode(m);
        View root = view.getRootView();
        if (root.getTag(R.id.vertical_selection) == this) root.setTag(R.id.vertical_selection, null);
        possibleTap = false;
        view.invalidate();
    }

    @Override void position(boolean start, PointF anchor, PointF corner) {
        VerticalTextRange.Unit unit = start ? range.start() : range.end();
        anchor.set(view.offsetX() + unit.center(), view.offsetY() + (start ? unit.top : unit.bottom));
        float half = unit.piece.breadth / 2f;
        corner.set(anchor.x + (start ? -half : half + view.spineShift(unit.piece)), anchor.y);
    }

    @Override boolean move(boolean start, float x, float y) {
        return range.move(start, x, y);
    }
}
