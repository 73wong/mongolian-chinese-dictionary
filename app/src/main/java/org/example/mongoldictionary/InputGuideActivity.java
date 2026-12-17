package org.example.mongoldictionary;

import android.app.Activity;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import org.json.*;

/** Localized keyboard charts and source website instructions in Swiss monochrome styling. */
public class InputGuideActivity extends Activity {
    private LinearLayout body;
    private ScrollView scroll;
    private String language;
    private int savedY;

    private int dp(int n) { return UiTheme.dp(this, n); }
    private String tr(String zh, String en) { return language.equals("en") ? en : zh; }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTextIsSelectable(true);
        t.setLineSpacing(0, 1.4f);
        t.setPadding(0, dp(6), 0, dp(6));
        body.addView(t);
        return t;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        savedY = state == null ? 0 : state.getInt("guideY");
        render();
    }

    @Override public void onResume() {
        super.onResume();
        if (!UiText.language(this).equals(language)) {
            savedY = scroll.getScrollY();
            render();
        }
    }

    @Override public void onSaveInstanceState(Bundle out) {
        out.putInt("guideY", scroll.getScrollY());
        super.onSaveInstanceState(out);
    }

    static String chartFile(android.content.Context context) {
        return UiText.language(context).equals("en") ? "guide-english.png" : "guide-chinese.png";
    }

    private void chart(String file, String description) throws Exception {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(UiTheme.card(this, UiTheme.colors(this).SURFACE, UiTheme.colors(this).BORDER, UiTheme.RADIUS_CARD));
        frame.setPadding(dp(8), dp(8), dp(8), dp(8));
        UiTheme.clipRounded(frame, UiTheme.RADIUS_CARD);

        ImageView image = new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(description);
        try (java.io.InputStream in = getAssets().open("input-guide/" + file)) {
            image.setImageDrawable(android.graphics.drawable.Drawable.createFromStream(in, null));
        }
        frame.addView(image, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(12), 0, dp(14));
        body.addView(frame, params);

        image.setOnClickListener(v -> {
            android.webkit.WebView zoom = new android.webkit.WebView(this);
            zoom.getSettings().setJavaScriptEnabled(false);
            zoom.getSettings().setBuiltInZoomControls(true);
            zoom.getSettings().setDisplayZoomControls(false);
            zoom.getSettings().setSupportZoom(true);
            zoom.getSettings().setUseWideViewPort(true);
            zoom.getSettings().setLoadWithOverviewMode(true);
            zoom.loadDataWithBaseURL("file:///android_asset/input-guide/",
                "<html><head><meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=5'></head><body style='margin:0;background:white'><img alt='Keyboard chart' style='width:100%' src='" + file + "'></body></html>",
                "text/html", "UTF-8", null);
            android.app.AlertDialog d = new android.app.AlertDialog.Builder(this)
                .setTitle(description).setView(zoom).setPositiveButton(tr("关闭", "Close"), null).create();
            d.setOnDismissListener(x -> zoom.destroy());
            d.show();
            d.getWindow().setLayout(-1, (int) (getResources().getDisplayMetrics().heightPixels * 0.85));
        });
    }

    private void openBrowser(String url) {
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url));
        intent.addCategory(android.content.Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, tr("没有可用浏览器，请复制链接后打开。", "No browser available. Copy the link to open it elsewhere."), Toast.LENGTH_LONG).show();
        }
    }

    private void render() {
        language = UiText.language(this);
        FrameLayout host = new FrameLayout(this);
        host.setBackgroundColor(UiTheme.colors(this).BG);
        LinearLayout root = UiTheme.wrapResponsive(this, host);
        root.setPadding(dp(18), dp(10), dp(18), dp(10));
        setContentView(host);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(topBar, new LinearLayout.LayoutParams(-1, dp(50)));
        topBar.addView(UiTheme.backButton(this, tr("返回", "Back"), this::finish));

        scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2), dp(4), dp(2), dp(28));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView heading = text(tr("输入与转写指南", "Input & transliteration guide"), 24, UiTheme.colors(this).INK);
        heading.setTypeface(UiTheme.serif(this));
        heading.setPadding(0, dp(4), 0, dp(10));

        try (java.io.InputStream in = getAssets().open("input-guide.json")) {
            JSONObject guide = new JSONObject(new String(DictionaryStore.read(in, 200000), java.nio.charset.StandardCharsets.UTF_8));
            text(guide.getString("note_" + language), 15, UiTheme.colors(this).INK_BODY);

            JSONArray sections = guide.getJSONArray("sections");
            for (int i = 0; i < sections.length(); i++) {
                JSONObject s = sections.getJSONObject(i);
                TextView secTitle = text(s.getString("title_" + language), 18, UiTheme.colors(this).INK);
                secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                secTitle.setPadding(0, dp(16), 0, dp(4));
                text(s.getString(language), 15, UiTheme.colors(this).INK_BODY);
            }

            chart(chartFile(this), tr("蒙古文字、转写与按键 · 点击放大", "Letters, transliteration and keys · Tap to zoom"));
            text(guide.getString("fuzzy_" + language), 15, UiTheme.colors(this).INK_BODY);

            TextView srcHeading = text(tr("原站完整说明", "Full source guide"), 18, UiTheme.colors(this).INK);
            srcHeading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            srcHeading.setPadding(0, dp(16), 0, dp(4));

            String url = guide.getString("source");
            String sourceLabel = tr("栗林均在线《蒙汉词典（增订本）》检索与转写说明",
                    "Kuribayashi Online Mongolian–Chinese Dictionary (Rev. Ed.) — Transliteration Guide");
            TextView link = text(sourceLabel, 15, UiTheme.colors(this).INK);
            link.setTextIsSelectable(false);
            link.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            link.setPaintFlags(link.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            link.setContentDescription(tr("原站链接：点击打开，长按复制", "Source link: tap to open, long-press to copy"));
            link.setOnClickListener(v -> openBrowser(url));
            link.setOnLongClickListener(v -> {
                TextCopy.copy(this, url);
                Toast.makeText(this, tr("链接已复制", "Link copied"), Toast.LENGTH_SHORT).show();
                return true;
            });
            text(tr("点击上方标题用浏览器打开，长按复制链接。", "Tap the title above to open it in your browser; long-press to copy the link."), 13, UiTheme.colors(this).INK_MUTED);
        } catch (Exception e) {
            text(tr("指南暂时无法读取。", "Could not load the guide."), 16, UiTheme.colors(this).INK_SECONDARY);
        }
        scroll.post(() -> scroll.scrollTo(0, savedY));
    }
}
