# Design, Linguistics & Engineering Conventions

This document captures the established design, linguistic, typographic, and engineering rules for **Monggol Hitad Toli** (`org.example.mongoldictionary`). Any future UI, data, or tooling work should preserve these invariants unless explicitly changed by the owner.

## 1. Visual Identity & UI ("Swiss Monochrome" — International Typographic Minimalism)

- **Aesthetic**: Pure Swiss editorial monochrome (strictly achromatic grayscale, zero chromatic accents). Hierarchy is carried exclusively by typographic weight, scale, negative space, crisp `1dp` hairlines, and inverted `#111111` active states — **no drop shadows**, **no decorative short rules**, **no color tint noise**.
- **Color Palette** (`UiTheme.java`):
  - Canvas background: `#F6F6F6` (`BG`)
  - Card surface: `#FFFFFF` (`SURFACE`), `1dp` border `#E2E2E2` (`BORDER`), hairline `#ECECEC` (`HAIRLINE`), subtle fill `#EDEDED` (`SURFACE_SUBTLE`), inverted active fill `#111111` (`SURFACE_ACTIVE`)
  - Typography: Deep carbon ink `#111111` (`INK`), body `#333333` (`INK_BODY`), secondary `#555555` (`INK_SECONDARY`), muted `#767676` (`INK_MUTED`), faint `#A8A8A8` (`INK_FAINT`)
- **Launcher Icon & Name**: Pure Android Adaptive `VectorDrawable` (`108dp`, `icon_foreground.xml` + Android 13+ `icon_monochrome.xml`) on solid `#111111` (`@color/icon_background`) featuring the authentic `MongolianUniversalWhite.ttf` vector silhouette of `ᠲᠣᠯᠢ` (*toli*) centered in the `66dp` safe circle; concise launcher label `Toli` (English) / `蒙汉词典` (Chinese).
- **Responsive Layout**: Centered max column width `680dp` on wide/tablet screens (`UiTheme.wrapResponsive`).
- **Home Masthead**: `"Monggol Hitad Toli"` — **never** put a hyphen or en-dash between `Monggol` and `Hitad` (avoids confusion with NNBSP `-` in transliteration).
- **Product Focus**: Prioritize core dictionary lookup, typography, and data quality. Bottom Study tab and `"＋ 加入学习"` / `"学习设置"` entry points are intentionally hidden (Study code remains intact in the repo for potential future reuse); Home shows `☆ 收藏生词` and `最近查词` (30 MRU entries).
- **Unified Audio Controls**: Both search/recent list cards and the entry detail page use crisp monochrome speaker icons (`ic_audio.xml` / `ic_audio_stop.xml`), switching cleanly to inverted `#111111` fill with white stop icon while playing.
- **Detail Page**:
  - Uncluttered header with unified `ic_back` + `返回` on left and 3 uniform `40dp` icon actions (`ic_star_outline`/`ic_star_filled`, `ic_copy`, `ic_flag`) on right.
  - Hero Card: Traditional Mongolian sits directly on the pure white card surface, separated from right-hand metadata by a `1dp` vertical hairline (`UiTheme.HAIRLINE`). Optical scale: Transliteration `26sp` LiberationSerif (`#111111`), Cyrillic `19sp` medium sans (`#333333`), IPA `18sp` `Typeface.SERIF` (`NotoSerif`, `#767676`), with consistent `14dp` top spacing before the monochrome audio pill.
  - Multi-word headwords wrap cleanly word-by-word across side-by-side columns; height automatically grows to prevent vertical clipping; 4+ word headwords cap width at `148dp` with left-aligned horizontal scrolling.
  - Definition Card trims vertical height cleanly (`setTrimHeight(120)`) for short entries while preserving `320dp` column wrapping for long multi-sense entries; sense numbers (`①`–`⑩`) render in bold `#111111` and POS/domain tags (`〔…〕`/`〈…〉`) in `#555555`.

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
