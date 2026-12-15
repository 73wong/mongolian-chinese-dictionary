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
    private View activeAudioContainer;
    private ImageView activeAudioIcon;
    private TextView activeAudioLabel;
    private boolean activeAudioIsDetail;
    private int audioGeneration;
    void styleListAudioButton(ImageView btn, boolean playing) {
        if (playing) {
            btn.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 18, true));
            btn.setImageResource(R.drawable.ic_audio_stop);
            btn.setColorFilter(UiTheme.colors(host).SURFACE);
        } else {
            btn.setBackground(UiTheme.rippleGhost(host, 18));
            btn.setImageResource(R.drawable.ic_audio);
            btn.setColorFilter(UiTheme.colors(host).INK_SECONDARY);
        }
    }

    void styleDetailAudioPill(View container, ImageView icon, TextView label, boolean hasAudio, boolean playing) {
        if (!hasAudio) {
            container.setBackground(UiTheme.rounded(host, UiTheme.colors(host).BG, 20));
            icon.setImageResource(R.drawable.ic_audio);
            icon.setColorFilter(UiTheme.colors(host).INK_FAINT);
            label.setText(tr("暂无录音"));
            label.setTextColor(UiTheme.colors(host).INK_FAINT);
        } else if (playing) {
            container.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_ACTIVE, 0, 20, true));
            icon.setImageResource(R.drawable.ic_audio_stop);
            icon.setColorFilter(UiTheme.colors(host).SURFACE);
            label.setText(tr("正在播放"));
            label.setTextColor(UiTheme.colors(host).SURFACE);
        } else {
            container.setBackground(UiTheme.ripplePill(host, UiTheme.colors(host).SURFACE_SUBTLE, UiTheme.colors(host).BORDER, 20, false));
            icon.setImageResource(R.drawable.ic_audio);
            icon.setColorFilter(UiTheme.colors(host).INK);
            label.setText(tr("朗读词条"));
            label.setTextColor(UiTheme.colors(host).INK);
        }
    }

    void toggleEntryAudio(JSONObject entry, View containerView, ImageView iconView, TextView labelView, boolean isDetail) {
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

}
