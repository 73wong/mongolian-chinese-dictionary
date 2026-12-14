package org.example.mongoldictionary;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** Swiss monochrome bottom sheet for search scope, match mode, and transliteration options. */
final class SearchFilterSheet {
    interface Changed { void accept(int scope, int mode, boolean fuzzy, boolean ignoreCase); }

    private final Activity owner;
    private final Changed changed;
    private final Dialog dialog;
    private final LinearLayout content;
    private int scope, mode;
    private boolean fuzzy, ignoreCase;

    static Dialog show(Activity a, int s, int m, boolean f, boolean c, Changed listener) {
        SearchFilterSheet sheet = new SearchFilterSheet(a, s, m, f, c, listener);
        sheet.open();
        return sheet.dialog;
    }

    private SearchFilterSheet(Activity a, int s, int m, boolean f, boolean c, Changed listener) {
        owner = a;
        scope = s;
        mode = s == 0 ? 3 : m;
        fuzzy = f;
        ignoreCase = c;
        changed = listener;

        dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout shell = new LinearLayout(a);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(topSheetBackground());

        // Drag handle pill
        View handle = new View(a);
        handle.setBackground(UiTheme.rounded(a, 0xFFD0D0D0, 3));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.topMargin = dp(10);
        hLp.bottomMargin = dp(4);
        shell.addView(handle, hLp);

        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(false);
        content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(22));
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        dialog.setContentView(shell);
        render();
    }

    private int dp(int value) { return UiTheme.dp(owner, value); }
    private String tr(String value) { return UiText.get(owner, value); }

    private GradientDrawable topSheetBackground() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(UiTheme.BG);
        float r = dp(UiTheme.RADIUS_SHEET);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return d;
    }

    private void open() {
        dialog.show();
        Window w = dialog.getWindow();
        if (w == null) return;
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams p = w.getAttributes();
        p.gravity = Gravity.BOTTOM;
        int screenWidthDp = owner.getResources().getConfiguration().screenWidthDp;
        p.width = screenWidthDp >= 720 ? dp(680) : WindowManager.LayoutParams.MATCH_PARENT;
        p.height = WindowManager.LayoutParams.WRAP_CONTENT;
        p.dimAmount = 0.36f;
        w.setAttributes(p);
        w.getDecorView().setPadding(0, 0, 0, 0);
    }

    private void notifyChanged() {
        if (scope == 0) mode = 3;
        changed.accept(scope, mode, fuzzy, ignoreCase);
    }

    private TextView sectionHeading(String title) {
        TextView t = new TextView(owner);
        t.setText(tr(title));
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(UiTheme.INK_MUTED);
        t.setPadding(dp(2), dp(18), dp(2), dp(10));
        content.addView(t);
        return t;
    }

    private TextView scopeChip(String label, boolean selected, Runnable onTap) {
        TextView chip = new TextView(owner);
        chip.setText(tr(label));
        chip.setTextSize(14);
        chip.setTypeface(Typeface.create(selected ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        chip.setTextColor(selected ? UiTheme.SURFACE : UiTheme.INK);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(44));
        chip.setPadding(dp(12), dp(10), dp(12), dp(10));
        chip.setBackground(UiTheme.ripplePill(
            owner,
            selected ? UiTheme.SURFACE_ACTIVE : UiTheme.SURFACE,
            selected ? 0 : UiTheme.BORDER,
            UiTheme.RADIUS_CARD,
            selected
        ));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> onTap.run());
        return chip;
    }

    private void addScopeGrid() {
        // Row 1: Full-width All Fields option; Rows 2-3: Symmetric 2x2 grid (zero awkward orphan slot)
        TextView allChip = scopeChip("全部字段", scope == 0, () -> {
            scope = 0;
            notifyChanged();
            render();
        });
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(-1, -2);
        allLp.bottomMargin = dp(8);
        content.addView(allChip, allLp);

        String[][] rows = {
            {"传统蒙古文", "转写字母"},
            {"西里尔蒙古文", "中文释义"}
        };
        int[][] vals = {
            {1, 2},
            {3, 4}
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(owner);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
            if (r < rows.length - 1) rLp.bottomMargin = dp(8);
            content.addView(row, rLp);
            for (int c = 0; c < rows[r].length; c++) {
                final int val = vals[r][c];
                TextView chip = scopeChip(rows[r][c], scope == val, () -> {
                    scope = val;
                    notifyChanged();
                    render();
                });
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, -2, 1);
                if (c > 0) cLp.leftMargin = dp(8);
                row.addView(chip, cLp);
            }
        }
    }

    private void addMatchSegmentedBar() {
        boolean enabled = scope != 0;
        LinearLayout bar = new LinearLayout(owner);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        bar.setBackground(UiTheme.card(owner, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD));
        bar.setAlpha(enabled ? 1f : 0.45f);
        content.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        String[] labels = {"包含", "开头", "精确", "结尾"};
        int[] vals = {3, 0, 1, 2};
        for (int i = 0; i < labels.length; i++) {
            final int val = vals[i];
            boolean selected = (enabled ? mode : 3) == val;
            TextView seg = new TextView(owner);
            seg.setText(tr(labels[i]));
            seg.setTextSize(14);
            seg.setTypeface(Typeface.create(selected ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            seg.setTextColor(selected ? UiTheme.SURFACE : UiTheme.INK_SECONDARY);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(dp(40));
            seg.setBackground(selected
                ? UiTheme.rounded(owner, UiTheme.SURFACE_ACTIVE, 9)
                : UiTheme.rippleGhost(owner, 9));
            seg.setEnabled(enabled);
            if (enabled) {
                seg.setClickable(true);
                seg.setFocusable(true);
                seg.setOnClickListener(v -> {
                    mode = val;
                    notifyChanged();
                    render();
                });
            }
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) sLp.leftMargin = dp(4);
            bar.addView(seg, sLp);
        }

        if (!enabled) {
            TextView hint = new TextView(owner);
            hint.setText(tr("选择单一字段后可切换匹配方式"));
            hint.setTextSize(12);
            hint.setTextColor(UiTheme.INK_MUTED);
            hint.setPadding(dp(2), dp(6), dp(2), 0);
            content.addView(hint);
        }
    }

    private interface ToggleChanged { void onChanged(boolean checked); }

    /** High-contrast Swiss monochrome pill toggle (avoids Android Switch's washed-out track alpha). */
    private final class TogglePill extends View {
        private boolean checked;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        TogglePill(boolean initial) {
            super(owner);
            this.checked = initial;
        }

        boolean isChecked() { return checked; }
        void setChecked(boolean value) { checked = value; invalidate(); }

        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Switch"; }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(44), dp(26));
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            paint.setColor(checked ? UiTheme.SURFACE_ACTIVE : 0xFFD4D4D4);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            float pad = dp(3);
            float thumbR = r - pad;
            float cx = checked ? (w - r) : r;
            paint.setColor(UiTheme.SURFACE);
            canvas.drawCircle(cx, r, thumbR, paint);
        }
    }

    private void addToggleRow(LinearLayout card, String title, String subtitle, boolean checked, boolean enabled, ToggleChanged listener) {
        LinearLayout row = new LinearLayout(owner);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(58));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setAlpha(enabled ? 1f : 0.42f);

        LinearLayout textCol = new LinearLayout(owner);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(owner);
        t.setText(tr(title));
        t.setTextSize(15);
        t.setTextColor(UiTheme.INK);
        textCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(owner);
            sub.setText(tr(subtitle));
            sub.setTextSize(12);
            sub.setTextColor(UiTheme.INK_MUTED);
            sub.setPadding(0, dp(2), 0, 0);
            textCol.addView(sub);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));

        final TogglePill toggle = new TogglePill(checked);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(44), dp(26));
        tLp.leftMargin = dp(12);
        row.addView(toggle, tLp);

        if (enabled) {
            row.setBackground(UiTheme.rippleGhost(owner, 0));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                boolean next = !toggle.isChecked();
                toggle.setChecked(next);
                listener.onChanged(next);
            });
        }
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void render() {
        content.removeAllViews();

        // Editorial Header Row
        LinearLayout header = new LinearLayout(owner);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(4), 0, dp(12));
        content.addView(header);

        TextView title = new TextView(owner);
        title.setText(tr("搜索筛选"));
        title.setTextSize(21);
        title.setTypeface(UiTheme.serif(owner));
        title.setTextColor(UiTheme.INK);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        ImageView close = new ImageView(owner);
        close.setImageResource(R.drawable.ic_close);
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setContentDescription(tr("关闭筛选"));
        close.setBackground(UiTheme.ripplePill(owner, UiTheme.SURFACE_SUBTLE, 0, 18, false));
        close.setClickable(true);
        close.setFocusable(true);
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));

        content.addView(UiTheme.hairline(owner));

        // 1. Search Scope
        sectionHeading("搜索范围");
        addScopeGrid();

        // 2. Match Mode
        sectionHeading("匹配方式");
        addMatchSegmentedBar();

        // 3. Search Options
        sectionHeading("搜索选项");
        LinearLayout optCard = new LinearLayout(owner);
        optCard.setOrientation(LinearLayout.VERTICAL);
        optCard.setBackground(UiTheme.card(owner, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD));
        UiTheme.clipRounded(optCard, UiTheme.RADIUS_CARD);
        content.addView(optCard, new LinearLayout.LayoutParams(-1, -2));

        boolean fuzzyApplicable = (scope == 0 || scope == 2);
        addToggleRow(optCard, "转写模糊查询", "o/u · ö/ü · t/d · g/k 互通", fuzzy, fuzzyApplicable, on -> {
            fuzzy = on;
            notifyChanged();
        });
        optCard.addView(UiTheme.hairline(owner));
        addToggleRow(optCard, "不分大小写", "忽略大小写差异", ignoreCase, true, on -> {
            ignoreCase = on;
            notifyChanged();
        });

        // 4. Bottom Action Row: Reset + Done
        LinearLayout actions = new LinearLayout(owner);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(-1, -2);
        aLp.topMargin = dp(20);
        content.addView(actions, aLp);

        TextView reset = new TextView(owner);
        reset.setText(tr("恢复默认"));
        reset.setTextSize(15);
        reset.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        reset.setTextColor(UiTheme.INK_SECONDARY);
        reset.setGravity(Gravity.CENTER);
        reset.setMinHeight(dp(48));
        reset.setBackground(UiTheme.ripplePill(owner, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD, false));
        reset.setClickable(true);
        reset.setFocusable(true);
        reset.setOnClickListener(v -> {
            scope = 0;
            mode = 3;
            fuzzy = true;
            ignoreCase = false;
            notifyChanged();
            render();
        });
        LinearLayout.LayoutParams rBtnLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        rBtnLp.rightMargin = dp(10);
        actions.addView(reset, rBtnLp);

        TextView done = new TextView(owner);
        done.setText(tr("完成"));
        done.setTextSize(15);
        done.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        done.setTextColor(UiTheme.SURFACE);
        done.setGravity(Gravity.CENTER);
        done.setMinHeight(dp(48));
        done.setBackground(UiTheme.ripplePill(owner, UiTheme.SURFACE_ACTIVE, 0, UiTheme.RADIUS_CARD, true));
        done.setClickable(true);
        done.setFocusable(true);
        done.setOnClickListener(v -> dialog.dismiss());
        actions.addView(done, new LinearLayout.LayoutParams(0, dp(48), 1.4f));
    }
}
