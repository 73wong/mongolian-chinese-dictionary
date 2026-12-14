package org.example.mongoldictionary;

import android.content.Context;
import java.text.Normalizer;

/** Display-only Altaic transliteration formatter and search query normalizer; source fields stay ASCII. */
public final class TransliterationDisplay {
    public static final String PREF_KEY = "transliterationStyle";
    public static final String STYLE_ALTAIC = "altaic";
    public static final String STYLE_ASCII = "ascii";

    public static String style(Context context) {
        if (context == null) return STYLE_ALTAIC;
        String value = context.getSharedPreferences("ui", Context.MODE_PRIVATE).getString(PREF_KEY, STYLE_ALTAIC);
        return STYLE_ASCII.equals(value) ? STYLE_ASCII : STYLE_ALTAIC;
    }

    public static String format(Context context, String source) {
        if (source == null) return "";
        return STYLE_ASCII.equals(style(context)) ? source : format(source);
    }

    public static String format(String source) {
        if (source == null || source.isEmpty()) return "";
        StringBuilder out = new StringBuilder(source.length());
        int len = source.length();
        for (int i = 0; i < len; i++) {
            char c = source.charAt(i);
            if (i + 1 < len && source.charAt(i + 1) == 'h') {
                if (c == 'l') { out.append('\u0142'); i++; continue; } // lh -> ł (ᡀ)
                if (c == 'z') { out.append('\u1E91'); i++; continue; } // zh -> ẑ (ᡁ)
                if (c == 'c') { out.append('\u0109'); i++; continue; } // ch -> ĉ (ᡂ)
            }
            switch (c) {
                case 'O': out.append('\u00F6'); break; // ö
                case 'U': out.append('\u00FC'); break; // ü
                case 'G': out.append('\u0263'); break; // ɣ
                case 'q': out.append('\u03C7'); break; // χ
                case 'k': out.append('x'); break;      // x (native front ᠬ)
                case 'S': out.append('\u0161'); break; // š
                case 'c': out.append('\u010D'); break; // č
                case 'j': out.append('\u01F0'); break; // ǰ
                case 'E': out.append('\u0113'); break; // ē (ᠧ)
                case 'K': out.append('k'); break;      // k (foreign ᠺ)
                case 'C': out.append('c'); break;      // c (foreign ᠼ)
                case 'D': out.append('d'); break;      // FVS d
                case 'T': out.append('t'); break;      // FVS t
                case '\'':
                case '`':
                case '*':
                    break; // Strip display-only FVS/ZWJ markers
                default:
                    out.append(c);
                    break;
            }
        }
        return out.toString();
    }

    /** Convert Altaic transliteration symbols in a search query back to canonical ASCII index keys. */
    public static String toSearchAscii(String query) {
        if (query == null || query.isEmpty()) return "";
        String norm = Normalizer.normalize(query, Normalizer.Form.NFC);
        StringBuilder out = new StringBuilder(norm.length());
        int len = norm.length();
        for (int i = 0; i < len; i++) {
            char c = norm.charAt(i);
            if ((c == 'J' || c == 'j') && i + 1 < len && norm.charAt(i + 1) == '\u030C') {
                out.append('j');
                i++;
                continue;
            }
            switch (c) {
                case '\u00F6': case '\u00D6': out.append('O'); break; // ö Ö
                case '\u00FC': case '\u00DC': out.append('U'); break; // ü Ü
                case '\u0263': case '\u0194': case '\u03B3': case '\u0393': out.append('G'); break; // ɣ Ɣ γ Γ
                case '\u03C7': case '\u03A7': out.append('q'); break; // χ Χ
                case 'x': case 'X': out.append('k'); break;           // x X -> native k
                case '\u0161': case '\u0160': out.append('S'); break; // š Š
                case '\u010D': case '\u010C': out.append('c'); break; // č Č
                case '\u01F0': out.append('j'); break;                // ǰ
                case '\u0113': case '\u0112': out.append('E'); break; // ē Ē
                case '\u0142': case '\u0141': case '\u026C': out.append("lh"); break; // ł Ł ɬ
                case '\u1E91': case '\u1E90': out.append("zh"); break; // ẑ Ẑ
                case '\u0109': case '\u0108': out.append("ch"); break; // ĉ Ĉ
                default: out.append(c); break;
            }
        }
        return out.toString();
    }
}
