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
            boolean added = !host.favorites.remove(k);
            if (added) host.favorites.add(k);
            host.prefs.edit().putStringSet("entries", new HashSet<>(host.favorites)).apply();
            SearchFilterSheet.hapticToggle(starBtn, added);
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

        // 1. Unified Figure-1 Sheet Card:
        // Tall vertical Traditional Mongolian pillar on the left | full-height divider | right tier (Latin/Cyrillic/IPA) — horizontal divider — tall vertical definition
        String mongolianHead = field(e, "mongolian").trim();
        String trFormatted = TransliterationDisplay.format(host, field(e, "transliteration"));
        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        String ipaRaw = ReferenceDefinitions.ipa(e);

        int screenWidthDp = host.getResources().getConfiguration().screenWidthDp;
        int screenHeightDp = host.getResources().getConfiguration().screenHeightDp;
        int columnWidthPx = screenWidthDp >= 720 ? dp(680) : host.getResources().getDisplayMetrics().widthPixels;
        int cardTotalW = Math.max(dp(260), columnWidthPx - dp(36));
        int minRightW = Math.max(dp(196), (int) (cardTotalW * 0.56f));
        int maxRailW = Math.max(dp(84), cardTotalW - dp(26) - minRightW - dp(21));
        int defHeightDp = Math.max(320, Math.min(540, screenHeightDp - 290));
        int railHeightDp = Math.max(240, Math.min(480, screenHeightDp - 220));

        final boolean hasAudio = host.store.hasAudio(e);
        final boolean showVoiceImport = !hasAudio && BuildConfig.LITE && !ReferenceDefinitions.audioFile(e).isEmpty() && !host.store.voice.installed();
        final boolean showAudioBtn = hasAudio || showVoiceImport;

        OptionalNForms forms = OptionalNForms.get(e);
        View headMon = null;
        int desiredMonW = 0;
        if (forms != null) {
            OptionalNHead pair = new OptionalNHead(host, forms, 36, 56);
            if (pair.desiredWidth > maxRailW) {
                pair = new OptionalNHead(host, forms, 32, 48);
            }
            headMon = pair;
            desiredMonW = pair.desiredWidth;
        } else if (!mongolianHead.isEmpty()) {
            String[] words = mongolianHead.split("\\s+");
            int wordCount = words.length;
            int maxCols = wordCount <= 2 ? 1 : (wordCount <= 5 ? 2 : 3);
            int[] sizes = wordCount <= 3 ? new int[]{36, 32, 28, 24} : new int[]{32, 28, 25, 22};
            int railMaxH = dp(railHeightDp);
            VerticalTextView chosen = null;
            for (int i = 0; i < sizes.length; i++) {
                int sp = sizes[i];
                float gapDp = Math.max(8f, sp * 0.34f);
                VerticalTextView cand = VerticalTextView.createHeadRail(host, mongolianHead, sp, railHeightDp, maxCols, 6f, gapDp, 0.36f);
                chosen = cand;
                if (cand.getContentWidth() <= maxRailW && cand.getContentHeight() <= railMaxH) {
                    break;
                }
            }
            headMon = chosen;
            desiredMonW = (int) Math.ceil(chosen.getContentWidth());
        }

        LinearLayout sheetCard = host.cardContainer(content, 2);
        sheetCard.setOrientation(LinearLayout.HORIZONTAL);
        sheetCard.setBaselineAligned(false);
        sheetCard.setPadding(dp(12), dp(14), dp(14), dp(16));
        UiTheme.animateEnter(sheetCard);

        if (headMon != null) {
            FrameLayout leftRail = new FrameLayout(host);
            leftRail.setMinimumWidth(dp(56));
            int railSlotW = desiredMonW > maxRailW ? maxRailW : Math.max(dp(56), desiredMonW);
            if (desiredMonW > maxRailW) {
                HorizontalScrollView railScroll = new HorizontalScrollView(host);
                railScroll.setHorizontalScrollBarEnabled(false);
                railScroll.addView(headMon, new FrameLayout.LayoutParams(desiredMonW, -2));
                FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(maxRailW, -2);
                sLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                sLp.topMargin = dp(4);
                leftRail.addView(railScroll, sLp);
            } else {
                FrameLayout.LayoutParams mLp = new FrameLayout.LayoutParams(desiredMonW, -2);
                mLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                mLp.topMargin = dp(4);
                leftRail.addView(headMon, mLp);
            }
            sheetCard.addView(leftRail, new LinearLayout.LayoutParams(railSlotW, -1));

            View vDivider = new View(host);
            vDivider.setBackgroundColor(UiTheme.colors(host).HAIRLINE);
            LinearLayout.LayoutParams vDivLp = new LinearLayout.LayoutParams(dp(1), -1);
            vDivLp.setMargins(dp(8), dp(2), dp(12), dp(2));
            sheetCard.addView(vDivider, vDivLp);
        }

        LinearLayout rightCol = new LinearLayout(host);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.TOP);
        sheetCard.addView(rightCol, new LinearLayout.LayoutParams(0, -2, 1));

        // Top-right metadata block in natural language order: Latin -> Cyrillic -> [IPA]
        LinearLayout topMetaRow = new LinearLayout(host);
        topMetaRow.setOrientation(LinearLayout.HORIZONTAL);
        topMetaRow.setGravity(Gravity.TOP);

        TextView headTr = HorizontalSelection.create(host);
        headTr.setText(trFormatted);
        headTr.setTypeface(UiTheme.serif(host));
        headTr.setTextSize(19f);
        headTr.setLineSpacing(0, 1.15f);
        headTr.setTextColor(UiTheme.colors(host).INK);
        topMetaRow.addView(headTr, new LinearLayout.LayoutParams(0, -2, 1));

        if (showAudioBtn) {
            final ImageView audioBtn = new ImageView(host);
            audioBtn.setScaleType(ImageView.ScaleType.CENTER);
            audioBtn.setClickable(true);
            audioBtn.setFocusable(true);
            host.audio.styleDetailAudioButton(audioBtn, hasAudio, false);
            if (hasAudio) {
                audioBtn.setOnClickListener(v -> {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    host.audio.toggleEntryAudio(e, audioBtn, true);
                });
            } else {
                audioBtn.setOnClickListener(v -> host.settingsPage());
            }
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            abLp.leftMargin = dp(8);
            topMetaRow.addView(audioBtn, abLp);
        }
        rightCol.addView(topMetaRow, new LinearLayout.LayoutParams(-1, -2));

        if (!cyr.isEmpty()) {
            TextView cyrView = HorizontalSelection.create(host);
            cyrView.setText(cyr);
            cyrView.setTextSize(18f);
            cyrView.setLineSpacing(0, 1.15f);
            cyrView.setTypeface(Typeface.DEFAULT);
            cyrView.setTextColor(UiTheme.colors(host).INK_BODY);
            LinearLayout.LayoutParams cyrLp = new LinearLayout.LayoutParams(-1, -2);
            cyrLp.topMargin = dp(5);
            rightCol.addView(cyrView, cyrLp);
        }

        if (!ipaRaw.isEmpty()) {
            TextView ipaView = HorizontalSelection.create(host);
            ipaView.setText(PronunciationDisplay.format(ipaRaw));
            ipaView.setTypeface(UiTheme.serif(host));
            ipaView.setTextSize(16.5f);
            ipaView.setLineSpacing(0, 1.15f);
            ipaView.setTextColor(UiTheme.colors(host).INK_MUTED);
            LinearLayout.LayoutParams ipaLp = new LinearLayout.LayoutParams(-1, -2);
            ipaLp.topMargin = dp(5);
            rightCol.addView(ipaView, ipaLp);
        }

        View hDivider = UiTheme.hairline(host);
        LinearLayout.LayoutParams hDivLp = new LinearLayout.LayoutParams(-1, dp(1));
        hDivLp.setMargins(0, dp(12), 0, dp(8));
        rightCol.addView(hDivider, hDivLp);

        LinearLayout defHeader = new LinearLayout(host);
        defHeader.setGravity(Gravity.CENTER_VERTICAL);
        defHeader.setPadding(0, 0, 0, dp(4));
        TextView defTitle = new TextView(host);
        defTitle.setText(tr("释义与例句"));
        defTitle.setTextSize(11);
        defTitle.setLetterSpacing(0.08f);
        defTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        defTitle.setTextColor(UiTheme.colors(host).INK_MUTED);
        defHeader.addView(defTitle, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView swipeHint = new TextView(host);
        swipeHint.setTextSize(12);
        swipeHint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        swipeHint.setTextColor(UiTheme.colors(host).INK_SECONDARY);
        swipeHint.setVisibility(View.GONE);
        defHeader.addView(swipeHint);
        rightCol.addView(defHeader, new LinearLayout.LayoutParams(-1, -2));

        final HorizontalScrollView panel = new HorizontalScrollView(host);
        panel.setHorizontalScrollBarEnabled(true);
        panel.setPadding(0, dp(2), dp(2), dp(4));
        final VerticalTextView defView = new VerticalTextView(host, field(e, "definition"), 20, defHeightDp, true)
                .setTrimHeight(96)
                .annotate(e);
        String activeQuery = host.results == null ? "" : host.results.currentQuery();
        if (!activeQuery.trim().isEmpty()) {
            int[] hit = SearchRules.findDefinitionMatch(
                    defView.source,
                    activeQuery,
                    host.results.currentScope(),
                    host.results.currentIgnoreCase(),
                    host.results.currentFuzzy()
            );
            if (hit != null) defView.highlightRange(hit[0], hit[1]);
        }
        panel.addView(defView, new ViewGroup.LayoutParams(-2, -2));
        String forward = tr("← 左滑查看更多");
        String backward = tr("右滑查看前文 →");
        String both = tr("← 左右滑动 →");
        Runnable updateHint = () -> {
            boolean next = panel.canScrollHorizontally(1);
            boolean prev = panel.canScrollHorizontally(-1);
            swipeHint.setVisibility(next || prev ? View.VISIBLE : View.GONE);
            String hint = next ? (prev ? both : forward) : backward;
            if (!hint.contentEquals(swipeHint.getText())) swipeHint.setText(hint);
        };
        panel.setOnScrollChangeListener((v, x, y, oldX, oldY) -> updateHint.run());
        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateHint.run());
        panel.post(() -> {
            float hlX = defView.getHighlightX();
            if (hlX >= 0f) {
                panel.scrollTo(Math.max(0, Math.round(hlX - panel.getWidth() * 0.3f)), 0);
            }
        });
        rightCol.addView(panel, new LinearLayout.LayoutParams(-1, -2));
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
