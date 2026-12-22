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
        OptionalNForms forms = OptionalNForms.get(e);
        BottomSheet sheet = new BottomSheet(host, tr("复制词条"));
        String head = field(e, "mongolian");
        if (forms == null) {
            sheet.action(tr("蒙古文"), false, () -> TextCopy.copy(host, head));
        } else {
            sheet.copyAction(tr("不带 n"), forms.plain);
            sheet.copyAction(tr("带 n"), forms.nasal);
        }
        String transcription = TransliterationDisplay.format(host, field(e, "transliteration"));
        String definition = field(e, "definition");
        sheet.action(tr("转写"), false, () -> TextCopy.copy(host, transcription));
        sheet.action(tr("释义与例句"), false, () -> TextCopy.copy(host, definition));
        sheet.action(tr("整个词条"), false, () -> TextCopy.copy(host,
                head + "\n" + transcription + "\n" + definition));
        sheet.cancel();
        sheet.open();
        return sheet.dialog;
    }

    void detail(JSONObject e) {
        host.detailId = key(e);
        host.recordHistory(key(e));
        host.audio.stopAudio();
        host.details = true;
        host.shell();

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

        ImageView feedbackBtn = UiTheme.headerIcon(host, R.drawable.ic_flag, UiText.language(host).equals("en") ? "Report" : "反馈", () -> EntryFeedback.show(host, e));
        header.addView(feedbackBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        ScrollView scroll = new ScrollView(host);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(6), 0, dp(24));
        scroll.addView(content);
        host.root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // 1. Swiss Architectural Hero Headword Card
        // Single-instance layout that dynamically follows the vertical Mongolian script's actual footprint:
        // narrow (1-2 cols) stays compact side-by-side; wider (3+ cols or long metadata) expands to full-width stacked
        // at full 36sp so future Cyrillic + IPA always have generous room, with zero throwaway View allocations.
        String mongolianHead = field(e, "mongolian");
        String trFormatted = TransliterationDisplay.format(host, field(e, "transliteration"));
        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        String ipaRaw = field(e, "pronunciation").trim();
        JSONObject referenceSource = resolveReferenceFallback(e);
        if (ipaRaw.isEmpty() && referenceSource != null) {
            ipaRaw = referenceSource.optString("pronunciation").trim();
        }

        int screenWidthDp = host.getResources().getConfiguration().screenWidthDp;
        int columnWidthPx = screenWidthDp >= 720 ? dp(680) : host.getResources().getDisplayMetrics().widthPixels;
        int cardTotalW = Math.max(dp(260), columnWidthPx - dp(36));
        int sideInnerW = cardTotalW - dp(30);    // 12dp left + 18dp right (VerticalTextView already has 12dp inset)
        int stackedInnerW = cardTotalW - dp(32); // 16dp left + 16dp right
        // Reserve 25dp divider + at least 184dp for translit/Cyrillic/IPA so side-by-side never cramps right metadata
        int sideMaxMonW = Math.max(dp(84), Math.min((int) (sideInnerW * 0.40f), sideInnerW - dp(25) - dp(184)));

        OptionalNForms forms = OptionalNForms.get(e);
        View headMon;
        int desiredMonW;
        boolean stacked;
        if (forms != null) {
            OptionalNHead pair = new OptionalNHead(host, forms);
            headMon = pair;
            desiredMonW = pair.desiredWidth;
            android.text.TextPaint measure = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            measure.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                    20, host.getResources().getDisplayMetrics()));
            measure.setTypeface(UiTheme.serif(host));
            float metaWidth = Math.max(measure.measureText(trFormatted), measure.measureText(ipaRaw));
            measure.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            metaWidth = Math.max(metaWidth, measure.measureText(cyr));
            stacked = desiredMonW + dp(25) + Math.max(dp(114), metaWidth + dp(4)) > sideInnerW;
        } else {
            VerticalTextView single = new VerticalTextView(host, mongolianHead, 36, 168, false)
                    .setTrimHeight(96).setCenterVertically(true);
            desiredMonW = (int)Math.ceil(single.getContentWidth());
            boolean longMeta = trFormatted.length() > 24 || cyr.length() > 24 || ipaRaw.length() > 26;
            stacked = desiredMonW > sideMaxMonW || (desiredMonW > dp(104) && longMeta);
            if (stacked && desiredMonW > stackedInnerW) {
                int fittedSp = Math.max(22, (int)Math.floor(36f * stackedInnerW / desiredMonW));
                single = new VerticalTextView(host, mongolianHead, fittedSp, 196, false)
                        .setTrimHeight(96).setCenterVertically(true);
                desiredMonW = (int)Math.ceil(single.getContentWidth());
            }
            headMon = single;
        }

        LinearLayout heroCard = host.cardContainer(content, 2);
        heroCard.setBaselineAligned(false);

        LinearLayout metaCol = new LinearLayout(host);
        metaCol.setOrientation(LinearLayout.VERTICAL);

        if (!stacked) {
            heroCard.setOrientation(LinearLayout.HORIZONTAL);
            heroCard.setGravity(Gravity.CENTER_VERTICAL);
            heroCard.setPadding(dp(12), dp(14), dp(18), dp(14));
            int monBoxW = Math.max(dp(56), desiredMonW);
            heroCard.addView(headMon, new LinearLayout.LayoutParams(monBoxW, -2));

            View vDivider = new View(host);
            vDivider.setBackgroundColor(UiTheme.colors(host).HAIRLINE);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), -1);
            divLp.setMargins(dp(8), dp(6), dp(16), dp(6));
            heroCard.addView(vDivider, divLp);

            metaCol.setGravity(Gravity.CENTER_VERTICAL);
            heroCard.addView(metaCol, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            heroCard.setOrientation(LinearLayout.VERTICAL);
            heroCard.setPadding(dp(16), dp(10), dp(16), dp(18));
            if (desiredMonW > stackedInnerW) {
                HorizontalScrollView fallbackScroll = new HorizontalScrollView(host);
                fallbackScroll.setHorizontalScrollBarEnabled(true);
                fallbackScroll.addView(headMon, new FrameLayout.LayoutParams(desiredMonW, -2));
                heroCard.addView(fallbackScroll, new LinearLayout.LayoutParams(-1, -2));
            } else {
                LinearLayout.LayoutParams monLp = new LinearLayout.LayoutParams(desiredMonW, -2);
                monLp.gravity = Gravity.CENTER_HORIZONTAL;
                heroCard.addView(headMon, monLp);
            }

            View hDivider = UiTheme.hairline(host);
            LinearLayout.LayoutParams hDivLp = new LinearLayout.LayoutParams(-1, dp(1));
            hDivLp.setMargins(0, dp(8), 0, dp(14));
            heroCard.addView(hDivider, hDivLp);

            metaCol.setGravity(Gravity.START);
            heroCard.addView(metaCol, new LinearLayout.LayoutParams(-1, -2));
        }

        // Keep transliteration, Cyrillic, and IPA strictly the same font size (20sp)
        final float metaSizeSp = 20f;

        TextView headTr = HorizontalSelection.create(host);
        headTr.setText(trFormatted);
        headTr.setTypeface(UiTheme.serif(host));
        headTr.setTextSize(metaSizeSp);
        headTr.setLineSpacing(0, 1.15f);
        headTr.setTextColor(UiTheme.colors(host).INK);
        metaCol.addView(headTr);

        if (!cyr.isEmpty()) {
            TextView cyrView = HorizontalSelection.create(host);
            cyrView.setText(cyr);
            cyrView.setTextSize(metaSizeSp);
            cyrView.setLineSpacing(0, 1.15f);
            cyrView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            cyrView.setTextColor(UiTheme.colors(host).INK_BODY);
            LinearLayout.LayoutParams cyrLp = new LinearLayout.LayoutParams(-2, -2);
            cyrLp.topMargin = dp(6);
            metaCol.addView(cyrView, cyrLp);
        }

        if (!ipaRaw.isEmpty()) {
            TextView ipaView = HorizontalSelection.create(host);
            ipaView.setText(PronunciationDisplay.format(ipaRaw));
            ipaView.setTypeface(Typeface.SERIF);
            ipaView.setTextSize(metaSizeSp);
            ipaView.setLineSpacing(0, 1.15f);
            ipaView.setTextColor(UiTheme.colors(host).INK_MUTED);
            LinearLayout.LayoutParams ipaLp = new LinearLayout.LayoutParams(-2, -2);
            ipaLp.topMargin = dp(6);
            metaCol.addView(ipaView, ipaLp);
        }

        final JSONObject audioEntry = (!host.store.hasAudio(e) && referenceSource != null && host.store.hasAudio(referenceSource))
                ? referenceSource : e;
        final boolean hasAudio = host.store.hasAudio(audioEntry);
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
            audioPill.setOnClickListener(v -> host.audio.toggleEntryAudio(audioEntry, audioPill, audioIcon, audioText, true));
        }
        if (!hasAudio && BuildConfig.LITE && !audioEntry.optString("audio_file").isEmpty() && !host.store.voice.installed()) {
            audioText.setText(tr("导入离线语音包"));
            audioText.setTextColor(UiTheme.colors(host).INK);
            audioPill.setOnClickListener(v -> host.settingsPage());
        }
        LinearLayout.LayoutParams audioLp = new LinearLayout.LayoutParams(-2, -2);
        audioLp.topMargin = dp(14);
        metaCol.addView(audioPill, audioLp);

        // 2. Editorial Definition & Examples Card (dynamic viewport height + trimmed fit avoids both premature breaks and empty voids)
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
        int screenHeightDp = host.getResources().getConfiguration().screenHeightDp;
        int defHeightDp = Math.max(320, Math.min(540, screenHeightDp - 290));
        final VerticalTextView defView = new VerticalTextView(host, field(e, "definition"), 22, defHeightDp, true)
                .setTrimHeight(120)
                .annotate(e);
        panel.addView(defView, new ViewGroup.LayoutParams(-2, -2));
        panel.post(() -> {
            if (defView.getContentWidth() > panel.getWidth() - dp(16)) {
                swipeHint.setVisibility(View.VISIBLE);
            }
        });
        defCard.addView(panel, new LinearLayout.LayoutParams(-1, -2));
    }

    private JSONObject resolveReferenceFallback(JSONObject e) {
        if (e == null || !e.has("resolved_definition")) return null;
        String rawDef = e.optString("definition").trim();
        if (!rawDef.startsWith("⇒")) return null;
        boolean needIpa = e.optString("pronunciation").trim().isEmpty();
        boolean needAudio = !host.store.hasAudio(e);
        if (!needIpa && !needAudio) return null;
        if (!(host.entries instanceof IndexedDictionary)) return null;
        String target = rawDef.substring(1).trim();
        if (target.isEmpty()) return null;
        List<JSONObject> hits = ((IndexedDictionary) host.entries).search(
                target, 1, 1, false, false, Collections.emptySet(), false, () -> false);
        String resolved = e.optString("resolved_definition");
        String trRaw = e.optString("transliteration");
        JSONObject fallback = null;
        for (JSONObject row : hits) {
            if (row == null || key(row).equals(key(e))) continue;
            if (!target.equals(row.optString("mongolian"))) continue;
            String rowDef = row.optString("definition").trim();
            if (rowDef.startsWith("⇒")) continue;
            if (!resolved.isEmpty() && ReferenceDefinitions.text(row).equals(resolved)) {
                return row;
            }
            if (fallback == null && !trRaw.isEmpty() && trRaw.equals(row.optString("transliteration"))) {
                fallback = row;
            }
        }
        return fallback;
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
