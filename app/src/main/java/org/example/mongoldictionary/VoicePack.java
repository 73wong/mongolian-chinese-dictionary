package org.example.mongoldictionary;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.zip.ZipFile;

/** Both versions are pinned. Keep the existing v1 path across APK upgrades. */
final class VoicePack {
    private final Context context;
    private final File v1, v2;

    VoicePack(Context context) {
        this.context = context;
        v1 = archive(BuildConfig.VOICE_SHA256);
        v2 = archive(BuildConfig.VOICE_V2_SHA256);
    }

    private File archive(String digest) {
        return new File(context.getFilesDir(), "voice-" + digest + ".zip");
    }

    int version() {
        if (v2.length() == BuildConfig.VOICE_V2_BYTES) return 2;
        return v1.length() == BuildConfig.VOICE_BYTES ? 1 : 0;
    }

    boolean installed() {
        return version() != 0;
    }

    ZipFile open() throws IOException {
        switch (version()) {
            case 2: return new ZipFile(v2);
            case 1: return new ZipFile(v1);
            default: return null;
        }
    }

    // Both editions keep the original MP3 hash as the stable dictionary ID.
    String resolve(ZipFile pack, String name) {
        if (!name.endsWith(".mp3")) return name;
        String opus = name.substring(0, name.length() - 4) + ".ogg";
        boolean available = BuildConfig.LITE
                ? pack != null && pack.getEntry("audio/" + opus) != null
                : bundled(opus);
        return available ? opus : name;
    }

    boolean bundled(String name) {
        try (InputStream ignored = context.getAssets().open("audio/" + name)) {
            return true;
        } catch (IOException missing) {
            return false;
        }
    }

    void install(InputStream source) throws Exception {
        synchronized (VoicePack.class) {
            File temp = new File(context.getFilesDir(), "voice-install.tmp");
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long size = 0;
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[128 * 1024];
                    int n;
                    while ((n = source.read(buffer)) != -1) {
                        size += n;
                        if (size > Math.max(BuildConfig.VOICE_BYTES, BuildConfig.VOICE_V2_BYTES)) throw invalid();
                        digest.update(buffer, 0, n);
                        out.write(buffer, 0, n);
                    }
                    out.getFD().sync();
                }
                String hash = DictionaryStore.hex(digest.digest());
                boolean isV2 = size == BuildConfig.VOICE_V2_BYTES && hash.equals(BuildConfig.VOICE_V2_SHA256);
                if (!isV2 && (size != BuildConfig.VOICE_BYTES || !hash.equals(BuildConfig.VOICE_SHA256))) {
                    throw invalid();
                }
                try (ZipFile pack = new ZipFile(temp)) {
                    if (pack.size() != (isV2 ? BuildConfig.VOICE_V2_FILES : BuildConfig.VOICE_FILES)) throw invalid();
                }
                File target = isV2 ? v2 : v1;
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                // Only retire the previous private copy after the verified replacement is durable.
                Files.deleteIfExists((isV2 ? v1 : v2).toPath());
            } finally {
                temp.delete();
            }
        }
    }

    private IOException invalid() {
        return new IOException(UiText.get(context, "语音包校验失败，请选择完整且版本匹配的语音包。"));
    }
}
