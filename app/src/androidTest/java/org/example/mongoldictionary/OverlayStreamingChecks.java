package org.example.mongoldictionary;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.SystemClock;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/** Verify >1 MiB streaming overlays, boundary integrity, re-import, cache invalidation and index parity. */
final class OverlayStreamingChecks {
    private static final int OLD_LIMIT = 1024 * 1024;
    private static final String[] OVERLAYS = {
        "supplemental-entries.json",
        "headword-corrections.json",
        "pronunciation-corrections.json",
        "cyrillic-additions.json",
        "cyrillic-corrections.json",
        "reference-resolutions.json",
        "definition-corrections.json",
    };

    private interface ItemFactory { String build(int index); }

    private static File writePaddedArray(File dir, String name, int minBytes, int maxBytes, ItemFactory padding, String tailJson, boolean limitCount) throws Exception {
        File file = new File(dir, name);
        long bytes = 0;
        try (Writer out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            out.write('[');
            bytes += 1;
            int idx = 0;
            while (bytes + tailJson.getBytes(StandardCharsets.UTF_8).length + 4 < minBytes) {
                if (idx > 0) {
                    out.write(',');
                    bytes += 1;
                }
                String item = padding.build(idx++);
                out.write(item);
                bytes += item.getBytes(StandardCharsets.UTF_8).length;
                if (limitCount && idx >= 25) break;
            }
            if (idx > 0) {
                out.write(',');
                bytes += 1;
            }
            out.write(tailJson);
            bytes += tailJson.getBytes(StandardCharsets.UTF_8).length;
            out.write(']');
        }
        long actual = file.length();
        if (!limitCount && actual < minBytes) throw new AssertionError(name + " smaller than target: " + actual + " < " + minBytes);
        if (maxBytes > 0 && actual > maxBytes) throw new AssertionError(name + " exceeded max target: " + actual + " > " + maxBytes);
        return file;
    }

    private static Map<String, File> buildFixtureSet(File dir, int defMinBytes, int defMaxBytes, int extraMinBytes) throws Exception {
        Map<String, File> files = new HashMap<>();
        String padText = String.join("", Collections.nCopies(160, "测"));
        files.put("supplemental-entries.json", writePaddedArray(
            dir, "supplemental-entries.json", extraMinBytes, 0,
            i -> "{\"id\":\"sup-pad-" + i + "\",\"mongolian\":\"ᠠ\",\"transliteration\":\"sup-" + i + "\",\"definition\":\"" + padText + "\"}",
            "{\"id\":\"sup-tail\",\"mongolian\":\"ᠪᠠᠭ᠎ᠠ\",\"transliteration\":\"supTail\",\"definition\":\"①末条补充义\"}",
            false
        ));
        files.put("headword-corrections.json", writePaddedArray(
            dir, "headword-corrections.json", 4096, 0,
            i -> "{\"id\":\"hw-pad-" + i + "\",\"original_mongolian\":\"ᠠ\",\"original_transliteration\":\"a" + i + "\",\"mongolian\":\"ᠡ\",\"transliteration\":\"e" + i + "\"}",
            "{\"id\":\"hw-tail\",\"original_mongolian\":\"ᠬᠤᠪᠢ\",\"original_transliteration\":\"qubiOld\",\"mongolian\":\"ᠬᠤᠪᠢᠰ\",\"transliteration\":\"qubiNew\"}",
            true
        ));
        files.put("pronunciation-corrections.json", writePaddedArray(
            dir, "pronunciation-corrections.json", 2048, 0,
            i -> "{\"id\":\"pr-pad-" + i + "\",\"transliteration\":\"pr" + i + "\",\"from\":\"a\",\"to\":\"b\"}",
            "{\"id\":\"def-tail\",\"transliteration\":\"defTail\",\"from\":\"old_ipa\",\"to\":\"new_ipa\"}",
            true
        ));
        files.put("cyrillic-additions.json", writePaddedArray(
            dir, "cyrillic-additions.json", 4096, 0,
            i -> "{\"id\":\"ca-pad-" + i + "\",\"transliteration\":\"ca" + i + "\",\"cyrillic\":\"тест\"}",
            "{\"id\":\"cyr-add-tail\",\"transliteration\":\"cyrAddTail\",\"cyrillic\":\"нэмэлт\"}",
            true
        ));
        files.put("cyrillic-corrections.json", writePaddedArray(
            dir, "cyrillic-corrections.json", extraMinBytes, 0,
            i -> "{\"id\":\"cc-pad-" + i + "\",\"transliteration\":\"cc" + i + "\",\"from\":\"хуучин_" + padText + "\",\"to\":\"шинэ\"}",
            "{\"id\":\"cyr-corr-tail\",\"transliteration\":\"cyrCorrTail\",\"from\":\"буруу\",\"to\":\"зөв\"}",
            false
        ));
        files.put("reference-resolutions.json", writePaddedArray(
            dir, "reference-resolutions.json", 4096, 0,
            i -> "{\"id\":\"rr-pad-" + i + "\",\"target_id\":\"rr-t\",\"original\":\"⇒ ᠠ\",\"target_definition\":\"靶\",\"chain\":[],\"chain_definitions\":[]}",
            "{\"id\":\"ref-src\",\"target_id\":\"def-tail\",\"original\":\"⇒ ᠲᠡᠰᠲ\",\"target_definition\":\"orig-tail\",\"chain\":[],\"chain_definitions\":[],\"resolved_definition\":\"①末条参见义\"}",
            true
        ));
        files.put("definition-corrections.json", writePaddedArray(
            dir, "definition-corrections.json", defMinBytes, defMaxBytes,
            i -> "{\"id\":\"dc-pad-" + i + "\",\"transliteration\":\"dc" + i + "\",\"original\":\"orig\",\"definition\":\"①填充释义：" + padText + "\"}",
            "{\"id\":\"def-tail\",\"transliteration\":\"defTail\",\"original\":\"orig-tail\",\"definition\":\"①流式边界末条释义\"},"
                + "{\"id\":\"def-wrong-orig\",\"transliteration\":\"wrongOrig\",\"original\":\"expected-orig\",\"definition\":\"①不应覆盖原义不符\"},"
                + "{\"id\":\"def-wrong-tr\",\"transliteration\":\"expectedTr\",\"original\":\"orig-match\",\"definition\":\"①不应覆盖转写不符\"}",
            false
        ));
        File opt = new File(dir, "optional-n-forms.json");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(opt), StandardCharsets.UTF_8)) { out.write("{}"); }
        files.put("optional-n-forms.json", opt);
        return files;
    }

    private static ReferenceDefinitions.AssetOpener openerFor(Map<String, File> files) {
        return name -> {
            File file = files.get(name);
            if (file == null) throw new IOException("Missing test asset: " + name);
            return new FileInputStream(file);
        };
    }

    private static List<JSONObject> sampleBaseRows() throws Exception {
        List<JSONObject> rows = new ArrayList<>();
        rows.add(new JSONObject().put("id", "hw-tail").put("mongolian", "ᠬᠤᠪᠢ").put("transliteration", "qubiOld").put("definition", "词头样本"));
        rows.add(new JSONObject().put("id", "cyr-add-tail").put("mongolian", "ᠨᠡᠮᠡᠯᠲᠡ").put("transliteration", "cyrAddTail").put("definition", "补写样本"));
        rows.add(new JSONObject().put("id", "cyr-corr-tail").put("mongolian", "ᠵᠥᠪ").put("transliteration", "cyrCorrTail").put("pronunciation_extra", "буруу").put("definition", "拼写校正样本"));
        rows.add(new JSONObject().put("id", "ref-src").put("mongolian", "ᠲᠡᠰᠲ").put("transliteration", "refSrc").put("definition", "⇒ ᠲᠡᠰᠲ"));
        rows.add(new JSONObject().put("id", "def-tail").put("mongolian", "ᠰᠡᠭᠦᠯ").put("transliteration", "defTail").put("pronunciation", "old_ipa").put("definition", "orig-tail"));
        rows.add(new JSONObject().put("id", "def-wrong-orig").put("mongolian", "ᠪᠤᠷᠤᠭᠤ").put("transliteration", "wrongOrig").put("definition", "actual-changed-orig"));
        rows.add(new JSONObject().put("id", "def-wrong-tr").put("mongolian", "ᠥᠭᠡᠷ᠎ᠡ").put("transliteration", "actualTr").put("definition", "orig-match"));
        return rows;
    }

    private static void verifyAppliedRows(List<JSONObject> rows, boolean expectTail) throws Exception {
        Map<String, JSONObject> byId = new HashMap<>();
        for (JSONObject r : rows) byId.put(r.getString("id"), r);
        ImportChecks.require("①末条补充义".equals(ReferenceDefinitions.text(byId.get("sup-tail"))), "Supplemental tail missing");
        ImportChecks.require("qubiNew".equals(byId.get("hw-tail").getString("transliteration")), "Headword tail missing");
        ImportChecks.require("нэмэлт".equals(byId.get("cyr-add-tail").getString("pronunciation_extra")), "Cyrillic addition tail missing");
        ImportChecks.require("зөв".equals(byId.get("cyr-corr-tail").getString("pronunciation_extra")), "Cyrillic correction tail missing");
        ImportChecks.require("①末条参见义".equals(ReferenceDefinitions.text(byId.get("ref-src"))), "Reference resolution tail missing");
        ImportChecks.require("actual-changed-orig".equals(ReferenceDefinitions.text(byId.get("def-wrong-orig"))), "Original mismatch must not apply");
        ImportChecks.require("orig-match".equals(ReferenceDefinitions.text(byId.get("def-wrong-tr"))), "Transliteration mismatch must not apply");
        if (expectTail) {
            ImportChecks.require("①流式边界末条释义".equals(ReferenceDefinitions.text(byId.get("def-tail"))), "Over-1MiB definition tail missing");
        }
    }

    private static void checkMalformedRejection(Map<String, File> valid) throws Exception {
        byte[] dummy = "[{\"id\":\"_none\",\"transliteration\":\"_none\",\"target_id\":\"_none\"}]".getBytes(StandardCharsets.UTF_8);
        String[] arrays = {
            "supplemental-entries.json", "headword-corrections.json",
            "cyrillic-additions.json", "cyrillic-corrections.json",
            "reference-resolutions.json", "definition-corrections.json",
            "pronunciation-corrections.json"
        };
        byte[][] badPayloads = {
            "[{\"id\":\"broken\"".getBytes(StandardCharsets.UTF_8),
            "[{\"id\":\"_none\"}] trailing".getBytes(StandardCharsets.UTF_8),
            "[{\"id\":\"_none\"}],{}".getBytes(StandardCharsets.UTF_8),
        };
        for (String target : arrays) {
            for (byte[] bad : badPayloads) {
                boolean rejected = false;
                try {
                    if ("pronunciation-corrections.json".equals(target)) {
                        ReferenceDefinitions.streamArray(name -> new ByteArrayInputStream(bad), target, "Trailing", ignored -> {});
                    } else {
                        ReferenceDefinitions.apply(name -> {
                            if (name.equals(target)) return new ByteArrayInputStream(bad);
                            if (name.equals("optional-n-forms.json")) return new FileInputStream(valid.get(name));
                            return new ByteArrayInputStream(dummy);
                        }, sampleBaseRows());
                    }
                } catch (Exception expected) {
                    rejected = true;
                }
                ImportChecks.require(rejected, "Accepted truncated or trailing JSON for " + target);
            }
        }
    }

    static String run(Context context) throws Exception {
        File root = new File(context.getCacheDir(), "overlay-streaming-" + UUID.randomUUID());
        if (!root.mkdirs()) throw new IOException("Cannot create streaming test dir");
        try {
            File underDir = new File(root, "under"); underDir.mkdirs();
            Map<String, File> underFiles = buildFixtureSet(underDir, OLD_LIMIT - 8192, OLD_LIMIT - 64, 4096);
            List<JSONObject> underRows = sampleBaseRows();
            ReferenceDefinitions.apply(openerFor(underFiles), underRows);
            verifyAppliedRows(underRows, true);

            File overDir = new File(root, "over"); overDir.mkdirs();
            Map<String, File> overFiles = buildFixtureSet(overDir, OLD_LIMIT + 128 * 1024, 0, OLD_LIMIT + 64 * 1024);
            long overDefBytes = overFiles.get("definition-corrections.json").length();
            ImportChecks.require(overDefBytes > OLD_LIMIT, "Over-boundary fixture too small");
            List<JSONObject> overRows = sampleBaseRows();
            ReferenceDefinitions.apply(openerFor(overFiles), overRows);
            verifyAppliedRows(overRows, true);

            checkMalformedRejection(overFiles);

            // Full re-import, cache invalidation, and index parity over >1 MiB overlays.
            File storeDir = new File(root, "store"); storeDir.mkdirs();
            Context isolated = new ContextWrapper(context) { @Override public File getFilesDir() { return storeDir; } };
            ReferenceDefinitions.AssetOpener overOpener = openerFor(overFiles);
            DictionaryStore store = new DictionaryStore(isolated, overOpener);
            DictionaryStore.Plan initial = new DictionaryStore.Plan();
            for (JSONObject row : sampleBaseRows()) initial.rows.add(row);
            store.commit(initial);

            List<JSONObject> loaded = store.load();
            ImportChecks.require(loaded instanceof IndexedDictionary, "Imported over-1MiB store must use IndexedDictionary");
            IndexedDictionary indexed = (IndexedDictionary) loaded;
            verifyAppliedRows(indexed, true);

            Map<String, JSONObject> map = indexed.byId();
            ImportChecks.require("new_ipa".equals(map.get("def-tail").optString("pronunciation")), "Pronunciation stream missing");
            for (String[] check : new String[][]{
                {"4", "流式边界末条释义", "def-tail"},
                {"4", "①末条补充义", "sup-tail"},
                {"3", "зөв", "cyr-corr-tail"},
                {"2", "qubiNew", "hw-tail"},
            }) {
                int scope = Integer.parseInt(check[0]);
                List<JSONObject> sqlHits = indexed.search(check[1], scope, 1, false, false, Collections.emptySet(), false, () -> false);
                List<String> expected = new ArrayList<>();
                for (JSONObject row : indexed) if (SearchRules.matches(row, check[1], scope, 1, false, false)) expected.add(row.getString("id"));
                ImportChecks.require(sqlHits.size() == 1 && check[2].equals(sqlHits.get(0).getString("id")) && expected.equals(Collections.singletonList(check[2])),
                    "Indexed parity failed for " + check[1]);
            }

            // Cache invalidation: mutate def-tail original definition + add a new row, re-commit, verify rebuild.
            DictionaryStore.Plan refresh = new DictionaryStore.Plan();
            for (JSONObject row : sampleBaseRows()) {
                if ("def-tail".equals(row.getString("id"))) row.put("definition", "已重导入新原义");
                refresh.rows.add(row);
            }
            refresh.rows.add(new JSONObject().put("id", "reimport-v2").put("mongolian", "ᠰᠢᠨ᠎ᠡ").put("transliteration", "sineV2").put("definition", "重导入缓存失效验证"));
            store.commit(refresh);
            IndexedDictionary reloaded = (IndexedDictionary) new DictionaryStore(isolated, overOpener).load();
            ImportChecks.require("已重导入新原义".equals(ReferenceDefinitions.text(reloaded.byId().get("def-tail"))),
                "Cache invalidation failed or mismatched original was overwritten");
            ImportChecks.require(reloaded.search("流式边界末条释义", 4, 1, false, false, Collections.emptySet(), false, () -> false).isEmpty(),
                "Stale definition index remained after re-import");
            ImportChecks.require(reloaded.search("重导入缓存失效验证", 4, 1, false, false, Collections.emptySet(), false, () -> false).size() == 1,
                "New re-imported entry missing from index");

            // Measure parse duration & heap delta across all real bundled streaming overlays.
            System.gc();
            Runtime rt = Runtime.getRuntime();
            long heapBefore = rt.totalMemory() - rt.freeMemory();
            long peakDelta = 0;
            int bundledCount = 0;
            long startMs = SystemClock.elapsedRealtime();
            for (String asset : OVERLAYS) {
                final int[] c = {0};
                ReferenceDefinitions.streamArray(context, asset, "Trailing " + asset, ignored -> c[0]++);
                bundledCount += c[0];
                peakDelta = Math.max(peakDelta, (rt.totalMemory() - rt.freeMemory()) - heapBefore);
            }
            long streamMs = SystemClock.elapsedRealtime() - startMs;
            return "streaming ok (over_def_bytes=" + overDefBytes + ", overlays_entries=" + bundledCount
                + ", stream_ms=" + streamMs + ", heap_delta_kb=" + Math.max(0, peakDelta / 1024) + ")";
        } finally {
            ImportChecks.delete(root);
        }
    }
}
