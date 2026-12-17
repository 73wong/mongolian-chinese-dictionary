package org.example.mongoldictionary;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Shared scrollable shell for search, actions, choices and file operations. */
final class BottomSheet {
    final Dialog dialog;
    final LinearLayout content;
    private final Activity owner;

    BottomSheet(Activity a) {
        owner = a;
        dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout shell = new LinearLayout(a);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(topSheetBackground());

        // Drag handle pill
        View handle = new View(a);
        handle.setBackground(UiTheme.rounded(a, UiTheme.colors(owner).BORDER, 3));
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
    }

    private int dp(int value) { return UiTheme.dp(owner, value); }

    private GradientDrawable topSheetBackground() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(UiTheme.colors(owner).BG);
        float r = dp(UiTheme.RADIUS_SHEET);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return d;
    }

    void open() {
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

    private TextView label(String text, int size) {
        TextView view = new TextView(owner);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(UiTheme.colors(owner).INK);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(14), dp(12), dp(14), dp(12));
        content.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    TextView action(String title, boolean selected, Runnable onClick) {
        TextView view = label(title, 16);
        view.setMinHeight(dp(52));
        view.setSelected(selected);
        view.setFocusable(true);
        view.setTextColor(selected ? UiTheme.colors(owner).SURFACE : UiTheme.colors(owner).INK);
        view.setBackground(UiTheme.ripplePill(owner, selected ? UiTheme.colors(owner).INK : UiTheme.colors(owner).SURFACE,
                selected ? 0 : UiTheme.colors(owner).BORDER, UiTheme.RADIUS_CARD, selected));
        ((LinearLayout.LayoutParams)view.getLayoutParams()).topMargin = dp(8);
        view.setOnClickListener(v -> {
            dialog.dismiss();
            onClick.run();
        });
        return view;
    }

    BottomSheet(Activity owner, String title) {
        this(owner);
        TextView heading = label(title, 21);
        heading.setTypeface(UiTheme.serif(owner));
        heading.setPadding(dp(2), dp(8), dp(2), dp(14));
        content.addView(UiTheme.hairline(owner));
    }

    static Dialog choices(Activity owner, String title, String[] names, int selected, IntConsumer choose) {
        BottomSheet sheet = new BottomSheet(owner, title);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            sheet.action(names[i], selected == i, () -> choose.accept(index));
        }
        sheet.cancel();
        sheet.open();
        return sheet.dialog;
    }

    void copyAction(String label, String value) {
        TextView row = action(label, false, () -> TextCopy.copy(owner, value));
        row.setText(DictionaryFont.apply(owner, value + "    " + label));
        android.graphics.drawable.Drawable icon = owner.getDrawable(R.drawable.ic_copy).mutate();
        icon.setTint(UiTheme.colors(owner).INK_MUTED);
        row.setCompoundDrawablePadding(dp(8));
        row.setCompoundDrawablesWithIntrinsicBounds(null, null, icon, null);
    }

    void cancel() {
        TextView cancel = label(UiText.get(owner, "取消"), 15);
        cancel.setGravity(Gravity.CENTER);
        cancel.setMinimumHeight(dp(48));
        cancel.setBackground(UiTheme.rippleGhost(owner, UiTheme.RADIUS_CARD));
        cancel.setOnClickListener(v -> dialog.dismiss());
    }

    static Dialog message(Activity owner, String title, String text, String button, Runnable accept) {
        BottomSheet sheet = new BottomSheet(owner, title);
        sheet.label(text, 15);
        sheet.action(button, true, accept == null ? () -> {} : accept);
        if (accept != null) sheet.cancel();
        sheet.open();
        return sheet.dialog;
    }

    static Dialog progress(Activity owner, String title) {
        BottomSheet sheet = new BottomSheet(owner, title);
        sheet.content.addView(new ProgressBar(owner));
        sheet.dialog.setCancelable(false);
        sheet.open();
        return sheet.dialog;
    }
}
