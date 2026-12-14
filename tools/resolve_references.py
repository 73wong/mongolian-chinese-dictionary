"""Audit and inline-expand cross-reference definitions; retain original source data."""
import json
import re
from collections import Counter, defaultdict
from pathlib import Path
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parents[1]

MONGOL_WORD = r"[\u1800-\u18AF\u202F\u200C\u200D]+(?:\(\u180A\u1828\))?"
MONGOL_PHRASE = rf"{MONGOL_WORD}(?:\s+{MONGOL_WORD})*"

STANDALONE_RE = re.compile(
    r"^(?P<prefix>(?:〔[^〕]+〕|〈[^〉]+〉|\s)*)"
    r"(?P<arrow>[⇒→＝])"
    r"\s*(?P<target>(?:[\u1800-\u18AF\u202F\u200C\u200D\u4E00-\u9FFF]+(?:\(\u180A\u1828\))?)(?:\s+[\u1800-\u18AF\u202F\u200C\u200D\u4E00-\u9FFF]+(?:\(\u180A\u1828\))?)*)"
    r"(?:\s*/(?P<hom>\d+))?"
    r"(?:\s*(?P<tpos>〔[^〕]+〕))?"
    r"(?P<senses>(?:\s*[①②③④⑤⑥⑦⑧⑨⑩])+)?"
    r"\s*(?:[（(](?P<page>[^()（）]+)[)）])?\s*[。.]?$"
)

INLINE_REDIRECT_RE = re.compile(
    r"(?P<arrow>[⇒→＝])\s*"
    rf"(?P<target>{MONGOL_PHRASE})"
    r"(?:\s*/(?P<hom>\d+))?"
    r"(?:\s*(?P<tpos>〔[^〕]+〕))?"
    r"(?P<senses>(?:\s*[①②③④⑤⑥⑦⑧⑨⑩])+)?"
    r"(?:\s*[（(](?P<page>[^()（）]+)[)）])?"
)

REDIRECT_START_RE = re.compile(r"^(?:〔[^〕]+〕|〈[^〉]+〉|\s)*[⇒→＝]")
POS_TAG_RE = re.compile(r"〔[^〕]+〕")
SENSE_CIRCLES = "①②③④⑤⑥⑦⑧⑨⑩"
SENSE_SPLIT_RE = re.compile(r"(?=[①②③④⑤⑥⑦⑧⑨⑩])")
HAS_CJK_RE = re.compile(r"[\u4e00-\u9fff]")
HAS_MONGOL_RE = re.compile(r"[\u1800-\u18AF]")


def _page_num(text: str) -> str:
    m = re.search(r"(\d+)", text or "")
    return m.group(1) if m else ""


def _page_section(text: str) -> str:
    m = re.search(r"(\d+[a-z])", text or "")
    return m.group(1) if m else ""


def _strip_optional_n(mon: str) -> str:
    return re.sub(r"\([^)]*\)", "", mon or "").strip()


def _norm_tr(tr: str) -> str:
    return re.sub(r"\s*～\s*", "～", (tr or "").strip())


def _extract_ref_keywords(refs):
    keywords = []
    for raw in refs or []:
        url = urlparse(raw)
        query = parse_qs(url.query)
        if url.hostname == "hkuri.cneas.tohoku.ac.jp" and query.get("dicId") == ["7"]:
            kw = (query.get("keyword") or [""])[0].strip()
            if kw:
                keywords.append(kw)
    return keywords


def _extract_pos_block(defn: str, pos_tag: str) -> str:
    """Extract only the requested POS block (e.g. 〔形〕) if target has multiple POS blocks."""
    if not pos_tag or pos_tag not in defn:
        return defn
    blocks = re.split(r"(?<!〕)(?=〔[^〕]+〕)", defn)
    matched = [b.strip() for b in blocks if b.strip().startswith(pos_tag)]
    if matched:
        return " ".join(matched)
    return defn


def _extract_senses(defn: str, senses_str: str) -> tuple[str, bool]:
    """Extract only requested circled sense numbers (e.g. ① ②) when cleanly present."""
    if not senses_str:
        return defn, False
    wanted = [ch for ch in senses_str if ch in SENSE_CIRCLES]
    if not wanted:
        return defn, False
    # Split off leading POS/domain tags before ①
    m_first = re.search(r"[①②③④⑤⑥⑦⑧⑨⑩]", defn)
    if not m_first:
        return defn, False
    lead = defn[: m_first.start()].strip()
    body = defn[m_first.start() :]
    # Keep only the POS block containing the first sense if multiple POS blocks exist
    next_pos = re.search(r"(?<!〕)〔[^〕]+〕", body)
    if next_pos:
        body = body[: next_pos.start()].strip()
    parts = [p.strip() for p in SENSE_SPLIT_RE.split(body) if p.strip()]
    by_num = {}
    for p in parts:
        if p and p[0] in SENSE_CIRCLES and p[0] not in by_num:
            by_num[p[0]] = p
    picked = [by_num[n] for n in wanted if n in by_num]
    if len(picked) != len(wanted):
        return defn, False
    # Clean trailing punctuation; re-add period if single/last picked lost it
    joined = " ".join(picked)
    if len(picked) == 1:
        # Strip the lone circled number when only 1 sense is extracted (e.g. ②邪的 -> 邪的)
        joined = joined[1:].strip()
    out = (lead + joined) if lead else joined
    if out and out[-1] not in "。！？":
        out += "。"
    return out, True


def _strip_embedded_headword(defn: str, target_mon: str) -> str:
    """When target matched an embedded phrase inside a parent entry's definition, strip the leading phrase."""
    d = defn.strip()
    if target_mon and d.startswith(target_mon):
        rest = d[len(target_mon) :].strip()
        if rest:
            return rest
    return d


def _format_standalone_replacement(
    source_prefix: str,
    arrow: str,
    target_mon: str,
    target_def: str,
    tpos: str,
    senses: str,
    embedded: bool = False,
) -> str:
    """Build clean in-place definition showing target Mongolian word + meaning (no jump needed)."""
    body = _strip_embedded_headword(target_def, target_mon) if embedded else target_def.strip()
    if tpos:
        body = _extract_pos_block(body, tpos)
    elif source_prefix:
        src_pos = POS_TAG_RE.findall(source_prefix)
        if len(src_pos) == 1 and src_pos[0] in body:
            body = _extract_pos_block(body, src_pos[0])
    extracted = False
    if senses:
        body, extracted = _extract_senses(body, senses)

    # Bare optional-n headword alias (⇒ 词头(᠊ᠨ)): keep clean target definition directly
    if arrow == "⇒" and not source_prefix and not senses and not tpos:
        return body

    # Format tag: （同 目标词） or （同 目标词 ① ②） if senses weren't cleanly subsetted
    if not HAS_MONGOL_RE.search(target_mon):
        return body
    tag_inner = f"同 {target_mon}"
    if senses and not extracted:
        tag_inner += f" {senses}"
    tag = f"（{tag_inner}）"

    # Insert （同 目标词） cleanly right after leading POS/domain tags
    m_lead = re.match(r"^((?:〔[^〕]+〕|〈[^〉]+〉)+)\s*(.*)$", body, re.S)
    if m_lead:
        lead_tags, rest = m_lead.group(1), m_lead.group(2).strip()
        return f"{lead_tags}{tag}{rest}"
    if source_prefix:
        clean_prefix = re.sub(r"\s+", "", source_prefix)
        return f"{clean_prefix}{tag}{body}"
    return f"{tag}{body}"


def _format_inline_snippet(
    target_mon: str,
    target_def: str,
    tpos: str,
    senses: str,
    outer_has_senses: bool,
    outer_has_pos: bool,
    embedded: bool = False,
) -> str:
    """Format an in-place replacement snippet for an inline → / ＝ inside a multi-sense definition."""
    body = _strip_embedded_headword(target_def, target_mon) if embedded else target_def.strip()
    if tpos:
        body = _extract_pos_block(body, tpos)
    if senses:
        body, _ = _extract_senses(body, senses)
    # Strip redundant leading POS tag if outer text already introduces POS/sense
    if outer_has_pos or outer_has_senses:
        body = re.sub(r"^(?:〔[^〕]+〕)+\s*", "", body).strip()
    # Avoid numbered-sense collision (① ② inside an outer ①/②) by flattening inner ①②③ to ；
    if outer_has_senses and re.search(r"[①②③④⑤⑥⑦⑧⑨⑩]", body):
        parts = [p[1:].strip().rstrip("。；;") for p in SENSE_SPLIT_RE.split(body) if p.strip() and p[0] in SENSE_CIRCLES]
        if parts:
            # Preserve any prefix before ①
            m0 = re.search(r"[①②③④⑤⑥⑦⑧⑨⑩]", body)
            pre = body[: m0.start()].strip() if m0 else ""
            body = (pre + "；".join(parts)) if pre else "；".join(parts)
    body = body.rstrip("。").strip()
    return f"（同 {target_mon}）{body}"


def _build_indices(rows):
    by_mon = defaultdict(list)
    by_mon_base = defaultdict(list)
    byid = {}
    for row in rows:
        byid[row["id"]] = row
        mon = (row.get("mongolian") or "").strip()
        by_mon[mon].append(row)
        base = _strip_optional_n(mon)
        if base and base != mon:
            by_mon_base[base].append(row)
    return byid, by_mon, by_mon_base


def _resolve_candidate(
    row,
    target_text,
    hom,
    tpos,
    page_hint,
    prefix,
    arrow,
    ref_kws,
    by_mon,
    by_mon_base,
):
    """Return (candidate_row, embedded_bool, error_reason_or_None)."""
    cands = [c for c in by_mon.get(target_text, []) if c["id"] != row["id"]]
    embedded = False

    if not cands and ref_kws:
        for kw in ref_kws:
            cands = [c for c in by_mon.get(kw, []) if c["id"] != row["id"]]
            if cands:
                break
    if not cands:
        cands = [c for c in by_mon_base.get(target_text, []) if c["id"] != row["id"]]
    if not cands and ref_kws:
        for kw in ref_kws:
            cands = [c for c in by_mon_base.get(kw, []) if c["id"] != row["id"]]
            if cands:
                break

    # Embedded phrase fallback: e.g. target="ᠠᠭᠰᠠᠩ ᠠᠭᠰᠠᠩ" inside headword "ᠠᠭᠰᠠᠩ"
    if not cands and " " in target_text and HAS_MONGOL_RE.search(target_text):
        first_word = target_text.split()[0]
        parent_cands = [
            c
            for c in (by_mon.get(first_word, []) + by_mon_base.get(first_word, []))
            if c["id"] != row["id"]
            and (c.get("definition") or "").strip().startswith(target_text)
        ]
        if parent_cands:
            cands = parent_cands
            embedded = True

    if not cands:
        return None, False, "missing_target"

    if len(cands) > 1 and hom:
        narrowed = [
            c for c in cands if re.search(rf"/{hom}\b", c.get("transliteration") or "")
        ]
        if narrowed:
            cands = narrowed

    if len(cands) > 1 and page_hint:
        sec = _page_section(page_hint)
        if sec:
            narrowed = [c for c in cands if sec in (c.get("source_page") or "")]
            if narrowed:
                cands = narrowed
        if len(cands) > 1:
            pnum = _page_num(page_hint)
            if pnum:
                narrowed = [
                    c for c in cands if _page_num(c.get("source_page")) == pnum
                ]
                if narrowed:
                    cands = narrowed

    if len(cands) > 1:
        pos_hints = []
        if tpos:
            pos_hints.append(tpos)
        pos_hints.extend(POS_TAG_RE.findall(prefix))
        for pos in pos_hints:
            narrowed = [c for c in cands if pos in (c.get("definition") or "")]
            if narrowed:
                cands = narrowed
                if len(cands) == 1:
                    break

    if len(cands) > 1 and arrow == "⇒" and row.get("transliteration"):
        src_tr = _norm_tr(row.get("transliteration"))
        narrowed = [
            c
            for c in cands
            if _norm_tr(c.get("transliteration")) == src_tr
            and (not row.get("source_page") or c.get("source_page") == row.get("source_page"))
        ]
        if len(narrowed) == 1:
            cands = narrowed

    if len(cands) > 1:
        unique_defs = {(c.get("definition") or "").strip() for c in cands}
        if len(unique_defs) == 1:
            cands = [cands[0]]

    if len(cands) != 1:
        return None, False, "ambiguous_target"

    return cands[0], embedded, None


def audit(rows):
    byid, by_mon, by_mon_base = _build_indices(rows)

    edges = {}
    edge_meta = {}
    issues = []

    # Pass 1: standalone redirects (entire definition is a redirect)
    for row in rows:
        definition = (row.get("definition") or "").strip()
        if not REDIRECT_START_RE.match(definition):
            continue

        m = STANDALONE_RE.match(definition)
        refs = row.get("references") or []
        ref_kws = _extract_ref_keywords(refs)

        if not m:
            issues.append(
                {
                    "id": row["id"],
                    "transliteration": row.get("transliteration", ""),
                    "reason": "additional_text",
                }
            )
            continue

        target_text = re.sub(r"\s+", " ", m.group("target")).strip()
        hom = m.group("hom")
        tpos = (m.group("tpos") or "").strip()
        senses = re.sub(r"\s+", " ", (m.group("senses") or "")).strip()
        page_hint = (m.group("page") or "").strip()
        prefix = (m.group("prefix") or "").strip()
        arrow = m.group("arrow")

        if HAS_CJK_RE.search(target_text) and not HAS_MONGOL_RE.search(target_text):
            if target_text not in ref_kws:
                issues.append(
                    {
                        "id": row["id"],
                        "transliteration": row.get("transliteration", ""),
                        "reason": "additional_text",
                    }
                )
                continue

        if refs and not ref_kws and arrow in ("⇒", "→") and not HAS_MONGOL_RE.search(target_text):
            issues.append(
                {
                    "id": row["id"],
                    "transliteration": row.get("transliteration", ""),
                    "reason": "unrecognized_source",
                }
            )
            continue

        cand, embedded, err = _resolve_candidate(
            row, target_text, hom, tpos, page_hint, prefix, arrow, ref_kws, by_mon, by_mon_base
        )
        if err:
            issues.append(
                {
                    "id": row["id"],
                    "transliteration": row.get("transliteration", ""),
                    "reason": err,
                }
            )
            continue

        edges[row["id"]] = cand["id"]
        edge_meta[row["id"]] = (prefix, arrow, target_text, tpos, senses, embedded)

    resolved = []
    resolved_by_id = {}

    for source in edges:
        chain = [source]
        target = source
        while target in edges and edges[target] not in chain:
            target = edges[target]
            chain.append(target)
        terminal = byid[target]
        term_def = (terminal.get("definition") or "").strip()
        if (
            target in edges
            or REDIRECT_START_RE.match(term_def)
            or not HAS_CJK_RE.search(term_def)
        ):
            issues.append(
                {
                    "id": source,
                    "transliteration": byid[source].get("transliteration", ""),
                    "reason": "cycle_or_unresolved_chain",
                }
            )
            continue

        prefix, arrow, orig_target_text, tpos, senses, embedded = edge_meta[source]
        # Prefer terminal's clean Mongolian headword unless it was an embedded phrase
        display_mon = orig_target_text if embedded else (terminal.get("mongolian") or orig_target_text)
        formatted = _format_standalone_replacement(
            prefix, arrow, display_mon, terminal["definition"], tpos, senses, embedded=embedded
        )
        item = {
            "id": source,
            "original": byid[source]["definition"],
            "target_id": target,
            "target_definition": terminal["definition"],
            "target_transliteration": terminal["transliteration"],
            "resolved_definition": formatted,
            "chain": chain,
            "chain_definitions": [byid[x]["definition"] for x in chain],
        }
        note_parts = [p for p in (tpos, senses) if p]
        if note_parts:
            item["note"] = " ".join(note_parts)
        resolved.append(item)
        resolved_by_id[source] = item

    # Pass 2: inline partial redirects (e.g. "①拴马 ② ＝ ᠮᠣᠷᠢ ᠰᠣᠢᠬᠤ (本段:828c)" or "〔名〕→ ᠪᠥᠭᠯᠡᠭᠡ ②...")
    # Also resolves any Pass-1 standalone entries whose target definition itself contains an inline redirect!
    def effective_target_def(entry_id):
        if entry_id in resolved_by_id:
            return resolved_by_id[entry_id]["resolved_definition"]
        return byid[entry_id].get("definition") or ""

    for row in rows:
        if row["id"] in resolved_by_id:
            continue
        definition = (row.get("definition") or "").strip()
        if not any(sym in definition for sym in ("→", "⇒", "＝")):
            continue
        # Only expand entries that have actual inline Mongolian redirects (not pure standalone failures)
        matches = list(INLINE_REDIRECT_RE.finditer(definition))
        if not matches:
            continue

        outer_has_senses = bool(re.search(r"[①②③④⑤⑥⑦⑧⑨⑩]", definition))
        outer_has_pos = bool(POS_TAG_RE.search(definition))
        new_parts = []
        last_end = 0
        replaced_any = False
        first_target = None
        dep_ids = [row["id"]]

        for m in matches:
            t_text = re.sub(r"\s+", " ", m.group("target")).strip()
            hom = m.group("hom")
            tpos = (m.group("tpos") or "").strip()
            senses = re.sub(r"\s+", " ", (m.group("senses") or "")).strip()
            page_hint = (m.group("page") or "").strip()
            arrow = m.group("arrow")
            # Context prefix immediately preceding this match (last POS tag before match)
            pre_pos_matches = POS_TAG_RE.findall(definition[: m.start()])
            ctx_prefix = pre_pos_matches[-1] if pre_pos_matches else ""

            cand, embedded, err = _resolve_candidate(
                row, t_text, hom, tpos, page_hint, ctx_prefix, arrow, [], by_mon, by_mon_base
            )
            if err or cand is None:
                continue
            # Follow resolved chain if candidate itself was a pure redirect
            final_id = resolved_by_id[cand["id"]]["target_id"] if cand["id"] in resolved_by_id else cand["id"]
            if final_id == row["id"]:
                continue
            t_def = (byid[final_id].get("definition") or "").strip()
            if REDIRECT_START_RE.match(t_def) or not HAS_CJK_RE.search(t_def):
                continue

            display_mon = t_text if embedded else (byid[final_id].get("mongolian") or t_text)
            snippet = _format_inline_snippet(
                display_mon,
                t_def,
                tpos,
                senses,
                outer_has_senses=outer_has_senses,
                outer_has_pos=outer_has_pos,
                embedded=embedded,
            )
            new_parts.append(definition[last_end : m.start()])
            # Insert a colon if immediately preceded by a bare Mongolian phrase with no punctuation
            before = definition[last_end : m.start()]
            if before and HAS_MONGOL_RE.search(before[-1]):
                new_parts.append(" ")
            new_parts.append(snippet)
            last_end = m.end()
            replaced_any = True
            if first_target is None:
                first_target = byid[final_id]
            if final_id not in dep_ids:
                dep_ids.append(final_id)

        if replaced_any and first_target is not None:
            new_parts.append(definition[last_end:])
            expanded = "".join(new_parts)
            # Clean double periods/spaces around inlined snippets
            expanded = re.sub(r"([①②③④⑤⑥⑦⑧⑨⑩〕〉）)])\s+（同 ", r"\1（同 ", expanded)
            expanded = re.sub(r"。\s*。", "。", expanded)
            expanded = re.sub(r"\s{2,}", " ", expanded).strip()
            if expanded and expanded[-1] not in "。！？":
                expanded += "。"
            item = {
                "id": row["id"],
                "original": row["definition"],
                "target_id": first_target["id"],
                "target_definition": first_target["definition"],
                "target_transliteration": first_target["transliteration"],
                "resolved_definition": expanded,
                "inline": True,
                "chain": dep_ids,
                "chain_definitions": [byid[x]["definition"] for x in dep_ids],
            }
            resolved.append(item)
            resolved_by_id[row["id"]] = item

    # Filter out issues that were actually resolved in Pass 2 (e.g. bOglegesU(n) with ② after →)
    issues = [i for i in issues if i["id"] not in resolved_by_id]
    return resolved, issues


def load_active_rows():
    assets = ROOT / "app/src/main/assets"
    rows = json.loads((assets / "dictionary.json").read_text(encoding="utf-8"))
    ids = {r["id"] for r in rows}
    heads = {(r.get("mongolian"), r.get("transliteration")) for r in rows}
    for r in json.loads((assets / "supplemental-entries.json").read_text(encoding="utf-8")):
        head = (r.get("mongolian"), r.get("transliteration"))
        if r["id"] not in ids and head not in heads:
            rows.append(r)
            ids.add(r["id"])
            heads.add(head)
    byid = {r["id"]: r for r in rows}
    for c in json.loads((assets / "headword-corrections.json").read_text(encoding="utf-8")):
        r = byid.get(c["id"])
        if (
            r
            and r.get("mongolian") == c["original_mongolian"]
            and r.get("transliteration") == c["original_transliteration"]
        ):
            r["mongolian"] = c["mongolian"]
            r["transliteration"] = c["transliteration"]
    return rows


if __name__ == "__main__":
    rows = load_active_rows()
    resolved, issues = audit(rows)
    (ROOT / "app/src/main/assets/reference-resolutions.json").write_text(
        json.dumps(resolved, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    inline_count = sum(1 for r in resolved if r.get("inline"))
    report = {
        "resolved": len(resolved),
        "standalone_resolved": len(resolved) - inline_count,
        "inline_resolved": inline_count,
        "pending": len(issues),
        "reasons": dict(Counter(x["reason"] for x in issues)),
        "issues": issues,
    }
    (ROOT / "data/reference-audit.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print({k: v for k, v in report.items() if k != "issues"})
