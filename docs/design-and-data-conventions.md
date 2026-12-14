# Design, Linguistics & Engineering Conventions

This document captures the established design, linguistic, typographic, and engineering rules for **Monggol Hitad Toli** (`org.example.mongoldictionary`). Any future UI, data, or tooling work should preserve these invariants unless explicitly changed by the owner.

## 1. Visual Identity & UI ("Scholar Amber" — Western Academic Minimalism)

- **Aesthetic**: Western academic reference publishing (Oxford / Swiss editorial minimalism). Generous whitespace, sharp typography, calm hierarchy — **no Chinese scroll/ink-wash clichés**, **no green accents anywhere**.
- **Color Palette** (`UiTheme.java`):
  - Canvas background: `#F7F7F5` (`BG`)
  - Card surface: `#FFFFFF` (`SURFACE`), `1dp` border `#E4E3DD` (`BORDER`), hairline `#EFEEE9` (`HAIRLINE`)
  - Typography: Carbon ink `#141414` (`INK`), secondary `#52565E` (`INK_SECONDARY`), muted `#8A8E96` (`INK_MUTED`)
  - Accent: Burnished amber `#B4690E` (`AMBER`), amber text `#8C4F08` (`AMBER_TEXT`), amber tint `#FDF3E3` (`AMBER_TINT`), amber border `#EBD2A6` (`AMBER_BORDER`)
- **Responsive Layout**: Centered max column width `680dp` on wide/tablet screens (`UiTheme.responsiveColumn`).
- **Home Masthead**: `"Monggol Hitad Toli"` — **never** put a hyphen or en-dash between `Monggol` and `Hitad` (avoids confusion with NNBSP `-` in transliteration).
- **Product Focus**: Prioritize core dictionary lookup, typography, and data quality. Bottom Study tab and `"＋ 加入学习"` / `"学习设置"` entry points are intentionally hidden (Study code remains intact in the repo for potential future reuse); Home shows `☆ 收藏生词` and `最近查词` (30 MRU entries).
- **Unified Audio Controls**: Both search/recent list cards and the entry detail page use the same speaker icon (`ic_audio.xml` / `ic_audio_stop.xml`), directly tappable to play/stop entry pronunciation.
- **Detail Hero Card**:
  - Traditional Mongolian sits directly on the pure white card surface (**no nested gray box**), separated from right-hand metadata by a delicate `1dp` vertical hairline (`UiTheme.HAIRLINE`).
  - Optical sizing: Transliteration `26sp` serif, Cyrillic `22sp` medium sans-serif, IPA `22sp` `Typeface.SERIF` (`NotoSerif`).
  - Multi-word headwords wrap cleanly word-by-word across side-by-side columns; height automatically grows to prevent vertical clipping even when Cyrillic/IPA are absent; 4+ word headwords cap width at `148dp` with left-aligned horizontal scrolling.

## 2. Vertical Typography & IPA Rendering (`VerticalTextView.java`)

- **Punctuation**:
  - `，、。` use native vertical upper-right forms (`︐︑︒`).
  - `：；！？` stay **strictly upright** and visually centered via `Paint.getTextBounds()` (never rotated sideways into horizontal `..` or tilted `;`).
  - Brackets (`()（）〔〕【】〈〉《》「」『』［］｛｝`) use vertical presentation forms with top/bottom blank-space trimming.
- **Column Breaking & Grouping**:
  - In definitions (`highlightSyntax == true`), subsequent numbered senses (`②`–`⑩`) and new POS blocks (`〔…〕`) start a fresh column.
  - Short 2-word Mongolian example phrases (e.g. `ᠠᠮᠢᠨ ᠤ ᠬᠡᠷᠡᠭ`) stay intact within one column in definitions; this grouping is **disabled** in Hero headword boxes (`highlightSyntax == false`).
  - Kinsoku (`避头` / `避尾`) prevents orphan punctuation at column starts and keeps POS/sense markers attached to their first content unit.
  - Optical `mongolSpineShift` compensates for `MongolianUniversalWhite.ttf`'s asymmetric ascent/descent so Mongolian spines align with Chinese column axes.
- **IPA Font Requirement**:
  - All IPA views (Detail Hero `ipaView`, Home/Search list card `TypefaceSpan("serif")`, and `VerticalTextView` inline pronunciation popup) **must** use Android system `Typeface.SERIF` (`NotoSerif-Regular.ttf`), which has native GPOS `MarkBasePos` anchors for all four IPA short vowels (`ə̆`, `ɑ̆`, `ɔ̆`, `ŏ`). Do not render IPA in Roboto sans-serif or bundled `LiberationSerif`, which shift combining breves (`U+0306`) off-center.

## 3. Transliteration & Linguistic Rules

- **Unified Altaic Transliteration** (`TransliterationDisplay.java`, aligned with the A1 flashcard deck):
  - Native Mongolian: `O → ö`, `U → ü`, `G → ɣ`, `q → χ`, `k → x`, `S → š`, `c → č`, `j → ǰ`.
  - Preserve `ng`, `_` (MVS), and `-` (NNBSP).
  - Foreign / loanword letters: `E → ē`, `K → k`, `C → c`, `lh → ł`, `zh → ẑ`, `ch → ĉ`.
  - Display strips FVS markers (`D → d`, `T → t`, `'`, `` ` ``, `*`).
  - Dual-mode search accepts both Altaic and original ASCII key-input transliteration; users can toggle display style in Settings (`转写显示`).
- **Chahar IPA vs. Khalkha Cyrillic**:
  - The dictionary's IPA reflects **Chahar** pronunciation (`tʃ/dʒ`, `æː/œː`, `b`, vowel contraction), whereas Cyrillic spellings follow **Khalkha** (Mongolia standard: `ц/з`, `ай/ой`, `в`, etc.).
  - Never filter or reject Khalkha Cyrillic additions via naive character comparison against Chahar IPA; always anchor matching on normalized Traditional Mongolian script + semantic/syllable-structure verification.
- **Traditional Mongolian Unicode**: Maintain strict Unicode consistency with the dictionary's standard Traditional Mongolian orthography.
- **In-Place Synonym/Redirect Resolution** (`tools/resolve_references.py`, `reference-resolutions.json`):
  - Redirect entries are expanded **in-place** as `（同 目标词）释义` rather than requiring tap-to-jump buttons.

## 4. Architecture & Data Integrity Rules

- **Tech Stack**: Pure Java 17 Android app with **zero external library dependencies**. Keep startup and scrolling fast (Canvas direct drawing in `VerticalTextView`, single-JOIN SQLite pagination in `IndexedDictionary`, zero main-thread asset directory scans).
- **Strictly Additive Data Overlays**:
  - **Never** mutate raw `app/src/main/assets/dictionary.json` or `app/src/main/assets/audio/`.
  - All corrections and additions live in audited JSON overlays under `app/src/main/assets/`:
    - `cyrillic-additions.json` (197 verified Khalkha Cyrillic additions)
    - `headword-corrections.json`
    - `pronunciation-corrections.json`
    - `definition-corrections.json`
    - `reference-resolutions.json`
    - `supplemental-entries.json`
    - `optional-n-aliases.json`
    - `favorite-migrations.json`
- **Single Repository Workflow**:
  - Active repo: `/Users/mac/Documents/mongolian-chinese-dictionary` (`origin`: `73wong/mongolian-chinese-dictionary`).
  - Large offline assets (`dictionary.json`, `dictionary.db`, `audio/`, `local.properties`) stay gitignored locally for full offline APK builds and are distributed via GitHub Releases, never committed to Git.
  - Build command (JDK 21): `JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home ./gradlew :app:assembleDebug --offline`
  - Python tests: `python3 -m unittest discover -s tools -p 'test_*.py'`
