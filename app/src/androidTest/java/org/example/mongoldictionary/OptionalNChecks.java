package org.example.mongoldictionary;

import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

import static org.example.mongoldictionary.SearchUiChecks.*;

/** Runs on the same real activity and test dictionary as SearchUiChecks. */
final class OptionalNChecks {
    private static JSONObject find(IndexedDictionary db, String word, String transcription) {
        List<JSONObject> rows = db.search(word, 1, 1, false, false, Collections.emptySet(), false, () -> false);
        for (JSONObject row : rows) if (transcription.equals(row.optString("transliteration"))) return row;
        throw new AssertionError("Missing exact form " + word);
    }

    private static String contents(MainActivity host) {
        ClipboardManager manager = (ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);
        return manager.getPrimaryClip().getItemAt(0).getText().toString();
    }

    static void run(Instrumentation instrumentation, MainActivity host) throws Exception {
        IndexedDictionary db = (IndexedDictionary)host.entries;
        JSONObject entry = find(db, "ᠮᠣᠷᠢ", "mori(n)");
        String id = entry.getString("id");
        for (String query : new String[]{"ᠮᠣᠷᠢᠨ", "ᠮᠣᠷᠢ(᠊ᠨ)"}) {
            check(id.equals(find(db, query, "mori(n)").getString("id")), "Different optional-n entry");
        }
        check(find(db, "ᠠᠯᠢᠮᠠᠨ", "alim_a(n)").getString("mongolian").equals("ᠠᠯᠢᠮ᠎ᠠ(᠊ᠨ)"), "MVS");
        check(find(db, "ᠰᠦᠨ", "sU'(n)").getString("mongolian").equals("ᠰᠦ᠋(᠊ᠨ)"), "Milk");
        check(!find(db, "ᠰᠤᠷ(᠊ᠨ)", "sur(n) /1").has("with_n"), "Unverified spelling");
        ui(instrumentation, () -> host.detailScreen.detail(entry));
        ui(instrumentation, () -> {
            TextView plain = text(host.root, "不带 n"), nasal = text(host.root, "带 n");
            check(plain != null && nasal != null, "Missing form labels");
            ViewGroup left = (ViewGroup)plain.getParent(), right = (ViewGroup)nasal.getParent();
            check(left.getLeft() < right.getLeft(), "Form order");
            java.util.ArrayList<View> copyIcons = new java.util.ArrayList<>();
            host.root.findViewsWithText(copyIcons, "复制", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            check(copyIcons.isEmpty(), "Unexpected detail copy icon");
            check(text(host.root, "来源页／段：" + entry.optString("source_page")) == null, "Unexpected detail source row");
            View a = left.getChildAt(0), b = right.getChildAt(0);
            for (View v : new View[]{left, right, a, b, plain, nasal}) {
                check(!v.isClickable() && !v.hasOnClickListeners(), "Unexpected headword tap action");
            }
            check(a.getTop() == b.getTop() && plain.getTop() == nasal.getTop(), "Misaligned pair");
            check(a.getWidth() >= ((VerticalTextView)a).getContentWidth(), "Clipped word");
            screenshot(host,host.getWindow().getDecorView(),"optional-n-detail.png");
            check(left.performLongClick() && ((VerticalTextView)a).selecting(), "Plain selection");
            check(right.performLongClick() && ((VerticalTextView)b).selecting()
                    && !((VerticalTextView)a).selecting(), "Independent forms");
            VerticalSelection.dismiss(host);
        });
        SelectionChecks.gestures(instrumentation, host);
        ui(instrumentation, () -> {
            Dialog all = host.detailScreen.showCopyDialog(entry);
            click(all.getWindow().getDecorView(), "ᠮᠣᠷᠢ    不带 n");
            check("ᠮᠣᠷᠢ".equals(contents(host)), "Copy sheet plain form");
        });
        JSONObject paper = find(db, "ᠴᠠᠭᠠᠰᠤᠨ", "caGasu(n)");
        ui(instrumentation, () -> host.detailScreen.detail(paper));
        ui(instrumentation, () -> screenshot(host,host.getWindow().getDecorView(),"optional-n-paper.png"));
    }
}
