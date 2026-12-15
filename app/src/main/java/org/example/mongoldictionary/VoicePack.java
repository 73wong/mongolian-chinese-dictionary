package org.example.mongoldictionary;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.zip.ZipFile;

/** Only a byte-identical, release-pinned ZIP can become the active pack. */
final class VoicePack {
    private final Context context;
    private final File archive;

    VoicePack(Context context) {
        this.context = context;
        archive = new File(context.getFilesDir(), "voice-" + BuildConfig.VOICE_SHA256 + ".zip");
    }

    boolean installed() {
        return archive.length() == BuildConfig.VOICE_BYTES;
    }

    ZipFile open() throws IOException {
        return installed() ? new ZipFile(archive) : null;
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
                        if (size > BuildConfig.VOICE_BYTES) throw invalid();
                        digest.update(buffer, 0, n);
                        out.write(buffer, 0, n);
                    }
                    if (size != BuildConfig.VOICE_BYTES ||
                            !DictionaryStore.hex(digest.digest()).equals(BuildConfig.VOICE_SHA256)) throw invalid();
                    out.getFD().sync();
                }
                try (ZipFile pack = new ZipFile(temp)) {
                    if (pack.size() != BuildConfig.VOICE_FILES) throw invalid();
                }
                Files.move(temp.toPath(), archive.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } finally {
                temp.delete();
            }
        }
    }

    private IOException invalid() {
        return new IOException(UiText.get(context, "语音包校验失败，请选择完整且版本匹配的语音包。"));
    }
}
