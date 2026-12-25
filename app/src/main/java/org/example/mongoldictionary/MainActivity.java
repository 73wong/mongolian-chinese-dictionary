package org.example.mongoldictionary;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    List<JSONObject> entries = new ArrayList<>();
    Set<String> favorites;
    final List<String> history = new ArrayList<>();
    SharedPreferences prefs, historyPrefs;
    DictionaryStore store;

    final HomeScreen results = new HomeScreen(this);
    final DetailScreen detailScreen = new DetailScreen(this);
    final SettingsScreen settings = new SettingsScreen(this);
    final EntryAudio audio = new EntryAudio(this);
    final DictionaryTransfers transfers = new DictionaryTransfers(this);
    boolean details, settingsOpen;
    String detailId;
    LinearLayout root;
    View beforeSettingsView;
    LinearLayout beforeSettings;
    private String beforeSettingsLanguage, beforeSettingsTranslit;
    private boolean beforeSettingsDetails;
    boolean loaded;

    int dp(int n) { return UiTheme.dp(this, n); }
    String tr(String zh) { return UiText.get(this, zh); }
    String field(JSONObject e, String name) { return name.equals("definition") ? ReferenceDefinitions.text(e) : e.optString(name, ""); }
    String key(JSONObject e) { return field(e, "id"); }
    private String legacyKey(JSONObject e) {
        return field(e, "mongolian") + "\u0001" + field(e, "transliteration") + "\u0001" + field(e, "source_page") + "\u0001" + e.optString("definition");
    }
    void hideKeyboard() {
        if (root == null) return;
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    void closeSettings() {
        settingsOpen = false;
        getIntent().removeExtra("destination");
        if (beforeSettingsView != null && beforeSettings != null
                && UiText.language(this).equals(beforeSettingsLanguage)
                && TransliterationDisplay.style(this).equals(beforeSettingsTranslit)) {
            hostFrame = (FrameLayout) beforeSettingsView;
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

    void recordHistory(String id) {
        if (id == null || id.isEmpty()) return;
        history.remove(id);
        history.add(0, id);
        while (history.size() > 30) history.remove(history.size() - 1);
        historyPrefs.edit().putString("ids", String.join("\n", history)).apply();
    }

    void clearHistory() {
        history.clear();
        historyPrefs.edit().remove("ids").apply();
        results.refresh();
    }

    JSONObject findById(String id) {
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
        results.restore(state);
        settingsOpen = state != null && state.getBoolean("settingsOpen");
        String restoreDetail = state == null ? null : state.getString("detailId");
        store = new DictionaryStore(this);
        final boolean restoreSettings = settingsOpen;
        final Set<String> startupFavorites = new HashSet<>(favorites);
        final boolean needsMigration = !prefs.getBoolean("migratedV1", false);
        home();
        new Thread(() -> {
            try {
                List<JSONObject> loadedRows = store.load();
                JSONObject restoredEntry = restoreDetail == null ? null : ((IndexedDictionary) loadedRows).byId().get(restoreDetail);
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
                        if (results.startupMenu != null) results.startupMenu.setEnabled(true);
                        if (restoreSettings || "settings".equals(getIntent().getStringExtra("destination"))) settingsPage();
                        else if (restoredEntry != null) detailScreen.detail(restoredEntry);
                        else results.refresh();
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
    void shell() {
        results.cancel();
        hostFrame = new FrameLayout(this);
        hostFrame.setBackgroundColor(UiTheme.colors(this).BG);
        root = UiTheme.wrapResponsive(this, hostFrame);
        root.setPadding(dp(18), dp(10), dp(18), dp(10));
        setContentView(hostFrame);
    }

    private TextView label(String text, int size) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(UiTheme.colors(this).INK);
        t.setTextIsSelectable(true);
        t.setPadding(0, dp(6), 0, dp(6));
        root.addView(t);
        return t;
    }

    LinearLayout cardContainer(LinearLayout parent, int topMarginDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.card(this, UiTheme.colors(this).SURFACE, UiTheme.colors(this).BORDER, UiTheme.RADIUS_CARD));
        UiTheme.clipRounded(card, UiTheme.RADIUS_CARD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topMarginDp);
        parent.addView(card, lp);
        return card;
    }

    void openInputGuide() { hideKeyboard(); startActivity(new android.content.Intent(this, InputGuideActivity.class)); }

    void home() { results.show(); }

    void settingsPage() {
        if (!settingsOpen) {
            beforeSettingsView = hostFrame;
            beforeSettings = root;
            beforeSettingsLanguage = UiText.language(this);
            beforeSettingsTranslit = TransliterationDisplay.style(this);
            beforeSettingsDetails = details;
        }
        audio.stopAudio();
        details = false;
        settingsOpen = true;
        hideKeyboard();
        shell();

        settings.show();
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        transfers.accept(request, result, data);
    }

    @Override protected void onDestroy() {
        results.destroy();
        transfers.dismiss();
        super.onDestroy();
    }
    @Override protected void onStop() { audio.stopAudio(); super.onStop(); }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        VerticalSelection.observeTouch(this, event);
        return super.dispatchTouchEvent(event);
    }

    @Override public void onBackPressed() {
        if (VerticalSelection.dismiss(this)) return;
        if (!details && !settingsOpen && results.isDrawerOpen()) { results.closeDrawer(); return; }
        if (!details && !settingsOpen && results.isFavoritesOnly()) { results.exitFavorites(); return; }
        if (settingsOpen) closeSettings();
        else if (details) home();
        else if (results.searching) { hideKeyboard(); results.searching = false; home(); }
        else moveTaskToBack(true);
    }
    @Override public void onSaveInstanceState(Bundle out) {
        results.save(out);
        out.putBoolean("settingsOpen", settingsOpen);
        if (details) out.putString("detailId", detailId);
        super.onSaveInstanceState(out);
    }
}
