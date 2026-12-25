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
    private LinearLayout topBar;
    private boolean moreAvailable;
    private List<RowItem> boundItems;
    private LinearLayout favoritesChip, emptyFavoritesBox;
    private TextView emptyFavoritesMsg;
    private ImageView favoritesStar;
    private TextView favoritesLabel, clearHistoryButton;
    private boolean onlyFavorites = false, lastRefreshStars = false;
    private String query = "", lastRefreshQuery = null;
    boolean searching = false, ignoreCase = false, fuzzy = true, drawerOpen = false;
    private int scope = 0, matchMode = 3, resultPosition = 0, resultTop = 0, searchLimit = PAGE_SIZE;

    boolean isDrawerOpen() { return drawerOpen; }
    void closeDrawer() { if (drawerOpen) toggleDrawer(false); }
    boolean isFavoritesOnly() { return onlyFavorites; }
    String currentQuery() { return query; }
    int currentScope() { return scope; }
    boolean currentIgnoreCase() { return ignoreCase; }
    boolean currentFuzzy() { return fuzzy; }
    void exitFavorites() {
        if (!onlyFavorites) return;
        onlyFavorites = false;
        resultPosition = 0;
        resultTop = 0;
        searchLimit = PAGE_SIZE;
        refresh();
    }
    private SearchFilterSheet filterDrawer;
    private View filterDrawerHolder, filterDot;
    private LinearLayout filterTrigger, activeFilterChip;
    private FrameLayout filterTriggerPill;
    private ImageView filterTriggerIcon;
    private TextView activeSummaryText;
    ImageButton startupMenu;

    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService searchWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int searchGeneration;

    void exitSearch() {
        host.hideKeyboard();
        searching = false;
        query = "";
        resultPosition = resultTop = 0;
        searchLimit = PAGE_SIZE;
        host.home();
    }

    void cancel() {
        moreAvailable = false;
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

        topBar = new LinearLayout(host);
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
            SearchFilterSheet.hapticToggle(favoritesChip, onlyFavorites);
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

        // Architectural Flat Search Field
        final LinearLayout searchBar = new LinearLayout(host);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(UiTheme.card(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD));
        searchBar.setPadding(0, 0, dp(4), 0);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, dp(52));
        sbLp.topMargin = dp(2);
        host.root.addView(searchBar, sbLp);

        ImageView searchIcon = new ImageView(host);
        searchIcon.setScaleType(ImageView.ScaleType.CENTER);
        searchIcon.setColorFilter(UiTheme.colors(host).INK);
        searchBar.addView(searchIcon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        Runnable updateSearchHeader = () -> {
            landing.setVisibility(searching ? View.GONE : View.VISIBLE);
            updateTopBar();
            searchIcon.setImageResource(searching ? R.drawable.ic_back : R.drawable.ic_search);
            searchIcon.setContentDescription(searching ? tr("返回") : null);
            searchIcon.setBackground(searching ? UiTheme.rippleGhost(host, 20) : null);
            searchIcon.setOnClickListener(searching ? v -> host.onBackPressed() : null);
            searchIcon.setClickable(searching);
            searchIcon.setFocusable(searching);
        };
        updateSearchHeader.run();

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

        filterTriggerPill = new FrameLayout(host);
        filterTriggerPill.setMinimumWidth(dp(36));
        filterTriggerPill.setMinimumHeight(dp(36));
        filterTrigger.addView(filterTriggerPill, new LinearLayout.LayoutParams(dp(36), dp(36)));

        filterTriggerIcon = new ImageView(host);
        filterTriggerIcon.setImageResource(R.drawable.ic_settings_controls);
        filterTriggerIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        filterTriggerIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams iconFlp = new FrameLayout.LayoutParams(dp(20), dp(20));
        iconFlp.gravity = Gravity.CENTER;
        filterTriggerPill.addView(filterTriggerIcon, iconFlp);

        filterDot = new View(host);
        filterDot.setBackground(UiTheme.rounded(host, UiTheme.colors(host).INK, 4));
        filterDot.setVisibility(View.GONE);
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(6), dp(6));
        dotLp.gravity = Gravity.TOP | Gravity.END;
        dotLp.setMargins(0, dp(4), dp(4), 0);
        filterTriggerPill.addView(filterDot, dotLp);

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

        // Editorial Section Header Row (Recent / Saved / Result count + Active Filter Chip + Clear History)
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

        activeFilterChip = new LinearLayout(host);
        activeFilterChip.setOrientation(LinearLayout.HORIZONTAL);
        activeFilterChip.setGravity(Gravity.CENTER_VERTICAL);
        activeFilterChip.setPadding(dp(10), dp(4), dp(8), dp(4));
        activeFilterChip.setMinimumHeight(dp(28));
        activeFilterChip.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, 14, false));
        activeFilterChip.setClickable(true);
        activeFilterChip.setFocusable(true);
        activeFilterChip.setContentDescription(tr("清除筛选"));
        activeFilterChip.setVisibility(View.GONE);
        activeFilterChip.setOnClickListener(v -> {
            SearchFilterSheet.hapticToggle(v, false);
            scope = 0; matchMode = 3; fuzzy = true;
            saveSearchOptions();
            if (filterDrawer != null) filterDrawer.sync(scope, matchMode, fuzzy, true);
            refresh();
        });

        activeSummaryText = new TextView(host);
        activeSummaryText.setTextSize(12f);
        activeSummaryText.setSingleLine(true);
        activeSummaryText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        activeSummaryText.setTextColor(UiTheme.colors(host).INK);
        activeSummaryText.setVisibility(View.GONE);
        activeFilterChip.addView(activeSummaryText, new LinearLayout.LayoutParams(-2, -2));

        TextView activeChipClose = new TextView(host);
        activeChipClose.setText("\u00d7");
        activeChipClose.setTextSize(13f);
        activeChipClose.setTextColor(UiTheme.colors(host).INK_MUTED);
        activeChipClose.setPadding(dp(5), 0, 0, dp(1));
        activeChipClose.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        activeFilterChip.addView(activeChipClose, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout.LayoutParams afcLp = new LinearLayout.LayoutParams(-2, -2);
        afcLp.leftMargin = dp(8);
        statusRow.addView(activeFilterChip, afcLp);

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

        emptyFavoritesBox = new LinearLayout(host);
        emptyFavoritesBox.setOrientation(LinearLayout.VERTICAL);
        emptyFavoritesBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyFavoritesBox.setPadding(dp(20), dp(18), dp(20), dp(18));
        emptyFavoritesBox.setBackground(UiTheme.card(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD));
        emptyFavoritesBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams efLp = new LinearLayout.LayoutParams(-1, -2);
        efLp.topMargin = dp(8);
        host.root.addView(emptyFavoritesBox, efLp);

        emptyFavoritesMsg = new TextView(host);
        emptyFavoritesMsg.setTextSize(14);
        emptyFavoritesMsg.setTextColor(UiTheme.colors(host).INK_SECONDARY);
        emptyFavoritesMsg.setGravity(Gravity.CENTER);
        emptyFavoritesBox.addView(emptyFavoritesMsg);

        TextView searchAllBtn = new TextView(host);
        searchAllBtn.setText(tr("在全部词库中搜索"));
        searchAllBtn.setTextSize(14);
        searchAllBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        searchAllBtn.setTextColor(UiTheme.colors(host).SURFACE);
        searchAllBtn.setGravity(Gravity.CENTER);
        searchAllBtn.setMinHeight(dp(42));
        searchAllBtn.setPadding(dp(18), 0, dp(18), 0);
        searchAllBtn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 21, true));
        searchAllBtn.setClickable(true);
        searchAllBtn.setFocusable(true);
        searchAllBtn.setOnClickListener(v -> {
            SearchFilterSheet.hapticToggle(v, false);
            exitFavorites();
        });
        LinearLayout.LayoutParams saLp = new LinearLayout.LayoutParams(-2, dp(42));
        saLp.topMargin = dp(12);
        emptyFavoritesBox.addView(searchAllBtn, saLp);

        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}

            @Override public void onScroll(AbsListView view, int first, int shown, int total) {
                if (view != list || !moreAvailable || shown == 0 || first + shown < total - 6) return;
                // ListView can call onScroll while laying out. Schedule at most one next page.
                moreAvailable = false;
                int generation = searchGeneration;
                searchHandler.post(() -> {
                    if (generation != searchGeneration || view != list) return;
                    searchLimit += PAGE_SIZE;
                    refresh(true);
                });
            }
        });

        list.setOnItemClickListener((parent, view, position, id) -> {
            rememberScroll();
            host.hideKeyboard();
            host.detailScreen.detail(visible.get(position));
        });

        search.setOnFocusChangeListener((v, focus) -> {
            searchBar.setBackground(focus
                ? UiTheme.cardStroke(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER_STRONG, 1.5f, UiTheme.RADIUS_CARD)
                : UiTheme.card(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD));
            if (focus && !searching) {
                searching = true;
                updateSearchHeader.run();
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
        searchLimit = PAGE_SIZE;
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
        filterTriggerIcon.setColorFilter(UiTheme.colors(host).INK);
        filterTriggerPill.setBackground(drawerOpen
            ? UiTheme.rounded(host, UiTheme.colors(host).SURFACE_SUBTLE, 10)
            : UiTheme.rippleGhost(host, 10));
        if (filterDot != null) {
            filterDot.setVisibility(isCustom ? View.VISIBLE : View.GONE);
        }
        if (activeFilterChip != null) {
            if (isCustom) {
                if (activeSummaryText.getVisibility() != View.VISIBLE) activeSummaryText.setVisibility(View.VISIBLE);
                if (activeFilterChip.getVisibility() != View.VISIBLE) activeFilterChip.setVisibility(View.VISIBLE);
                String summary = suffix.toString();
                if (!summary.equals(activeSummaryText.getText().toString())) {
                    activeSummaryText.setText(DictionaryFont.apply(host, summary));
                }
            } else {
                if (activeSummaryText.getVisibility() != View.GONE) activeSummaryText.setVisibility(View.GONE);
                if (activeFilterChip.getVisibility() != View.GONE) activeFilterChip.setVisibility(View.GONE);
            }
        }
    }

    private void updateTopBar() {
        // Keep the active favorites scope visible until the user exits it.
        topBar.setVisibility(searching && !onlyFavorites ? View.GONE : View.VISIBLE);
    }

    private void updateFavoritesChip() {
        updateTopBar();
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
        final String translit, mongolian, definition;
        final CharSequence meta;
        final int defMatchStart, defMatchEnd;
        final boolean starred, hasAudio;
        RowItem(String translit, String mongolian, CharSequence meta, String definition, int defMatchStart, int defMatchEnd, boolean starred, boolean hasAudio) {
            this.translit = translit;
            this.mongolian = mongolian;
            this.meta = meta;
            this.definition = definition;
            this.defMatchStart = defMatchStart;
            this.defMatchEnd = defMatchEnd;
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
        return buildRowItem(e, stars, query, scope, ignoreCase, fuzzy);
    }

    private RowItem buildRowItem(JSONObject e, Set<String> stars, String activeQuery, int activeScope, boolean foldCase, boolean ambiguous) {
        String trText = TransliterationDisplay.format(host, field(e, "transliteration"));
        String mon = listMongolianHead(e);
        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        String ipaRaw = ReferenceDefinitions.ipa(e);
        android.text.SpannableStringBuilder meta = new android.text.SpannableStringBuilder();
        if (!cyr.isEmpty()) meta.append(cyr);
        if (!ipaRaw.isEmpty()) {
            if (meta.length() > 0) meta.append("  ·  ");
            int start = meta.length();
            meta.append(PronunciationDisplay.format(ipaRaw));
            meta.setSpan(UiTheme.serifSpan(host), start, meta.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        String rawDef = formatListDefinition(field(e, "definition").replace("\n", " ").trim());
        int[] hit = activeQuery.trim().isEmpty()
            ? null
            : SearchRules.findDefinitionMatch(rawDef, activeQuery, activeScope, foldCase, ambiguous);
        String def = rawDef;
        int matchStart = -1, matchEnd = -1;
        if (hit != null) {
            int cut = snippetCut(rawDef, hit[0], hit[1]);
            if (cut > 0) {
                def = "\u2026" + rawDef.substring(cut);
                int shift = cut - 1;
                matchStart = Math.max(1, hit[0] - shift);
                matchEnd = Math.min(def.length(), hit[1] - shift);
            } else {
                matchStart = hit[0];
                matchEnd = hit[1];
            }
        }
        boolean hasAudio = host.store.hasAudio(e);
        return new RowItem(trText, mon, meta, def, matchStart, matchEnd, stars.contains(key(e)), hasAudio);
    }

    private static String formatListDefinition(String raw) {
        if (raw.isEmpty()) return raw;
        StringBuilder sb = new StringBuilder(raw.length() + 4);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            sb.append(c);
            if (i + 1 < raw.length() && DictionaryFont.part(c) && isCjk(raw.charAt(i + 1))) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static boolean isCjk(char c) {
        return c >= '\u4e00' && c <= '\u9fff';
    }

    /** Finds a clean clause/sense boundary before a deep match so the matched phrase and its translation appear immediately. */
    private static int snippetCut(String def, int hitStart, int hitEnd) {
        if (hitEnd <= 48 && def.length() <= 96) return 0;
        if (hitEnd <= 48) return 0;
        int limit = Math.max(0, hitStart - 64);
        int cut = limit;
        for (int i = hitStart - 1; i >= limit; i--) {
            char c = def.charAt(i);
            if (c == '；' || c == '。') { cut = i + 1; break; }
            if (c == '◇' || (c >= '\u2460' && c <= '\u2473') || c == '〔') { cut = i; break; }
            if (c == '：') {
                // Keep short sense marker like "②天气：" if immediately preceding the colon.
                int senseStart = i + 1;
                int peekLimit = Math.max(0, i - 24);
                for (int k = i - 1; k >= peekLimit; k--) {
                    char kc = def.charAt(k);
                    if (kc == '；' || kc == '。') break;
                    if ((kc >= '\u2460' && kc <= '\u2473') || kc == '〔') { senseStart = k; break; }
                }
                cut = senseStart;
                break;
            }
        }
        while (cut < hitStart && def.charAt(cut) == ' ') cut++;
        return cut <= 2 ? 0 : cut;
    }

    private static final class HighlightTextView extends TextView {
        private final android.graphics.Paint hlPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF hlRect = new android.graphics.RectF();
        private int hlStart = -1, hlEnd = -1;

        HighlightTextView(android.content.Context context) { super(context); }

        void setHighlight(int start, int end, int color) {
            this.hlStart = start;
            this.hlEnd = end;
            this.hlPaint.setColor(color);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            android.text.Layout layout = getLayout();
            if (layout != null && hlStart >= 0 && hlEnd > hlStart) {
                int len = layout.getText().length();
                int s = Math.max(0, Math.min(hlStart, len));
                int e = Math.max(s, Math.min(hlEnd, len));
                if (s < e) {
                    float density = getResources().getDisplayMetrics().density;
                    float padX = 3f * density;
                    float radius = 5.5f * density;
                    float spacingMult = Math.max(1f, getLineSpacingMultiplier());
                    int lineFirst = layout.getLineForOffset(s);
                    int lineLast = layout.getLineForOffset(e - 1);
                    int lineCount = layout.getLineCount();
                    canvas.save();
                    canvas.translate(getTotalPaddingLeft() - getScrollX(), getTotalPaddingTop() - getScrollY());
                    for (int line = lineFirst; line <= lineLast; line++) {
                        int lineStart = layout.getLineStart(line);
                        int ellipsis = layout.getEllipsisCount(line);
                        int visEnd = ellipsis > 0 ? lineStart + layout.getEllipsisStart(line) : layout.getLineVisibleEnd(line);
                        int ls = Math.max(s, lineStart);
                        int le = Math.min(e, visEnd);
                        if (ls >= le) continue;
                        float x0 = layout.getPrimaryHorizontal(ls);
                        float x1 = le >= visEnd ? layout.getLineRight(line) : layout.getPrimaryHorizontal(le);
                        float top = layout.getLineTop(line);
                        float rawH = (layout.getLineBottom(line) - top) / (line < lineCount - 1 ? spacingMult : 1f);
                        hlRect.set(Math.min(x0, x1) - padX, top + 0.5f * density, Math.max(x0, x1) + padX, top + rawH - 0.5f * density);
                        canvas.drawRoundRect(hlRect, radius, radius, hlPaint);
                    }
                    canvas.restore();
                }
            }
            super.onDraw(canvas);
        }
    }

    private static final class RowHolder {
        TextView headword, meta;
        HighlightTextView definition;
        ImageView star, audioBtn;
    }

    private void bindList(List<JSONObject> rows, List<RowItem> items) {
        visible.clear();
        visible.addAll(rows);
        boundItems = items;
        final boolean compact = !query.trim().isEmpty();
        list.setDividerHeight(dp(compact ? 5 : 8));
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int pos) { return items.get(pos); }
            @Override public long getItemId(int pos) { return pos; }
            @Override public View getView(int pos, View convertView, ViewGroup parent) {
                RowHolder h;
                if (convertView == null) {
                    LinearLayout card = new LinearLayout(host);
                    card.setOrientation(LinearLayout.VERTICAL);
                    int inset = dp(compact ? 8 : 13);
                    card.setPadding(dp(16), inset, dp(12), inset);
                    card.setBackground(UiTheme.rippleCard(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD, false));

                    LinearLayout topRow = new LinearLayout(host);
                    topRow.setOrientation(LinearLayout.HORIZONTAL);
                    topRow.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

                    h = new RowHolder();
                    h.headword = new TextView(host);
                    h.headword.setTextSize(16);
                    h.headword.setTypeface(UiTheme.serif(host));
                    h.headword.setLineSpacing(0, 1.2f);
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
                    rowStarLp.leftMargin = dp(8);
                    rowStarLp.rightMargin = dp(4);
                    topRow.addView(h.star, rowStarLp);

                    h.audioBtn = new ImageView(host);
                    h.audioBtn.setScaleType(ImageView.ScaleType.CENTER);
                    h.audioBtn.setContentDescription(tr("朗读词条"));
                    h.audioBtn.setFocusable(false);
                    h.audioBtn.setFocusableInTouchMode(false);
                    h.audioBtn.setClickable(true);
                    LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(dp(36), dp(36));
                    aLp.leftMargin = dp(4);
                    topRow.addView(h.audioBtn, aLp);

                    h.meta = new TextView(host);
                    h.meta.setTextSize(15);
                    h.meta.setTypeface(Typeface.DEFAULT);
                    h.meta.setTextColor(UiTheme.colors(host).INK_MUTED);
                    h.meta.setMaxLines(2);
                    h.meta.setEllipsize(TextUtils.TruncateAt.END);
                    h.meta.setPadding(0, dp(3), 0, 0);
                    card.addView(h.meta);

                    h.definition = new HighlightTextView(host);
                    h.definition.setTextSize(14);
                    h.definition.setTextColor(UiTheme.colors(host).INK_BODY);
                    h.definition.setLineSpacing(0, compact ? 1.2f : 1.34f);
                    h.definition.setMaxLines(2);
                    h.definition.setEllipsize(TextUtils.TruncateAt.END);
                    h.definition.setPadding(0, dp(5), 0, 0);
                    card.addView(h.definition, new LinearLayout.LayoutParams(-1, -2));

                    card.setTag(h);
                    convertView = card;
                } else {
                    h = (RowHolder) convertView.getTag();
                }

                final JSONObject entry = visible.get(pos);
                RowItem item = items.get(pos);

                String headText = item.mongolian.isEmpty() ? item.translit : (item.translit + "   " + item.mongolian);
                h.headword.setText(DictionaryFont.apply(host, headText, 1.22f));

                h.star.setVisibility(item.starred ? View.VISIBLE : View.GONE);

                if (item.hasAudio) {
                    boolean playingThis = key(entry).equals(host.audio.activeAudioEntryId);
                    host.audio.styleListAudioButton(h.audioBtn, playingThis);
                    h.audioBtn.setVisibility(View.VISIBLE);
                    h.audioBtn.setOnClickListener(v -> {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        host.audio.toggleEntryAudio(entry, h.audioBtn, false);
                    });
                } else {
                    h.audioBtn.setVisibility(View.GONE);
                    h.audioBtn.setOnClickListener(null);
                }

                if (item.meta.length() == 0) {
                    h.meta.setVisibility(View.GONE);
                } else {
                    h.meta.setText(item.meta);
                    h.meta.setVisibility(View.VISIBLE);
                }

                if (item.definition.isEmpty()) {
                    h.definition.setVisibility(View.GONE);
                } else {
                    h.definition.setMaxLines(item.defMatchStart >= 0 ? 3 : 2);
                    h.definition.setHighlight(item.defMatchStart, item.defMatchEnd, UiTheme.colors(host).MATCH_HIGHLIGHT);
                    h.definition.setText(DictionaryFont.applyHighlightedRange(
                        host,
                        item.definition,
                        1.14f,
                        item.defMatchStart,
                        item.defMatchEnd,
                        UiTheme.colors(host).INK,
                        0
                    ));
                    h.definition.setVisibility(View.VISIBLE);
                }
                return convertView;
            }
        });
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    void refresh() { refresh(false); }

    private void refresh(boolean append) {
        moreAvailable = false;
        updateFavoritesChip();
        updateQuickFilterBar();

        final int generation = ++searchGeneration;
        searchHandler.removeCallbacksAndMessages(null);
        final String requested = query;
        final int selectedScope = scope, selectedMode = matchMode, limit = searchLimit;
        final boolean folded = selectedScope == 3;
        final boolean foldCyrillic = selectedScope == 0 || selectedScope == 3;
        final boolean foldCase = ignoreCase;
        final boolean ambiguous = (selectedScope == 0 || selectedScope == 2) && fuzzy;
        final boolean starsOnly = onlyFavorites;
        final Set<String> stars = new HashSet<>(host.favorites);
        final List<String> recentIds = new ArrayList<>(host.history);
        final List<JSONObject> snapshot = host.entries;

        if (!host.loaded) {
            lastRefreshQuery = null;
            visible.clear();
            list.setAdapter(null);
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
            if (emptyFavoritesBox != null) emptyFavoritesBox.setVisibility(View.GONE);
            if (list != null) list.setVisibility(View.VISIBLE);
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
        if (!append) count.setText("…");
        // The index returns a ranked prefix. Reuse rendered rows only while their IDs agree.
        final List<JSONObject> previous = append ? new ArrayList<>(visible) : Collections.emptyList();
        searchHandler.postDelayed(() -> searchWorker.execute(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            List<JSONObject> matches = new ArrayList<>();
            List<RowItem> items = new ArrayList<>();
            boolean hasMore = false;
            if (snapshot instanceof IndexedDictionary) {
                IndexedDictionary.SearchPage page = ((IndexedDictionary) snapshot).searchPage(
                    requested, selectedScope, selectedMode, folded, ambiguous, foldCyrillic, stars, starsOnly, limit, () -> generation != searchGeneration);
                hasMore = page.hasMore;
                matches.addAll(page.items);
            } else {
                for (JSONObject e : snapshot) {
                    if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                    if ((!starsOnly || stars.contains(key(e))) && SearchRules.matches(e, requested, selectedScope, selectedMode, folded, ambiguous, foldCyrillic)) {
                        if (matches.size() >= limit) { hasMore = true; break; }
                        matches.add(e);
                    }
                }
            }
            boolean samePrefix = append && matches.size() >= previous.size();
            for (int i = 0; samePrefix && i < previous.size(); i++) {
                samePrefix = key(previous.get(i)).equals(key(matches.get(i)));
            }
            final int reused = samePrefix ? previous.size() : 0;
            for (int i = reused; i < matches.size(); i++) {
                if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                items.add(buildRowItem(matches.get(i), stars, requested, selectedScope, foldCase, ambiguous));
            }
            final boolean more = hasMore && matches.size() > reused;
            android.util.Log.i("DictionaryPerf", "search_ms=" + (android.os.SystemClock.elapsedRealtime() - started) + " count=" + matches.size() + " more=" + more);
            host.runOnUiThread(() -> {
                if (generation != searchGeneration || host.isFinishing() || host.isDestroyed()) return;
                boolean showFavEmpty = starsOnly && matches.isEmpty();
                if (emptyFavoritesBox != null) {
                    if (showFavEmpty) {
                        emptyFavoritesMsg.setText(UiText.language(host).equals("en")
                            ? "No saved matches for \"" + requested.trim() + "\"."
                            : "收藏生词中没有匹配「" + requested.trim() + "」的词条。");
                    }
                    emptyFavoritesBox.setVisibility(showFavEmpty ? View.VISIBLE : View.GONE);
                }
                if (list != null) list.setVisibility(showFavEmpty ? View.GONE : View.VISIBLE);
                count.setText(matches.isEmpty() ? tr("没有匹配词条。") : (more ? matches.size() + "+" : matches.size()) + tr(" 条结果"));
                if (reused > 0) {
                    visible.addAll(matches.subList(reused, matches.size()));
                    boundItems.addAll(items);
                    ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                } else {
                    bindList(matches, items);
                }
                moreAvailable = more;
            });
        }), append ? 0 : 120);
    }

}
