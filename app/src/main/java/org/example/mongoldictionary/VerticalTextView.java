package org.example.mongoldictionary;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;
import android.view.MotionEvent;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** High-speed vertical Mongolian + CJK view with kinsoku line-breaking, vertical punctuation, and editorial accents. */
public final class VerticalTextView extends View {
    private static final String OPEN_BRACKETS = "(（〔【〈《「『［｛";
    private static final String CLOSE_BRACKETS = ")）〕】〉》」』］｝";
    private static final String NO_COL_START = "，、。：；！？)）〕】〉》」』］｝,.;:!?";
    private static final String PAUSE_PUNCT = "，、。";
    private static final String VERT_PAUSE =  "︐︑︒";
    private static final String UPRIGHT_PUNCT = "：；！？";
    private final float mongolSpineShift;
    private final boolean highlightSyntax;

    private final TextPaint paint;
    private final TextPaint mongolPaint;
    private final Paint ipaMarkerPaint;
    private final Rect drawClip = new Rect();
    private final float textSizePx;
    private final float baselineOffset;
    private final float uprightHeight;
    final String source;
    private float downX, downY;
    private boolean dismissing;
    private VerticalSelection selection;
    final List<Piece> pieces = new ArrayList<>();
    private final float inset, gap;
    private float contentWidth, contentHeight;
    private float maxColumnBottom;
    private float minTrimHeight;
    private boolean centerVertically;
    private boolean interactive = true;
    private final boolean useVertPunct;
    private int highlightStart = -1, highlightEnd = -1;
    private Paint searchHighlightPaint;

    static final class Piece {
        final String text;
        final String display;
        final boolean sideways;
        final Layout layout;
        final float advance, breadth;
        final float drawDx, drawDy; // Offset from (x, y) to drawText origin for upright glyphs
        final int color;
        final boolean bold;
        float x, y;
        int start;
        String ipa;

        Piece(Context context, String text, boolean sideways, TextPaint paint, TextPaint mongolPaint,
              float uprightHeight, float baselineOffset, float textSizePx, int color, boolean bold, boolean useVertPunct) {
            this.text = text;
            this.sideways = sideways;
            this.color = color;
            this.bold = bold;
            this.display = toVerticalGlyph(text, useVertPunct);

            if (!sideways) {
                this.layout = null;
                float w = Math.max(1f, paint.measureText(this.display));
                Rect b = new Rect();
                paint.getTextBounds(this.display, 0, this.display.length(), b);
                boolean hasInk = b.height() > 0 && b.width() > 0;

                if (text.length() == 1 && OPEN_BRACKETS.indexOf(text.charAt(0)) >= 0 && hasInk) {
                    // Trim top empty space of vertical opening brackets (︹ ︵ ︿) so col-1 aligns flush at top.
                    float pad = 0.14f * textSizePx;
                    this.advance = b.height() + pad;
                    this.breadth = w;
                    this.drawDx = 0f;
                    this.drawDy = -b.top + pad * 0.35f;
                } else if (text.length() == 1 && CLOSE_BRACKETS.indexOf(text.charAt(0)) >= 0 && hasInk) {
                    // Trim bottom empty space of vertical closing brackets (︺ ︶ ﹀) so tags stay compact.
                    float pad = 0.16f * textSizePx;
                    this.advance = b.height() + pad;
                    this.breadth = w;
                    this.drawDx = 0f;
                    this.drawDy = -b.top + pad * 0.25f;
                } else if (text.length() == 1 && PAUSE_PUNCT.indexOf(text.charAt(0)) >= 0 && hasInk) {
                    if (useVertPunct) {
                        // Native vertical pause form (︐ ︑ ︒): authentic upper-right placement, compact bottom.
                        float inkBottomFromTop = baselineOffset + b.bottom;
                        float pad = 0.18f * textSizePx;
                        this.advance = Math.max(0.54f * uprightHeight, Math.min(uprightHeight, inkBottomFromTop + pad));
                        this.breadth = w;
                        this.drawDx = 0f;
                        this.drawDy = baselineOffset;
                    } else {
                        this.advance = 0.56f * uprightHeight;
                        this.breadth = w;
                        this.drawDx = Math.max(0f, 0.44f * w - b.left);
                        this.drawDy = -b.top + 0.08f * textSizePx;
                    }
                } else if (text.length() == 1 && UPRIGHT_PUNCT.indexOf(text.charAt(0)) >= 0 && hasInk) {
                    // Keep ： ； ！ ？ strictly upright (never rotated sideways) and optically centered.
                    float pad = 0.24f * textSizePx;
                    this.advance = Math.max(0.68f * uprightHeight, b.height() + pad);
                    this.breadth = w;
                    this.drawDx = (w - b.width()) * 0.5f - b.left;
                    this.drawDy = (this.advance - b.height()) * 0.5f - b.top;
                } else {
                    this.advance = uprightHeight;
                    this.breadth = w;
                    this.drawDx = 0f;
                    this.drawDy = baselineOffset;
                }
            } else {
                boolean pureMongol = mongolian(this.display);
                TextPaint activePaint = pureMongol ? mongolPaint : paint;
                CharSequence styled = pureMongol ? this.display : DictionaryFont.apply(context, this.display);
                int width = Math.max(1, (int) Math.ceil(Layout.getDesiredWidth(styled, activePaint)) + 1);
                StaticLayout sl = StaticLayout.Builder.obtain(styled, 0, styled.length(), activePaint, width)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .build();
                this.layout = sl;
                this.advance = width;
                this.breadth = sl.getHeight();
                this.drawDx = 0f;
                this.drawDy = 0f;
            }
        }
    }

    public VerticalTextView(Context context, String text, int sizeSp, int heightDp) {
        this(context, text, sizeSp, heightDp, false);
    }

    public VerticalTextView(Context context, String text, int sizeSp, int heightDp, boolean highlightSyntax) {
        this(context, text, sizeSp, heightDp, highlightSyntax, 12f, 10f, 0, 0f);
    }

    /** Creates a compact, balanced-column vertical Mongolian rail for list and detail headers. */
    static VerticalTextView createHeadRail(Context context, String text, int sizeSp, int maxHeightDp, int maxCols, float insetDp, float gapDp, float wordGapRatio) {
        return new VerticalTextView(context, text, sizeSp, Math.round(maxHeightDp), false, insetDp, gapDp, maxCols, wordGapRatio);
    }

    private VerticalTextView(Context context, String text, int sizeSp, int heightDp, boolean highlightSyntax,
                             float insetDp, float gapDp, int balancedMaxCols, float customWordGapRatio) {
        super(context);
        this.highlightSyntax = highlightSyntax;
        source = text;
        textSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, getResources().getDisplayMetrics());
        paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setTextSize(textSizePx);
        paint.setColor(UiTheme.colors(getContext()).INK);

        mongolPaint = new TextPaint(paint);
        mongolPaint.setTypeface(DictionaryFont.get(context));
        Paint.FontMetrics mFm = mongolPaint.getFontMetrics();
        mongolSpineShift = Math.max(0f, (-mFm.ascent - mFm.descent) * 0.14f);

        Paint.FontMetrics fm = paint.getFontMetrics();
        baselineOffset = -fm.ascent;
        uprightHeight = Math.max(textSizePx, fm.descent - fm.ascent);
        useVertPunct = paint.hasGlyph("\uFE10") && paint.hasGlyph("\uFE12");

        float density = getResources().getDisplayMetrics().density;
        ipaMarkerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ipaMarkerPaint.setColor(UiTheme.colors(getContext()).INK_MUTED);
        ipaMarkerPaint.setStrokeWidth(density);
        ipaMarkerPaint.setPathEffect(new DashPathEffect(new float[]{5, 4}, 0));

        inset = insetDp * density;
        gap = gapDp * density;

        boolean inPos = false, inDomain = false;
        int offset = 0;
        List<String> tokenList = balancedMaxCols > 0 ? headRailTokens(text) : tokens(text);
        for (String token : tokenList) {
            int cp = token.codePointAt(0);
            int color = UiTheme.colors(getContext()).INK;
            boolean bold = false;
            if (highlightSyntax) {
                if (token.equals("〔")) inPos = true;
                else if (token.equals("〈")) inDomain = true;

                if (cp >= 0x2460 && cp <= 0x2473) {
                    color = UiTheme.colors(getContext()).INK;
                    bold = true;
                } else if (inPos || inDomain) {
                    color = UiTheme.colors(getContext()).INK_SECONDARY;
                }

                if (token.equals("〕")) inPos = false;
                else if (token.equals("〉")) inDomain = false;
            }
            boolean sideways = balancedMaxCols > 0 ? (!"\n".equals(token) && !isWhitespace(token)) : isSideways(cp);
            Piece piece = new Piece(context, token, sideways, paint, mongolPaint, uprightHeight, baselineOffset, textSizePx, color, bold, useVertPunct);
            piece.start = offset;
            offset += token.length();
            pieces.add(piece);
        }

        if (balancedMaxCols > 0) {
            arrangeBalanced(heightDp * density, balancedMaxCols,
                    customWordGapRatio > 0f ? textSizePx * customWordGapRatio : paint.measureText(" "));
        } else {
            contentHeight = heightDp * density;
            for (Piece piece : pieces) contentHeight = Math.max(contentHeight, piece.advance + 2 * inset);
            for (int i = 0; i < pieces.size();) {
                int end = groupEnd(i);
                float height = 0;
                for (int j = i; j < end; j++) height += pieces.get(j).advance;
                contentHeight = Math.max(contentHeight, height + 2 * inset);
                i = end;
            }
            arrange();
        }
        setOnLongClickListener(v -> interactive && selectWord(downX, downY));
        setContentDescription(text);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    /** Disables selection gestures when embedded inside clickable list rows. */
    VerticalTextView setInteractive(boolean interactive) {
        this.interactive = interactive;
        if (!interactive) {
            setOnLongClickListener(null);
            setLongClickable(false);
            setClickable(false);
            setFocusable(false);
        }
        return this;
    }

    public VerticalTextView setCenterVertically(boolean center) {
        this.centerVertically = center;
        invalidate();
        return this;
    }

    /** Trims vertical card height to fit short entries cleanly while preserving column wrap height for long ones. */
    public VerticalTextView setTrimHeight(int minHeightDp) {
        this.minTrimHeight = minHeightDp * getResources().getDisplayMetrics().density;
        requestLayout();
        return this;
    }

    /** Highlights a matched source character range [start, end) inside the vertical view. */
    public VerticalTextView highlightRange(int start, int end) {
        this.highlightStart = start;
        this.highlightEnd = end;
        invalidate();
        return this;
    }

    /** Returns the left X coordinate of the first highlighted piece, or -1 if none. */
    public float getHighlightX() {
        if (highlightStart < 0 || highlightEnd <= highlightStart) return -1f;
        for (Piece p : pieces) {
            if (p.text.trim().isEmpty()) continue;
            int pEnd = p.start + p.text.length();
            if (p.start < highlightEnd && pEnd > highlightStart) return p.x + offsetX();
        }
        return -1f;
    }

    public float getContentWidth() {
        return contentWidth;
    }

    public float getContentHeight() {
        return Math.max(maxColumnBottom + inset, contentHeight);
    }

    float spineShift(Piece p) { return p.sideways && mongolian(p.display) ? mongolSpineShift : 0f; }

    float offsetX() { return centerVertically ? Math.max(0f, (getWidth() - contentWidth) / 2f) : 0f; }
    float offsetY() { return centerVertically ? Math.max(0f, (getHeight() - maxColumnBottom - inset) / 2f) : 0f; }

    boolean selectWord(float x, float y) {
        if (!isAttachedToWindow()) return false;
        if (pronunciationPopup != null) pronunciationPopup.dismiss();
        if (selection == null) selection = new VerticalSelection(this);
        return selection.selectWord(x, y);
    }

    boolean selecting() { return selection != null && selection.active(); }

    @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setText(source);
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_SELECTION);
        if (selecting()) selection.describe(info);
    }

    @Override public boolean performAccessibilityAction(int action, android.os.Bundle args) {
        if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_COPY && selecting()) {
            selection.copy();
            return true;
        }
        if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_SELECTION && isAttachedToWindow()) {
            if (selection == null) selection = new VerticalSelection(this);
            return selection.accessibleRange(args);
        }
        return super.performAccessibilityAction(action, args);
    }

    private Piece tapped;
    private android.widget.PopupWindow pronunciationPopup;
    public VerticalTextView annotate(org.json.JSONObject row) {
        org.json.JSONArray notes = row.optJSONArray("pronunciation_annotations");
        if (notes == null) return this;
        for (int i = 0; i < notes.length(); i++) {
            org.json.JSONObject note = notes.optJSONObject(i);
            if (note == null) continue;
            for (Piece piece : pieces) if (piece.text.equals(note.optString("text"))) piece.ipa = note.optString("ipa");
        }
        setOnClickListener(v -> { if (tapped != null) showPronunciation(tapped); });
        return this;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dismissing = selecting();
            downX = event.getX();
            downY = event.getY();
            tapped = null;
            float padding = 8 * getResources().getDisplayMetrics().density;
            float dx = offsetX();
            float dy = offsetY();
            for (Piece p : pieces) {
                float px = p.x + dx, py = p.y + dy;
                if (p.ipa != null && event.getX() >= px - padding && event.getX() <= px + p.breadth + padding
                        && event.getY() >= py && event.getY() <= py + p.advance) {
                    tapped = p;
                }
            }
        }
        if (dismissing && event.getActionMasked() == MotionEvent.ACTION_UP) {
            // Dismiss a previous selection without also opening the copy sheet or IPA popup.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.onTouchEvent(cancel);
            cancel.recycle();
            dismissing = false;
            return true;
        }
        return super.onTouchEvent(event);
    }

    private void showPronunciation(Piece piece) {
        if (pronunciationPopup != null) pronunciationPopup.dismiss();
        float density = getResources().getDisplayMetrics().density;
        TextView label = new TextView(getContext());
        label.setText(PronunciationDisplay.format(piece.ipa));
        label.setTypeface(UiTheme.serif(getContext()));
        label.setTextSize(22);
        label.setTextColor(UiTheme.colors(getContext()).INK);
        int pad = (int) (14 * density);
        label.setPadding(pad, pad / 2, pad, pad / 2);
        android.graphics.drawable.GradientDrawable background = UiTheme.card(getContext(), UiTheme.colors(getContext()).SURFACE, UiTheme.colors(getContext()).BORDER_STRONG, 10);
        label.setBackground(background);
        label.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        pronunciationPopup = new android.widget.PopupWindow(label, -2, -2, true);
        pronunciationPopup.setBackgroundDrawable(background);
        pronunciationPopup.setOutsideTouchable(true);
        pronunciationPopup.setElevation(8 * density);
        int[] location = new int[2];
        getLocationOnScreen(location);
        Rect visible = new Rect();
        getWindowVisibleDisplayFrame(visible);
        int x = Math.max(visible.left, Math.min(location[0] + (int) piece.x, visible.right - label.getMeasuredWidth()));
        int y = Math.max(visible.top, Math.min(location[1] + (int) piece.y - label.getMeasuredHeight(), visible.bottom - label.getMeasuredHeight()));
        pronunciationPopup.showAtLocation(this, android.view.Gravity.TOP | android.view.Gravity.LEFT, x, y);
    }

    @Override protected void onDetachedFromWindow() {
        if (pronunciationPopup != null) pronunciationPopup.dismiss();
        if (selection != null) selection.finish();
        super.onDetachedFromWindow();
    }

    static String verticalPunctuation(String text) {
        return toVerticalGlyph(text, false);
    }

    private static String toVerticalGlyph(String text, boolean useVertPunct) {
        if (text.length() == 1) {
            char ch = text.charAt(0);
            String horizontal = "()（）〔〕【】〈〉《》「」『』［］｛｝";
            String vertical =   "︵︶︵︶︹︺︻︼︿﹀︽︾﹁﹂﹃﹄﹇﹈︷︸";
            int index = horizontal.indexOf(ch);
            if (index >= 0) return String.valueOf(vertical.charAt(index));
            if (useVertPunct) {
                int pIdx = PAUSE_PUNCT.indexOf(ch);
                if (pIdx >= 0) return String.valueOf(VERT_PAUSE.charAt(pIdx));
            }
        }
        return text;
    }

    static boolean isSideways(int cp) {
        if ((cp >= 0x2460 && cp <= 0x24ff) || "()（）〔〕【】〈〉《》「」『』［］｛｝".indexOf(cp) >= 0) return false;
        return (cp >= 0x1800 && cp <= 0x18af) || cp == 0x202f || cp == 0x200d || cp == 0x200c
                || (cp < 0x2e80 && !Character.isWhitespace(cp));
    }

    /** ASCII spaces allow wrapping; NNBSP, MVS and selectors stay with the word. */
    static List<String> tokens(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int cp = text.codePointAt(start);
            int end = start + Character.charCount(cp);
            if (isSideways(cp)) {
                while (end < text.length()) {
                    int next = text.codePointAt(end);
                    if (!isSideways(next) || next == '\n' || next == ' ') break;
                    end += Character.charCount(next);
                }
            } else {
                while (end < text.length()) {
                    int next = text.codePointAt(end);
                    int type = Character.getType(next);
                    if (type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK
                            && next != 0xfe0f) break;
                    end += Character.charCount(next);
                }
            }
            result.add(text.substring(start, end));
            start = end;
        }
        return result;
    }

    /** Keeps Mongolian headwords and optional -(᠊n) endings in single MongolianBaiti shaping runs. */
    private static List<String> headRailTokens(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            char ch = text.charAt(start);
            if (ch == ' ' || ch == '\t' || ch == '\n') {
                result.add(String.valueOf(ch));
                start++;
            } else {
                int end = start + 1;
                while (end < text.length()) {
                    char next = text.charAt(end);
                    if (next == ' ' || next == '\t' || next == '\n') break;
                    end++;
                }
                result.add(text.substring(start, end));
                start = end;
            }
        }
        return result;
    }

    private static boolean mongolian(String value) {
        boolean letter = false;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (cp >= 0x1800 && cp <= 0x18af) letter = true;
            else if (cp != 0x202f && cp != 0x200d && cp != 0x200c && cp != '(' && cp != ')') return false;
            i += Character.charCount(cp);
        }
        return letter;
    }

    private static boolean isSenseNumber(String token) {
        if (token.isEmpty()) return false;
        int cp = token.codePointAt(0);
        return cp >= 0x2460 && cp <= 0x2473;
    }

    private static boolean isNoColStart(String token) {
        return token.length() == 1 && NO_COL_START.indexOf(token.charAt(0)) >= 0;
    }

    private static boolean isWhitespace(String token) {
        return token.equals(" ") || token.equals("\t");
    }

    /** Kinsoku grouping: keep sense markers (①-⑩), tags (〔名〕/〈法〉), opening brackets, and optional -(n) bound to their content; keep trailing punctuation attached. */
    private int groupEnd(int start) {
        int n = pieces.size();
        int i = start;
        if (i >= n) return i;
        String first = pieces.get(i).text;
        if (first.equals("\n") || isWhitespace(first)) return i + 1;

        // 1. Consume any non-line-ending prefix tokens: sense numbers, 〔...〕, 〈...〉, opening brackets
        if (highlightSyntax && first.equals("〔")) {
            int j = i + 1;
            int limit = Math.min(n, start + 12);
            while (j < limit && !pieces.get(j).text.equals("〕")) j++;
            if (j < limit && pieces.get(j).text.equals("〕")) {
                return j + 1;
            }
        }
        boolean consumedPrefix = false;
        int prefixLimit = Math.min(n, start + 12);
        while (i < prefixLimit) {
            String t = pieces.get(i).text;
            if (isSenseNumber(t)) {
                i++;
                consumedPrefix = true;
                while (i < prefixLimit && isWhitespace(pieces.get(i).text)) i++;
            } else if (t.equals("〔") || t.equals("〈")) {
                String close = t.equals("〔") ? "〕" : "〉";
                int j = i + 1;
                while (j < prefixLimit && !pieces.get(j).text.equals(close)) j++;
                if (j < prefixLimit && pieces.get(j).text.equals(close)) {
                    i = j + 1;
                    consumedPrefix = true;
                    while (i < prefixLimit && isWhitespace(pieces.get(i).text)) i++;
                } else {
                    break;
                }
            } else if (t.length() == 1 && OPEN_BRACKETS.indexOf(t.charAt(0)) >= 0) {
                i++;
                consumedPrefix = true;
            } else {
                break;
            }
        }

        // 2. Bind at least one content unit (Mongolian 1-2 word phrase + optional (᠊n), or 1 CJK char)
        if (i < n && !pieces.get(i).text.equals("\n")) {
            int opening = i;
            if (mongolian(pieces.get(i).text)) {
                opening++;
                // Keep short 2-word Mongolian phrases intact in definitions/examples (not in headword boxes, where words wrap cleanly across columns).
                if (highlightSyntax && opening + 1 < n && isWhitespace(pieces.get(opening).text) && mongolian(pieces.get(opening + 1).text)) {
                    float combined = pieces.get(i).advance + paint.measureText(" ") + pieces.get(opening + 1).advance;
                    if (combined <= textSizePx * 8.5f) {
                        opening += 2;
                    }
                }
            }
            if (opening + 2 < n) {
                String left = pieces.get(opening).text, right = pieces.get(opening + 2).text;
                if (((left.equals("(") && right.equals(")")) || (left.equals("（") && right.equals("）")))
                        && mongolian(pieces.get(opening + 1).text)) {
                    i = opening + 3;
                } else {
                    i = Math.max(i + 1, opening);
                }
            } else {
                i = Math.max(i + 1, opening);
            }
        } else if (!consumedPrefix) {
            i = start + 1;
        }

        // 3. Keep immediately following non-line-start punctuation attached (避头)
        while (i < n && i < start + 16 && isNoColStart(pieces.get(i).text)) {
            i++;
        }
        return Math.max(start + 1, i);
    }

    private void arrangeBalanced(float targetHeightPx, int maxCols, float wordGap) {
        List<List<Piece>> segments = new ArrayList<>();
        List<Piece> current = new ArrayList<>();
        for (Piece p : pieces) {
            if (isWhitespace(p.text) || p.text.equals("\n")) {
                if (!current.isEmpty()) {
                    segments.add(current);
                    current = new ArrayList<>();
                }
            } else {
                current.add(p);
            }
        }
        if (!current.isEmpty()) segments.add(current);
        if (segments.isEmpty()) {
            maxColumnBottom = inset;
            contentHeight = Math.max(inset * 2, textSizePx + inset * 2);
            contentWidth = textSizePx + inset * 2;
            return;
        }
        int n = segments.size();
        float[] segH = new float[n];
        float[] segW = new float[n];
        for (int i = 0; i < n; i++) {
            float h = 0f, w = 0f;
            for (Piece p : segments.get(i)) {
                h += p.advance;
                w = Math.max(w, p.breadth);
            }
            segH[i] = h;
            segW[i] = w;
        }

        int capCols = Math.max(1, Math.min(maxCols, n));
        int[] bestSplit = null;
        float bestMaxH = Float.MAX_VALUE;
        for (int cols = 1; cols <= capCols; cols++) {
            int[] split = partitionBalanced(segH, cols, wordGap);
            float maxH = 0f;
            for (int c = 0; c < cols; c++) {
                float ch = spanHeight(segH, split[c], split[c + 1], wordGap);
                if (ch > maxH) maxH = ch;
            }
            bestSplit = split;
            bestMaxH = maxH;
            if (maxH <= targetHeightPx - 2 * inset) break;
        }

        float density = getResources().getDisplayMetrics().density;
        Paint.FontMetrics mFm = mongolPaint.getFontMetrics();
        float leftOverhang = Math.max(0f, (mFm.bottom - mFm.descent) - mongolSpineShift);
        float rightOverhang = Math.max(0f, (mFm.ascent - mFm.top) + mongolSpineShift);
        float hInset = Math.max(inset, Math.max(leftOverhang, rightOverhang) + 3f * density);

        int colsCount = bestSplit.length - 1;
        float x = hInset;
        maxColumnBottom = inset;
        for (int c = 0; c < colsCount; c++) {
            float y = inset;
            float breadth = textSizePx;
            List<Piece> colPieces = new ArrayList<>();
            for (int s = bestSplit[c]; s < bestSplit[c + 1]; s++) {
                if (s > bestSplit[c]) y += wordGap;
                for (Piece p : segments.get(s)) {
                    p.y = y;
                    y += p.advance;
                    breadth = Math.max(breadth, p.breadth);
                    colPieces.add(p);
                }
            }
            center(colPieces, x, breadth);
            maxColumnBottom = Math.max(maxColumnBottom, y);
            x += breadth + (c + 1 < colsCount ? gap : hInset);
        }
        contentWidth = x;
        contentHeight = Math.max(maxColumnBottom + inset, bestMaxH + 2 * inset);
    }

    private static float spanHeight(float[] segH, int from, int to, float wordGap) {
        float h = 0f;
        for (int i = from; i < to; i++) {
            if (i > from) h += wordGap;
            h += segH[i];
        }
        return h;
    }

    private static int[] partitionBalanced(float[] segH, int cols, float wordGap) {
        int n = segH.length;
        int[] best = new int[cols + 1];
        if (cols == 1) {
            best[1] = n;
            return best;
        }
        double[] bestScore = {Double.MAX_VALUE};
        int[] cur = new int[cols + 1];
        cur[cols] = n;
        searchPartitions(segH, wordGap, 0, 1, cols, cur, best, bestScore);
        return best;
    }

    private static void searchPartitions(float[] segH, float wordGap, int start, int colIdx, int cols,
                                         int[] cur, int[] best, double[] bestScore) {
        int n = segH.length;
        if (colIdx == cols) {
            float maxH = 0f, minH = Float.MAX_VALUE;
            for (int c = 0; c < cols; c++) {
                float ch = spanHeight(segH, cur[c], cur[c + 1], wordGap);
                if (ch > maxH) maxH = ch;
                if (ch < minH) minH = ch;
            }
            double score = maxH * 1000.0 + (maxH - minH) * 60.0;
            if (score < bestScore[0]) {
                bestScore[0] = score;
                System.arraycopy(cur, 0, best, 0, cols + 1);
            }
            return;
        }
        int remainingCols = cols - colIdx;
        for (int end = start + 1; end <= n - remainingCols; end++) {
            cur[colIdx] = end;
            searchPartitions(segH, wordGap, end, colIdx + 1, cols, cur, best, bestScore);
        }
    }

    private void arrange() {
        float x = inset, y = inset, breadth = 0;
        maxColumnBottom = inset;
        List<Piece> column = new ArrayList<>();
        int groupLimit = 0;
        boolean breakAfterPos = false;
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            boolean beginning = i >= groupLimit;
            float required = piece.advance;
            if (beginning) {
                groupLimit = groupEnd(i);
                required = 0;
                for (int j = i; j < groupLimit; j++) {
                    String t = pieces.get(j).text;
                    required += isWhitespace(t) ? paint.measureText(" ") : pieces.get(j).advance;
                }
            }
            boolean newline = piece.text.equals("\n");
            if (newline || isWhitespace(piece.text)) {
                if (newline) {
                    center(column, x, breadth);
                    maxColumnBottom = Math.max(maxColumnBottom, y);
                    x += Math.max(breadth, textSizePx) + gap;
                    y = inset;
                    breadth = 0;
                    column.clear();
                    breakAfterPos = false;
                } else if (y > inset && !breakAfterPos) {
                    y += paint.measureText(" ");
                }
                continue;
            }
            boolean startPosSection = highlightSyntax && beginning && piece.text.equals("〔") && y > inset;
            boolean breakForPos = highlightSyntax && breakAfterPos;
            boolean breakForSense = false;
            if (highlightSyntax && beginning && !breakForPos && y > inset + textSizePx * 1.2f) {
                int cp = piece.text.codePointAt(0);
                // Start a fresh column for numbered senses (①-⑳) so parallel senses align cleanly.
                if (cp >= 0x2460 && cp <= 0x2473) {
                    breakForSense = true;
                }
            }
            if (breakForPos || startPosSection || breakForSense || (beginning && y > inset && y + required > contentHeight - inset)) {
                center(column, x, breadth);
                maxColumnBottom = Math.max(maxColumnBottom, y);
                float columnGap = startPosSection ? gap * 2.1f : gap;
                x += Math.max(breadth, textSizePx) + columnGap;
                y = inset;
                breadth = 0;
                column.clear();
                breakAfterPos = false;
            }
            piece.y = y;
            y += piece.advance;
            breadth = Math.max(breadth, piece.breadth);
            column.add(piece);
            if (highlightSyntax && piece.text.equals("〕")) {
                breakAfterPos = true;
            }
        }
        center(column, x, breadth);
        maxColumnBottom = Math.max(maxColumnBottom, y);
        contentWidth = x + Math.max(breadth, textSizePx) + inset;
    }

    private static void center(List<Piece> column, float x, float width) {
        for (Piece piece : column) piece.x = x + (width - piece.breadth) / 2f;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int desiredW = (int) Math.ceil(contentWidth);
        float h;
        if (minTrimHeight > 0f) {
            h = Math.max(minTrimHeight, maxColumnBottom + inset);
        } else if (centerVertically) {
            h = Math.max(maxColumnBottom + inset, contentHeight);
        } else {
            h = contentHeight;
        }
        int desiredH = (int) Math.ceil(h);
        setMeasuredDimension(resolveSize(desiredW, widthSpec), resolveSize(desiredH, heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (selecting()) selection.draw(canvas);
        boolean clipped = canvas.getClipBounds(drawClip);
        float dx = offsetX();
        float dy = offsetY();
        if (highlightStart >= 0 && highlightEnd > highlightStart) {
            float density = getResources().getDisplayMetrics().density;
            float hlPadX = 3f * density;
            float hlPadY = 2f * density;
            float hlRadius = 5.5f * density;
            if (searchHighlightPaint == null) {
                searchHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                searchHighlightPaint.setColor(UiTheme.colors(getContext()).MATCH_HIGHLIGHT);
            }
            float segL = 0f, segT = 0f, segR = 0f, segB = 0f;
            boolean hasSeg = false;
            for (Piece piece : pieces) {
                if (piece.text.trim().isEmpty()) continue;
                boolean hit = piece.start < highlightEnd && (piece.start + piece.text.length()) > highlightStart;
                if (!hit) continue;
                float px = piece.x + dx;
                float py = piece.y + dy;
                float pr = px + piece.breadth;
                float pb = py + piece.advance;
                // Merge adjacent highlighted tokens in the same vertical column into one seamless pill.
                if (hasSeg && Math.abs(px - segL) < textSizePx * 0.6f && py >= segT && (py - segB) < textSizePx * 0.6f) {
                    segL = Math.min(segL, px);
                    segR = Math.max(segR, pr);
                    segB = Math.max(segB, pb);
                } else {
                    if (hasSeg && (!clipped || (segR + hlPadX >= drawClip.left && segL - hlPadX <= drawClip.right))) {
                        canvas.drawRoundRect(segL - hlPadX, segT - hlPadY, segR + hlPadX, segB + hlPadY, hlRadius, hlRadius, searchHighlightPaint);
                    }
                    segL = px; segT = py; segR = pr; segB = pb;
                    hasSeg = true;
                }
            }
            if (hasSeg && (!clipped || (segR + hlPadX >= drawClip.left && segL - hlPadX <= drawClip.right))) {
                canvas.drawRoundRect(segL - hlPadX, segT - hlPadY, segR + hlPadX, segB + hlPadY, hlRadius, hlRadius, searchHighlightPaint);
            }
        }
        for (Piece piece : pieces) {
            if (piece.text.trim().isEmpty()) continue;
            float px = piece.x + dx;
            float py = piece.y + dy;
            if (clipped && (px + piece.breadth < drawClip.left || px > drawClip.right)) continue;
            if (piece.layout != null) {
                canvas.save();
                if (piece.sideways) {
                    float spineDx = spineShift(piece);
                    canvas.translate(px + piece.breadth + spineDx, py);
                    canvas.rotate(90);
                } else {
                    canvas.translate(px, py);
                }
                piece.layout.draw(canvas);
                canvas.restore();
            } else {
                paint.setColor(piece.color);
                paint.setFakeBoldText(piece.bold);
                canvas.drawText(piece.display, px + piece.drawDx, py + piece.drawDy, paint);
            }
            if (piece.ipa != null) {
                canvas.drawLine(px + piece.breadth, py, px + piece.breadth, py + piece.advance, ipaMarkerPaint);
            }
        }
        paint.setFakeBoldText(false);
        paint.setColor(UiTheme.colors(getContext()).INK);
    }
}
