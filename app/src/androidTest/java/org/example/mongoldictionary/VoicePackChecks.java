package org.example.mongoldictionary;

import android.content.Context;
import android.content.ContextWrapper;
import android.media.MediaPlayer;
import java.io.*;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import static org.example.mongoldictionary.ImportChecks.require;

/** Exercise both real, pinned packs without writing to the user's dictionary. */
final class VoicePackChecks {
    private static void reject(VoicePack voice, InputStream in) throws Exception {
        try (InputStream source = in) {
            voice.install(source);
            throw new AssertionError("Damaged pack accepted");
        } catch (IOException expected) {
            // No change to previously installed audio.
        }
    }

    static void play(File clip, String extension) throws Exception {
        require(clip != null && clip.getName().endsWith(extension), "Wrong format " + clip);
        MediaPlayer player = new MediaPlayer();
        CountDownLatch end = new CountDownLatch(1);
        try {
            player.setOnCompletionListener(p -> end.countDown());
            player.setOnErrorListener((p, what, extra) -> true);
            player.setDataSource(clip.getAbsolutePath());
            player.prepare();
            require(player.getDuration() > 0, "No duration " + clip);
            player.start();
            require(end.await(8, TimeUnit.SECONDS), "Playback failed " + clip);
        } finally {
            player.release();
        }
    }

    static String run(Context app) throws Exception {
        require(BuildConfig.LITE, "Requires -Plite");
        File dir = new File(app.getCacheDir(), "voice-" + UUID.randomUUID());
        require(dir.mkdirs(), "Test directory");
        Context isolated = new ContextWrapper(app) {
            @Override public File getFilesDir() { return dir; }
            @Override public File getCacheDir() { return dir; }
        };
        try {
            DictionaryStore store = new DictionaryStore(isolated);
            IndexedDictionary rows = (IndexedDictionary)store.load();
            require(rows.size() == ImportChecks.bundledCount(isolated), "Incomplete lite dictionary");
            JSONObject sample = rows.search("kereg", 2, 1, false, false,
                    Collections.emptySet(), false, () -> false).get(0);
            reject(store.voice, new ByteArrayInputStream(new byte[]{80, 75, 3, 4}));
            require(!store.hasAudio(sample) && store.audio(sample) == null, "Phantom audio");
            store.export(new ByteArrayOutputStream(), Collections.singletonList(sample));
            File legacy = new File(app.getExternalFilesDir(null), "toli-voice-v1.zip");
            if (!legacy.isFile()) legacy = new File(app.getFilesDir(), "voice-" + BuildConfig.VOICE_SHA256 + ".zip");
            try (InputStream in = new FileInputStream(legacy)) {
                store.voice.install(in);
            }
            require(store.voice.version() == 1, "Legacy pack not detected");
            play(store.audio(sample), ".mp3");
            File source = new File(app.getExternalFilesDir(null), "toli-voice-v2.zip");
            try (InputStream in = new FileInputStream(source)) {
                store.voice.install(in);
            }
            require(store.voice.version() == 2, "V2 not detected");
            require(!new File(dir, "voice-" + BuildConfig.VOICE_SHA256 + ".zip").exists(), "Old copy still stored");
            // Corrupt one byte without changing the ZIP length.
            reject(store.voice, new FilterInputStream(new FileInputStream(source)) {
                boolean changed;
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    int n = super.read(b, off, len);
                    if (!changed && n > 0) { b[off] ^= 1; changed = true; }
                    return n;
                }
            });
            DictionaryStore reopened = new DictionaryStore(isolated);
            require(reopened.voice.version() == 2 && reopened.hasAudio(sample), "Installation not persistent");
            play(reopened.audio(sample), ".ogg");
            JSONObject protectedRow = new JSONObject().put("audio_file",
                    "141499665acd22b77ba4b5261d90d602632c49fa49701915c1bec2602787f130.mp3");
            play(reopened.audio(protectedRow), ".mp3");
            ByteArrayOutputStream backup = new ByteArrayOutputStream();
            reopened.export(backup, Collections.singletonList(sample));
            DictionaryStore.Plan plan = reopened.preview(new ByteArrayInputStream(backup.toByteArray()),
                    Collections.singletonList(sample));
            require(plan.audioAdded == 1, "Missing exported audio");
            require(plan.audio.keySet().iterator().next().endsWith(".ogg"), "Wrong exported extension");
            require(!new File(dir, "voice-install.tmp").exists(), "Partial data left behind");
            return "PASS: empty, v1 playback, v2 migration, checksum rollback, reopen, Opus and MP3 playback, export";
        } finally {
            ImportChecks.delete(dir);
        }
    }
}
