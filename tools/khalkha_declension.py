#!/usr/bin/env python3
"""Khalkha Cyrillic Case Declension Engine (Монгол хэлний зөв бичих дүрэм).

Generates standard Khalkha Cyrillic inflected forms from:
  1. A Khalkha Cyrillic base stem (noun / pronoun / verbal-noun), and
  2. Its Traditional Mongolian Kuribayashi stem + case/possessive suffix sequence
     (e.g. 'modun-u', 'dalai-yin', 'gajar-un', 'gar-taGan', 'bey_e-ber-iyen').

Anchored strictly on Traditional Mongolian:
  - unstable -n stems (нууц н: modun-u -> модны, modun-du -> модонд, modu-bar -> модоор),
  - velar -ng stems (sang-un -> сангийн, baising-un -> байшингийн),
  - hard г (-га/-го -> -ын/-ыг) vs soft/final г (-г -> -ийн/-ийг),
  - fleeting vowel drop (гээгдэх эгшиг: газар -> газрын, гэрэл -> гэрлийн, аялал -> аяллын),
  - loanword vowel harmony (феодал -> феодалын, автобус -> автобусны),
  - historical i-breaking / front-shifted stems (niGur -> нүүрийн, jimis -> жимсний),
  - strict Dative -д vs -т separation (never generate adjective -т on -n-du or vocalized stems).

Usage:
  python3 tools/khalkha_declension.py             # Run built-in 25-case textbook self-check
"""

from __future__ import annotations

from typing import Dict, List, Optional, Sequence, Set

VOWELS = set("аэиоуөүяёюеы")
LONG_VOWELS = {
    "аа", "ээ", "оо", "өө", "уу", "үү", "ий",
    "ай", "эй", "ой", "уй", "үй",
    "яа", "еэ", "ёо", "юу", "юү",
}
DIPHTHONGS = {"ай", "эй", "ой", "уй", "үй"}
# Consonants that legitimately take Khalkha Dative -т (в, г, р, с — and Tradition -tu/-tU)
DAT_T_STEM_ENDS = set("вгрс")
# Consonants/vowels that trigger palatal -ийн/-ийг after consonant stem
PALATAL_FINALS = set("гкжчш")

LONG_HARM = {"а": "аа", "о": "оо", "э": "ээ", "ө": "өө"}
SHORT_HARM = {"а": "а", "о": "о", "э": "э", "ө": "ө"}

# Supported Kuribayashi case/possessive suffix sequences -> canonical tag
SUFFIX_MAP: Dict[str, str] = {
    # Genitive (Харьяалахын тийн ялгал)
    "-yin": "GEN",
    "-un": "GEN",
    "-Un": "GEN",
    "-u": "GEN_N",
    "-U": "GEN_N",
    # Accusative (Заахын тийн ялгал)
    "-i": "ACC",
    "-yi": "ACC",
    # Dative-Locative (Өгөх оршихын тийн ялгал)
    "-du": "DAT_D",
    "-dU": "DAT_D",
    "-tu": "DAT_T",
    "-tU": "DAT_T",
    # Ablative (Гарахын тийн ялгал)
    "-aca": "ABL",
    "-ece": "ABL",
    # Instrumental (Үйлдэхийн тийн ялгал)
    "-bar": "INS",
    "-ber": "INS",
    "-iyar": "INS",
    "-iyer": "INS",
    # Reflexive-Possessive (Ерөнхийлөн хамаатуулах)
    "-ban": "REFL",
    "-ben": "REFL",
    "-iyan": "REFL",
    "-iyen": "REFL",
    # Comitative (Хамтрахын тийн ялгал)
    "-tai": "COM",
    "-tei": "COM",
    # Dative + Reflexive
    "-daGan": "DAT_REFL",
    "-degen": "DAT_REFL",
    "-taGan": "DAT_T_REFL",
    "-tegen": "DAT_T_REFL",
    # Instrumental + Reflexive
    "-bar-iyan": "INS_REFL",
    "-ber-iyen": "INS_REFL",
    "-iyar-iyan": "INS_REFL",
    "-iyer-iyen": "INS_REFL",
    # Ablative + Reflexive
    "-aca-ban": "ABL_REFL",
    "-ece-ben": "ABL_REFL",
    # Accusative + Reflexive (merges with reflexive in Khalkha)
    "-i-ben": "REFL",
    "-i-ban": "REFL",
    # Dative + 3rd person possessive нь
    "-duni": "DAT_NI",
    "-dUni": "DAT_NI",
    "-tuni": "DAT_T_NI",
    "-tUni": "DAT_T_NI",
    # Genitive + -х
    "-u_kin": "GEN_N_KH",
    "-U_kin": "GEN_N_KH",
    "-un_kin": "GEN_KH",
    "-Un_kin": "GEN_KH",
    # Locative attributive
    "-daki": "DAT_KH",
    "-dekin": "DAT_KH",
}

# Irregular / high-frequency pronoun & special stem case forms
PRONOUN_CASE: Dict[str, List[str]] = {
    "tegUn-U": ["түүний"], "tegUn-dU": ["түүнд"], "tegUn-i": ["түүнийг"],
    "tegUn-ece": ["түүнээс"], "tegUn-iyer": ["түүгээр"],
    "egUn-U": ["үүний"], "egUn-dU": ["үүнд"], "egUn-i": ["үүнийг"],
    "egUn-ece": ["үүнээс"], "egUn-iyer": ["үүгээр"],
    "Ober-Un": ["өөрийн"], "Ober-tegen": ["өөртөө"], "Ober-iyen": ["өөрөө"],
    "Ober-ece": ["өөрөөс"], "Ober-iyer": ["өөрөөр"], "Ober-iyer-iyen": ["өөрөөрөө"],
    "Ober-tU": ["өөрт"], "Ober-i": ["өөрийг"], "Ober-i-ben": ["өөрийгөө"],
    "Ober-Un_kin": ["өөрийнх"],
    "bidan-u": ["бидний"], "bidan-du": ["бидэнд"], "bidan-i": ["биднийг"],
    "biden-U": ["бидний"], "biden-dU": ["бидэнд"], "biden-iyer": ["биднээр"],
    "biden-tei": ["бидэнтэй"],
    "man-u": ["манай"], "tan-u": ["таны"], "tan-du": ["танд"],
    "tan-iyar": ["танаар"], "tan-tai": ["тантай"],
    "nada-du": ["надад"], "nada-aca": ["надаас"], "nada-bar": ["надаар"],
    "cima-du": ["чамд"], "cima-aca": ["чамаас"],
    "kOmUn-U": ["хүний"], "kOmUn-dU": ["хүнд"], "kOmUn-i": ["хүнийг"],
    "kOmUn-ece": ["хүнээс"], "kOmUn-iyer": ["хүнээр"],
    "yaGun-u": ["юуны"], "yaGun-du": ["юунд"], "yaGun-aca": ["юунаас"],
    "yaGun-bar": ["юугаар"], "yaGun-iyar": ["юугаар"],
    "arad-un": ["ардын"], "arad-u": ["ардын"],
    "ger-Un": ["гэрийн"], "ger-tU": ["гэрт"], "ger-tegen": ["гэртээ"],
    "ger-ece": ["гэрээс"], "ger-iyer": ["гэрээр"],
    "Gar-un": ["гарын"], "Gar-tu": ["гарт"], "Gar-taGan": ["гартаа"],
    "Gar-aca": ["гараас"], "Gar-iyar": ["гараар"], "Gar-iyan": ["гараа"],
}


def dominant_vowels(cyr: str) -> List[str]:
    """Return ordered harmony vowel candidates ('а','о','э','ө') for a Khalkha Cyrillic stem.

    Supports both native Mongolian harmony (with у/ү/ий rounding-harmony blocking)
    and Russian/international loanwords (where the last back/front vowel governs harmony:
    e.g. феодал -> 'а', автобус -> 'а', металл -> 'а', кино -> 'о', элемент -> 'э').
    """
    wl = cyr.lower()
    has_back = any(c in wl for c in "аоуяё")
    has_front = any(c in wl for c in "эөүе")

    # Loanword mixed-harmony check (e.g., феодал, металл, телефон, систем, театр, период)
    if has_back and has_front:
        for ch in reversed(wl):
            if ch in "аяу":
                return ["а"]
            if ch in "оё":
                return ["о", "а"]
            if ch == "ө":
                return ["ө", "э"]
            if ch in "эүе":
                return ["э"]

    first_v = None
    for ch in wl:
        if ch == "ө":
            first_v = "ө"
            break
        if ch in "үэе":
            first_v = "э"
            break
        if ch in "оё":
            first_v = "о"
            break
        if ch in "аяу":
            first_v = "а"
            break
    if first_v is None:
        return ["э"]  # pure и stems are front in Khalkha

    if first_v == "о":
        if "у" in wl or "ий" in wl or "ю" in wl or "а" in wl:
            return ["а", "о"]
        return ["о", "а"]
    if first_v == "ө":
        if "ү" in wl or "ий" in wl or "э" in wl:
            return ["э", "ө"]
        return ["ө", "э"]
    return [first_v]


def is_back_cyr(cyr: str) -> bool:
    return dominant_vowels(cyr)[0] in ("а", "о")


def ends_with_long_or_diphthong(cyr: str) -> bool:
    wl = cyr.lower()
    return len(wl) >= 2 and wl[-2:] in LONG_VOWELS


def ends_with_diphthong(cyr: str) -> bool:
    wl = cyr.lower()
    return len(wl) >= 2 and wl[-2:] in DIPHTHONGS


def fleeting_variants(stem: str, allow_drop: bool = True) -> List[str]:
    """Return [dropped_fleeting, original] or [original] for Khalkha гээгдэх эгшиг."""
    sl = stem.lower()
    out: List[str] = []
    if allow_drop and len(sl) >= 4:
        if sl[-1] not in VOWELS and sl[-2] in "аэоөуүи" and sl[-3] not in VOWELS:
            earlier = sl[:-2]
            if any(c in VOWELS for c in earlier) and sl[-3] not in ("ь", "й"):
                dropped = stem[:-2] + stem[-1]
                if not (len(dropped) >= 3 and dropped[-1] == dropped[-2] == dropped[-3]):
                    out.append(dropped)
    out.append(stem)
    return list(dict.fromkeys(out))


def _dedup(seq: Sequence[str]) -> List[str]:
    return list(dict.fromkeys(s for s in seq if s))


def decline_word(
    cyr_stem: str,
    kuri_stem: str,
    kuri_suffix: str,
    attr_n_forms: Optional[Set[str]] = None,
) -> List[str]:
    """Generate ordered Khalkha Cyrillic candidates for (cyr_stem, kuri_stem + kuri_suffix).

    Candidates are ordered strictly by official Khalkha orthography priority.
    Caller should verify candidates against Toli corpus frequency / exact phrase match.
    """
    full_tok = f"{kuri_stem}{kuri_suffix}"
    if full_tok in PRONOUN_CASE:
        return list(PRONOUN_CASE[full_tok])

    tag = SUFFIX_MAP.get(kuri_suffix)
    if not tag:
        return []

    s = cyr_stem.strip()
    if not s or " " in s:
        return []
    sl = s.lower()

    h_list = dominant_vowels(s)
    back = h_list[0] in ("а", "о")
    is_velar_ng = kuri_stem.endswith("ng")
    has_kuri_n = kuri_stem.endswith("n") and not is_velar_ng
    cands: List[str] = []

    # Build n-extended stems when Traditional Mongolian has -n (нууц н: modun, usun, alban, morin)
    n_stems: List[str] = []
    if has_kuri_n or tag in ("GEN_N", "GEN_N_KH"):
        if attr_n_forms:
            for af in sorted(attr_n_forms):
                if af.lower().endswith("н"):
                    n_stems.extend(fleeting_variants(af))
        if sl.endswith("н"):
            n_stems.extend(fleeting_variants(s))
        elif sl.endswith("ь"):
            n_stems.append(s[:-1] + "ин")
            n_stems.append(s[:-1] + "н")
        elif ends_with_long_or_diphthong(s):
            n_stems.append(s + "н")
        elif sl[-1] in "аэоөи":
            n_stems.append(s + "н")
            n_stems.append(s[:-1] + "н")
        else:
            n_stems.append(s + "н")
            for hv in h_list:
                n_stems.append(s + SHORT_HARM[hv] + "н")
            for fv in fleeting_variants(s):
                if fv != s:
                    n_stems.append(fv + "н")
                    for hv in h_list:
                        n_stems.append(fv + SHORT_HARM[hv] + "н")
    n_stems = _dedup(n_stems)

    # ---------------- 1. GENITIVE ----------------
    if tag in ("GEN", "GEN_N", "GEN_KH", "GEN_N_KH"):
        gen_forms: List[str] = []

        # Case 1A: Unstable-n / -n stem genitive (-u / -U -> -ны / -ний / -ы / -ий)
        if tag in ("GEN_N", "GEN_N_KH") or has_kuri_n:
            for ns in n_stems:
                gen_forms.append(ns + ("ы" if back else "ий"))
            if not sl.endswith("н"):
                gen_forms.append(s + ("ны" if back else "ний"))
                if sl.endswith("ь"):
                    gen_forms.append(s[:-1] + ("ины" if back else "иний"))
                if sl[-1] in "аэоө" and not ends_with_long_or_diphthong(s):
                    gen_forms.append(s[:-1] + ("ны" if back else "ний"))
            # Khalkha velar-n stems (e.g. хөндлөн -> хөндлөнгийн, ногоон -> ногооны)
            if sl.endswith("н"):
                gen_forms.append(s + "гийн")
            # Fallback for Traditional -n stems that dropped -n in Khalkha (e.g. өвчний vs галын)
            for fv in fleeting_variants(s):
                fvl = fv.lower()
                if fvl[-1] in PALATAL_FINALS or fvl[-1] in ("ь", "и") or not back:
                    gen_forms.append(fv + "ийн")
                else:
                    gen_forms.append(fv + "ын")

        # Case 1B: Regular genitive (-yin, -un, -Un)
        if tag in ("GEN", "GEN_KH"):
            if is_velar_ng or sl.endswith("н"):
                gen_forms.append(s + "гийн")
                if sl[-1] in "аэоө" and not ends_with_long_or_diphthong(s):
                    gen_forms.append(s[:-1] + "гийн")
            if ends_with_diphthong(s) or sl.endswith("ий"):
                gen_forms.append(s + "н")
                gen_forms.append(s + "гийн")
            elif ends_with_long_or_diphthong(s):
                gen_forms.append(s + "гийн")
                gen_forms.append(s + ("ны" if back else "ний"))
            elif sl.endswith("ь"):
                gen_forms.append(s[:-1] + "ийн")
                gen_forms.append(s[:-1] + ("ины" if back else "иний"))
            elif sl.endswith("и"):
                gen_forms.append(s + "йн")
                gen_forms.append(s + "гийн")
            elif sl[-1] in "аэоө":
                # Hard г (арга -> аргын, бодлого -> бодлогын, утга -> утгын) takes -ын!
                base = s[:-1]
                if base:
                    if not back or base.lower()[-1] in ("ж", "ч", "ш", "ь", "и"):
                        gen_forms.append(base + "ийн")
                    elif base.lower()[-1] == "г":
                        gen_forms.append(base + "ын")
                        gen_forms.append(base + "ийн")
                    else:
                        gen_forms.append(base + "ын")
                gen_forms.append(s + ("ны" if back else "ний"))
                gen_forms.append(s + "гийн")
            elif sl[-1] in "уү":
                gen_forms.append(s + "гийн")
                gen_forms.append(s[:-1] + ("ын" if back else "ийн"))
            else:
                for fv in fleeting_variants(s):
                    fvl = fv.lower()
                    if fvl[-1] in PALATAL_FINALS or not back:
                        gen_forms.append(fv + "ийн")
                    else:
                        gen_forms.append(fv + "ын")
                    if back and fvl[-1] == "г":
                        gen_forms.append(fv + "ын")
                if sl.endswith("н"):
                    for fv in fleeting_variants(s):
                        gen_forms.append(fv + ("ы" if back else "ий"))
                # Khalkha n-stem fallback when Traditional omitted -n (e.g. бөөрний, шатны, жимсний, шүдэнзний)
                gen_forms.append(s + ("ны" if back else "ний"))

        if tag in ("GEN_KH", "GEN_N_KH"):
            cands = [g + "х" for g in _dedup(gen_forms)]
        else:
            cands = _dedup(gen_forms)

    # ---------------- 2. ACCUSATIVE ----------------
    elif tag == "ACC":
        if is_velar_ng or sl.endswith("н"):
            cands.append(s + "гийг")
        if ends_with_long_or_diphthong(s):
            cands.append(s + "г")
        elif sl.endswith("ь"):
            cands.append(s[:-1] + "ийг")
        elif sl.endswith("и"):
            cands.append(s + "йг")
            cands.append(s + "г")
        elif sl[-1] in "аэоө":
            base = s[:-1]
            cands.append(s + "г")
            if base:
                if not back or base.lower()[-1] in ("ж", "ч", "ш", "ь", "и"):
                    cands.append(base + "ийг")
                elif base.lower()[-1] == "г":
                    cands.append(base + "ыг")
                    cands.append(base + "ийг")
                else:
                    cands.append(base + "ыг")
        elif sl[-1] in "уү":
            cands.append(s + "г")
        else:
            for fv in fleeting_variants(s):
                fvl = fv.lower()
                if fvl[-1] in PALATAL_FINALS or not back:
                    cands.append(fv + "ийг")
                else:
                    cands.append(fv + "ыг")
        if has_kuri_n:
            for ns in n_stems:
                cands.append(ns + ("ыг" if back else "ийг"))

    # ---------------- 3. DATIVE-LOCATIVE (+REFL / +нь / +х) ----------------
    elif tag in ("DAT_D", "DAT_T", "DAT_REFL", "DAT_T_REFL", "DAT_NI", "DAT_T_NI", "DAT_KH"):
        dat_forms: List[str] = []

        # Strict Rule: Traditional -n before -du (modun-du -> модонд, usun-du -> усанд)
        # ALWAYS takes -нд, NEVER adjective -т and NEVER bare -д on vowel stems (prevents ичээд/тоглоод converbs)!
        if has_kuri_n:
            for ns in n_stems:
                if ns.lower().endswith("н"):
                    dat_forms.append(ns + "д")
            if not sl.endswith("н"):
                for hv in h_list:
                    dat_forms.append(s + SHORT_HARM[hv] + "нд")
                dat_forms.append(s + "нд")
                if sl.endswith("ь"):
                    dat_forms.append(s[:-1] + "инд")
            # Fallback bare -д ONLY on consonant/diphthong stems (e.g. ойд, цаазад), NEVER on long vowels (ичээ->ичээд!)
            if sl[-1] in "гдтзцсшчжх":
                for hv in h_list:
                    dat_forms.append(s + SHORT_HARM[hv] + "д")
            elif ends_with_diphthong(s):
                dat_forms.append(s + "д")
        elif tag in ("DAT_T", "DAT_T_REFL", "DAT_T_NI"):
            # Explicit Traditional -tu / -tU: в, г, р, с -> -т; д/т -> -ад/-эд/-од/-өд
            if sl[-1] in DAT_T_STEM_ENDS:
                dat_forms.append(s + "т")
                for hv in h_list:
                    dat_forms.append(s + SHORT_HARM[hv] + "д")
                dat_forms.append(s + "д")
            elif sl[-1] in "дтзцшчжх":
                for hv in h_list:
                    dat_forms.append(s + SHORT_HARM[hv] + "д")
                    dat_forms.append(s + SHORT_HARM[hv] + "т")
                dat_forms.append(s + "т")
                dat_forms.append(s + "д")
            else:
                dat_forms.append(s + "д")
                dat_forms.append(s + "т")
        else:
            # Explicit Traditional -du / -dU without -n:
            # NEVER generate -т on м, н, л, б, в, vowel stems (prevents номт / уст false positives!)
            if sl[-1] in "гдтзцсшчжх":
                for hv in h_list:
                    dat_forms.append(s + SHORT_HARM[hv] + "д")
                dat_forms.append(s + "д")
                if sl[-1] in DAT_T_STEM_ENDS:
                    dat_forms.append(s + "т")
            elif sl.endswith("ь"):
                dat_forms.append(s[:-1] + "ид")
                dat_forms.append(s + "д")
            elif sl[-1] == "р":
                # Some -р stems take -т in Khalkha (газар -> газарт, өдөр -> өдөрт)
                dat_forms.append(s + "т")
                dat_forms.append(s + "д")
            else:
                dat_forms.append(s + "д")

        dat_forms = _dedup(dat_forms)
        if tag in ("DAT_REFL", "DAT_T_REFL"):
            for df in dat_forms:
                for hv in h_list:
                    cands.append(df + LONG_HARM[hv])
        elif tag in ("DAT_NI", "DAT_T_NI"):
            cands = [df + " нь" for df in dat_forms]
        elif tag == "DAT_KH":
            for df in dat_forms:
                if back:
                    cands.append(df + "ахь")
                    cands.append(df + "ах")
                else:
                    cands.append(df + "эх")
                    cands.append(df + "эхь")
        else:
            cands = dat_forms

    # ---------------- 4. ABLATIVE / INSTRUMENTAL / REFLEXIVE ----------------
    elif tag in ("ABL", "ABL_REFL", "INS", "INS_REFL", "REFL"):
        end_c = {"ABL": "с", "ABL_REFL": "с", "INS": "р", "INS_REFL": "р", "REFL": ""}[tag]
        base_forms: List[str] = []

        if tag in ("ABL", "ABL_REFL") and has_kuri_n:
            for ns in n_stems:
                for hv in h_list:
                    base_forms.append(ns + LONG_HARM[hv] + end_c)

        # Velar -ng OR multisyllabic Khalkha velar-n stems (сан -> сангаас, хөндлөн -> хөндлөнгөөс)
        # Guard: monosyllabic non-velar 'мөн' must NEVER become 'мөнгөөр'!
        if is_velar_ng or (sl.endswith("н") and len(sl) >= 5):
            for hv in h_list:
                base_forms.append(s + "г" + LONG_HARM[hv] + end_c)

        if ends_with_long_or_diphthong(s):
            for hv in h_list:
                base_forms.append(s + "г" + LONG_HARM[hv] + end_c)
        elif sl.endswith("ь"):
            v_map = {"а": "иа", "о": "ио", "э": "иэ", "ө": "иө"}
            for hv in h_list:
                base_forms.append(s[:-1] + v_map[hv] + end_c)
                base_forms.append(s[:-1] + "и" + LONG_HARM[hv] + end_c)
                base_forms.append(s[:-1] + LONG_HARM[hv] + end_c)
        elif sl.endswith("и"):
            for hv in h_list:
                base_forms.append(s + SHORT_HARM[hv] + end_c)
                base_forms.append(s + "г" + LONG_HARM[hv] + end_c)
        elif sl.endswith("е"):
            base_forms.append(s + "э" + end_c)
            base_forms.append(s + "гээ" + end_c)
        elif sl.endswith("я"):
            # Short -я (ая -> аяар / аяас / аяа, NEVER аягаар which collides with аяга!)
            base_forms.append(s + "а" + end_c)
            base_forms.append(s + "гаар" if end_c == "р" else s + "гаа" + end_c)
        elif sl[-1] in "аэоө":
            base = s[:-1]
            for hv in h_list:
                base_forms.append(base + LONG_HARM[hv] + end_c)
                base_forms.append(s + "г" + LONG_HARM[hv] + end_c)
        elif sl[-1] in "уү":
            for hv in h_list:
                base_forms.append(s + "г" + LONG_HARM[hv] + end_c)
                base_forms.append(s[:-1] + LONG_HARM[hv] + end_c)
        else:
            for fv in fleeting_variants(s):
                for hv in h_list:
                    base_forms.append(fv + LONG_HARM[hv] + end_c)
            if sl[-1] in "ёю":
                for hv in h_list:
                    base_forms.append(s + "г" + LONG_HARM[hv] + end_c)

        base_forms = _dedup(base_forms)
        if tag in ("ABL_REFL", "INS_REFL"):
            for bf in base_forms:
                for hv in h_list:
                    cands.append(bf + LONG_HARM[hv])
        else:
            cands = base_forms

    # ---------------- 5. COMITATIVE (-tai / -tei) ----------------
    elif tag == "COM":
        for fv in fleeting_variants(s):
            if back:
                for hv in h_list:
                    cands.append(fv + ("той" if hv == "о" else "тай"))
            else:
                cands.append(fv + "тэй")
        if sl.endswith("ь"):
            if back:
                cands.extend([s + "тай", s + "той"])
            else:
                cands.append(s + "тэй")

    return _dedup(cands)


if __name__ == "__main__":
    examples = [
        ("мод", "modun", "-u", "модны"),
        ("мод", "modun", "-du", "модонд"),
        ("мод", "modun", "-aca", "модноос"),
        ("мод", "modu", "-bar", "модоор"),
        ("далай", "dalai", "-yin", "далайн"),
        ("далай", "dalai", "-aca", "далайгаас"),
        ("сан", "sang", "-un", "сангийн"),
        ("газар", "gajar", "-un", "газрын"),
        ("улс", "ulus", "-un", "улсын"),
        ("гэр", "ger", "-Un", "гэрийн"),
        ("гэр", "ger", "-tegen", "гэртээ"),
        ("бие", "bey_e", "-ber-iyen", "биеэрээ"),
        ("морь", "morin", "-u", "морины"),
        ("морь", "mori", "-iyar", "мориор"),
        ("арга", "arG_a", "-yin", "аргын"),
        ("цаг", "caG", "-un", "цагийн"),
        ("хүн", "kOmUn", "-U", "хүний"),
        ("эд", "eD", "-Un", "эдийн"),
        ("ачаа", "aciyan", "-u", "ачааны"),
        ("аялал", "ayalal", "-un", "аяллын"),
        ("феодал", "fEodal", "-un", "феодалын"),
        ("нүүр", "niGur", "-un", "нүүрийн"),
        ("нүүр", "niGur", "-iyan", "нүүрээ"),
        ("хөндлөн", "kOndelen", "-ece", "хөндлөнгөөс"),
        ("бөөр", "bOger_e", "-yin", "бөөрний"),
        ("дэлхий", "delekei", "-yin", "дэлхийн"),
        ("хий", "kei", "-yin", "хийн"),
        ("зөгий", "jOgei", "-yin", "зөгийн"),
    ]
    ok = 0
    for cyr, ks, suf, exp in examples:
        got = decline_word(cyr, ks, suf)
        hit = exp in got
        ok += int(hit)
        print(f"  {'OK  ' if hit else 'MISS'} {cyr:8s} ({ks}{suf:10s}) -> expected {exp:12s} | cands={got[:4]}")
    print(f"\nSelf-check: {ok}/{len(examples)} matched!")
    # Strict negative guards
    assert "номт" not in decline_word("ном", "nom", "-du")
    assert "уст" not in decline_word("ус", "usun", "-du")
    assert "мөнгөөр" not in decline_word("мөн", "mOn", "-iyer")
    assert "ичээд" not in decline_word("ичээ", "icegen", "-dU")
    assert "улаан" not in decline_word("улаа", "ulaG_a", "-yin")
    assert decline_word("ая", "ay_a", "-bar")[0] == "аяар"
    print("Negative guards passed (no номт/уст/мөнгөөр/ичээд/улаан/аягаар false positives)!")
