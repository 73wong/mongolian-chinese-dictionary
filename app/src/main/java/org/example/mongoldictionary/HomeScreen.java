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
    private TextView favoritesChip, clearHistoryButton;
    private boolean onlyFavorites = false;
    private String query = "";
    boolean searching = false, ignoreCase = false, fuzzy = true;
    private int scope = 0, matchMode = 0, resultPosition = 0, resultTop = 0, searchLimit = PAGE_SIZE;
    private TextView filterTag;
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
        matchMode = scope == 0 ? 3 : options.getInt("match", 0);
        ignoreCase = options.getBoolean("ignoreCase", false);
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

    private String[] scopes() { return new String[]{tr("全部字段"), tr("传统蒙古文"), tr("转写字母"), tr("西里尔蒙古文"), tr("中文释义")}; }
    void show() {
        host.audio.stopAudio();
        host.details = false;
        host.settingsOpen = false;
        host.shell();

        // Swiss Editorial top chrome: optically left-aligned menu + subtle input guide link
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
        TextView help = new TextView(host);
        help.setText(tr("输入指南"));
        help.setTextSize(13);
        help.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        help.setTextColor(UiTheme.colors(host).INK_SECONDARY);
        help.setGravity(Gravity.CENTER);
        help.setMinHeight(dp(44));
        help.setPadding(dp(12), 0, dp(2), 0);
        help.setBackground(UiTheme.rippleGhost(host, 10));
        help.setOnClickListener(v -> host.openInputGuide());
        topBar.addView(help);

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
        title.setText("Monggol Hitad Toli");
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
        search.setHint(tr("搜蒙文、转写或中文"));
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
        searchBar.addView(clear, new LinearLayout.LayoutParams(dp(40), dp(44)));

        ImageButton filter = new ImageButton(host);
        filter.setImageResource(R.drawable.ic_settings_controls);
        filter.setColorFilter(UiTheme.colors(host).INK);
        filter.setScaleType(ImageView.ScaleType.CENTER);
        filter.setBackground(UiTheme.rippleGhost(host, 20));
        filter.setContentDescription(tr("搜索筛选"));
        filter.setOnClickListener(v -> filters());
        searchBar.addView(filter, new LinearLayout.LayoutParams(dp(44), dp(44)));

        // Subtle Utility Strip: Active Scope Filter + Saved Words Toggle
        LinearLayout tools = new LinearLayout(host);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(-1, -2);
        toolsLp.topMargin = dp(10);
        toolsLp.bottomMargin = dp(4);
        host.root.addView(tools, toolsLp);

        FrameLayout tagTarget = new FrameLayout(host);
        tools.addView(tagTarget, new LinearLayout.LayoutParams(-2, dp(36)));
        filterTag = new TextView(host);
        filterTag.setTextSize(12);
        filterTag.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        filterTag.setTextColor(UiTheme.colors(host).SURFACE);
        filterTag.setPadding(dp(11), dp(6), dp(11), dp(6));
        filterTag.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 18, true));
        FrameLayout.LayoutParams tagLayout = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL);
        tagLayout.rightMargin = dp(8);
        tagTarget.addView(filterTag, tagLayout);
        tagTarget.setContentDescription(tr("清除搜索范围筛选"));
        tagTarget.setOnClickListener(v -> { scope = 0; matchMode = 3; saveSearchOptions(); refresh(); });

        favoritesChip = new TextView(host);
        favoritesChip.setTextSize(13);
        favoritesChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        favoritesChip.setGravity(Gravity.CENTER);
        favoritesChip.setMinHeight(dp(34));
        favoritesChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        favoritesChip.setClickable(true);
        favoritesChip.setFocusable(true);
        tools.addView(favoritesChip, new LinearLayout.LayoutParams(-2, -2));
        favoritesChip.setOnClickListener(v -> { onlyFavorites = !onlyFavorites; resultPosition = 0; resultTop = 0; searchLimit = PAGE_SIZE; refresh(); });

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
        clearHistoryButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clearHistoryButton.setTextColor(UiTheme.colors(host).INK_SECONDARY);
        clearHistoryButton.setPadding(dp(10), dp(6), dp(2), dp(6));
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
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            host.detailScreen.showCopyDialog(visible.get(position));
            return true;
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
        if (scope == 0) matchMode = 3;
        host.getSharedPreferences("ui", host.MODE_PRIVATE).edit()
            .putInt("scope", scope).putInt("match", matchMode)
            .putBoolean("ignoreCase", ignoreCase).putBoolean("fuzzyTransliteration", fuzzy).apply();
        resultPosition = 0;
        resultTop = 0;
    }

    private android.app.Dialog filters() {
        host.hideKeyboard();
        return SearchFilterSheet.show(host, scope, matchMode, fuzzy, ignoreCase, (field, mode, ambiguous, folded) -> {
            scope = field; matchMode = mode; fuzzy = ambiguous; ignoreCase = folded;
            saveSearchOptions();
            refresh();
        });
    }

    private void updateFavoritesChip() {
        if (favoritesChip == null) return;
        favoritesChip.setText((onlyFavorites ? "★ " : "☆ ") + tr("收藏生词") + "  " + host.favorites.size());
        favoritesChip.setTextColor(onlyFavorites ? UiTheme.colors(host).SURFACE : UiTheme.colors(host).INK_SECONDARY);
        favoritesChip.setBackground(UiTheme.ripplePill(
            host,
            onlyFavorites ? UiTheme.colors(host).SURFACE_ACTIVE : UiTheme.colors(host).SURFACE,
            onlyFavorites ? 0 : UiTheme.colors(host).BORDER,
            18,
            onlyFavorites
        ));
    }

    private static final class RowItem {
        final String translit, mongolian, definition;
        final CharSequence meta;
        final boolean starred, hasAudio;
        RowItem(String translit, String mongolian, CharSequence meta, String definition, boolean starred, boolean hasAudio) {
            this.translit = translit;
            this.mongolian = mongolian;
            this.meta = meta;
            this.definition = definition;
            this.starred = starred;
            this.hasAudio = hasAudio;
        }
    }

    private RowItem buildRowItem(JSONObject e, Set<String> stars) {
        String trText = TransliterationDisplay.format(host, field(e, "transliteration"));
        String mon = field(e, "mongolian");
        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        String ipa = field(e, "pronunciation").trim();
        android.text.SpannableStringBuilder meta = new android.text.SpannableStringBuilder();
        if (!cyr.isEmpty()) meta.append(cyr);
        if (!ipa.isEmpty()) {
            if (meta.length() > 0) meta.append("  ·  ");
            int start = meta.length();
            meta.append(PronunciationDisplay.format(ipa));
            meta.setSpan(new android.text.style.TypefaceSpan("serif"), start, meta.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        String def = field(e, "definition").replace("\n", " ").trim();
        boolean hasAudio = host.store.hasAudio(e);
        return new RowItem(trText, mon, meta, def, stars.contains(key(e)), hasAudio);
    }

    private static final class RowHolder {
        TextView headword, star, meta, definition;
        ImageView audioBtn;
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
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setPadding(dp(16), dp(13), dp(12), dp(13));
                    card.setBackground(UiTheme.rippleCard(host, UiTheme.colors(host).SURFACE, UiTheme.colors(host).BORDER, UiTheme.RADIUS_CARD, false));

                    LinearLayout topRow = new LinearLayout(host);
                    topRow.setOrientation(LinearLayout.HORIZONTAL);
                    topRow.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

                    h = new RowHolder();
                    h.headword = new TextView(host);
                    h.headword.setTextSize(17);
                    h.headword.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    h.headword.setTextColor(UiTheme.colors(host).INK);
                    h.headword.setSingleLine(true);
                    h.headword.setEllipsize(TextUtils.TruncateAt.END);
                    topRow.addView(h.headword, new LinearLayout.LayoutParams(0, -2, 1));

                    h.star = new TextView(host);
                    h.star.setText("★");
                    h.star.setTextSize(13);
                    h.star.setTextColor(UiTheme.colors(host).INK);
                    h.star.setPadding(dp(8), 0, dp(4), 0);
                    topRow.addView(h.star);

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
                    h.meta.setTextSize(14);
                    h.meta.setTextColor(UiTheme.colors(host).INK_MUTED);
                    h.meta.setSingleLine(true);
                    h.meta.setEllipsize(TextUtils.TruncateAt.END);
                    h.meta.setPadding(0, dp(3), 0, 0);
                    card.addView(h.meta);

                    h.definition = new TextView(host);
                    h.definition.setTextSize(14);
                    h.definition.setTextColor(UiTheme.colors(host).INK_BODY);
                    h.definition.setLineSpacing(0, 1.34f);
                    h.definition.setMaxLines(2);
                    h.definition.setEllipsize(TextUtils.TruncateAt.END);
                    h.definition.setPadding(0, dp(5), 0, 0);
                    card.addView(h.definition);

                    card.setTag(h);
                    convertView = card;
                } else {
                    h = (RowHolder) convertView.getTag();
                }

                final JSONObject entry = rows.get(pos);
                RowItem item = items.get(pos);
                String headText = item.mongolian.isEmpty() ? item.translit : (item.translit + "   " + item.mongolian);
                h.headword.setText(DictionaryFont.apply(host, headText));

                h.star.setVisibility(item.starred ? View.VISIBLE : View.GONE);

                if (item.hasAudio) {
                    boolean playingThis = key(entry).equals(host.audio.activeAudioEntryId);
                    host.audio.styleListAudioButton(h.audioBtn, playingThis);
                    h.audioBtn.setVisibility(View.VISIBLE);
                    h.audioBtn.setOnClickListener(v -> host.audio.toggleEntryAudio(entry, h.audioBtn, h.audioBtn, null, false));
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
                h.definition.setText(DictionaryFont.apply(host, item.definition));
                return convertView;
            }
        });
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    void refresh() {
        visible.clear();
        updateFavoritesChip();
        filterTag.setText((scope == 0 ? "" : scopes()[scope]) + "  ×");
        ((View) filterTag.getParent()).setVisibility(scope == 0 ? View.GONE : View.VISIBLE);
        if (loadMoreButton != null) loadMoreButton.setVisibility(View.GONE);
        if (clearHistoryButton != null) clearHistoryButton.setVisibility(View.GONE);

        final int generation = ++searchGeneration;
        searchHandler.removeCallbacksAndMessages(null);
        final String requested = query;
        final int selectedScope = scope, selectedMode = matchMode, limit = searchLimit;
        final boolean folded = ignoreCase, ambiguous = fuzzy, starsOnly = onlyFavorites;
        final Set<String> stars = new HashSet<>(host.favorites);
        final List<String> recentIds = new ArrayList<>(host.history);
        final List<JSONObject> snapshot = host.entries;
        list.setAdapter(null);

        if (!host.loaded) { count.setText(tr("正在准备离线词库…")); return; }

        if (requested.trim().isEmpty()) {
            if (starsOnly) {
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
            if (recentIds.isEmpty()) { count.setText(""); return; }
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

        count.setText("…");
        searchHandler.postDelayed(() -> searchWorker.execute(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            List<JSONObject> matches = new ArrayList<>();
            List<RowItem> items = new ArrayList<>();
            boolean hasMore = false;
            if (snapshot instanceof IndexedDictionary) {
                IndexedDictionary.SearchPage page = ((IndexedDictionary) snapshot).searchPage(
                    requested, selectedScope, selectedMode, folded, ambiguous, stars, starsOnly, limit, () -> generation != searchGeneration);
                hasMore = page.hasMore;
                for (JSONObject e : page.items) {
                    if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                    matches.add(e);
                    items.add(buildRowItem(e, stars));
                }
            } else {
                for (JSONObject e : snapshot) {
                    if (generation != searchGeneration || Thread.currentThread().isInterrupted()) return;
                    if ((!starsOnly || stars.contains(key(e))) && SearchRules.matches(e, requested, selectedScope, selectedMode, folded, ambiguous)) {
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
