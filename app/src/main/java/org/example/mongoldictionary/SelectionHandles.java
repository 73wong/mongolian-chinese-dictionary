package org.example.mongoldictionary;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.Rect;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.HorizontalScrollView;
import android.widget.PopupWindow;
import android.widget.ScrollView;

/** Shared draggable corners. The anchor tracks the text, the corner sits outside the highlight. */
abstract class SelectionHandles extends ActionMode.Callback2 implements ViewTreeObserver.OnPreDrawListener {
    private final View view;
    private final boolean vertical;
    private final Paint ink = new Paint();
    private final int[] location = new int[2];
    private Handle first, last;
    final Rect visible = new Rect();
    ActionMode mode;

    SelectionHandles(View view, boolean vertical) {
        this.view = view;
        this.vertical = vertical;
        ink.setColor(UiTheme.colors(view.getContext()).INK);
    }

    abstract void position(boolean start, PointF anchor, PointF corner);
    abstract boolean move(boolean start, float x, float y);

    final int dp(int value) { return UiTheme.dp(view.getContext(), value); }
    final boolean active() { return mode != null; }

    final boolean open(ActionMode m) {
        if (m == null) return false;
        if (first == null) {
            first = new Handle(true);
            last = new Handle(false);
        }
        mode = m;
        view.getViewTreeObserver().addOnPreDrawListener(this);
        view.invalidate();
        return true;
    }

    void update() { mode.invalidateContentRect(); }

    @Override public void onDestroyActionMode(ActionMode m) {
        mode = null;
        view.getViewTreeObserver().removeOnPreDrawListener(this);
        first.close();
        last.close();
    }

    @Override public boolean onPreDraw() {
        if (!active()) return true;
        view.getLocationInWindow(location);
        if (!view.getLocalVisibleRect(visible)) visible.setEmpty();
        first.place();
        last.place();
        return true;
    }

    private final class Handle extends View implements Runnable {
        private final boolean start;
        private final PopupWindow popup;
        // The touch target stays large even when the visible strokes are thin.
        private final int size = dp(44);
        private final PointF anchor = new PointF(), corner = new PointF();
        private boolean dragging;
        private float fingerX, fingerY, anchorDx, anchorDy;
        private int left, top;

        Handle(boolean start) {
            super(view.getContext());
            this.start = start;
            popup = new PopupWindow(this, size, size, false);
            popup.setClippingEnabled(false);
            popup.setAnimationStyle(0);
            popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void place() {
            position(start, anchor, corner);
            // The caret after the last glyph can lie exactly on a layout edge.
            if (!dragging && (!view.hasWindowFocus() || visible.isEmpty()
                    || anchor.x < visible.left || anchor.x > visible.right
                    || anchor.y < visible.top || anchor.y > visible.bottom)) {
                popup.dismiss();
                return;
            }
            int l = Math.round(location[0] + corner.x) - size/2;
            int t = Math.round(location[1] + corner.y) - size/2;
            if (!popup.isShowing()) popup.showAtLocation(view, Gravity.LEFT | Gravity.TOP, l, t);
            else if (l != left || t != top) popup.update(l, t, size, size);
            left = l;
            top = t;
        }

        void close() {
            dragging = false;
            removeCallbacks(this);
            popup.dismiss();
        }

        @Override protected void onDraw(Canvas c) {
            int sign = start ? 1 : -1;
            int origin = size/2 - sign * dp(2);
            int stroke = Math.max(1, Math.round(1.5f * getResources().getDisplayMetrics().density));
            c.save();
            c.translate(origin, origin);
            c.scale(sign, sign);
            c.drawRect(0, 0, dp(vertical ? 12 : 5), stroke, ink);
            c.drawRect(0, stroke, stroke, dp(vertical ? 5 : 12), ink);
            c.restore();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!active()) return false;
            fingerX = e.getRawX();
            fingerY = e.getRawY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.getLocationOnScreen(location);
                    anchorDx = anchor.x + location[0] - fingerX;
                    anchorDy = anchor.y + location[1] - fingerY;
                    dragging = true;
                    mode.hide(-1);
                    break;
                case MotionEvent.ACTION_MOVE:
                    removeCallbacks(this);
                    run();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    removeCallbacks(this);
                    mode.hide(0);
                    update();
                    break;
            }
            return true;
        }

        private int edge(float pos, int min, int max) {
            return pos <= min + dp(10) ? -dp(6) : pos >= max - dp(10) ? dp(6) : 0;
        }

        @Override public void run() {
            if (!dragging || !active() || !view.getLocalVisibleRect(visible)) return;
            view.getLocationOnScreen(location);
            float x = fingerX + anchorDx - location[0], y = fingerY + anchorDy - location[1];
            if (move(start, x, y)) update();
            int dx = edge(x, visible.left, visible.right);
            int dy = edge(y, visible.top, visible.bottom);
            boolean scrolled = false;
            for (android.view.ViewParent parent = view.getParent(); parent instanceof View; parent = parent.getParent()) {
                View v = (View)parent;
                if (dx != 0 && v instanceof HorizontalScrollView && v.canScrollHorizontally(dx)) {
                    v.scrollBy(dx, 0);
                    scrolled = true;
                }
                if (dy != 0 && v instanceof ScrollView && v.canScrollVertically(dy)
                        && (dy < 0 ? visible.top > 0 : visible.bottom < view.getHeight())) {
                    v.scrollBy(0, dy);
                    scrolled = true;
                }
            }
            if (scrolled) postOnAnimation(this);
        }
    }
}
