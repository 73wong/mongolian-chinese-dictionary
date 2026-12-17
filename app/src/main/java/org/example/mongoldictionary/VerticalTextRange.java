package org.example.mongoldictionary;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.icu.text.BreakIterator;
import java.util.ArrayList;
import java.util.Locale;

/** Maps caret positions in the original UTF-16 text to the already shaped vertical layout. */
final class VerticalTextRange {
    static final class Unit {
        final VerticalTextView.Piece piece;
        final int start, end;
        final float top, bottom;

        Unit(VerticalTextView.Piece p, int from, int to, float y, float nextY) {
            piece = p;
            start = from;
            end = to;
            top = p.y + y;
            bottom = p.y + nextY;
        }

        float center() { return piece.x + piece.breadth / 2f; }
    }

    private final VerticalTextView view;
    private final ArrayList<Unit> units = new ArrayList<>();
    private int first, last;

    VerticalTextRange(VerticalTextView view) {
        this.view = view;
        BreakIterator chars = BreakIterator.getCharacterInstance(Locale.ROOT);
        chars.setText(view.source);
        for (VerticalTextView.Piece p : view.pieces) {
            if (p.text.trim().isEmpty()) continue;
            int from = p.start, end = p.start + p.text.length();
            float y = 0;
            if (p.layout != null) {
                for (int i = chars.following(from); i != BreakIterator.DONE && i < end; i = chars.next()) {
                    if (joined(view.source.charAt(i - 1), view.source.charAt(i))) continue;
                    float next = p.layout.getPrimaryHorizontal(i - p.start);
                    // Coincident stops inside a ligature are not independent drag targets.
                    if (next <= y || next >= p.advance - 1) continue;
                    units.add(new Unit(p, from, i, y, next));
                    from = i;
                    y = next;
                }
            }
            units.add(new Unit(p, from, end, y, p.advance));
        }
    }

    private static boolean joined(char left, char right) {
        // Older Android ICU versions predate FVS4. Also keep a separated final vowel
        // with its MVS and the preceding letter, and never strand a join control.
        return (right >= '\u180b' && right <= '\u180f') || left == '\u180e'
                || left == '\u200c' || left == '\u200d' || right == '\u200c' || right == '\u200d'
                || left == '\u202f' || right == '\u202f';
    }

    Unit start() { return units.get(first); }
    Unit end() { return units.get(last); }
    String selected() { return view.source.substring(start().start, end().end); }

    boolean select(int from, int to) {
        if (from < 0 || from >= to || to > view.source.length()) return false;
        int a = 0, b = units.size() - 1;
        while (a <= b && units.get(a).end <= from) a++;
        while (b >= a && units.get(b).start >= to) b--;
        if (a > b) return false;
        first = a;
        last = b;
        return true;
    }

    boolean word(float x, float y) {
        if (units.isEmpty()) return false;
        Unit hit = units.get(closest(x, y, 0));
        String word = hit.piece.text;
        int from = hit.piece.start, to = from + word.length();
        if (Character.isIdeographic(word.codePointAt(0))) {
            BreakIterator words = BreakIterator.getWordInstance(Locale.CHINESE);
            words.setText(view.source);
            from = words.preceding(hit.start + 1);
            to = words.following(hit.start);
        } else if (hit.piece.sideways) {
            // Keep a suffix separated by NNBSP with its stem, but exclude adjoining punctuation.
            if (punctuation(view.source.charAt(hit.start))) return select(hit.start, hit.end);
            for (int i = hit.start - 1; i >= from; i--) {
                if (punctuation(view.source.charAt(i))) { from = i + 1; break; }
            }
            for (int i = hit.end; i < to; i++) {
                if (punctuation(view.source.charAt(i))) { to = i; break; }
            }
        }
        return select(from, to);
    }

    private static boolean punctuation(char c) {
        return (c >= '\u1800' && c <= '\u1809') || ",.!?:;".indexOf(c) >= 0;
    }

    boolean move(boolean start, float x, float y) {
        int before = start ? first : last;
        int target = closest(x, y, start ? -1 : 1);
        if (start) first = Math.min(last, target);
        else last = Math.max(first, target);
        return before != (start ? first : last);
    }

    // Choose the column first so dragging into the space below a short column
    // cannot jump to the middle of a taller neighbour.
    private int closest(float x, float y, int edge) {
        x -= view.offsetX();
        y -= view.offsetY();
        float bestX = Float.MAX_VALUE, bestY = Float.MAX_VALUE;
        int index = 0;
        for (int i = 0; i < units.size(); i++) {
            Unit u = units.get(i);
            float dx = Math.abs(x - u.center());
            float dy = edge < 0 ? Math.abs(y - u.top) : edge > 0 ? Math.abs(y - u.bottom)
                    : Math.max(0, Math.max(u.top - y, y - u.bottom));
            if (dx < bestX - 0.1f || (Math.abs(dx - bestX) < 0.1f && dy < bestY)) {
                bestX = dx;
                bestY = dy;
                index = i;
            }
        }
        return index;
    }

    // Paint the background only. Never issue a separate shaping pass for a substring.
    void bounds(Rect out, Canvas canvas, Paint paint) {
        out.setEmpty();
        float dx = view.offsetX(), dy = view.offsetY();
        for (int i = first; i <= last;) {
            Unit a = units.get(i), b = a;
            float breadth = a.piece.breadth, shift = view.spineShift(a.piece);
            while (++i <= last && Math.abs(units.get(i).center() - a.center()) < 0.1f) {
                b = units.get(i);
                breadth = Math.max(breadth, b.piece.breadth);
                shift = Math.max(shift, view.spineShift(b.piece));
            }
            int l = (int)(dx + a.center() - breadth / 2f);
            int r = (int)Math.ceil(dx + a.center() + breadth / 2f + shift);
            int t = (int)(dy + a.top), bottom = (int)Math.ceil(dy + b.bottom);
            out.union(l, t, r, bottom);
            if (canvas != null) canvas.drawRect(l, t, r, bottom, paint);
        }
    }
}
