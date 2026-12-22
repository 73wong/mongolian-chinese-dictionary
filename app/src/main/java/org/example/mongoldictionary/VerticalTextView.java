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
    private final boolean useVertPunct;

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

        inset = 12 * density;
        gap = 10 * density;

        boolean inPos = false, inDomain = false;
        int offset = 0;
        for (String token : tokens(text)) {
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
            Piece piece = new Piece(context, token, isSideways(cp), paint, mongolPaint, uprightHeight, baselineOffset, textSizePx, color, bold, useVertPunct);
            piece.start = offset;
            offset += token.length();
            pieces.add(piece);
        }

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
        setOnLongClickListener(v -> selectWord(downX, downY));
        setContentDescription(text);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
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
        label.setTypeface(android.graphics.Typeface.SERIF);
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

    private static boolean mongolian(String value) {
        boolean letter = false;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (cp >= 0x1800 && cp <= 0x18af) letter = true;
            else if (cp != 0x202f && cp != 0x200d && cp != 0x200c) return false;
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
