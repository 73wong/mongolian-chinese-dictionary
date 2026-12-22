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
        JSONObject numu = db.byId().get("entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be");
        check(numu != null, "Missing numu(n) reference entry");
        ui(instrumentation, () -> host.detailScreen.detail(numu));
        ui(instrumentation, () -> {
            check(text(host.root, "[nʊm]") != null, "Reference entry missing target IPA fallback");
            if (!BuildConfig.LITE || host.store.voice.installed()) {
                check(text(host.root, "朗读词条") != null, "Reference entry missing target audio fallback");
            }
            VerticalTextView def = findDefinitionView(host.root);
            check(def != null, "Missing definition view");
            VerticalTextView.Piece pos1 = findPiece(def, "〔", 0);
            VerticalTextView.Piece pos1Close = findPiece(def, "〕", 0);
            VerticalTextView.Piece s1 = findPiece(def, "①", 0);
            VerticalTextView.Piece s2 = findPiece(def, "②", 0);
            VerticalTextView.Piece s3 = findPiece(def, "③", 0);
            VerticalTextView.Piece pos2 = findPiece(def, "〔", s3.start + 1);
            VerticalTextView.Piece bow = findPiece(def, "弓", pos2.start + 1);
            check(pos1 != null && pos1Close != null && s1 != null && s2 != null && s3 != null && pos2 != null && bow != null, "Missing numu pieces");
            check(pos1.x == pos1Close.x || Math.abs(pos1.x - pos1Close.x) < 12f, "POS tag must stay in one column");
            check(s1.x > pos1Close.x && s2.x > s1.x && s3.x > s2.x && pos2.x > s3.x && bow.x > pos2.x,
                    "Expected POS column separated from parallel senses");
            check(Math.abs(s1.y - s2.y) < 1f && Math.abs(s2.y - s3.y) < 1f && Math.abs(s1.y - bow.y) < 1f,
                    "Numbered senses and post-POS column must align at top");
            check((pos2.x - s3.x) > (s2.x - s1.x), "Expected wider gap before new POS section");
            screenshot(host, host.getWindow().getDecorView(), "numu-layout-detail.png");
        });
    }

    private static VerticalTextView findDefinitionView(View v) {
        if (v instanceof VerticalTextView && ((VerticalTextView)v).source.startsWith("〔名〕")) return (VerticalTextView)v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup)v;
            for (int i = 0; i < g.getChildCount(); i++) {
                VerticalTextView found = findDefinitionView(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static VerticalTextView.Piece findPiece(VerticalTextView v, String text, int minStart) {
        for (VerticalTextView.Piece p : v.pieces) {
            if (p.start >= minStart && text.equals(p.text)) return p;
        }
        return null;
    }
}
