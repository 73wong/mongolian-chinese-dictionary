package org.example.mongoldictionary;

import android.content.Intent;
import android.widget.Toast;
import java.io.*;
import java.util.List;
import org.json.*;

final class DictionaryTransfers extends DictionaryScreen {
    DictionaryTransfers(MainActivity host) { super(host); }

    private static final int IMPORT = 41, EXPORT = 42, VOICE = 44;

    android.app.Dialog packages() {
        BottomSheet sheet = new BottomSheet(host, tr("词库导入与导出"));
        sheet.action(tr("导入词库 ZIP（先预览）"), false, () -> chooseZip(IMPORT));
        sheet.action(tr("导出词库与本地语音 ZIP"), false, () -> chooseZip(EXPORT));
        sheet.cancel();
        sheet.open();
        return sheet.dialog;
    }

    void chooseVoicePack() {
        chooseZip(VOICE);
    }

    private void chooseZip(int request) {
        boolean writing = request == EXPORT;
        Intent intent = new Intent(writing ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        if (writing) intent.putExtra(Intent.EXTRA_TITLE, "mongol-dictionary.zip");
        host.startActivityForResult(intent, request);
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

    void accept(int request, int result, Intent data) {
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
            return () -> Toast.makeText(host, tr("词库 ZIP 已导出"), Toast.LENGTH_LONG).show();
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
