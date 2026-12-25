package org.example.mongoldictionary;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/** Ultra-minimal inline search filter drawer with draggable spring bars and API 34+ haptics. */
final class SearchFilterSheet {
    interface Changed { void accept(int scope, int mode, boolean fuzzy); }

    static void hapticSegmentTick(View view) {
        if (view == null) return;
        int code = Build.VERSION.SDK_INT >= 34
            ? HapticFeedbackConstants.SEGMENT_TICK
            : HapticFeedbackConstants.CLOCK_TICK;
        view.performHapticFeedback(code);
    }

    static void hapticToggle(View view, boolean on) {
        if (view == null) return;
        int code = Build.VERSION.SDK_INT >= 34
            ? (on ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.TOGGLE_OFF)
            : HapticFeedbackConstants.CONTEXT_CLICK;
        view.performHapticFeedback(code);
    }

    private final Activity owner;
    private final Changed changed;
    final LinearLayout root;
    private final SegmentedSliderBar scopeBar, matchBar;
    private final TextView translitSegLabel, fuzzyLabel;
    private final TogglePill fuzzyToggle;
    private final View modeSection, trSection;
    private int scope, mode;
    private boolean fuzzy;

    static SearchFilterSheet createInline(Activity a, int s, int m, boolean f, Changed listener) {
        return new SearchFilterSheet(a, s, m, f, listener);
    }

    private SearchFilterSheet(Activity a, int s, int m, boolean f, Changed listener) {
        owner = a;
        scope = s;
        mode = scope == 0 ? 3 : (m < 0 || m > 3 ? 3 : m);
        fuzzy = f;
        changed = listener;

        root = new LinearLayout(owner);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(10));
        root.setBackground(UiTheme.cardStroke(owner, UiTheme.colors(owner).SURFACE, UiTheme.colors(owner).BORDER, 0.75f, UiTheme.RADIUS_CARD));
        root.setElevation(UiTheme.dpFloat(owner, 2f));
        root.setClipToOutline(true);

        // 1. Scope sliding bar: 全部 | ᠮᠣᠩᠭᠣᠯ (vertical) | mongɣol/mongGol | монгол
        scopeBar = new SegmentedSliderBar(owner, 11, 3);
        scopeBar.addSegment(makeSegmentText(tr("全部"), tr("全部字段")), new LinearLayout.LayoutParams(0, dp(44), 1f), 0, (idx, fromDrag) -> onScopePicked(idx, fromDrag));

        LinearLayout mongolSeg = new LinearLayout(owner);
        mongolSeg.setGravity(Gravity.CENTER);
        mongolSeg.setMinimumHeight(dp(44));
        mongolSeg.setPadding(0, dp(2), 0, dp(2));
        mongolSeg.setContentDescription(tr("传统蒙古文"));
        VerticalWordView mongolGlyph = new VerticalWordView(owner, "\u182e\u1823\u1829\u182d\u1823\u182f", 19.5f, UiTheme.colors(owner).INK_SECONDARY);
        mongolSeg.addView(mongolGlyph, new LinearLayout.LayoutParams(-2, -2));
        scopeBar.addSegment(mongolSeg, new LinearLayout.LayoutParams(0, dp(44), 0.9f), 1, (idx, fromDrag) -> onScopePicked(idx, fromDrag));

        translitSegLabel = makeSegmentText(transliterationExample(), tr("转写字母"));
        scopeBar.addSegment(translitSegLabel, new LinearLayout.LayoutParams(0, dp(44), 1.15f), 2, (idx, fromDrag) -> onScopePicked(idx, fromDrag));
        scopeBar.addSegment(makeSegmentText("\u043c\u043e\u043d\u0433\u043e\u043b", tr("西里尔蒙古文")), new LinearLayout.LayoutParams(0, dp(44), 1.05f), 3, (idx, fromDrag) -> onScopePicked(idx, fromDrag));
        root.addView(scopeBar, new LinearLayout.LayoutParams(-1, -2));

        // 2. Match sliding bar (shown only for single-script searches): 包含 | 开头 | 整词 | 结尾
        LinearLayout modeWrap = new LinearLayout(owner);
        modeWrap.setOrientation(LinearLayout.VERTICAL);
        matchBar = new SegmentedSliderBar(owner, 10, 3);
        String[] modeLabels = {"包含", "开头", "整词", "结尾"};
        for (int i = 0; i < modeLabels.length; i++) {
            final int segIndex = i;
            matchBar.addSegment(makeSegmentText(tr(modeLabels[i]), null), new LinearLayout.LayoutParams(0, dp(40), 1f), segIndex, (idx, fromDrag) -> {
                int nextMode = segmentToMode(idx);
                if (nextMode != mode) {
                    if (!fromDrag) hapticSegmentTick(matchBar);
                    mode = nextMode;
                    sync(scope, mode, fuzzy, true);
                    notifyChanged();
                }
            });
        }
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(-1, -2);
        mbLp.topMargin = dp(8);
        modeWrap.addView(matchBar, mbLp);
        modeSection = modeWrap;
        root.addView(modeWrap, new LinearLayout.LayoutParams(-1, -2));

        // 3. Conditional single-line fuzzy transliteration switch (hidden for Traditional & Cyrillic)
        LinearLayout trWrap = new LinearLayout(owner);
        trWrap.setOrientation(LinearLayout.VERTICAL);
        View divider = UiTheme.hairline(owner);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, 1);
        divLp.setMargins(dp(4), dp(10), dp(4), dp(6));
        trWrap.addView(divider, divLp);

        LinearLayout fuzzyRow = new LinearLayout(owner);
        fuzzyRow.setOrientation(LinearLayout.HORIZONTAL);
        fuzzyRow.setGravity(Gravity.CENTER_VERTICAL);
        fuzzyRow.setMinimumHeight(dp(42));
        fuzzyRow.setPadding(dp(6), dp(2), dp(4), dp(2));
        fuzzyRow.setBackground(UiTheme.rippleGhost(owner, 9));
        fuzzyRow.setClickable(true);
        fuzzyRow.setFocusable(true);

        fuzzyLabel = new TextView(owner);
        fuzzyLabel.setTextSize(14);
        fuzzyLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fuzzyRow.addView(fuzzyLabel, new LinearLayout.LayoutParams(0, -2, 1));

        fuzzyToggle = new TogglePill(fuzzy, this::onFuzzyToggled);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(46), dp(28));
        tLp.leftMargin = dp(10);
        fuzzyRow.addView(fuzzyToggle, tLp);

        fuzzyRow.setOnClickListener(v -> {
            fuzzy = !fuzzy;
            hapticToggle(fuzzyToggle, fuzzy);
            fuzzyToggle.setChecked(fuzzy, true);
            notifyChanged();
        });
        trWrap.addView(fuzzyRow, new LinearLayout.LayoutParams(-1, -2));

        trSection = trWrap;
        root.addView(trWrap, new LinearLayout.LayoutParams(-1, -2));

        sync(scope, mode, fuzzy, false);
    }

    private int dp(int value) { return UiTheme.dp(owner, value); }
    private String tr(String value) { return UiText.get(owner, value); }
    private boolean isAsciiStyle() { return TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(owner)); }
    private String transliterationExample() { return isAsciiStyle() ? "mongGol" : "mong\u0263ol"; }

    private void notifyChanged() {
        changed.accept(scope, scope == 0 ? 3 : mode, fuzzy);
    }

    private void onFuzzyToggled(boolean next, boolean alreadyHaptic) {
        if (!alreadyHaptic) hapticToggle(fuzzyToggle, next);
        fuzzy = next;
        fuzzyToggle.setChecked(fuzzy, true);
        notifyChanged();
    }

    private void onScopePicked(int idx, boolean fromDrag) {
        int next = segmentToScope(idx);
        if (next != scope) {
            if (!fromDrag) hapticSegmentTick(scopeBar);
            scope = next;
            if (scope == 0) mode = 3;
            sync(scope, mode, fuzzy, true);
            notifyChanged();
        }
    }

    void sync(int s, int m, boolean f, boolean animate) {
        scope = s;
        mode = scope == 0 ? 3 : (m < 0 || m > 3 ? 3 : m);
        fuzzy = f;

        translitSegLabel.setText(transliterationExample());
        fuzzyLabel.setText(tr("转写模糊"));
        fuzzyLabel.setTextColor(UiTheme.colors(owner).INK);
        fuzzyToggle.setChecked(fuzzy, animate);

        scopeBar.setSelectedIndex(scopeToSegment(scope), animate);
        matchBar.setSelectedIndex(modeToSegment(mode), animate);

        int targetModeVis = scope != 0 ? View.VISIBLE : View.GONE;
        int targetTrVis = (scope == 0 || scope == 2) ? View.VISIBLE : View.GONE;
        boolean visChanged = modeSection.getVisibility() != targetModeVis || trSection.getVisibility() != targetTrVis;
        if (visChanged) {
            if (animate && root.isAttachedToWindow()) {
                ViewParent holderParent = root.getParent() != null ? root.getParent().getParent() : null;
                ViewGroup animRoot = holderParent instanceof ViewGroup ? (ViewGroup) holderParent : root;
                TransitionSet tr = new TransitionSet().setOrdering(TransitionSet.ORDERING_TOGETHER);
                tr.addTransition(new Fade(Fade.OUT).setDuration(100));
                tr.addTransition(new ChangeBounds().setDuration(165));
                tr.addTransition(new Fade(Fade.IN).setDuration(130));
                tr.setInterpolator(new DecelerateInterpolator(2.0f));
                tr.excludeTarget(scopeBar, true);
                tr.excludeChildren(scopeBar, true);
                if (targetModeVis == View.VISIBLE && modeSection.getVisibility() == View.VISIBLE) {
                    tr.excludeTarget(matchBar, true);
                    tr.excludeChildren(matchBar, true);
                }
                for (int i = 0; i < animRoot.getChildCount(); i++) {
                    View child = animRoot.getChildAt(i);
                    if (child instanceof ListView || child instanceof EditText) {
                        tr.excludeChildren(child, true);
                    }
                }
                TransitionManager.beginDelayedTransition(animRoot, tr);
            }
            modeSection.setVisibility(targetModeVis);
            trSection.setVisibility(targetTrVis);
        }
    }

    private TextView makeSegmentText(String text, String a11y) {
        TextView seg = new TextView(owner);
        seg.setText(text);
        seg.setTextSize(13);
        seg.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        seg.setSingleLine(true);
        seg.setGravity(Gravity.CENTER);
        seg.setMinHeight(dp(40));
        seg.setPadding(dp(6), 0, dp(6), 0);
        if (a11y != null) seg.setContentDescription(a11y);
        return seg;
    }

    private static int scopeToSegment(int s) { return s == 1 ? 1 : s == 2 ? 2 : s == 3 ? 3 : 0; }
    private static int segmentToScope(int idx) { return idx == 1 ? 1 : idx == 2 ? 2 : idx == 3 ? 3 : 0; }
    private static int modeToSegment(int m) { return m == 0 ? 1 : m == 1 ? 2 : m == 2 ? 3 : 0; }
    private static int segmentToMode(int idx) { return idx == 1 ? 0 : idx == 2 ? 1 : idx == 3 ? 2 : 3; }

    /** Single-column vertical Traditional Mongolian word drawn rotated 90 degrees clockwise. */
    static final class VerticalWordView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String word;
        private final Rect bounds = new Rect();
        private final float glyphWidth, glyphHeight;

        VerticalWordView(Context context, String word, float sizeSp, int color) {
            super(context);
            this.word = word;
            float density = getResources().getDisplayMetrics().density;
            float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
            paint.setTypeface(DictionaryFont.get(context));
            paint.setFakeBoldText(true);
            paint.setTextSize(sizeSp * scaledDensity);
            paint.setColor(color);
            paint.getTextBounds(word, 0, word.length(), bounds);
            glyphWidth = Math.max(1f, bounds.height()) + 4 * density;
            glyphHeight = Math.max(paint.measureText(word), bounds.width()) + 2 * density;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setInkColor(int color) {
            if (paint.getColor() != color) {
                paint.setColor(color);
                invalidate();
            }
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int desiredW = Math.round(glyphWidth) + getPaddingLeft() + getPaddingRight();
            int desiredH = Math.round(glyphHeight) + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float availW = getWidth() - getPaddingLeft() - getPaddingRight();
            float availH = getHeight() - getPaddingTop() - getPaddingBottom();
            float drawX = getPaddingLeft() + availW * 0.5f + (bounds.bottom + bounds.top) * 0.5f;
            float drawY = getPaddingTop() + (availH - paint.measureText(word)) * 0.5f;
            canvas.save();
            canvas.translate(drawX, drawY);
            canvas.rotate(90);
            canvas.drawText(word, 0, 0, paint);
            canvas.restore();
        }
    }

    /** Draggable Swiss monochrome segmented control with zero-relayout spring Canvas pill & haptics. */
    static final class SegmentedSliderBar extends FrameLayout {
        interface OnPick { void onPick(int index, boolean fromDrag); }

        private static final float SPRING_NORM = 1f / (float) (1.0 - (1.0 + 7.5) * Math.exp(-7.5));
        private static float springCurve(float t) {
            if (t <= 0f) return 0f;
            if (t >= 1f) return 1f;
            return Math.min(1f, (float) ((1.0 - (1.0 + 7.5 * t) * Math.exp(-7.5 * t)) * SPRING_NORM));
        }

        private final LinearLayout row;
        private final List<View> items = new ArrayList<>();
        private final List<OnPick> listeners = new ArrayList<>();
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF thumbRect = new RectF();
        private final float thumbRadiusPx, minFlickVelocityPx, shadowDyPx, dividerW, dividerInsetY;
        private final int touchSlop;

        private int selected = 0;
        private int highlighted = -1;
        private float thumbLeft = -1f, thumbWidth = 0f, thumbScale = 1f;
        private ValueAnimator slideAnim, pressAnim;
        private boolean needsSnap = true;

        private boolean dragging = false;
        private float downX, downY, downRowX, startThumbCenter;
        private boolean grabbedActiveThumb = false;
        private int hoverIndex = 0, lastDragHapticIndex = -1;
        private VelocityTracker velocityTracker;

        SegmentedSliderBar(Context context, int radiusDp, int padDp) {
            super(context);
            float density = getResources().getDisplayMetrics().density;
            boolean dark = (context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            thumbRadiusPx = Math.max(6f, radiusDp - 2f) * density;
            minFlickVelocityPx = 420f * density;
            shadowDyPx = 1.25f * density;
            dividerW = Math.max(1f, density);
            dividerInsetY = 9f * density;
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            int padPx = UiTheme.dp(context, padDp);
            setPadding(padPx, padPx, padPx, padPx);
            setBackground(UiTheme.rounded(context, UiTheme.colors(context).SURFACE_SUBTLE, radiusDp));
            thumbPaint.setColor(dark ? 0xFF636366 : UiTheme.colors(context).SURFACE);
            shadowPaint.setColor(dark ? 0x33000000 : 0x1A000000);
            dividerPaint.setColor(dark ? 0x2EFFFFFF : 0x1E000000);

            row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            addView(row, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }

        void addSegment(View view, LinearLayout.LayoutParams lp, final int index, final OnPick listener) {
            view.setBackground(null);
            view.setClickable(true);
            view.setFocusable(true);
            view.setOnClickListener(v -> listener.onPick(index, false));
            while (listeners.size() <= index) listeners.add(null);
            listeners.set(index, listener);
            items.add(view);
            row.addView(view, lp);
        }

        void setSelectedIndex(int index, boolean animate) {
            if (index < 0 || index >= items.size()) return;
            boolean changed = index != selected;
            selected = index;
            updateLabelColors(selected);
            if (row.getWidth() > 0) {
                moveThumbTo(index, animate && changed && thumbLeft >= 0f);
            } else {
                needsSnap = true;
            }
        }

        private void updateLabelColors(int activeIndex) {
            if (highlighted == activeIndex) return;
            highlighted = activeIndex;
            int activeFg = UiTheme.colors(getContext()).INK;
            int idleFg = UiTheme.colors(getContext()).INK_SECONDARY;
            for (int i = 0; i < items.size(); i++) {
                View v = items.get(i);
                int fg = (i == activeIndex) ? activeFg : idleFg;
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(fg);
                } else if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int c = 0; c < g.getChildCount(); c++) {
                        View child = g.getChildAt(c);
                        if (child instanceof VerticalWordView) ((VerticalWordView) child).setInkColor(fg);
                        else if (child instanceof TextView) ((TextView) child).setTextColor(fg);
                    }
                }
            }
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if ((needsSnap || changed) && !dragging) {
                needsSnap = false;
                if (slideAnim == null || !slideAnim.isRunning()) {
                    moveThumbTo(selected, false);
                }
            }
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            float rowLeft = row.getLeft();
            float rowTop = row.getTop();
            float rowH = row.getHeight();
            float tl = rowLeft + thumbLeft;
            float tr = tl + thumbWidth;
            if (items.size() > 1 && rowH > dividerInsetY * 2) {
                for (int i = 0; i < items.size() - 1; i++) {
                    float x = rowLeft + items.get(i).getRight();
                    if (thumbLeft >= 0f && x >= tl - 6f && x <= tr + 6f) continue;
                    canvas.drawRoundRect(x - dividerW * 0.5f, rowTop + dividerInsetY, x + dividerW * 0.5f, rowTop + rowH - dividerInsetY, dividerW, dividerW, dividerPaint);
                }
            }
            if (thumbLeft >= 0f && thumbWidth > 0f && rowH > 0) {
                float top = rowTop;
                float bottom = rowTop + rowH;
                if (thumbScale < 0.999f) {
                    float insetX = (tr - tl) * (1f - thumbScale) * 0.5f;
                    float insetY = (bottom - top) * (1f - thumbScale) * 0.5f;
                    thumbRect.set(tl + insetX, top + insetY, tr - insetX, bottom - insetY);
                } else {
                    thumbRect.set(tl, top, tr, bottom);
                }
                float r = thumbRadiusPx * thumbScale;
                thumbRect.offset(0f, shadowDyPx);
                canvas.drawRoundRect(thumbRect, r, r, shadowPaint);
                thumbRect.offset(0f, -shadowDyPx);
                canvas.drawRoundRect(thumbRect, r, r, thumbPaint);
            }
            super.dispatchDraw(canvas);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recordTouchDown(ev);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    trackVelocity(ev);
                    return beginDragIfNeeded(ev);
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    animateThumbScale(1f);
                    recycleVelocity();
                    dragging = false;
                    return false;
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    recordTouchDown(ev);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    trackVelocity(ev);
                    if (!dragging && !beginDragIfNeeded(ev)) return true;
                    scrubToCenter(mapRowXToCenter(ev.getX() - row.getLeft()));
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        finishDrag(true);
                    } else {
                        animateThumbScale(1f);
                        recycleVelocity();
                        int tapped = indexForRowX(ev.getX() - row.getLeft());
                        if (tapped >= 0 && tapped < items.size()) items.get(tapped).performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) finishDrag(false);
                    else { animateThumbScale(1f); recycleVelocity(); }
                    return true;
            }
            return super.onTouchEvent(ev);
        }

        private void trackVelocity(MotionEvent ev) {
            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
            velocityTracker.addMovement(ev);
        }

        private void recycleVelocity() {
            if (velocityTracker != null) { velocityTracker.recycle(); velocityTracker = null; }
        }

        private void animateThumbScale(float target) {
            if (pressAnim != null) pressAnim.cancel();
            if (Math.abs(thumbScale - target) < 0.002f) { thumbScale = target; return; }
            pressAnim = ValueAnimator.ofFloat(thumbScale, target);
            pressAnim.setDuration(110);
            pressAnim.setInterpolator(new DecelerateInterpolator(1.6f));
            pressAnim.addUpdateListener(a -> {
                thumbScale = (Float) a.getAnimatedValue();
                postInvalidateOnAnimation();
            });
            pressAnim.start();
        }

        private void recordTouchDown(MotionEvent ev) {
            downX = ev.getX();
            downY = ev.getY();
            downRowX = downX - row.getLeft();
            dragging = false;
            hoverIndex = selected;
            lastDragHapticIndex = selected;
            grabbedActiveThumb = thumbLeft >= 0f && downRowX >= thumbLeft && downRowX <= thumbLeft + thumbWidth;
            startThumbCenter = thumbLeft >= 0f ? (thumbLeft + thumbWidth * 0.5f) : downRowX;
            recycleVelocity();
            trackVelocity(ev);
            if (grabbedActiveThumb) animateThumbScale(0.965f);
        }

        private boolean beginDragIfNeeded(MotionEvent ev) {
            if (dragging || items.size() < 2) return dragging;
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            if (Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy)) {
                dragging = true;
                if (slideAnim != null) slideAnim.cancel();
                animateThumbScale(0.96f);
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
                scrubToCenter(mapRowXToCenter(ev.getX() - row.getLeft()));
                return true;
            }
            return false;
        }

        private void finishDrag(boolean commit) {
            dragging = false;
            animateThumbScale(1f);
            ViewParent p = getParent();
            if (p != null) p.requestDisallowInterceptTouchEvent(false);

            int target = hoverIndex;
            if (commit && velocityTracker != null && target == selected) {
                velocityTracker.computeCurrentVelocity(1000);
                float vx = velocityTracker.getXVelocity();
                if (vx > minFlickVelocityPx && selected + 1 < items.size()) target = selected + 1;
                else if (vx < -minFlickVelocityPx && selected - 1 >= 0) target = selected - 1;
            }
            recycleVelocity();

            OnPick listener = target >= 0 && target < listeners.size() ? listeners.get(target) : null;
            if (commit && target != selected && listener != null) {
                if (target != lastDragHapticIndex) hapticSegmentTick(this);
                listener.onPick(target, true);
            } else {
                updateLabelColors(selected);
                moveThumbTo(selected, true);
            }
        }

        private float segmentCenter(int index) {
            View v = items.get(index);
            return v.getLeft() + v.getWidth() * 0.5f;
        }

        private float mapRowXToCenter(float rowX) {
            if (items.size() < 2) return rowX;
            float firstCenter = segmentCenter(0);
            float lastCenter = segmentCenter(items.size() - 1);
            if (!grabbedActiveThumb) return rowX;
            if (rowX <= downRowX && downRowX > firstCenter * 0.5f && startThumbCenter > firstCenter) {
                float minFinger = Math.min(firstCenter, downRowX - 1f);
                float t = (rowX - downRowX) / (minFinger - downRowX);
                return startThumbCenter + (firstCenter - startThumbCenter) * Math.min(1f, Math.max(0f, t));
            }
            float maxEdge = Math.max(lastCenter, row.getWidth() - (items.get(items.size() - 1).getWidth() * 0.25f));
            if (rowX > downRowX && maxEdge > downRowX && startThumbCenter < lastCenter) {
                float t = (rowX - downRowX) / (maxEdge - downRowX);
                return startThumbCenter + (lastCenter - startThumbCenter) * Math.min(1f, Math.max(0f, t));
            }
            return startThumbCenter + (rowX - downRowX);
        }

        private int indexForRowX(float rowX) {
            if (items.isEmpty()) return 0;
            for (int i = 0; i < items.size(); i++) {
                View v = items.get(i);
                if (rowX >= v.getLeft() && rowX <= v.getRight()) return i;
            }
            return rowX < items.get(0).getLeft() ? 0 : items.size() - 1;
        }

        private void scrubToCenter(float centerX) {
            if (items.isEmpty()) return;
            int n = items.size();
            float firstCenter = segmentCenter(0);
            float lastCenter = segmentCenter(n - 1);
            float clamped = Math.max(firstCenter, Math.min(lastCenter, centerX));
            if (n == 1 || clamped <= firstCenter) {
                thumbLeft = items.get(0).getLeft();
                thumbWidth = items.get(0).getWidth();
            } else if (clamped >= lastCenter) {
                thumbLeft = items.get(n - 1).getLeft();
                thumbWidth = items.get(n - 1).getWidth();
            } else {
                for (int i = 0; i < n - 1; i++) {
                    float c0 = segmentCenter(i);
                    float c1 = segmentCenter(i + 1);
                    if (clamped <= c1) {
                        float t = (c1 > c0) ? (clamped - c0) / (c1 - c0) : 0f;
                        View a = items.get(i), b = items.get(i + 1);
                        thumbLeft = a.getLeft() + (b.getLeft() - a.getLeft()) * t;
                        thumbWidth = a.getWidth() + (b.getWidth() - a.getWidth()) * t;
                        break;
                    }
                }
            }
            int nextHover = indexForRowX(clamped);
            if (nextHover != hoverIndex) {
                hoverIndex = nextHover;
                updateLabelColors(hoverIndex);
                lastDragHapticIndex = hoverIndex;
                hapticSegmentTick(this);
            }
            invalidate();
        }

        private void applyThumbFrame(float targetLeft, float targetWidth) {
            thumbLeft = targetLeft;
            thumbWidth = targetWidth;
            postInvalidateOnAnimation();
        }

        private void moveThumbTo(int index, boolean animate) {
            if (index < 0 || index >= items.size()) return;
            View target = items.get(index);
            float destLeft = target.getLeft();
            float destWidth = target.getWidth();
            if (destWidth <= 0f) return;

            if (slideAnim != null) slideAnim.cancel();
            if (!animate || thumbLeft < 0f || thumbWidth <= 0f) {
                applyThumbFrame(destLeft, destWidth);
                return;
            }
            final float startLeft = thumbLeft;
            final float startWidth = thumbWidth;
            slideAnim = ValueAnimator.ofFloat(0f, 1f);
            slideAnim.setDuration(210);
            slideAnim.setInterpolator(SegmentedSliderBar::springCurve);
            slideAnim.addUpdateListener(anim -> {
                float f = (Float) anim.getAnimatedValue();
                applyThumbFrame(startLeft + (destLeft - startLeft) * f, startWidth + (destWidth - startWidth) * f);
            });
            slideAnim.start();
        }
    }

    /** Draggable Swiss monochrome pill toggle with midpoint threshold haptics & spring settle. */
    private final class TogglePill extends View {
        interface OnToggle { void onToggle(boolean checked, boolean alreadyHaptic); }

        private final OnToggle onToggle;
        private final int touchSlop;
        private boolean checked;
        private float progress;
        private ValueAnimator anim;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ArgbEvaluator colorEval = new ArgbEvaluator();
        private boolean dragging, scrubHalfState, dragHapticFired;
        private float downX, startProgress;

        TogglePill(boolean initial, OnToggle listener) {
            super(owner);
            onToggle = listener;
            touchSlop = ViewConfiguration.get(owner).getScaledTouchSlop();
            checked = initial;
            progress = initial ? 1f : 0f;
        }

        void setChecked(boolean value, boolean animate) {
            if (checked == value && !animate) return;
            checked = value;
            if (anim != null) anim.cancel();
            float target = value ? 1f : 0f;
            if (!animate) {
                progress = target;
                invalidate();
                return;
            }
            float start = progress;
            anim = ValueAnimator.ofFloat(start, target);
            anim.setDuration(180);
            anim.setInterpolator(SegmentedSliderBar::springCurve);
            anim.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            float travel = Math.max(1f, getWidth() - getHeight());
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    startProgress = progress;
                    scrubHalfState = progress >= 0.5f;
                    dragHapticFired = false;
                    dragging = false;
                    if (anim != null) anim.cancel();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getX() - downX;
                    if (!dragging && Math.abs(dx) > touchSlop) {
                        dragging = true;
                        ViewParent p = getParent();
                        if (p != null) p.requestDisallowInterceptTouchEvent(true);
                    }
                    if (dragging) {
                        progress = Math.max(0f, Math.min(1f, startProgress + dx / travel));
                        boolean half = progress >= 0.5f;
                        if (half != scrubHalfState) {
                            scrubHalfState = half;
                            dragHapticFired = true;
                            hapticToggle(this, half);
                        }
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    ViewParent upP = getParent();
                    if (upP != null) upP.requestDisallowInterceptTouchEvent(false);
                    if (dragging) {
                        dragging = false;
                        boolean next = progress >= 0.5f;
                        if (next != checked) onToggle.onToggle(next, dragHapticFired);
                        else setChecked(checked, true);
                    } else {
                        onToggle.onToggle(!checked, false);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    ViewParent cP = getParent();
                    if (cP != null) cP.requestDisallowInterceptTouchEvent(false);
                    setChecked(checked, true);
                    return true;
            }
            return super.onTouchEvent(ev);
        }

        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Switch"; }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(46), dp(28));
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            float d = getResources().getDisplayMetrics().density;
            int trackOff = UiTheme.colors(owner).BORDER;
            int trackOn = UiTheme.colors(owner).SURFACE_ACTIVE;
            paint.setColor((Integer) colorEval.evaluate(progress, trackOff, trackOn));
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            float pad = 2.5f * d;
            float thumbR = r - pad;
            float cx = r + (w - 2 * r) * progress;
            paint.setColor(0x1E000000);
            canvas.drawCircle(cx, r + d, thumbR, paint);
            paint.setColor(UiTheme.colors(owner).SURFACE);
            canvas.drawCircle(cx, r, thumbR, paint);
        }
    }
}
