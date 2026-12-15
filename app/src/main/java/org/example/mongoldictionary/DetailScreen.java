package org.example.mongoldictionary;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class DetailScreen extends DictionaryScreen {
    DetailScreen(MainActivity host) { super(host); }

    android.app.Dialog showCopyDialog(JSONObject e) {
        return BottomSheet.choices(host, tr("复制词条"),
            new String[]{tr("蒙古文"), tr("转写"), tr("释义与例句"), tr("整个词条")}, -1, w -> {
                String t = TransliterationDisplay.format(host, field(e, "transliteration"));
                String value = w == 0 ? field(e, "mongolian")
                        : w == 1 ? t
                        : w == 2 ? field(e, "definition")
                        : field(e, "mongolian") + "\n" + t + "\n" + field(e, "definition");
                TextCopy.copy(host, value);
            });
    }

    void detail(JSONObject e) {
        host.detailId = key(e);
        host.recordHistory(key(e));
        host.audio.stopAudio();
        host.details = true;
        host.shell();

        // Uncluttered Swiss Top Action Bar: Back on left, 3 crisp uniform icon actions on right
        LinearLayout header = new LinearLayout(host);
        header.setGravity(Gravity.CENTER_VERTICAL);
        host.root.addView(header, new LinearLayout.LayoutParams(-1, dp(50)));
        header.addView(UiTheme.backButton(host, tr("返回"), () -> host.home()));
        header.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1));

        final ImageView starBtn = UiTheme.headerIcon(host, R.drawable.ic_star_outline, "", () -> {});
        updateDetailStar(starBtn, e);
        starBtn.setOnClickListener(v -> {
            String k = key(e);
            if (!host.favorites.remove(k)) host.favorites.add(k);
            host.prefs.edit().putStringSet("entries", new HashSet<>(host.favorites)).apply();
            updateDetailStar(starBtn, e);
        });
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        starLp.rightMargin = dp(4);
        header.addView(starBtn, starLp);

        ImageView copyBtn = UiTheme.headerIcon(host, R.drawable.ic_copy, tr("复制"), () -> showCopyDialog(e));
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        copyLp.rightMargin = dp(4);
        header.addView(copyBtn, copyLp);

        ImageView feedbackBtn = UiTheme.headerIcon(host, R.drawable.ic_flag, UiText.language(host).equals("en") ? "Report" : "反馈", () -> EntryFeedback.show(host, e));
        header.addView(feedbackBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        ScrollView scroll = new ScrollView(host);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(6), 0, dp(24));
        scroll.addView(content);
        host.root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // 1. Swiss Architectural Hero Headword Card
        LinearLayout heroCard = host.cardContainer(content, 2);
        heroCard.setOrientation(LinearLayout.HORIZONTAL);
        heroCard.setBaselineAligned(false);
        heroCard.setPadding(dp(20), dp(20), dp(20), dp(20));
        heroCard.setGravity(Gravity.CENTER_VERTICAL);

        HorizontalScrollView monScroll = new HorizontalScrollView(host);
        monScroll.setHorizontalScrollBarEnabled(false);
        monScroll.setFillViewport(true);
        monScroll.setPadding(dp(2), dp(2), dp(2), dp(2));
        VerticalTextView headMon = new VerticalTextView(host, field(e, "mongolian"), 36, 116, false)
                .setCenterVertically(true);
        int desiredMonW = (int) Math.ceil(headMon.getContentWidth()) + dp(4);
        int monBoxW = Math.max(dp(64), Math.min(dp(148), desiredMonW));
        boolean monScrolls = desiredMonW > monBoxW;
        monScroll.addView(headMon, new FrameLayout.LayoutParams(-2, -1, monScrolls ? (Gravity.START | Gravity.CENTER_VERTICAL) : Gravity.CENTER));
        heroCard.addView(monScroll, new LinearLayout.LayoutParams(monBoxW, -1));

        View vDivider = new View(host);
        vDivider.setBackgroundColor(UiTheme.colors(host).HAIRLINE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), -1);
        divLp.setMargins(dp(14), dp(4), dp(18), dp(4));
        heroCard.addView(vDivider, divLp);

        LinearLayout metaCol = new LinearLayout(host);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setGravity(Gravity.CENTER_VERTICAL);
        metaCol.setMinimumHeight((int) Math.ceil(headMon.getContentHeight()) + dp(4));
        heroCard.addView(metaCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView headTr = new TextView(host);
        headTr.setText(TransliterationDisplay.format(host, field(e, "transliteration")));
        headTr.setTypeface(UiTheme.serif(host));
        headTr.setTextSize(26);
        headTr.setLineSpacing(0, 1.08f);
        headTr.setTextColor(UiTheme.colors(host).INK);
        headTr.setTextIsSelectable(true);
        metaCol.addView(headTr);

        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        if (!cyr.isEmpty()) {
            TextView cyrView = new TextView(host);
            cyrView.setText(cyr);
            cyrView.setTextSize(19);
            cyrView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            cyrView.setTextColor(UiTheme.colors(host).INK_BODY);
            cyrView.setTextIsSelectable(true);
            LinearLayout.LayoutParams cyrLp = new LinearLayout.LayoutParams(-2, -2);
            cyrLp.topMargin = dp(6);
            metaCol.addView(cyrView, cyrLp);
        }

        String ipaRaw = field(e, "pronunciation").trim();
        if (!ipaRaw.isEmpty()) {
            TextView ipaView = new TextView(host);
            ipaView.setText(PronunciationDisplay.format(ipaRaw));
            ipaView.setTypeface(Typeface.SERIF);
            ipaView.setTextSize(18);
            ipaView.setTextColor(UiTheme.colors(host).INK_MUTED);
            ipaView.setTextIsSelectable(true);
            LinearLayout.LayoutParams ipaLp = new LinearLayout.LayoutParams(-2, -2);
            ipaLp.topMargin = dp(4);
            metaCol.addView(ipaView, ipaLp);
        }

        final boolean hasAudio = host.store.hasAudio(e);
        final LinearLayout audioPill = new LinearLayout(host);
        audioPill.setOrientation(LinearLayout.HORIZONTAL);
        audioPill.setGravity(Gravity.CENTER_VERTICAL);
        audioPill.setMinimumHeight(dp(36));
        audioPill.setPadding(dp(13), dp(7), dp(15), dp(7));

        final ImageView audioIcon = new ImageView(host);
        LinearLayout.LayoutParams aiLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        aiLp.rightMargin = dp(7);
        audioPill.addView(audioIcon, aiLp);

        final TextView audioText = new TextView(host);
        audioText.setTextSize(13);
        audioText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        audioPill.addView(audioText);

        host.audio.styleDetailAudioPill(audioPill, audioIcon, audioText, hasAudio, false);

        if (hasAudio) {
            audioPill.setClickable(true);
            audioPill.setFocusable(true);
            audioPill.setOnClickListener(v -> host.audio.toggleEntryAudio(e, audioPill, audioIcon, audioText, true));
        }
        if (!hasAudio && BuildConfig.LITE && !e.optString("audio_file").isEmpty() && !host.store.voice.installed()) {
            audioText.setText(tr("导入离线语音包"));
            audioText.setTextColor(UiTheme.colors(host).INK);
            audioPill.setOnClickListener(v -> host.settingsPage());
        }
        LinearLayout.LayoutParams audioLp = new LinearLayout.LayoutParams(-2, -2);
        audioLp.topMargin = dp(14);
        metaCol.addView(audioPill, audioLp);

        // 2. Editorial Definition & Examples Card (dynamic trimmed height eliminates empty bottom voids)
        LinearLayout defCard = host.cardContainer(content, 12);
        LinearLayout defHeader = new LinearLayout(host);
        defHeader.setGravity(Gravity.CENTER_VERTICAL);
        defHeader.setPadding(dp(18), dp(12), dp(18), dp(11));
        TextView defTitle = new TextView(host);
        defTitle.setText(tr("释义与例句"));
        defTitle.setTextSize(12);
        defTitle.setLetterSpacing(0.08f);
        defTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        defTitle.setTextColor(UiTheme.colors(host).INK_MUTED);
        defHeader.addView(defTitle, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView swipeHint = new TextView(host);
        swipeHint.setText(UiText.language(host).equals("en") ? "Swipe →" : "左右滑动 →");
        swipeHint.setTextSize(11);
        swipeHint.setTextColor(UiTheme.colors(host).INK_MUTED);
        swipeHint.setVisibility(View.GONE);
        defHeader.addView(swipeHint);
        defCard.addView(defHeader);
        defCard.addView(UiTheme.hairline(host));

        final HorizontalScrollView panel = new HorizontalScrollView(host);
        panel.setHorizontalScrollBarEnabled(true);
        panel.setPadding(dp(8), dp(6), dp(8), dp(10));
        final VerticalTextView defView = new VerticalTextView(host, field(e, "definition"), 22, 320, true)
                .setTrimHeight(120)
                .annotate(e);
        panel.addView(defView, new ViewGroup.LayoutParams(-2, -2));
        panel.post(() -> {
            if (defView.getContentWidth() > panel.getWidth() - dp(16)) {
                swipeHint.setVisibility(View.VISIBLE);
            }
        });
        defCard.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        // 3. Subtle Colophon Metadata
        String src = field(e, "source_page").trim();
        TextView colophon = new TextView(host);
        colophon.setText(tr("来源页／段：") + (src.isEmpty() ? tr("未填写") : src));
        colophon.setTextSize(12);
        colophon.setTextColor(UiTheme.colors(host).INK_MUTED);
        colophon.setPadding(dp(4), dp(14), dp(4), dp(4));
        content.addView(colophon);
    }

    private void updateDetailStar(ImageView btn, JSONObject e) {
        boolean starred = host.favorites.contains(key(e));
        btn.setImageResource(starred ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
        String desc = starred ? tr("★ 已收藏 · 点击取消") : tr("☆ 收藏词条");
        btn.setContentDescription(desc);
        btn.setTooltipText(desc);
        btn.setBackground(starred
            ? UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_SUBTLE, 0, 20, false)
            : UiTheme.rippleGhost(host, 20));
    }

}
