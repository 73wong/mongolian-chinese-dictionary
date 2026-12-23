package org.example.mongoldictionary;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class SettingsScreen extends DictionaryScreen {
    SettingsScreen(MainActivity host) { super(host); }

    int audioCount = -1;
    private TextView sectionCaption(LinearLayout parent, String text) {
        TextView t = new TextView(host);
        t.setText(text);
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(UiTheme.colors(host).INK_MUTED);
        t.setPadding(dp(2), dp(18), dp(2), dp(8));
        parent.addView(t);
        return t;
    }

    private TextView settingsRow(LinearLayout card, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(12), dp(14), dp(12));
        if (action != null) {
            row.setBackground(UiTheme.rippleGhost(host, 0));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> action.run());
        }
        LinearLayout textCol = new LinearLayout(host);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView primary = new TextView(host);
        primary.setText(title);
        primary.setTextSize(15);
        primary.setTextColor(UiTheme.colors(host).INK);
        textCol.addView(primary);
        TextView secondary = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            secondary = new TextView(host);
            secondary.setText(subtitle);
            secondary.setTextSize(13);
            secondary.setTextColor(UiTheme.colors(host).INK_MUTED);
            secondary.setPadding(0, dp(2), 0, 0);
            textCol.addView(secondary);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            ImageView chevron = new ImageView(host);
            chevron.setImageResource(R.drawable.ic_chevron_right);
            chevron.setColorFilter(UiTheme.colors(host).INK);
            chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(16), dp(16));
            cLp.leftMargin = dp(8);
            row.addView(chevron, cLp);
        }
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return secondary != null ? secondary : primary;
    }

    void show() {
        // Swiss Editorial Top Bar with unified vector Back button
        LinearLayout topBar = new LinearLayout(host);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        host.root.addView(topBar, new LinearLayout.LayoutParams(-1, dp(50)));
        topBar.addView(UiTheme.backButton(host, tr("返回"), () -> host.closeSettings()));

        TextView title = new TextView(host);
        title.setText(tr("设置"));
        title.setTextSize(24);
        title.setTypeface(UiTheme.serif(host));
        title.setTextColor(UiTheme.colors(host).INK);
        title.setPadding(dp(2), dp(6), 0, dp(10));
        host.root.addView(title);

        ScrollView scroll = new ScrollView(host);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(4), 0, dp(24));
        scroll.addView(content);
        host.root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        sectionCaption(content, tr("偏好"));
        LinearLayout prefCard = host.cardContainer(content, 0);
        String langSub = UiText.language(host).equals("en") ? "English" : "简体中文";
        settingsRow(prefCard, tr("界面语言"), langSub, () -> languagePicker());
        prefCard.addView(UiTheme.hairline(host));
        String trSub = TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(host))
                ? tr("栗林均转写（mongGol · mOnggO · qaGan）")
                : tr("阿尔泰转写（mongɣol · mönggö · χaɣan）");
        settingsRow(prefCard, tr("转写显示"), trSub, () -> transliterationPicker());
        prefCard.addView(UiTheme.hairline(host));
        settingsRow(prefCard, tr("输入与转写指南"), null, () -> host.openInputGuide());

        sectionCaption(content, tr("数据管理"));
        LinearLayout dataCard = host.cardContainer(content, 0);
        settingsRow(dataCard, tr("词库导入与导出"), null, host.transfers::packages);

        if (BuildConfig.LITE) {
            dataCard.addView(UiTheme.hairline(host));
            int version = host.store.voice.version();
            String hint = version == 0 ? tr("选择 toli-voice-v2.zip，兼容 v1")
                    : "toli-voice-v" + version + ".zip · " + tr("点击更换");
            settingsRow(dataCard, tr(version == 0 ? "导入离线语音包" : "离线语音包已安装"),
                    hint, host.transfers::chooseVoicePack);
        }

        sectionCaption(content, tr("词库信息"));
        LinearLayout infoCard = host.cardContainer(content, 0);
        settingsRow(infoCard, tr("词条数量：") + host.entries.size(), null, null);
        infoCard.addView(UiTheme.hairline(host));
        TextView audioLabel = settingsRow(infoCard, tr("本地语音：") + (audioCount < 0 ? "…" : audioCount), null, null);
        if (audioCount < 0) {
            List<JSONObject> snapshot = host.entries;
            boolean complete = !BuildConfig.LITE || host.store.voice.installed();
            new Thread(() -> {
                int n = 0;
                if (complete && snapshot instanceof IndexedDictionary) n = ((IndexedDictionary) snapshot).countAudio();
                else if (new java.io.File(host.getFilesDir(), "audio").exists()) for (JSONObject e : snapshot) if (host.store.hasAudio(e)) n++;
                final int total = n;
                host.runOnUiThread(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    if (snapshot != host.entries || audioLabel.getRootView() != host.root.getRootView()
                            || complete != (!BuildConfig.LITE || host.store.voice.installed())) return;
                    audioCount = total;
                    audioLabel.setText(audioLabel.getContext().getString(R.string.audio_count, tr("本地语音："), total));
                });
            }, "audio-count").start();
        }
        infoCard.addView(UiTheme.hairline(host));
        settingsRow(infoCard, tr("应用版本：") + BuildConfig.VERSION_NAME, null, null);
        sectionCaption(content, tr("数据来源"));
        LinearLayout sourceCard = host.cardContainer(content, 0);
        addSourceRow(
                sourceCard,
                tr("栗林均在线《蒙汉词典（增订本）》（内蒙古大学出版社，1999 年）"),
                tr("主体词库、传统蒙古文词头、转写、察哈尔音标与语音"),
                "http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12");
        sourceCard.addView(UiTheme.hairline(host));
        addSourceRow(
                sourceCard,
                tr("《蒙古语大详解词典》（蒙古国科学院语言文学研究所）"),
                tr("喀尔喀西里尔蒙古文补全与蒙古国义项核对"),
                "https://mongoltoli.mn/");
        sourceCard.addView(UiTheme.hairline(host));
        addSourceRow(
                sourceCard,
                tr("《水晶词典》（Bolor Toli，Bolorsoft）"),
                tr("现代蒙古语多语词义对照与蒙古国用法复核"),
                "https://bolor-toli.com/");
        sourceCard.addView(UiTheme.hairline(host));
        addSourceRow(
                sourceCard,
                tr("维基词典（蒙古语词条）"),
                tr("西里尔拼写交叉核验与词义补充参考"),
                "https://mn.wiktionary.org/");
    }

    private void addSourceRow(LinearLayout card, String title, String subtitle, final String url) {
        settingsRow(card, title, subtitle, () -> {
            try {
                host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (android.content.ActivityNotFoundException e) {
                TextCopy.copy(host, url);
            }
        });
    }

    android.app.Dialog languagePicker() {
        String[] names = {"跟随系统 / System", "简体中文", "English"};
        String selected = host.getSharedPreferences("ui", host.MODE_PRIVATE).getString("language", "zh");
        int index = selected.equals("zh") ? 1 : selected.equals("en") ? 2 : 0;
        return BottomSheet.choices(host, tr("界面语言"), names, index, w -> {
                host.getSharedPreferences("ui", host.MODE_PRIVATE).edit().putString("language", new String[]{"system", "zh", "en"}[w]).apply();
                host.settingsPage();
            });
    }

    android.app.Dialog transliterationPicker() {
        String[] names = {tr("阿尔泰转写（mongɣol · mönggö · χaɣan）"), tr("栗林均转写（mongGol · mOnggO · qaGan）")};
        int index = TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(host)) ? 1 : 0;
        return BottomSheet.choices(host, tr("转写显示"), names, index, w -> {
                host.getSharedPreferences("ui", host.MODE_PRIVATE).edit()
                    .putString(TransliterationDisplay.PREF_KEY, w == 1 ? TransliterationDisplay.STYLE_ASCII : TransliterationDisplay.STYLE_ALTAIC).apply();
                host.settingsPage();
            });
    }

}
