package org.example.mongoldictionary;

import android.content.Context;
import android.content.ContextWrapper;
import java.io.*;
import java.util.Collections;
import java.util.UUID;
import org.json.JSONObject;

/** A real release pack is supplied separately, never bundled in the test APK. */
final class VoicePackChecks {
    private static void reject(VoicePack voice) throws Exception {
        try {
            voice.install(new ByteArrayInputStream(new byte[]{80, 75, 3, 4}));
            throw new AssertionError("Truncated pack accepted");
        } catch (IOException expected) {
            // Wrong version or incomplete stream must not change installed audio.
        }
    }

    static String run(Context app) throws Exception {
        ImportChecks.require(BuildConfig.LITE, "Requires -Plite");
        File dir = new File(app.getCacheDir(), "voice-" + UUID.randomUUID());
        ImportChecks.require(dir.mkdirs(), "Test directory");
        Context isolated = new ContextWrapper(app) {
            @Override public File getFilesDir() { return dir; }
        };
        try {
            DictionaryStore store = new DictionaryStore(isolated);
            IndexedDictionary rows = (IndexedDictionary)store.load();
            ImportChecks.require(rows.size() == 52904, "Incomplete lite dictionary");
            JSONObject sample = rows.search("kereg", 2, 1, false, false,
                    Collections.emptySet(), false, () -> false).get(0);
            reject(store.voice);
            ImportChecks.require(!store.hasAudio(sample) && store.audio(sample) == null, "Phantom audio");
            store.export(new ByteArrayOutputStream(), Collections.singletonList(sample));
            File source = new File(app.getExternalFilesDir(null), "toli-voice-v1.zip");
            try (InputStream in = new FileInputStream(source)) {
                store.voice.install(in);
            }
            reject(store.voice);
            DictionaryStore reopened = new DictionaryStore(isolated);
            ImportChecks.require(reopened.hasAudio(sample), "Installation not persistent");
            ByteArrayOutputStream backup = new ByteArrayOutputStream();
            reopened.export(backup, Collections.singletonList(sample));
            ImportChecks.require(reopened.preview(new ByteArrayInputStream(backup.toByteArray()),
                    Collections.singletonList(sample)).audioAdded == 1, "Missing exported audio");
            ImportChecks.decode(reopened, sample);
            ImportChecks.require(!new File(dir, "voice-install.tmp").exists(), "Partial data left behind");
            return "PASS: lite search, empty export, verified voice ZIP, rollback, reopen, export and decode";
        } finally {
            ImportChecks.delete(dir);
        }
    }
}
