package org.example.mongoldictionary;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class HomeScreen extends DictionaryScreen {
    HomeScreen(MainActivity host) { super(host); }

    private static final int PAGE_SIZE = 200;
    private final List<JSONObject> visible = new ArrayList<>();
    private EditText search;
    private TextView count;
    private ListView list;
    private Button loadMoreButton;
    private LinearLayout favoritesChip;
    private ImageView favoritesStar;
    private TextView favoritesLabel, clearHistoryButton;
    private boolean onlyFavorites = false, lastRefreshStars = false;
    private String query = "", lastRefreshQuery = null;
    boolean searching = false, ignoreCase = false, fuzzy = true, drawerOpen = false;
    private int scope = 0, matchMode = 3, resultPosition = 0, resultTop = 0, searchLimit = PAGE_SIZE;
    private SearchFilterSheet filterDrawer;
    private View filterDrawerHolder;
    private LinearLayout filterTrigger, filterTriggerPill;
    private ImageView filterTriggerIcon;
    private TextView activeSummaryText;
    ImageButton startupMenu;

    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService searchWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int searchGeneration;

    void cancel() {
        searchGeneration++;
        searchHandler.removeCallbacksAndMessages(null);
    }

    void destroy() {
        cancel();
        searchWorker.shutdownNow();
    }

    void restore(Bundle state) {
        if (state != null) {
            query = state.getString("query", "");
            onlyFavorites = state.getBoolean("favorites");
        }
        SharedPreferences options = host.getSharedPreferences("ui", host.MODE_PRIVATE);
        scope = options.getInt("scope", 0);
        // Older versions exposed definition-only search (4). Chinese is covered by all fields.
        if (scope < 0 || scope > 3) {
            scope = 0;
            matchMode = 3;
            options.edit().putInt("scope", 0).putInt("match", 3).apply();
        } else {
            matchMode = scope == 0 ? 3 : options.getInt("match", 3);
            if (matchMode < 0 || matchMode > 3) matchMode = 3;
        }
        ignoreCase = false;
        fuzzy = options.getBoolean("fuzzyTransliteration", true);
        if (state != null) {
            searching = state.getBoolean("searching");
            resultPosition = state.getInt("resultPosition");
            resultTop = state.getInt("resultTop");
            searchLimit = state.getInt("searchLimit", PAGE_SIZE);
        }
    }

    private void rememberScroll() {
        if (list.getChildAt(0) == null) return;
        resultPosition = list.getFirstVisiblePosition();
        // ListView.setSelectionFromTop takes an offset relative to list padding.
        resultTop = list.getChildAt(0).getTop() - list.getPaddingTop();
    }

    void save(Bundle out) {
        if (!host.details && !host.settingsOpen) rememberScroll();
        out.putInt("searchLimit", searchLimit);
        out.putBoolean("searching", searching);
        out.putInt("resultPosition", resultPosition);
        out.putInt("resultTop", resultTop);
        out.putString("query", query);
        out.putBoolean("favorites", onlyFavorites);
    }

    private void updateSearchHint() {
        switch (scope) {
            case 1: search.setHint(tr("搜传统蒙古文")); break;
            case 2: search.setHint(tr("搜转写字母")); break;
            case 3: search.setHint(tr("搜西里尔蒙古文")); break;
            default: search.setHint(tr("搜蒙文、转写或中文"));
        }
    }

    void show() {
        host.audio.stopAudio();
        host.details = false;
        host.settingsOpen = false;
        host.shell();

        LinearLayout topBar = new LinearLayout(host);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        host.root.addView(topBar, new LinearLayout.LayoutParams(-1, dp(48)));
        startupMenu = new ImageButton(host);
        startupMenu.setImageResource(R.drawable.ic_menu);
        startupMenu.setColorFilter(UiTheme.colors(host).INK);
        startupMenu.setScaleType(ImageView.ScaleType.CENTER);
        startupMenu.setPadding(0, 0, dp(16), 0);
        startupMenu.setContentDescription(tr("设置"));
        startupMenu.setBackground(UiTheme.rippleGhost(host, 20));
        startupMenu.setElevation(0);
        startupMenu.setOnClickListener(v -> host.settingsPage());
        startupMenu.setEnabled(host.loaded);
        topBar.addView(startupMenu, new LinearLayout.LayoutParams(dp(44), dp(44)));
        topBar.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1));

        favoritesChip = new LinearLayout(host);
        favoritesChip.setOrientation(LinearLayout.HORIZONTAL);
        favoritesChip.setGravity(Gravity.CENTER);
        favoritesChip.setMinimumHeight(dp(40));
        favoritesChip.setPadding(dp(12), 0, dp(12), 0);
        favoritesChip.setClickable(true);
        favoritesChip.setFocusable(true);
        favoritesChip.setOnClickListener(v -> {
            onlyFavorites = !onlyFavorites;
            resultPosition = 0;
            resultTop = 0;
            searchLimit = PAGE_SIZE;
            refresh();
        });
        favoritesStar = new ImageView(host);
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        starLp.rightMargin = dp(6);
        favoritesChip.addView(favoritesStar, starLp);
        favoritesLabel = new TextView(host);
        favoritesLabel.setTextSize(13);
        favoritesLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        favoritesChip.addView(favoritesLabel, new LinearLayout.LayoutParams(-2, -2));
        topBar.addView(favoritesChip, new LinearLayout.LayoutParams(-2, dp(40)));

        // Collapsible Swiss Editorial Masthead
        final LinearLayout landing = new LinearLayout(host);
        landing.setOrientation(LinearLayout.VERTICAL);
        landing.setGravity(Gravity.CENTER_HORIZONTAL);
        host.root.addView(landing);

        HomeWordmark wordmark = new HomeWordmark(host);
        LinearLayout.LayoutParams wmLp = new LinearLayout.LayoutParams(-1, dp(92));
        wmLp.topMargin = dp(Math.max(8, Math.min(24, host.getResources().getConfiguration().screenHeightDp / 34)));
        landing.addView(wordmark, wmLp);

        TextView title = new TextView(host);
        title.setText(R.string.dictionary_title);
        title.setTextSize(26);
        title.setTextColor(UiTheme.colors(host).INK);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(UiTheme.serif(host));
        title.setPadding(0, dp(6), 0, dp(20));
        landing.addView(title);
        landing.setVisibility(searching ? View.GONE : View.VISIBLE);

        // Architectural Flat Search Field
        final LinearLayout searchBar = new LinearLayout(host);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(UiTheme.card(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD));
        searchBar.setPadding(dp(14), 0, dp(4), 0);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, dp(52));
        sbLp.topMargin = dp(2);
        host.root.addView(searchBar, sbLp);

        ImageView searchIcon = new ImageView(host);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setColorFilter(UiTheme.colors(host).INK);
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconLp.rightMargin = dp(10);
        searchBar.addView(searchIcon, iconLp);

        search = new EditText(host);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(UiTheme.colors(host).INK);
        search.setHintTextColor(UiTheme.colors(host).INK_MUTED);
        updateSearchHint();
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setContentDescription(tr("搜索词条"));
        search.setText(query);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBar.addView(search, new LinearLayout.LayoutParams(0, dp(50), 1));

        ImageView clear = new ImageView(host);
        clear.setImageResource(R.drawable.ic_close);
        clear.setColorFilter(UiTheme.colors(host).INK);
        clear.setScaleType(ImageView.ScaleType.CENTER);
        clear.setContentDescription(tr("清空搜索"));
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        clear.setBackground(UiTheme.rippleGhost(host, 20));
        clear.setClickable(true);
        clear.setFocusable(true);
        clear.setOnClickListener(v -> search.setText(""));
        searchBar.addView(clear, new LinearLayout.LayoutParams(dp(36), dp(44)));

        filterTrigger = new LinearLayout(host);
        filterTrigger.setOrientation(LinearLayout.HORIZONTAL);
        filterTrigger.setGravity(Gravity.CENTER);
        filterTrigger.setMinimumWidth(dp(42));
        filterTrigger.setMinimumHeight(dp(44));
        filterTrigger.setPadding(dp(2), 0, dp(2), 0);
        filterTrigger.setClickable(true);
        filterTrigger.setFocusable(true);
        filterTrigger.setContentDescription(tr("搜索筛选"));
        filterTrigger.setOnClickListener(v -> filters());

        filterTriggerPill = new LinearLayout(host);
        filterTriggerPill.setOrientation(LinearLayout.HORIZONTAL);
        filterTriggerPill.setGravity(Gravity.CENTER);
        filterTriggerPill.setMinimumHeight(dp(34));
        filterTrigger.addView(filterTriggerPill, new LinearLayout.LayoutParams(-2, -2));

        filterTriggerIcon = new ImageView(host);
        filterTriggerIcon.setImageResource(R.drawable.ic_settings_controls);
        filterTriggerIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        filterTriggerIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        filterTriggerPill.addView(filterTriggerIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));

        activeSummaryText = new TextView(host);
        activeSummaryText.setTextSize(12f);
        activeSummaryText.setSingleLine(true);
        activeSummaryText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        activeSummaryText.setTextColor(UiTheme.colors(host).SURFACE);
        activeSummaryText.setVisibility(View.GONE);
        LinearLayout.LayoutParams astLp = new LinearLayout.LayoutParams(-2, -2);
        astLp.leftMargin = dp(5);
        filterTriggerPill.addView(activeSummaryText, astLp);

        searchBar.addView(filterTrigger, new LinearLayout.LayoutParams(-2, dp(44)));

        // Expandable single-copy inline filter drawer directly beneath the search bar
        filterDrawer = SearchFilterSheet.createInline(host, scope, matchMode, fuzzy, (field, mode, ambiguous) -> {
            scope = field; matchMode = mode; fuzzy = ambiguous;
            saveSearchOptions();
            refresh();
        });
        filterDrawerHolder = filterDrawer.root;
        filterDrawerHolder.setVisibility(drawerOpen ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams fdLp = new LinearLayout.LayoutParams(-1, -2);
        fdLp.topMargin = dp(8);
        host.root.addView(filterDrawerHolder, fdLp);

        // Editorial Section Header Row (Recent / Saved / Result count + Clear History)
        LinearLayout statusRow = new LinearLayout(host);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(2), dp(6), dp(2), dp(6));
        host.root.addView(statusRow);

        count = new TextView(host);
        count.setTextSize(12);
        count.setLetterSpacing(0.06f);
        count.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        count.setTextColor(UiTheme.colors(host).INK_MUTED);
        statusRow.addView(count, new LinearLayout.LayoutParams(0, -2, 1));

        clearHistoryButton = new TextView(host);
        clearHistoryButton.setText(tr("清空历史"));
        clearHistoryButton.setTextSize(12);
        clearHistoryButton.setGravity(Gravity.CENTER_VERTICAL);
        clearHistoryButton.setMinHeight(dp(40));
        clearHistoryButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clearHistoryButton.setTextColor(UiTheme.colors(host).INK_SECONDARY);
        clearHistoryButton.setPadding(dp(10), 0, dp(4), 0);
        clearHistoryButton.setBackground(UiTheme.rippleGhost(host, 8));
        clearHistoryButton.setVisibility(View.GONE);
        clearHistoryButton.setOnClickListener(v -> host.clearHistory());
        statusRow.addView(clearHistoryButton);

        // Card-Styled Entry ListView
        list = new ListView(host);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(8));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, dp(2), 0, dp(12));
        host.root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        loadMoreButton = new Button(host);
        loadMoreButton.setAllCaps(false);
        loadMoreButton.setText(tr("加载更多结果"));
        loadMoreButton.setTextSize(14);
        loadMoreButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        loadMoreButton.setTextColor(UiTheme.colors(host).INK);
        loadMoreButton.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER_STRONG, UiTheme.RADIUS_CARD, false));
        loadMoreButton.setStateListAnimator(null);
        loadMoreButton.setVisibility(View.GONE);
        loadMoreButton.setOnClickListener(v -> {
            rememberScroll();
            searchLimit += PAGE_SIZE;
            refresh();
        });
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(-1, dp(46));
        moreLp.setMargins(0, dp(6), 0, dp(4));
        host.root.addView(loadMoreButton, moreLp);

        list.setOnItemClickListener((parent, view, position, id) -> {
            rememberScroll();
            host.hideKeyboard();
            host.detailScreen.detail(visible.get(position));
        });

        search.setOnFocusChangeListener((v, focus) -> {
            searchBar.setBackground(focus
                ? UiTheme.cardStroke(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER_STRONG, 1.5f, UiTheme.RADIUS_CARD)
                : UiTheme.card(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD));
            if (focus) {
                searching = true;
                landing.setVisibility(View.GONE);
            }
        });
        host.root.setFocusableInTouchMode(true);
        if (!searching) host.root.requestFocus();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void afterTextChanged(Editable e) {}
            public void onTextChanged(CharSequence s, int st, int before, int c) {
                query = s.toString();
                clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                resultPosition = 0;
                resultTop = 0;
                searchLimit = PAGE_SIZE;
                refresh();
            }
        });
        search.setOnEditorActionListener((v, id, event) -> { host.hideKeyboard(); return true; });
        refresh();
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    private void saveSearchOptions() {
        updateSearchHint();
        if (scope == 0) matchMode = 3;
        host.getSharedPreferences("ui", host.MODE_PRIVATE).edit()
            .putInt("scope", scope).putInt("match", matchMode)
            .putBoolean("ignoreCase", ignoreCase).putBoolean("fuzzyTransliteration", fuzzy).apply();
        resultPosition = 0;
        resultTop = 0;
    }

    private void toggleDrawer(boolean open) {
        if (drawerOpen == open) return;
        drawerOpen = open;
        if (filterDrawerHolder != null) {
            if (host.root.isAttachedToWindow()) {
                android.transition.TransitionSet tr = new android.transition.TransitionSet()
                    .setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
                tr.addTransition(new android.transition.Fade(android.transition.Fade.OUT).setDuration(100));
                tr.addTransition(new android.transition.ChangeBounds().setDuration(165));
                tr.addTransition(new android.transition.Fade(android.transition.Fade.IN).setDuration(135));
                tr.setInterpolator(new android.view.animation.DecelerateInterpolator(2.0f));
                tr.excludeTarget(filterTrigger, true);
                tr.excludeChildren(filterTrigger, true);
                tr.excludeChildren(search, true);
                tr.excludeChildren(list, true);
                android.transition.TransitionManager.beginDelayedTransition(host.root, tr);
            }
            filterDrawerHolder.setVisibility(open ? View.VISIBLE : View.GONE);
            if (open && filterDrawer != null) filterDrawer.sync(scope, matchMode, fuzzy, false);
        }
        updateQuickFilterBar();
    }

    private View filters() {
        boolean next = !drawerOpen;
        SearchFilterSheet.hapticToggle(filterTrigger, next);
        toggleDrawer(next);
        return filterDrawerHolder;
    }

    private void updateQuickFilterBar() {
        if (filterTrigger == null || filterTriggerPill == null || filterTriggerIcon == null || activeSummaryText == null) return;

        boolean ascii = TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(host));
        StringBuilder suffix = new StringBuilder();
        if (scope == 1) suffix.append("\u182e\u1823\u1829\u182d\u1823\u182f");
        else if (scope == 2) suffix.append(ascii ? "mongGol" : "mong\u0263ol");
        else if (scope == 3) suffix.append("\u043c\u043e\u043d\u0433\u043e\u043b");

        if (scope != 0 && matchMode != 3) {
            if (suffix.length() > 0) suffix.append(" · ");
            suffix.append(matchMode == 0 ? tr("开头") : matchMode == 1 ? tr("整词") : tr("结尾"));
        }
        if ((scope == 0 || scope == 2) && !fuzzy) {
            if (suffix.length() > 0) suffix.append(" · ");
            suffix.append(tr("严拼"));
        }

        boolean isCustom = suffix.length() > 0;
        LinearLayout.LayoutParams iconLp = (LinearLayout.LayoutParams) filterTriggerIcon.getLayoutParams();
        int targetIconDim = dp(isCustom ? 14 : 20);
        int targetPadH = dp(isCustom ? 10 : 9);
        int targetPadV = dp(isCustom ? 4 : 7);
        if (isCustom) {
            if (activeSummaryText.getVisibility() != View.VISIBLE) activeSummaryText.setVisibility(View.VISIBLE);
            String summary = suffix.toString();
            if (!summary.equals(activeSummaryText.getText().toString())) {
                activeSummaryText.setText(DictionaryFont.apply(host, summary));
            }
            filterTriggerIcon.setColorFilter(UiTheme.colors(host).SURFACE);
            filterTriggerPill.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 17, true));
        } else {
            if (activeSummaryText.getVisibility() != View.GONE) activeSummaryText.setVisibility(View.GONE);
            filterTriggerIcon.setColorFilter(UiTheme.colors(host).INK);
            filterTriggerPill.setBackground(drawerOpen
                ? UiTheme.rounded(host, UiTheme.colors(host).SURFACE_SUBTLE, 10)
                : UiTheme.rippleGhost(host, 18));
        }
        if (filterTriggerPill.getPaddingLeft() != targetPadH || filterTriggerPill.getPaddingTop() != targetPadV) {
            filterTriggerPill.setPadding(targetPadH, targetPadV, targetPadH, targetPadV);
        }
        if (iconLp.width != targetIconDim || iconLp.height != targetIconDim) {
            iconLp.width = targetIconDim;
            iconLp.height = targetIconDim;
            filterTriggerIcon.setLayoutParams(iconLp);
        }
    }

    private void updateFavoritesChip() {
        if (favoritesChip == null || favoritesStar == null || favoritesLabel == null) return;
        int fg = onlyFavorites ? UiTheme.colors(host).SURFACE : UiTheme.colors(host).INK_SECONDARY;
        favoritesStar.setImageResource(onlyFavorites ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
        favoritesStar.setColorFilter(fg);
        favoritesLabel.setText(tr("收藏生词") + " " + host.favorites.size());
        favoritesLabel.setTextColor(fg);
        favoritesChip.setBackground(UiTheme.ripplePill(
            host,
            onlyFavorites ? UiTheme.colors(host).SURFACE_ACTIVE : UiTheme.colors(host).SURFACE,
            onlyFavorites ? 0 : UiTheme.colors(host).BORDER,
            20,
            onlyFavorites
        ));
    }

    private static final class RowItem {
        final String translit, mongolian, cyrillic, ipa, definition;
        final boolean starred, hasAudio;
        RowItem(String translit, String mongolian, String cyrillic, String ipa, String definition, boolean starred, boolean hasAudio) {
            this.translit = translit;
            this.mongolian = mongolian;
            this.cyrillic = cyrillic;
            this.ipa = ipa;
            this.definition = definition;
            this.starred = starred;
            this.hasAudio = hasAudio;
        }
    }

    static String listMongolianHead(JSONObject e) {
        String mon = e.optString("mongolian", "").trim();
        OptionalNForms forms = OptionalNForms.get(e);
        if (forms != null && !mon.isEmpty() && !mon.contains("(᠊ᠨ)") && !mon.contains("（᠊ᠨ）")) {
            return mon + "(᠊ᠨ)";
        }
        return mon;
    }

    private RowItem buildRowItem(JSONObject e, Set<String> stars) {
        String trText = TransliterationDisplay.format(host, field(e, "transliteration"));
        String mon = listMongolianHead(e);
        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        String ipaRaw = ReferenceDefinitions.ipa(e);
        String ipaFormatted = ipaRaw.isEmpty() ? "" : PronunciationDisplay.format(ipaRaw);
        String def = field(e, "definition").replace("\n", " ").trim();
        boolean hasAudio = host.store.hasAudio(e);
        return new RowItem(trText, mon, cyr, ipaFormatted, def, stars.contains(key(e)), hasAudio);
    }

    private static final class RowHolder {
        FrameLayout railSlot;
        View vDivider, hDivider;
        TextView headword, cyrillic, ipa, definition;
        ImageView star, audioBtn;
        String boundRailKey;
    }

    private int listRailWidthLimitPx() {
        int screenW = host.getResources().getDisplayMetrics().widthPixels;
        return Math.min(dp(138), Math.max(dp(84), (int) (screenW * 0.36f)));
    }

    private void bindListHeadRail(RowHolder h, String mon) {
        if (mon.isEmpty()) {
            h.railSlot.setVisibility(View.GONE);
            h.vDivider.setVisibility(View.GONE);
            h.boundRailKey = null;
            return;
        }
        h.railSlot.setVisibility(View.VISIBLE);
        h.vDivider.setVisibility(View.VISIBLE);
        int maxRailW = listRailWidthLimitPx();
        String cacheKey = mon + "|" + maxRailW;
        if (cacheKey.equals(h.boundRailKey)) return;
        h.boundRailKey = cacheKey;

        String[] words = mon.split("\\s+");
        int wordCount = words.length;
        int maxCols = wordCount <= 1 ? 1 : (wordCount <= 3 ? 2 : 3);
        int maxH = dp(148);
        int[] sizes;
        if (wordCount <= 1) sizes = new int[]{38, 34, 30, 26, 22};
        else if (wordCount == 2) sizes = new int[]{32, 28, 24, 20};
        else if (wordCount == 3) sizes = new int[]{26, 23, 20, 18};
        else if (wordCount <= 5) sizes = new int[]{22, 20, 18, 16};
        else sizes = new int[]{20, 18, 16};

        VerticalTextView chosen = null;
        for (int i = 0; i < sizes.length; i++) {
            int sp = sizes[i];
            float gapDp = Math.max(5f, sp * 0.28f);
            VerticalTextView cand = VerticalTextView.createHeadRail(host, mon, sp, 136, maxCols, 4f, gapDp, 0.32f)
                    .setInteractive(false)
                    .setCenterVertically(true);
            chosen = cand;
            if (cand.getContentWidth() <= maxRailW && cand.getContentHeight() <= maxH) {
                break;
            }
        }
        h.railSlot.removeAllViews();
        if (chosen != null) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    (int) Math.ceil(chosen.getContentWidth()),
                    (int) Math.ceil(chosen.getContentHeight()));
            lp.gravity = Gravity.CENTER;
            h.railSlot.addView(chosen, lp);
        }
    }

    private void bindList(List<JSONObject> rows, List<RowItem> items) {
        visible.clear();
        visible.addAll(rows);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int pos) { return items.get(pos); }
            @Override public long getItemId(int pos) { return pos; }
            @Override public View getView(int pos, View convertView, ViewGroup parent) {
                RowHolder h;
                if (convertView == null) {
                    LinearLayout card = new LinearLayout(host);
                    card.setOrientation(LinearLayout.HORIZONTAL);
                    card.setBaselineAligned(false);
                    card.setPadding(dp(10), dp(11), dp(14), dp(11));
                    card.setBackground(UiTheme.rippleCard(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD, false));

                    h = new RowHolder();
                    h.railSlot = new FrameLayout(host);
                    h.railSlot.setMinimumWidth(dp(54));
                    h.railSlot.setFocusable(false);
                    h.railSlot.setClickable(false);
                    card.addView(h.railSlot, new LinearLayout.LayoutParams(-2, -1));

                    h.vDivider = new View(host);
                    h.vDivider.setBackgroundColor(UiTheme.colors(host).HAIRLINE);
                    LinearLayout.LayoutParams vDivLp = new LinearLayout.LayoutParams(dp(1), -1);
                    vDivLp.setMargins(dp(8), dp(2), dp(12), dp(2));
                    card.addView(h.vDivider, vDivLp);

                    LinearLayout rightCol = new LinearLayout(host);
                    rightCol.setOrientation(LinearLayout.VERTICAL);
                    rightCol.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(rightCol, new LinearLayout.LayoutParams(0, -2, 1));

                    LinearLayout topRow = new LinearLayout(host);
                    topRow.setOrientation(LinearLayout.HORIZONTAL);
                    topRow.setGravity(Gravity.TOP);
                    rightCol.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

                    h.headword = new TextView(host);
                    h.headword.setTextSize(16);
                    h.headword.setTypeface(UiTheme.serif(host));
                    h.headword.setLineSpacing(0, 1.15f);
                    h.headword.setTextColor(UiTheme.colors(host).INK);
                    h.headword.setMaxLines(2);
                    h.headword.setEllipsize(TextUtils.TruncateAt.END);
                    topRow.addView(h.headword, new LinearLayout.LayoutParams(0, -2, 1));

                    h.star = new ImageView(host);
                    h.star.setImageResource(R.drawable.ic_star_filled);
                    h.star.setColorFilter(UiTheme.colors(host).INK);
                    h.star.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    h.star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    LinearLayout.LayoutParams rowStarLp = new LinearLayout.LayoutParams(dp(14), dp(14));
                    rowStarLp.topMargin = dp(3);
                    rowStarLp.leftMargin = dp(8);
                    rowStarLp.rightMargin = dp(2);
                    topRow.addView(h.star, rowStarLp);

                    h.audioBtn = new ImageView(host);
                    h.audioBtn.setScaleType(ImageView.ScaleType.CENTER);
                    h.audioBtn.setContentDescription(tr("朗读词条"));
                    h.audioBtn.setFocusable(false);
                    h.audioBtn.setFocusableInTouchMode(false);
                    h.audioBtn.setClickable(true);
                    LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(dp(32), dp(32));
                    aLp.leftMargin = dp(4);
                    topRow.addView(h.audioBtn, aLp);

                    h.cyrillic = new TextView(host);
                    h.cyrillic.setTextSize(14);
                    h.cyrillic.setTypeface(Typeface.DEFAULT);
                    h.cyrillic.setTextColor(UiTheme.colors(host).INK_SECONDARY);
                    h.cyrillic.setMaxLines(2);
                    h.cyrillic.setEllipsize(TextUtils.TruncateAt.END);
                    h.cyrillic.setPadding(0, dp(3), 0, 0);
                    rightCol.addView(h.cyrillic, new LinearLayout.LayoutParams(-1, -2));

                    h.ipa = new TextView(host);
                    h.ipa.setTextSize(13.5f);
                    h.ipa.setTypeface(UiTheme.serif(host));
                    h.ipa.setTextColor(UiTheme.colors(host).INK_MUTED);
                    h.ipa.setMaxLines(2);
                    h.ipa.setEllipsize(TextUtils.TruncateAt.END);
                    h.ipa.setPadding(0, dp(2), 0, 0);
                    rightCol.addView(h.ipa, new LinearLayout.LayoutParams(-1, -2));

                    h.hDivider = UiTheme.hairline(host);
                    LinearLayout.LayoutParams hDivLp = new LinearLayout.LayoutParams(-1, dp(1));
                    hDivLp.setMargins(0, dp(8), 0, dp(7));
                    rightCol.addView(h.hDivider, hDivLp);

                    h.definition = new TextView(host);
                    h.definition.setTextSize(14);
                    h.definition.setTextColor(UiTheme.colors(host).INK_BODY);
                    h.definition.setLineSpacing(0, 1.38f);
                    h.definition.setMaxLines(2);
                    h.definition.setEllipsize(TextUtils.TruncateAt.END);
                    rightCol.addView(h.definition, new LinearLayout.LayoutParams(-1, -2));

                    card.setTag(h);
                    convertView = card;
                } else {
                    h = (RowHolder) convertView.getTag();
                }

                final JSONObject entry = rows.get(pos);
                RowItem item = items.get(pos);

                bindListHeadRail(h, item.mongolian);
                h.headword.setText(item.translit);

                h.star.setVisibility(item.starred ? View.VISIBLE : View.GONE);

                if (item.hasAudio) {
                    boolean playingThis = key(entry).equals(host.audio.activeAudioEntryId);
                    host.audio.styleListAudioButton(h.audioBtn, playingThis);
                    h.audioBtn.setVisibility(View.VISIBLE);
                    h.audioBtn.setOnClickListener(v -> host.audio.toggleEntryAudio(entry, h.audioBtn, false));
                } else {
                    h.audioBtn.setVisibility(View.GONE);
                    h.audioBtn.setOnClickListener(null);
                }

                if (item.cyrillic.isEmpty()) {
                    h.cyrillic.setVisibility(View.GONE);
                } else {
                    h.cyrillic.setText(item.cyrillic);
                    h.cyrillic.setVisibility(View.VISIBLE);
                }

                if (item.ipa.isEmpty()) {
                    h.ipa.setVisibility(View.GONE);
                } else {
                    h.ipa.setText(item.ipa);
                    h.ipa.setVisibility(View.VISIBLE);
                }

                if (item.definition.isEmpty()) {
                    h.hDivider.setVisibility(View.GONE);
                    h.definition.setVisibility(View.GONE);
                } else {
                    h.hDivider.setVisibility(View.VISIBLE);
                    h.definition.setText(DictionaryFont.apply(host, item.definition));
                    h.definition.setVisibility(View.VISIBLE);
                }
                return convertView;
            }
        });
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    void refresh() {
        updateFavoritesChip();
        updateQuickFilterBar();

        final int generation = ++searchGeneration;
        searchHandler.removeCallbacksAndMessages(null);
        final String requested = query;
        final int selectedScope = scope, selectedMode = matchMode, limit = searchLimit;
        final boolean folded = selectedScope == 3;
        final boolean foldCyrillic = selectedScope == 0 || selectedScope == 3;
        final boolean ambiguous = (selectedScope == 0 || selectedScope == 2) && fuzzy;
        final boolean starsOnly = onlyFavorites;
        final Set<String> stars = new HashSet<>(host.favorites);
        final List<String> recentIds = new ArrayList<>(host.history);
        final List<JSONObject> snapshot = host.entries;

        if (!host.loaded) {
            lastRefreshQuery = null;
            visible.clear();
            list.setAdapter(null);
            if (loadMoreButton != null) loadMoreButton.setVisibility(View.GONE);
            if (clearHistoryButton != null) clearHistoryButton.setVisibility(View.GONE);
            count.setText(tr("正在准备离线词库…"));
            return;
        }

        boolean keepCurrentList = lastRefreshQuery != null
            && !requested.trim().isEmpty()
            && requested.equals(lastRefreshQuery)
            && starsOnly == lastRefreshStars;
        lastRefreshQuery = requested;
        lastRefreshStars = starsOnly;
        if (!keepCurrentList) {
            visible.clear();
            list.setAdapter(null);
        }

        if (requested.trim().isEmpty()) {
            if (loadMoreButton != null) loadMoreButton.setVisibility(View.GONE);
            if (starsOnly) {
                if (clearHistoryButton != null) clearHistoryButton.setVisibility(View.GONE);
                searchWorker.execute(() -> {
                    List<JSONObject> favRows = new ArrayList<>();
                    List<RowItem> items = new ArrayList<>();
                    Map<String, JSONObject> byId = snapshot instanceof IndexedDictionary ? ((IndexedDictionary) snapshot).byId() : null;
                    for (String id : stars) {
                        if (generation != searchGeneration) return;
                        JSONObject e = byId != null ? byId.get(id) : host.findById(id);
                        if (e != null) { favRows.add(e); items.add(buildRowItem(e, stars)); }
                    }
                    host.runOnUiThread(() -> {
                        if (generation != searchGeneration || host.isFinishing() || host.isDestroyed()) return;
                        count.setText(favRows.isEmpty() ? tr("还没有收藏词条。") : tr("收藏生词：") + favRows.size() + tr(" 条"));
                        bindList(favRows, items);
                    });
                });
                return;
            }
            if (recentIds.isEmpty()) {
                visible.clear();
                list.setAdapter(null);
                if (clearHistoryButton != null) clearHistoryButton.setVisibility(View.GONE);
                count.setText("");
                return;
            }
            searchWorker.execute(() -> {
                List<JSONObject> histRows = new ArrayList<>();
                List<RowItem> items = new ArrayList<>();
                Map<String, JSONObject> byId = snapshot instanceof IndexedDictionary ? ((IndexedDictionary) snapshot).byId() : null;
                for (String id : recentIds) {
                    if (generation != searchGeneration) return;
                    JSONObject e = byId != null ? byId.get(id) : host.findById(id);
                    if (e != null) { histRows.add(e); items.add(buildRowItem(e, stars)); }
                }
                host.runOnUiThread(() -> {
                    if (generation != searchGeneration || host.isFinishing() || host.isDestroyed()) return;
                    count.setText(histRows.isEmpty() ? "" : tr("最近查词"));
                    if (clearHistoryButton != null) clearHistoryButton.setVisibility(histRows.isEmpty() ? View.GONE : View.VISIBLE);
                    bindList(histRows, items);
                });
            });
            return;
        }

        if (clearHistoryButton != null) clearHistoryButton.setVisibility(View.GONE);
        count.setText("…");
        searchHandler.postDelayed(() -> searchWorker.execute(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            List<JSONObject> matches = new ArrayList<>();
            List<RowItem> items = new ArrayList<>();
            boolean hasMore = false;
            if (snapshot instanceof IndexedDictionary) {
                IndexedDictionary.SearchPage page = ((IndexedDictionary) snapshot).searchPage(
                    requested, selectedScope, selectedMode, folded, ambiguous, foldCyrillic, stars, starsOnly, limit, () -> generation != searchGeneration);
                hasMore = page.hasMore;
                for (JSONObject e : page.items) {
                    if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                    matches.add(e);
                    items.add(buildRowItem(e, stars));
                }
            } else {
                for (JSONObject e : snapshot) {
                    if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                    if ((!starsOnly || stars.contains(key(e))) && SearchRules.matches(e, requested, selectedScope, selectedMode, folded, ambiguous, foldCyrillic)) {
                        if (matches.size() >= limit) { hasMore = true; break; }
                        matches.add(e);
                        items.add(buildRowItem(e, stars));
                    }
                }
            }
            final boolean more = hasMore;
            android.util.Log.i("DictionaryPerf", "search_ms=" + (android.os.SystemClock.elapsedRealtime() - started) + " count=" + matches.size() + " more=" + more);
            host.runOnUiThread(() -> {
                if (generation != searchGeneration || host.isFinishing() || host.isDestroyed()) return;
                count.setText(matches.isEmpty() ? tr("没有匹配词条。") : (more ? matches.size() + "+ " : matches.size()) + tr(" 条结果"));
                if (loadMoreButton != null) loadMoreButton.setVisibility(more ? View.VISIBLE : View.GONE);
                bindList(matches, items);
            });
        }), 120);
    }

}
