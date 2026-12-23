package org.example.mongoldictionary;

import android.media.MediaPlayer;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class EntryAudio extends DictionaryScreen {
    EntryAudio(MainActivity host) { super(host); }

    private MediaPlayer player;
    String activeAudioEntryId;
    private ImageView activeAudioIcon;
    private boolean activeAudioIsDetail;
    private int audioGeneration;

    void styleListAudioButton(ImageView btn, boolean playing) {
        if (playing) {
            btn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 18, true));
            btn.setImageResource(R.drawable.ic_audio_stop);
            btn.setColorFilter(UiTheme.colors(host).SURFACE);
            String desc = tr("正在播放");
            btn.setContentDescription(desc);
            btn.setTooltipText(desc);
        } else {
            btn.setBackground(UiTheme.rippleGhost(host, 18));
            btn.setImageResource(R.drawable.ic_audio);
            btn.setColorFilter(UiTheme.colors(host).INK_SECONDARY);
            String desc = tr("朗读词条");
            btn.setContentDescription(desc);
            btn.setTooltipText(desc);
        }
    }

    void styleDetailAudioButton(ImageView btn, boolean hasAudio, boolean playing) {
        if (!hasAudio) {
            btn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).BG, UiTheme.colors(host).BORDER, 18, false));
            btn.setImageResource(R.drawable.ic_audio);
            btn.setColorFilter(UiTheme.colors(host).INK_MUTED);
            String desc = tr("导入离线语音包");
            btn.setContentDescription(desc);
            btn.setTooltipText(desc);
        } else if (playing) {
            btn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 18, true));
            btn.setImageResource(R.drawable.ic_audio_stop);
            btn.setColorFilter(UiTheme.colors(host).SURFACE);
            String desc = tr("正在播放");
            btn.setContentDescription(desc);
            btn.setTooltipText(desc);
        } else {
            btn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_SUBTLE, UiTheme.colors(host).BORDER, 18, false));
            btn.setImageResource(R.drawable.ic_audio);
            btn.setColorFilter(UiTheme.colors(host).INK);
            String desc = tr("朗读词条");
            btn.setContentDescription(desc);
            btn.setTooltipText(desc);
        }
    }

    void toggleEntryAudio(JSONObject entry, ImageView btn, boolean isDetail) {
        String id = key(entry);
        if (id.equals(activeAudioEntryId)) {
            stopAudio();
            return;
        }
        stopAudio();
        final int gen = ++audioGeneration;
        activeAudioEntryId = id;
        activeAudioIcon = btn;
        activeAudioIsDetail = isDetail;
        if (btn != null) {
            if (isDetail) styleDetailAudioButton(btn, true, true);
            else styleListAudioButton(btn, true);
        }
        new Thread(() -> {
            File file = host.store.audio(entry);
            host.runOnUiThread(() -> {
                if (gen != audioGeneration || host.isFinishing() || host.isDestroyed()) return;
                if (file == null || !file.isFile()) {
                    stopAudio();
                    Toast.makeText(host, tr("无法读取语音"), Toast.LENGTH_SHORT).show();
                    return;
                }
                player = new MediaPlayer();
                player.setOnPreparedListener(MediaPlayer::start);
                player.setOnCompletionListener(p -> stopAudio());
                player.setOnErrorListener((p, what, extra) -> {
                    stopAudio();
                    Toast.makeText(host, tr("语音无法播放，请检查音频格式"), Toast.LENGTH_LONG).show();
                    return true;
                });
                try {
                    player.setDataSource(file.getAbsolutePath());
                    player.prepareAsync();
                } catch (Exception error) {
                    stopAudio();
                    Toast.makeText(host, tr("无法读取语音"), Toast.LENGTH_SHORT).show();
                }
            });
        }, "audio-load").start();
    }

    void stopAudio() {
        audioGeneration++;
        if (player != null) { player.release(); player = null; }
        activeAudioEntryId = null;
        if (activeAudioIcon != null) {
            if (activeAudioIsDetail) styleDetailAudioButton(activeAudioIcon, true, false);
            else styleListAudioButton(activeAudioIcon, false);
        }
        activeAudioIcon = null;
        activeAudioIsDetail = false;
    }

}
