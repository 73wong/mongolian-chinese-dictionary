package org.example.mongoldictionary;

import android.app.Instrumentation;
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
            ViewGroup top = (ViewGroup)plain.getParent(), bottom = (ViewGroup)nasal.getParent();
            check(top.getBottom() <= bottom.getTop(), "Form order");
            java.util.ArrayList<View> copyIcons = new java.util.ArrayList<>();
            host.root.findViewsWithText(copyIcons, "复制", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            check(copyIcons.isEmpty(), "Unexpected detail copy icon");
            check(text(host.root, "来源页／段：" + entry.optString("source_page")) == null, "Unexpected detail source row");
            View a = top.getChildAt(0), b = bottom.getChildAt(0);
            for (View v : new View[]{top, bottom, a, b, plain, nasal}) {
                check(!v.isClickable() && !v.hasOnClickListeners(), "Unexpected headword tap action");
            }
            check(Math.abs((top.getLeft() + top.getRight()) - (bottom.getLeft() + bottom.getRight())) <= 2
                    && Math.abs((plain.getLeft() + plain.getRight()) - (nasal.getLeft() + nasal.getRight())) <= 2, "Misaligned pair");
            check(a.getWidth() >= ((VerticalTextView)a).getContentWidth(), "Clipped word");
            screenshot(host,host.getWindow().getDecorView(),"optional-n-detail.png");
            check(top.performLongClick() && ((VerticalTextView)a).selecting(), "Plain selection");
            check(bottom.performLongClick() && ((VerticalTextView)b).selecting()
                    && !((VerticalTextView)a).selecting(), "Independent forms");
            VerticalSelection.dismiss(host);
        });
        SelectionChecks.gestures(instrumentation, host);
        JSONObject paper = find(db, "ᠴᠠᠭᠠᠰᠤᠨ", "caGasu(n)");
        ui(instrumentation, () -> host.detailScreen.detail(paper));
        ui(instrumentation, () -> screenshot(host,host.getWindow().getDecorView(),"optional-n-paper.png"));
        JSONObject numu = db.byId().get("entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be");
        check(numu != null, "Missing numu(n) reference entry");
        check("ᠨᠤᠮᠤ(᠊ᠨ)".equals(HomeScreen.listMongolianHead(numu)), "List headword must show optional -(᠊ᠨ) for numu(n)");
        ui(instrumentation, () -> host.detailScreen.detail(numu));
        ui(instrumentation, () -> {
            check(text(host.root, "[nʊm]") != null, "Reference entry missing target IPA fallback");
            check(text(host.root, "朗读词条") == null && text(host.root, "暂无录音") == null, "Detail audio must be icon-only");
            if (!BuildConfig.LITE || host.store.voice.installed()) {
                check(desc(host.root, "朗读词条") != null, "Reference entry missing target audio fallback");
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

        List<JSONObject> boroExact = db.search("boro", 2, 1, false, false, Collections.emptySet(), false, () -> false);
        boolean hasBoro1 = false, hasBoro2 = false;
        for (JSONObject row : boroExact) {
            String tr = row.optString("transliteration");
            if ("boro /1".equals(tr)) hasBoro1 = true;
            if ("boro /2".equals(tr)) hasBoro2 = true;
        }
        check(hasBoro1 && hasBoro2, "Exact search for boro must return boro /1 and boro /2");

        JSONObject uu = db.byId().get("entry-48cf945e-4077-5bda-a9fa-e9443ef2cfc8");
        check(uu != null, "Missing exclamatory uu entry");
        ui(instrumentation, () -> host.detailScreen.detail(uu));
        ui(instrumentation, () -> {
            check(text(host.root, "uu / \u00FC\u00FC") != null, "Exclamatory uu must show dual transliteration");
            check(text(host.root, "\u0443\u0443, \u04AF\u04AF") != null, "Exclamatory uu must show dual Cyrillic");
            check(text(host.root, "[\u028A\u02D0], [u\u02D0]") != null, "Exclamatory uu must show dual IPA");
            screenshot(host, host.getWindow().getDecorView(), "uu-detail.png");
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
