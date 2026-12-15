package org.example.mongoldictionary;

import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class DictionaryTransfers extends DictionaryScreen {
    DictionaryTransfers(MainActivity host) { super(host); }

    private static final int IMPORT = 41, EXPORT = 42, RESTORE_STUDY = 43, VOICE = 44;
    android.app.Dialog packages() {
        return BottomSheet.choices(host, tr("词库管理"),
            new String[]{tr("导出词库、语音和学习进度 ZIP"), tr("导入词库 ZIP（先预览）"), tr("从 ZIP 恢复学习进度")}, -1, which -> {
                android.content.Intent intent = new android.content.Intent(which == 0 ? android.content.Intent.ACTION_CREATE_DOCUMENT : android.content.Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                intent.setType("application/zip");
                if (which == 0) intent.putExtra(android.content.Intent.EXTRA_TITLE, "mongol-dictionary.zip");
                host.startActivityForResult(intent, which == 0 ? EXPORT : (which == 1 ? IMPORT : RESTORE_STUDY));
            });
    }

    void chooseVoicePack() {
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        host.startActivityForResult(intent, VOICE);
    }

    interface Work { Runnable run() throws Exception; }
    private android.app.Dialog progress;

    void dismiss() {
        if (progress != null) progress.dismiss();
        progress = null;
    }

    private void background(String title, Work work) {
        progress = BottomSheet.progress(host, title);
        new Thread(() -> {
            try {
                Runnable done = work.run();
                host.runOnUiThread(() -> {
                    dismiss();
                    if (!host.isDestroyed() && !host.isFinishing()) done.run();
                });
            } catch (Exception error) {
                host.runOnUiThread(() -> {
                    dismiss();
                    if (host.isDestroyed() || host.isFinishing()) return;
                    String message = error.getMessage();
                    BottomSheet.message(host, tr("未完成"),
                            message == null ? tr("文件无法读取，请检查导入格式。") : message, tr("知道了"), null);
                });
            }
        }, "dictionary-transfer").start();
    }

    void accept(int request, int result, android.content.Intent data) {
        if (result != host.RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        if (request == VOICE && BuildConfig.LITE) background(tr("正在校验并安装语音包…"), () -> {
            try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(tr("无法读取文件"));
                host.store.voice.install(in);
            }
            return () -> {
                host.settings.audioCount = -1;
                host.beforeSettingsView = null;
                host.beforeSettings = null;
                host.settingsPage();
                Toast.makeText(host, tr("离线语音包已安装"), Toast.LENGTH_LONG).show();
            };
        });
        if (request == EXPORT) background(tr("正在导出…"), () -> {
            try (OutputStream out = host.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException(tr("无法写入文件"));
                host.store.export(out, host.entries);
            }
            return () -> Toast.makeText(host, tr("词库、语音和学习进度已导出"), Toast.LENGTH_LONG).show();
        });
        if (request == RESTORE_STUDY) background(tr("正在检查学习备份…"), () -> {
            JSONObject backup;
            try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(tr("无法读取文件"));
                backup = StudyStore.readBackup(in);
            }
            Set<String> available = new HashSet<>();
            for (JSONObject e : host.entries) available.add(key(e));
            for (Iterator<String> i = backup.getJSONObject("cards").keys(); i.hasNext();)
                if (!available.contains(i.next())) throw new IOException(tr("请先导入备份中的词库，再恢复学习进度"));
            return () -> BottomSheet.message(host, tr("恢复学习进度"),
                tr("此备份含 ") + backup.optJSONObject("cards").length() + tr(" 个学习词条。恢复将替换当前学习进度和设置；词库与收藏不变。"),
                tr("恢复"), () -> background(tr("正在恢复…"), () -> {
                    new StudyStore(host).restore(backup, available);
                    return () -> Toast.makeText(host, tr("学习进度已恢复"), Toast.LENGTH_LONG).show();
                }));
        });
        if (request == IMPORT) background(tr("正在检查导入包…"), () -> {
            DictionaryStore.Plan plan;
            try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException(tr("无法读取文件"));
                plan = host.store.preview(in, host.entries);
            }
            return () -> BottomSheet.message(host, tr("确认导入变更"), plan.summary(),
                tr("导入"), () -> background(tr("正在保存…"), () -> {
                    host.store.commit(plan);
                    List<JSONObject> imported = host.store.load();
                    return () -> { host.settings.audioCount = -1; host.entries = imported; host.home(); Toast.makeText(host, tr("导入完成"), Toast.LENGTH_LONG).show(); };
                }));
        });
    }

}
