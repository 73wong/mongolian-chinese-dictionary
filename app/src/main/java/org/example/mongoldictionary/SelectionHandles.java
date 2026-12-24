package org.example.mongoldictionary;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.Rect;
import android.os.Build;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.HorizontalScrollView;
import android.widget.Magnifier;
import android.widget.PopupWindow;
import android.widget.ScrollView;

/** Teardrop selection handles and native API 28+ magnifier for vertical Canvas text. */
abstract class SelectionHandles extends ActionMode.Callback2 implements ViewTreeObserver.OnPreDrawListener {
    private final View view;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dropPath = new Path();
    private final int[] location = new int[2];
    private Handle first, last;
    final Rect visible = new Rect();
    ActionMode mode;

    SelectionHandles(View view, boolean vertical) {
        this.view = view;
        UiTheme.Palette colors = UiTheme.colors(view.getContext());
        fill.setColor(colors.INK);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(colors.SURFACE);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1.5f, view.getResources().getDisplayMetrics().density));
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
        private final int size = dp(36);
        private final int offset = dp(8);
        private final PointF anchor = new PointF(), corner = new PointF();
        private final Object magnifier;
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
            magnifier = Build.VERSION.SDK_INT >= 28 ? createMagnifier() : null;
        }

        private Object createMagnifier() {
            if (Build.VERSION.SDK_INT >= 29) {
                return new Magnifier.Builder(view)
                        .setSize(dp(96), dp(64))
                        .setCornerRadius(dp(12))
                        .setInitialZoom(1.35f)
                        .setDefaultSourceToMagnifierOffset(0, -dp(56))
                        .build();
            }
            return new Magnifier(view);
        }

        private void showMagnifier(float vx, float vy) {
            if (magnifier == null || Build.VERSION.SDK_INT < 28 || view.getWidth() <= 0 || view.getHeight() <= 0) return;
            float cx = Math.max(1f, Math.min(view.getWidth() - 1f, vx));
            float cy = Math.max(1f, Math.min(view.getHeight() - 1f, vy));
            ((Magnifier) magnifier).show(cx, cy);
        }

        private void hideMagnifier() {
            if (magnifier != null && Build.VERSION.SDK_INT >= 28) {
                ((Magnifier) magnifier).dismiss();
            }
        }

        void place() {
            position(start, anchor, corner);
            if (!dragging && (!view.hasWindowFocus() || visible.isEmpty()
                    || anchor.x < visible.left || anchor.x > visible.right
                    || anchor.y < visible.top || anchor.y > visible.bottom)) {
                popup.dismiss();
                return;
            }
            // Offset the handle window outward along its teardrop diagonal so short selected words remain tappable.
            int shift = start ? -offset : offset;
            int l = Math.round(location[0] + corner.x) + shift - size / 2;
            int t = Math.round(location[1] + corner.y) + shift - size / 2;
            if (!popup.isShowing()) popup.showAtLocation(view, Gravity.LEFT | Gravity.TOP, l, t);
            else if (l != left || t != top) popup.update(l, t, size, size);
            left = l;
            top = t;
        }

        void close() {
            dragging = false;
            removeCallbacks(this);
            hideMagnifier();
            popup.dismiss();
        }

        @Override protected void onDraw(Canvas c) {
            // Classic tilted teardrop pin: tip meets text corner, bulb extends cleanly outside column.
            float r = dp(7);
            float dist = dp(10);
            float shift = start ? offset : -offset;
            float cx = size / 2f + shift;
            c.save();
            c.translate(cx, cx);
            c.rotate(start ? 135f : -45f);
            dropPath.reset();
            dropPath.moveTo(0f, 0f);
            dropPath.lineTo(-r, dist);
            dropPath.arcTo(-r, dist - r, r, dist + r, 180f, -180f, false);
            dropPath.close();
            c.drawPath(dropPath, fill);
            c.drawPath(dropPath, stroke);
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
                    showMagnifier(anchor.x, anchor.y);
                    break;
                case MotionEvent.ACTION_MOVE:
                    removeCallbacks(this);
                    run();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    removeCallbacks(this);
                    hideMagnifier();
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
            if (move(start, x, y)) {
                update();
                position(start, anchor, corner);
            }
            showMagnifier(anchor.x, anchor.y);
            int dx = edge(x, visible.left, visible.right);
            int dy = edge(y, visible.top, visible.bottom);
            boolean scrolled = false;
            for (android.view.ViewParent parent = view.getParent(); parent instanceof View; parent = parent.getParent()) {
                View v = (View) parent;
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
