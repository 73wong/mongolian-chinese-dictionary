package org.example.mongoldictionary;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaPlayer;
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

public class MainActivity extends Activity {
    private List<JSONObject> entries = new ArrayList<>();
    private final List<JSONObject> visible = new ArrayList<>();
    private Set<String> favorites;
    private final List<String> history = new ArrayList<>();
    private SharedPreferences prefs, historyPrefs;
    private DictionaryStore store;
    private MediaPlayer player;
    private static final int IMPORT = 41, EXPORT = 42, RESTORE_STUDY = 43, PAGE_SIZE = 200;

    private LinearLayout root;
    private EditText search;
    private TextView count;
    private ListView list;
    private Button loadMoreButton;
    private TextView favoritesChip, clearHistoryButton;
    private boolean onlyFavorites = false, details = false;
    private String query = "";
    private boolean searching = false, settingsOpen = false, ignoreCase = false, fuzzy = true;
    private int scope = 0, matchMode = 0, resultPosition = 0, resultTop = 0, searchLimit = PAGE_SIZE;
    private TextView filterTag;
    private View beforeSettingsView;
    private LinearLayout beforeSettings;
    private String beforeSettingsLanguage, beforeSettingsTranslit;
    private boolean beforeSettingsDetails;
    private boolean loaded;
    private ImageButton startupMenu;

    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService searchWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int searchGeneration;
    private int audioCount = -1;
    private WordAudioView wordAudio;
    private String activeAudioEntryId;
    private View activeAudioContainer;
    private ImageView activeAudioIcon;
    private TextView activeAudioLabel;
    private boolean activeAudioIsDetail;
    private int audioGeneration;

    private int dp(int n) { return UiTheme.dp(this, n); }
    private String tr(String zh) { return UiText.get(this, zh); }
    private String field(JSONObject e, String name) { return name.equals("definition") ? ReferenceDefinitions.text(e) : e.optString(name, ""); }
    private String key(JSONObject e) { return field(e, "id"); }
    private String legacyKey(JSONObject e) {
        return field(e, "mongolian") + "\u0001" + field(e, "transliteration") + "\u0001" + field(e, "source_page") + "\u0001" + e.optString("definition");
    }
    private String[] scopes() { return new String[]{tr("全部字段"), tr("传统蒙古文"), tr("转写字母"), tr("西里尔蒙古文"), tr("中文释义")}; }
    private void hideKeyboard() {
        if (root == null) return;
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    private void closeSettings() {
        settingsOpen = false;
        getIntent().removeExtra("destination");
        if (beforeSettingsView != null && beforeSettings != null
                && UiText.language(this).equals(beforeSettingsLanguage)
                && TransliterationDisplay.style(this).equals(beforeSettingsTranslit)) {
            root = beforeSettings;
            details = beforeSettingsDetails;
            setContentView(beforeSettingsView);
        } else {
            home();
        }
        beforeSettings = null;
        beforeSettingsView = null;
    }

    private void loadHistory() {
        history.clear();
        String raw = historyPrefs.getString("ids", "");
        if (raw.isEmpty()) return;
        for (String id : raw.split("\n")) if (!id.isEmpty() && !history.contains(id)) history.add(id);
    }

    private void recordHistory(String id) {
        if (id == null || id.isEmpty()) return;
        history.remove(id);
        history.add(0, id);
        while (history.size() > 30) history.remove(history.size() - 1);
        historyPrefs.edit().putString("ids", String.join("\n", history)).apply();
    }

    private void clearHistory() {
        history.clear();
        historyPrefs.edit().remove("ids").apply();
        refresh();
    }

    private JSONObject findById(String id) {
        if (entries instanceof IndexedDictionary) return ((IndexedDictionary) entries).byId().get(id);
        for (JSONObject e : entries) if (id.equals(key(e))) return e;
        return null;
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if ("settings".equals(intent.getStringExtra("destination"))) {
            if (loaded) settingsPage();
        } else if (settingsOpen) {
            closeSettings();
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("favorites", MODE_PRIVATE);
        historyPrefs = getSharedPreferences("history", MODE_PRIVATE);
        favorites = new HashSet<>(prefs.getStringSet("entries", Collections.emptySet()));
        loadHistory();
        EntryAliases.migrateFavorites(favorites);
        if (state != null) {
            query = state.getString("query", "");
            onlyFavorites = state.getBoolean("favorites");
        }
        SharedPreferences options = getSharedPreferences("ui", MODE_PRIVATE);
        scope = options.getInt("scope", 0);
        matchMode = scope == 0 ? 3 : options.getInt("match", 0);
        ignoreCase = options.getBoolean("ignoreCase", false);
        fuzzy = options.getBoolean("fuzzyTransliteration", true);
        if (state != null) {
            searching = state.getBoolean("searching");
            settingsOpen = state.getBoolean("settingsOpen");
            resultPosition = state.getInt("resultPosition");
            resultTop = state.getInt("resultTop");
        }
        store = new DictionaryStore(this);
        final boolean restoreSettings = settingsOpen;
        final Set<String> startupFavorites = new HashSet<>(favorites);
        final boolean needsMigration = !prefs.getBoolean("migratedV1", false);
        home();
        new Thread(() -> {
            try {
                List<JSONObject> loadedRows = store.load();
                if (needsMigration) {
                    try (InputStream migration = getAssets().open("favorite-migrations.json")) {
                        ByteArrayOutputStream migratedBytes = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int length;
                        while ((length = migration.read(buf)) != -1) migratedBytes.write(buf, 0, length);
                        JSONObject mapping = new JSONObject(migratedBytes.toString("UTF-8"));
                        for (Iterator<String> keys = mapping.keys(); keys.hasNext();) {
                            String previous = keys.next();
                            if (startupFavorites.remove(previous)) startupFavorites.add(mapping.getString(previous));
                        }
                    }
                    boolean hasLegacyFavorites = false;
                    for (String favorite : startupFavorites) if (favorite.indexOf('\u0001') >= 0) { hasLegacyFavorites = true; break; }
                    if (hasLegacyFavorites) {
                        for (JSONObject entry : loadedRows) {
                            if (startupFavorites.remove(legacyKey(entry))) startupFavorites.add(key(entry));
                        }
                    }
                    prefs.edit().putStringSet("entries", new HashSet<>(startupFavorites)).putBoolean("migratedV1", true).apply();
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    try {
                        entries = loadedRows;
                        favorites.clear();
                        favorites.addAll(startupFavorites);
                        MainActivity.this.loaded = true;
                        if (startupMenu != null) startupMenu.setEnabled(true);
                        if (restoreSettings || "settings".equals(getIntent().getStringExtra("destination"))) settingsPage();
                        else refresh();
                    } catch (Exception e) { loadError(); }
                });
            } catch (Exception e) { runOnUiThread(() -> loadError()); }
        }, "dictionary-loader").start();
    }

    private void loadError() {
        if (isFinishing() || isDestroyed()) return;
        shell();
        label(tr("词库未能加载。请保留应用数据，检查存储空间后重试。"), 18);
    }

    private FrameLayout hostFrame;
    private void shell() {
        searchGeneration++;
        searchHandler.removeCallbacksAndMessages(null);
        hostFrame = new FrameLayout(this);
        hostFrame.setBackgroundColor(UiTheme.BG);
        root = UiTheme.wrapResponsive(this, hostFrame);
        root.setPadding(dp(18), dp(10), dp(18), dp(10));
        setContentView(hostFrame);
    }

    private TextView label(String text, int size) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(UiTheme.INK);
        t.setTextIsSelectable(true);
        t.setPadding(0, dp(6), 0, dp(6));
        root.addView(t);
        return t;
    }

    private TextView sectionCaption(LinearLayout parent, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(UiTheme.INK_MUTED);
        t.setPadding(dp(2), dp(18), dp(2), dp(8));
        parent.addView(t);
        return t;
    }

    private TextView settingsRow(LinearLayout card, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(12), dp(14), dp(12));
        if (action != null) {
            row.setBackground(UiTheme.rippleGhost(this, 0));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> action.run());
        }
        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView primary = new TextView(this);
        primary.setText(title);
        primary.setTextSize(15);
        primary.setTextColor(UiTheme.INK);
        textCol.addView(primary);
        TextView secondary = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            secondary = new TextView(this);
            secondary.setText(subtitle);
            secondary.setTextSize(13);
            secondary.setTextColor(UiTheme.INK_MUTED);
            secondary.setPadding(0, dp(2), 0, 0);
            textCol.addView(secondary);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            ImageView chevron = new ImageView(this);
            chevron.setImageResource(R.drawable.ic_chevron_right);
            chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(16), dp(16));
            cLp.leftMargin = dp(8);
            row.addView(chevron, cLp);
        }
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return secondary != null ? secondary : primary;
    }

    private LinearLayout cardContainer(LinearLayout parent, int topMarginDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.card(this, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD));
        UiTheme.clipRounded(card, UiTheme.RADIUS_CARD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topMarginDp);
        parent.addView(card, lp);
        return card;
    }

    private void home() {
        stopAudio();
        details = false;
        settingsOpen = false;
        shell();

        // Swiss Editorial top chrome: optically left-aligned menu + subtle input guide link
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(topBar, new LinearLayout.LayoutParams(-1, dp(48)));
        startupMenu = new ImageButton(this);
        startupMenu.setImageResource(R.drawable.ic_menu);
        startupMenu.setScaleType(ImageView.ScaleType.CENTER);
        startupMenu.setPadding(0, 0, dp(16), 0);
        startupMenu.setContentDescription(tr("设置"));
        startupMenu.setBackground(UiTheme.rippleGhost(this, 20));
        startupMenu.setElevation(0);
        startupMenu.setOnClickListener(v -> settingsPage());
        startupMenu.setEnabled(loaded);
        topBar.addView(startupMenu, new LinearLayout.LayoutParams(dp(44), dp(44)));
        topBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView help = new TextView(this);
        help.setText(tr("输入指南"));
        help.setTextSize(13);
        help.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        help.setTextColor(UiTheme.INK_SECONDARY);
        help.setGravity(Gravity.CENTER);
        help.setMinHeight(dp(44));
        help.setPadding(dp(12), 0, dp(2), 0);
        help.setBackground(UiTheme.rippleGhost(this, 10));
        help.setOnClickListener(v -> openInputGuide());
        topBar.addView(help);

        // Collapsible Swiss Editorial Masthead
        final LinearLayout landing = new LinearLayout(this);
        landing.setOrientation(LinearLayout.VERTICAL);
        landing.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(landing);

        HomeWordmark wordmark = new HomeWordmark(this);
        LinearLayout.LayoutParams wmLp = new LinearLayout.LayoutParams(-1, dp(92));
        wmLp.topMargin = dp(Math.max(8, Math.min(24, getResources().getConfiguration().screenHeightDp / 34)));
        landing.addView(wordmark, wmLp);

        TextView title = new TextView(this);
        title.setText("Monggol Hitad Toli");
        title.setTextSize(26);
        title.setTextColor(UiTheme.INK);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(UiTheme.serif(this));
        title.setPadding(0, dp(6), 0, dp(20));
        landing.addView(title);
        landing.setVisibility(searching ? View.GONE : View.VISIBLE);

        // Architectural Flat Search Field
        final LinearLayout searchBar = new LinearLayout(this);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(UiTheme.card(this, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD));
        searchBar.setPadding(dp(14), 0, dp(4), 0);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, dp(52));
        sbLp.topMargin = dp(2);
        root.addView(searchBar, sbLp);

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconLp.rightMargin = dp(10);
        searchBar.addView(searchIcon, iconLp);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(UiTheme.INK);
        search.setHintTextColor(UiTheme.INK_MUTED);
        search.setHint(tr("搜蒙文、转写或中文"));
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setContentDescription(tr("搜索词条"));
        search.setText(query);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBar.addView(search, new LinearLayout.LayoutParams(0, dp(50), 1));

        ImageView clear = new ImageView(this);
        clear.setImageResource(R.drawable.ic_close);
        clear.setScaleType(ImageView.ScaleType.CENTER);
        clear.setContentDescription(tr("清空搜索"));
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        clear.setBackground(UiTheme.rippleGhost(this, 20));
        clear.setClickable(true);
        clear.setFocusable(true);
        clear.setOnClickListener(v -> search.setText(""));
        searchBar.addView(clear, new LinearLayout.LayoutParams(dp(40), dp(44)));

        ImageButton filter = new ImageButton(this);
        filter.setImageResource(R.drawable.ic_settings_controls);
        filter.setScaleType(ImageView.ScaleType.CENTER);
        filter.setBackground(UiTheme.rippleGhost(this, 20));
        filter.setContentDescription(tr("搜索筛选"));
        filter.setOnClickListener(v -> filters());
        searchBar.addView(filter, new LinearLayout.LayoutParams(dp(44), dp(44)));

        // Subtle Utility Strip: Active Scope Filter + Saved Words Toggle
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(-1, -2);
        toolsLp.topMargin = dp(10);
        toolsLp.bottomMargin = dp(4);
        root.addView(tools, toolsLp);

        FrameLayout tagTarget = new FrameLayout(this);
        tools.addView(tagTarget, new LinearLayout.LayoutParams(-2, dp(36)));
        filterTag = new TextView(this);
        filterTag.setTextSize(12);
        filterTag.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        filterTag.setTextColor(UiTheme.SURFACE);
        filterTag.setPadding(dp(11), dp(6), dp(11), dp(6));
        filterTag.setBackground(UiTheme.ripplePill(this, UiTheme.SURFACE_ACTIVE, 0, 18, true));
        FrameLayout.LayoutParams tagLayout = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL);
        tagLayout.rightMargin = dp(8);
        tagTarget.addView(filterTag, tagLayout);
        tagTarget.setContentDescription(tr("清除搜索范围筛选"));
        tagTarget.setOnClickListener(v -> { scope = 0; matchMode = 3; saveSearchOptions(); refresh(); });

        favoritesChip = new TextView(this);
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
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(2), dp(6), dp(2), dp(6));
        root.addView(statusRow);

        count = new TextView(this);
        count.setTextSize(12);
        count.setLetterSpacing(0.06f);
        count.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        count.setTextColor(UiTheme.INK_MUTED);
        statusRow.addView(count, new LinearLayout.LayoutParams(0, -2, 1));

        clearHistoryButton = new TextView(this);
        clearHistoryButton.setText(tr("清空历史"));
        clearHistoryButton.setTextSize(12);
        clearHistoryButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clearHistoryButton.setTextColor(UiTheme.INK_SECONDARY);
        clearHistoryButton.setPadding(dp(10), dp(6), dp(2), dp(6));
        clearHistoryButton.setBackground(UiTheme.rippleGhost(this, 8));
        clearHistoryButton.setVisibility(View.GONE);
        clearHistoryButton.setOnClickListener(v -> clearHistory());
        statusRow.addView(clearHistoryButton);

        // Card-Styled Entry ListView
        list = new ListView(this);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(8));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, dp(2), 0, dp(12));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        loadMoreButton = new Button(this);
        loadMoreButton.setAllCaps(false);
        loadMoreButton.setText(tr("加载更多结果"));
        loadMoreButton.setTextSize(14);
        loadMoreButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        loadMoreButton.setTextColor(UiTheme.INK);
        loadMoreButton.setBackground(UiTheme.ripplePill(this, UiTheme.SURFACE, UiTheme.BORDER_STRONG, UiTheme.RADIUS_CARD, false));
        loadMoreButton.setStateListAnimator(null);
        loadMoreButton.setVisibility(View.GONE);
        loadMoreButton.setOnClickListener(v -> {
            resultPosition = list.getFirstVisiblePosition();
            resultTop = list.getChildAt(0) == null ? 0 : list.getChildAt(0).getTop();
            searchLimit += PAGE_SIZE;
            refresh();
        });
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(-1, dp(46));
        moreLp.setMargins(0, dp(6), 0, dp(4));
        root.addView(loadMoreButton, moreLp);

        list.setOnItemClickListener((parent, view, position, id) -> {
            resultPosition = list.getFirstVisiblePosition();
            resultTop = list.getChildAt(0) == null ? 0 : list.getChildAt(0).getTop();
            hideKeyboard();
            detail(visible.get(position));
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            showCopyDialog(visible.get(position));
            return true;
        });

        search.setOnFocusChangeListener((v, focus) -> {
            searchBar.setBackground(focus
                ? UiTheme.cardStroke(this, UiTheme.SURFACE, UiTheme.BORDER_STRONG, 1.5f, UiTheme.RADIUS_CARD)
                : UiTheme.card(this, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD));
            if (focus) {
                searching = true;
                landing.setVisibility(View.GONE);
            }
        });
        root.setFocusableInTouchMode(true);
        if (!searching) root.requestFocus();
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
        search.setOnEditorActionListener((v, id, event) -> { hideKeyboard(); return true; });
        refresh();
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    private void showCopyDialog(JSONObject e) {
        new android.app.AlertDialog.Builder(this).setTitle(tr("复制词条"))
            .setItems(new String[]{tr("蒙古文"), tr("转写"), tr("释义与例句"), tr("整个词条")}, (d, w) -> {
                String t = TransliterationDisplay.format(this, field(e, "transliteration"));
                String value = w == 0 ? field(e, "mongolian")
                        : w == 1 ? t
                        : w == 2 ? field(e, "definition")
                        : field(e, "mongolian") + "\n" + t + "\n" + field(e, "definition");
                TextCopy.copy(this, value);
            }).setNegativeButton(tr("取消"), null).show();
    }

    private void openInputGuide() { hideKeyboard(); startActivity(new android.content.Intent(this, InputGuideActivity.class)); }

    private void saveSearchOptions() {
        if (scope == 0) matchMode = 3;
        getSharedPreferences("ui", MODE_PRIVATE).edit()
            .putInt("scope", scope).putInt("match", matchMode)
            .putBoolean("ignoreCase", ignoreCase).putBoolean("fuzzyTransliteration", fuzzy).apply();
        resultPosition = 0;
        resultTop = 0;
    }

    private android.app.Dialog filters() {
        hideKeyboard();
        return SearchFilterSheet.show(this, scope, matchMode, fuzzy, ignoreCase, (field, mode, ambiguous, folded) -> {
            scope = field; matchMode = mode; fuzzy = ambiguous; ignoreCase = folded;
            saveSearchOptions();
            refresh();
        });
    }

    private void updateFavoritesChip() {
        if (favoritesChip == null) return;
        favoritesChip.setText((onlyFavorites ? "★ " : "☆ ") + tr("收藏生词") + "  " + favorites.size());
        favoritesChip.setTextColor(onlyFavorites ? UiTheme.SURFACE : UiTheme.INK_SECONDARY);
        favoritesChip.setBackground(UiTheme.ripplePill(
            this,
            onlyFavorites ? UiTheme.SURFACE_ACTIVE : UiTheme.SURFACE,
            onlyFavorites ? 0 : UiTheme.BORDER,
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
        String trText = TransliterationDisplay.format(MainActivity.this, field(e, "transliteration"));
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
        boolean hasAudio = !e.optString("audio_file").trim().isEmpty();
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
                    LinearLayout card = new LinearLayout(MainActivity.this);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setPadding(dp(16), dp(13), dp(12), dp(13));
                    card.setBackground(UiTheme.rippleCard(MainActivity.this, UiTheme.SURFACE, UiTheme.BORDER, UiTheme.RADIUS_CARD, false));

                    LinearLayout topRow = new LinearLayout(MainActivity.this);
                    topRow.setOrientation(LinearLayout.HORIZONTAL);
                    topRow.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

                    h = new RowHolder();
                    h.headword = new TextView(MainActivity.this);
                    h.headword.setTextSize(17);
                    h.headword.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    h.headword.setTextColor(UiTheme.INK);
                    h.headword.setSingleLine(true);
                    h.headword.setEllipsize(TextUtils.TruncateAt.END);
                    topRow.addView(h.headword, new LinearLayout.LayoutParams(0, -2, 1));

                    h.star = new TextView(MainActivity.this);
                    h.star.setText("★");
                    h.star.setTextSize(13);
                    h.star.setTextColor(UiTheme.INK);
                    h.star.setPadding(dp(8), 0, dp(4), 0);
                    topRow.addView(h.star);

                    h.audioBtn = new ImageView(MainActivity.this);
                    h.audioBtn.setScaleType(ImageView.ScaleType.CENTER);
                    h.audioBtn.setContentDescription(tr("朗读词条"));
                    h.audioBtn.setFocusable(false);
                    h.audioBtn.setFocusableInTouchMode(false);
                    h.audioBtn.setClickable(true);
                    LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(dp(36), dp(36));
                    aLp.leftMargin = dp(4);
                    topRow.addView(h.audioBtn, aLp);

                    h.meta = new TextView(MainActivity.this);
                    h.meta.setTextSize(14);
                    h.meta.setTextColor(UiTheme.INK_MUTED);
                    h.meta.setSingleLine(true);
                    h.meta.setEllipsize(TextUtils.TruncateAt.END);
                    h.meta.setPadding(0, dp(3), 0, 0);
                    card.addView(h.meta);

                    h.definition = new TextView(MainActivity.this);
                    h.definition.setTextSize(14);
                    h.definition.setTextColor(UiTheme.INK_BODY);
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
                h.headword.setText(DictionaryFont.apply(MainActivity.this, headText));

                h.star.setVisibility(item.starred ? View.VISIBLE : View.GONE);

                if (item.hasAudio) {
                    boolean playingThis = key(entry).equals(activeAudioEntryId);
                    styleListAudioButton(h.audioBtn, playingThis);
                    h.audioBtn.setVisibility(View.VISIBLE);
                    h.audioBtn.setOnClickListener(v -> toggleEntryAudio(entry, h.audioBtn, h.audioBtn, null, false));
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
                h.definition.setText(DictionaryFont.apply(MainActivity.this, item.definition));
                return convertView;
            }
        });
        list.setSelectionFromTop(resultPosition, resultTop);
    }

    private void refresh() {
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
        final Set<String> stars = new HashSet<>(favorites);
        final List<String> recentIds = new ArrayList<>(history);
        final List<JSONObject> snapshot = entries;
        list.setAdapter(null);

        if (!loaded) { count.setText(tr("正在准备离线词库…")); return; }

        if (requested.trim().isEmpty()) {
            if (starsOnly) {
                searchWorker.execute(() -> {
                    List<JSONObject> favRows = new ArrayList<>();
                    List<RowItem> items = new ArrayList<>();
                    Map<String, JSONObject> byId = snapshot instanceof IndexedDictionary ? ((IndexedDictionary) snapshot).byId() : null;
                    for (String id : stars) {
                        if (generation != searchGeneration) return;
                        JSONObject e = byId != null ? byId.get(id) : findById(id);
                        if (e != null) { favRows.add(e); items.add(buildRowItem(e, stars)); }
                    }
                    runOnUiThread(() -> {
                        if (generation != searchGeneration || isFinishing() || isDestroyed()) return;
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
                    JSONObject e = byId != null ? byId.get(id) : findById(id);
                    if (e != null) { histRows.add(e); items.add(buildRowItem(e, stars)); }
                }
                runOnUiThread(() -> {
                    if (generation != searchGeneration || isFinishing() || isDestroyed()) return;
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
            runOnUiThread(() -> {
                if (generation != searchGeneration || isFinishing() || isDestroyed()) return;
                count.setText(matches.isEmpty() ? tr("没有匹配词条。") : (more ? matches.size() + "+ " : matches.size()) + tr(" 条结果"));
                if (loadMoreButton != null) loadMoreButton.setVisibility(more ? View.VISIBLE : View.GONE);
                bindList(matches, items);
            });
        }), 120);
    }

    private void settingsPage() {
        if (!settingsOpen) {
            beforeSettingsView = hostFrame;
            beforeSettings = root;
            beforeSettingsLanguage = UiText.language(this);
            beforeSettingsTranslit = TransliterationDisplay.style(this);
            beforeSettingsDetails = details;
        }
        stopAudio();
        details = false;
        settingsOpen = true;
        hideKeyboard();
        shell();

        // Swiss Editorial Top Bar with unified vector Back button
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(topBar, new LinearLayout.LayoutParams(-1, dp(50)));
        topBar.addView(UiTheme.backButton(this, tr("返回"), () -> closeSettings()));

        TextView title = new TextView(this);
        title.setText(tr("设置"));
        title.setTextSize(24);
        title.setTypeface(UiTheme.serif(this));
        title.setTextColor(UiTheme.INK);
        title.setPadding(dp(2), dp(6), 0, dp(10));
        root.addView(title);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(4), 0, dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        sectionCaption(content, tr("偏好"));
        LinearLayout prefCard = cardContainer(content, 0);
        String langSub = UiText.language(this).equals("en") ? "English" : "简体中文";
        settingsRow(prefCard, tr("界面语言"), langSub, () -> languagePicker());
        prefCard.addView(UiTheme.hairline(this));
        String trSub = TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(this))
                ? tr("原始键位转写（qaGan · kereg · mOnggO）")
                : tr("阿尔泰转写（χaɣan · xereg · mönggö）");
        settingsRow(prefCard, tr("转写显示"), trSub, () -> transliterationPicker());
        prefCard.addView(UiTheme.hairline(this));
        settingsRow(prefCard, tr("输入与转写指南"), null, () -> openInputGuide());

        sectionCaption(content, tr("数据管理"));
        LinearLayout dataCard = cardContainer(content, 0);
        settingsRow(dataCard, tr("导入 / 导出与备份"), null, () -> packages());

        sectionCaption(content, tr("词库信息"));
        LinearLayout infoCard = cardContainer(content, 0);
        settingsRow(infoCard, tr("词条数量：") + entries.size(), null, null);
        infoCard.addView(UiTheme.hairline(this));
        TextView audioLabel = settingsRow(infoCard, tr("本地语音：") + (audioCount < 0 ? "…" : audioCount), null, null);
        if (audioCount < 0) {
            List<JSONObject> snapshot = entries;
            new Thread(() -> {
                int n = 0;
                if (snapshot instanceof IndexedDictionary) n = ((IndexedDictionary) snapshot).countAudio();
                else for (JSONObject e : snapshot) if (store.hasAudio(e)) n++;
                final int total = n;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    audioCount = total;
                    audioLabel.setText(tr("本地语音：") + total);
                });
            }, "audio-count").start();
        }
        infoCard.addView(UiTheme.hairline(this));
        final String sourceUrl = "http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12";
        settingsRow(infoCard, tr("数据来源"), sourceUrl, () -> {
            try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(sourceUrl))); }
            catch (android.content.ActivityNotFoundException e) { TextCopy.copy(this, sourceUrl); }
        });
    }

    private void languagePicker() {
        String[] names = {"跟随系统 / System", "简体中文", "English"};
        String selected = getSharedPreferences("ui", MODE_PRIVATE).getString("language", "zh");
        int index = selected.equals("zh") ? 1 : selected.equals("en") ? 2 : 0;
        new android.app.AlertDialog.Builder(this).setTitle(tr("界面语言"))
            .setSingleChoiceItems(names, index, (d, w) -> {
                getSharedPreferences("ui", MODE_PRIVATE).edit().putString("language", new String[]{"system", "zh", "en"}[w]).apply();
                d.dismiss();
                settingsPage();
            }).setNegativeButton(tr("取消"), null).show();
    }

    private void transliterationPicker() {
        String[] names = {tr("阿尔泰转写（χaɣan · xereg · mönggö）"), tr("原始键位转写（qaGan · kereg · mOnggO）")};
        int index = TransliterationDisplay.STYLE_ASCII.equals(TransliterationDisplay.style(this)) ? 1 : 0;
        new android.app.AlertDialog.Builder(this).setTitle(tr("转写显示"))
            .setSingleChoiceItems(names, index, (d, w) -> {
                getSharedPreferences("ui", MODE_PRIVATE).edit()
                    .putString(TransliterationDisplay.PREF_KEY, w == 1 ? TransliterationDisplay.STYLE_ASCII : TransliterationDisplay.STYLE_ALTAIC).apply();
                d.dismiss();
                settingsPage();
            }).setNegativeButton(tr("取消"), null).show();
    }

    private void detail(JSONObject e) {
        recordHistory(key(e));
        stopAudio();
        details = true;
        shell();

        // Uncluttered Swiss Top Action Bar: Back on left, 3 crisp uniform icon actions on right
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(50)));
        header.addView(UiTheme.backButton(this, tr("返回"), () -> home()));
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        final ImageView starBtn = UiTheme.headerIcon(this, R.drawable.ic_star_outline, "", () -> {});
        updateDetailStar(starBtn, e);
        starBtn.setOnClickListener(v -> {
            String k = key(e);
            if (!favorites.remove(k)) favorites.add(k);
            prefs.edit().putStringSet("entries", new HashSet<>(favorites)).apply();
            updateDetailStar(starBtn, e);
        });
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        starLp.rightMargin = dp(4);
        header.addView(starBtn, starLp);

        ImageView copyBtn = UiTheme.headerIcon(this, R.drawable.ic_copy, tr("复制"), () -> showCopyDialog(e));
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        copyLp.rightMargin = dp(4);
        header.addView(copyBtn, copyLp);

        ImageView feedbackBtn = UiTheme.headerIcon(this, R.drawable.ic_flag, UiText.language(this).equals("en") ? "Report" : "反馈", () -> EntryFeedback.show(this, e));
        header.addView(feedbackBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(6), 0, dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // 1. Swiss Architectural Hero Headword Card
        LinearLayout heroCard = cardContainer(content, 2);
        heroCard.setOrientation(LinearLayout.HORIZONTAL);
        heroCard.setBaselineAligned(false);
        heroCard.setPadding(dp(20), dp(20), dp(20), dp(20));
        heroCard.setGravity(Gravity.CENTER_VERTICAL);

        HorizontalScrollView monScroll = new HorizontalScrollView(this);
        monScroll.setHorizontalScrollBarEnabled(false);
        monScroll.setFillViewport(true);
        monScroll.setPadding(dp(2), dp(2), dp(2), dp(2));
        VerticalTextView headMon = new VerticalTextView(this, field(e, "mongolian"), 36, 116, false)
                .setCenterVertically(true);
        int desiredMonW = (int) Math.ceil(headMon.getContentWidth()) + dp(4);
        int monBoxW = Math.max(dp(64), Math.min(dp(148), desiredMonW));
        boolean monScrolls = desiredMonW > monBoxW;
        monScroll.addView(headMon, new FrameLayout.LayoutParams(-2, -1, monScrolls ? (Gravity.START | Gravity.CENTER_VERTICAL) : Gravity.CENTER));
        heroCard.addView(monScroll, new LinearLayout.LayoutParams(monBoxW, -1));

        View vDivider = new View(this);
        vDivider.setBackgroundColor(UiTheme.HAIRLINE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), -1);
        divLp.setMargins(dp(14), dp(4), dp(18), dp(4));
        heroCard.addView(vDivider, divLp);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setGravity(Gravity.CENTER_VERTICAL);
        metaCol.setMinimumHeight((int) Math.ceil(headMon.getContentHeight()) + dp(4));
        heroCard.addView(metaCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView headTr = new TextView(this);
        headTr.setText(TransliterationDisplay.format(this, field(e, "transliteration")));
        headTr.setTypeface(UiTheme.serif(this));
        headTr.setTextSize(26);
        headTr.setLineSpacing(0, 1.08f);
        headTr.setTextColor(UiTheme.INK);
        headTr.setTextIsSelectable(true);
        metaCol.addView(headTr);

        String cyr = field(e, "pronunciation_extra").replace("\n", ", ").trim();
        if (!cyr.isEmpty()) {
            TextView cyrView = new TextView(this);
            cyrView.setText(cyr);
            cyrView.setTextSize(19);
            cyrView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            cyrView.setTextColor(UiTheme.INK_BODY);
            cyrView.setTextIsSelectable(true);
            LinearLayout.LayoutParams cyrLp = new LinearLayout.LayoutParams(-2, -2);
            cyrLp.topMargin = dp(6);
            metaCol.addView(cyrView, cyrLp);
        }

        String ipaRaw = field(e, "pronunciation").trim();
        if (!ipaRaw.isEmpty()) {
            TextView ipaView = new TextView(this);
            ipaView.setText(PronunciationDisplay.format(ipaRaw));
            ipaView.setTypeface(Typeface.SERIF);
            ipaView.setTextSize(18);
            ipaView.setTextColor(UiTheme.INK_MUTED);
            ipaView.setTextIsSelectable(true);
            LinearLayout.LayoutParams ipaLp = new LinearLayout.LayoutParams(-2, -2);
            ipaLp.topMargin = dp(4);
            metaCol.addView(ipaView, ipaLp);
        }

        final boolean hasAudio = !e.optString("audio_file").trim().isEmpty();
        final LinearLayout audioPill = new LinearLayout(this);
        audioPill.setOrientation(LinearLayout.HORIZONTAL);
        audioPill.setGravity(Gravity.CENTER_VERTICAL);
        audioPill.setMinimumHeight(dp(36));
        audioPill.setPadding(dp(13), dp(7), dp(15), dp(7));

        final ImageView audioIcon = new ImageView(this);
        LinearLayout.LayoutParams aiLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        aiLp.rightMargin = dp(7);
        audioPill.addView(audioIcon, aiLp);

        final TextView audioText = new TextView(this);
        audioText.setTextSize(13);
        audioText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        audioPill.addView(audioText);

        styleDetailAudioPill(audioPill, audioIcon, audioText, hasAudio, false);

        if (hasAudio) {
            audioPill.setClickable(true);
            audioPill.setFocusable(true);
            audioPill.setOnClickListener(v -> toggleEntryAudio(e, audioPill, audioIcon, audioText, true));
        }
        LinearLayout.LayoutParams audioLp = new LinearLayout.LayoutParams(-2, -2);
        audioLp.topMargin = dp(14);
        metaCol.addView(audioPill, audioLp);

        // 2. Editorial Definition & Examples Card (dynamic trimmed height eliminates empty bottom voids)
        LinearLayout defCard = cardContainer(content, 12);
        LinearLayout defHeader = new LinearLayout(this);
        defHeader.setGravity(Gravity.CENTER_VERTICAL);
        defHeader.setPadding(dp(18), dp(12), dp(18), dp(11));
        TextView defTitle = new TextView(this);
        defTitle.setText(tr("释义与例句"));
        defTitle.setTextSize(12);
        defTitle.setLetterSpacing(0.08f);
        defTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        defTitle.setTextColor(UiTheme.INK_MUTED);
        defHeader.addView(defTitle, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView swipeHint = new TextView(this);
        swipeHint.setText(UiText.language(this).equals("en") ? "Swipe →" : "左右滑动 →");
        swipeHint.setTextSize(11);
        swipeHint.setTextColor(UiTheme.INK_MUTED);
        swipeHint.setVisibility(View.GONE);
        defHeader.addView(swipeHint);
        defCard.addView(defHeader);
        defCard.addView(UiTheme.hairline(this));

        final HorizontalScrollView panel = new HorizontalScrollView(this);
        panel.setHorizontalScrollBarEnabled(true);
        panel.setPadding(dp(8), dp(6), dp(8), dp(10));
        final VerticalTextView defView = new VerticalTextView(this, field(e, "definition"), 22, 320, true)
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
        TextView colophon = new TextView(this);
        colophon.setText(tr("来源页／段：") + (src.isEmpty() ? tr("未填写") : src));
        colophon.setTextSize(12);
        colophon.setTextColor(UiTheme.INK_MUTED);
        colophon.setPadding(dp(4), dp(14), dp(4), dp(4));
        content.addView(colophon);
    }

    private void updateDetailStar(ImageView btn, JSONObject e) {
        boolean starred = favorites.contains(key(e));
        btn.setImageResource(starred ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
        String desc = starred ? tr("★ 已收藏 · 点击取消") : tr("☆ 收藏词条");
        btn.setContentDescription(desc);
        btn.setTooltipText(desc);
        btn.setBackground(starred
            ? UiTheme.ripplePill(this, UiTheme.SURFACE_SUBTLE, 0, 20, false)
            : UiTheme.rippleGhost(this, 20));
    }

    private void styleListAudioButton(ImageView btn, boolean playing) {
        if (playing) {
            btn.setBackground(UiTheme.ripplePill(this, UiTheme.SURFACE_ACTIVE, 0, 18, true));
            btn.setImageResource(R.drawable.ic_audio_stop);
            btn.clearColorFilter();
        } else {
            btn.setBackground(UiTheme.rippleGhost(this, 18));
            btn.setImageResource(R.drawable.ic_audio);
            btn.setColorFilter(UiTheme.INK_SECONDARY);
        }
    }

    private void styleDetailAudioPill(View container, ImageView icon, TextView label, boolean hasAudio, boolean playing) {
        if (!hasAudio) {
            container.setBackground(UiTheme.rounded(this, UiTheme.BG, 20));
            icon.setImageResource(R.drawable.ic_audio);
            icon.setColorFilter(UiTheme.INK_FAINT);
            label.setText(tr("暂无录音"));
            label.setTextColor(UiTheme.INK_FAINT);
        } else if (playing) {
            container.setBackground(UiTheme.ripplePill(this, UiTheme.SURFACE_ACTIVE, 0, 20, true));
            icon.setImageResource(R.drawable.ic_audio_stop);
            icon.clearColorFilter();
            label.setText(tr("正在播放"));
            label.setTextColor(UiTheme.SURFACE);
        } else {
            container.setBackground(UiTheme.ripplePill(this, 0xFFF2F2F2, UiTheme.BORDER, 20, false));
            icon.setImageResource(R.drawable.ic_audio);
            icon.setColorFilter(UiTheme.INK);
            label.setText(tr("朗读词条"));
            label.setTextColor(UiTheme.INK);
        }
    }

    private void packages() {
        new android.app.AlertDialog.Builder(this).setTitle(tr("词库管理"))
            .setItems(new String[]{tr("导出词库、语音和学习进度 ZIP"), tr("导入词库 ZIP（先预览）"), tr("从 ZIP 恢复学习进度")}, (dialog, which) -> {
                android.content.Intent intent = new android.content.Intent(which == 0 ? android.content.Intent.ACTION_CREATE_DOCUMENT : android.content.Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                intent.setType("application/zip");
                if (which == 0) intent.putExtra(android.content.Intent.EXTRA_TITLE, "mongol-dictionary.zip");
                startActivityForResult(intent, which == 0 ? EXPORT : (which == 1 ? IMPORT : RESTORE_STUDY));
            }).setNegativeButton(tr("返回"), null).show();
    }

    interface Work { Runnable run() throws Exception; }
    private void background(String title, Work work) {
        android.app.ProgressDialog progress = new android.app.ProgressDialog(this);
        progress.setMessage(title);
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            try {
                Runnable done = work.run();
                runOnUiThread(() -> { if (!isDestroyed()) { progress.dismiss(); done.run(); } });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        progress.dismiss();
                        new android.app.AlertDialog.Builder(this).setTitle(tr("未完成"))
                            .setMessage(error.getMessage() == null ? tr("文件无法读取，请检查导入格式。") : error.getMessage())
                            .setPositiveButton(tr("知道了"), null).show();
                    }
                });
            }
        }).start();
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        if (request == EXPORT) background(tr("正在导出…"), () -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException(tr("无法写入文件"));
                store.export(out, entries);
            }
            return () -> Toast.makeText(this, tr("词库、语音和学习进度已导出"), Toast.LENGTH_LONG).show();
        });
        if (request == RESTORE_STUDY) background(tr("正在检查学习备份…"), () -> {
            JSONObject backup;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(tr("无法读取文件"));
                backup = StudyStore.readBackup(in);
            }
            Set<String> available = new HashSet<>();
            for (JSONObject e : entries) available.add(key(e));
            for (Iterator<String> i = backup.getJSONObject("cards").keys(); i.hasNext();)
                if (!available.contains(i.next())) throw new IOException(tr("请先导入备份中的词库，再恢复学习进度"));
            return () -> new android.app.AlertDialog.Builder(this).setTitle(tr("恢复学习进度"))
                .setMessage(tr("此备份含 ") + backup.optJSONObject("cards").length() + tr(" 个学习词条。恢复将替换当前学习进度和设置；词库与收藏不变。"))
                .setNegativeButton(tr("取消"), null)
                .setPositiveButton(tr("恢复"), (d, w) -> background(tr("正在恢复…"), () -> {
                    new StudyStore(this).restore(backup, available);
                    return () -> Toast.makeText(this, tr("学习进度已恢复"), Toast.LENGTH_LONG).show();
                })).show();
        });
        if (request == IMPORT) background(tr("正在检查导入包…"), () -> {
            DictionaryStore.Plan plan;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(tr("无法读取文件"));
                plan = store.preview(in, entries);
            }
            return () -> new android.app.AlertDialog.Builder(this).setTitle(tr("确认导入变更")).setMessage(plan.summary())
                .setNegativeButton(tr("取消"), null)
                .setPositiveButton(tr("导入"), (dialog, which) -> background(tr("正在保存…"), () -> {
                    store.commit(plan);
                    List<JSONObject> imported = store.load();
                    return () -> { audioCount = -1; entries = imported; home(); Toast.makeText(this, tr("导入完成"), Toast.LENGTH_LONG).show(); };
                })).show();
        });
    }

    private void toggleEntryAudio(JSONObject entry, View containerView, ImageView iconView, TextView labelView, boolean isDetail) {
        String id = key(entry);
        if (id.equals(activeAudioEntryId)) {
            stopAudio();
            return;
        }
        stopAudio();
        final int gen = ++audioGeneration;
        activeAudioEntryId = id;
        activeAudioContainer = containerView;
        activeAudioIcon = iconView;
        activeAudioLabel = labelView;
        activeAudioIsDetail = isDetail;
        if (isDetail && containerView != null && iconView != null && labelView != null) {
            styleDetailAudioPill(containerView, iconView, labelView, true, true);
        } else if (iconView != null) {
            styleListAudioButton(iconView, true);
        }
        new Thread(() -> {
            File file = store.audio(entry);
            runOnUiThread(() -> {
                if (gen != audioGeneration || isFinishing() || isDestroyed()) return;
                if (file == null || !file.isFile()) {
                    stopAudio();
                    Toast.makeText(MainActivity.this, tr("无法读取语音"), Toast.LENGTH_SHORT).show();
                    return;
                }
                player = new MediaPlayer();
                player.setOnPreparedListener(MediaPlayer::start);
                player.setOnCompletionListener(p -> stopAudio());
                player.setOnErrorListener((p, what, extra) -> {
                    stopAudio();
                    Toast.makeText(MainActivity.this, tr("语音无法播放，请检查音频格式"), Toast.LENGTH_LONG).show();
                    return true;
                });
                try {
                    player.setDataSource(file.getAbsolutePath());
                    player.prepareAsync();
                } catch (Exception error) {
                    stopAudio();
                    Toast.makeText(MainActivity.this, tr("无法读取语音"), Toast.LENGTH_SHORT).show();
                }
            });
        }, "audio-load").start();
    }

    private void stopAudio() {
        audioGeneration++;
        if (wordAudio != null) wordAudio.stop();
        if (player != null) { player.release(); player = null; }
        activeAudioEntryId = null;
        if (activeAudioIsDetail && activeAudioContainer != null && activeAudioIcon != null && activeAudioLabel != null) {
            styleDetailAudioPill(activeAudioContainer, activeAudioIcon, activeAudioLabel, true, false);
        } else if (activeAudioIcon != null) {
            styleListAudioButton(activeAudioIcon, false);
        }
        activeAudioContainer = null;
        activeAudioIcon = null;
        activeAudioLabel = null;
        activeAudioIsDetail = false;
    }

    @Override protected void onDestroy() { searchGeneration++; searchHandler.removeCallbacksAndMessages(null); searchWorker.shutdownNow(); super.onDestroy(); }
    @Override protected void onStop() { stopAudio(); super.onStop(); }
    @Override public void onBackPressed() {
        if (settingsOpen) closeSettings();
        else if (details) home();
        else if (searching) { hideKeyboard(); searching = false; home(); }
        else moveTaskToBack(true);
    }
    @Override public void onSaveInstanceState(Bundle out) {
        out.putBoolean("searching", searching);
        out.putBoolean("settingsOpen", settingsOpen);
        out.putInt("resultPosition", resultPosition);
        out.putInt("resultTop", resultTop);
        out.putString("query", query);
        out.putBoolean("favorites", onlyFavorites);
        super.onSaveInstanceState(out);
    }
}
