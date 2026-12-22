package org.example.mongoldictionary;

import android.content.Context;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Two complete traditional spellings of a single headword. Never change the source key. */
final class OptionalNForms {
    private static final String MARK = "(᠊ᠨ)";
    private static final Pattern VOWEL_ENDING = Pattern.compile("[ᠠ-ᡂ][᠋-᠍ᠠ-ᡂ]*\u180E?[ᠠ-ᠦ]");
    final String plain;
    final String nasal;

    private OptionalNForms(String head, String nasal) {
        this.plain = stripMark(head);
        this.nasal = nasal;
    }

    static OptionalNForms get(JSONObject row) {
        String nasal = row.optString("with_n");
        return nasal.isEmpty() ? null : new OptionalNForms(row.optString("mongolian"), nasal);
    }

    private static String stripMark(String head) {
        return head.endsWith(MARK) ? head.substring(0, head.length() - MARK.length()) : head;
    }

    // Keep in sync with tools/build_dictionary_db.py. An imported row may have changed
    // since its last export, so never reuse an old derived spelling.
    static void apply(Context context, List<JSONObject> rows) throws Exception {
        apply(name -> context.getAssets().open(name), rows);
    }

    static void apply(ReferenceDefinitions.AssetOpener assets, List<JSONObject> rows) throws Exception {
        JSONObject special;
        try (InputStream stream = assets.open("optional-n-forms.json")) {
            special = new JSONObject(new String(DictionaryStore.read(stream, 1024 * 1024), StandardCharsets.UTF_8));
        }
        for (JSONObject row : rows) {
            row.remove("with_n");
            String head = row.optString("mongolian");
            if (!head.endsWith(MARK) && !(row.optString("transliteration").contains("(n)")
                    && row.optString("definition").equals("⇒ " + head + MARK))) continue;
            String base = stripMark(head);
            String form = special.optString(base);
            // MVS separates a FINAL a/e only. Preserve the rest of the spelling, including FVS.
            if (form.isEmpty() && VOWEL_ENDING.matcher(base).matches()) {
                form = base.replace("\u180E", "") + "ᠨ";
            }
            if (!form.isEmpty()) row.put("with_n", form);
        }
    }
}
