# Toli — Mongolian–Chinese Dictionary (Monggol Hitad Toli)

**A clean, offline-first Android dictionary pairing Traditional Mongolian vertical script with Khalkha Cyrillic and Chinese definitions.**

[中文说明](README.md) · [Releases & Downloads](https://github.com/73wong/mongolian-chinese-dictionary/releases) · [Building from Source](docs/building.md) · [Data Sources](docs/data-sources.md) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

---

## Downloads

Pre-built APKs and the standalone offline voice pack are published on [GitHub Releases](https://github.com/73wong/mongolian-chinese-dictionary/releases) (latest release: **v1.5.0**):

| Package | Description | v1.5.0 Size |
|---|---|---:|
| `toli-lite.apk` | **Lite edition** with full dictionary index and fonts, without bundled audio | 20.2 MB |
| `toli-full.apk` | **Full edition** with offline pronunciations covering 25,916 entries (25,903 voice files) bundled offline | 257.7 MB |
| `toli-voice-v2.zip` | **Standalone voice pack** importable inside the Lite edition | 208.6 MiB (218.7 MB) |

---

## Key Metrics (v1.5.0)

| Metric | v1.5.0 Released |
|---|---:|
| Total dictionary entries (deduplicated) | 52,936 |
| Khalkha Cyrillic mappings | 51,035 |
| Cyrillic coverage | 96.41% |
| IPA pronunciation coverage | 40,632 (76.76%) |
| Entries with voice recordings | 25,916 |
| Lite APK size | 20.2 MB |
| Full APK size | 257.7 MB |

---

## Core Capabilities

- **Traditional Mongolian Vertical Rendering & Selection**: Custom `VerticalTextView` layout with embedded Mongolian fonts supporting vertical script display, handle-based partial selection, and clipboard copy inside definitions and examples.
- **Multi-Script Search**: Filter across All Fields, Traditional Mongolian, Latin Transliteration, Chinese Glosses, and Cyrillic Mongolian, with exact/prefix matching, case sensitivity, transliteration fuzzy search, and optional-`n` stem awareness.
- **Structured Entry Cards**: Displays Traditional script, Kuribayashi transliteration, Khalkha Cyrillic, IPA pronunciation, Chinese definitions, and contextual examples together.
- **Offline Human Voice Playback**: Opus-encoded recordings playable offline in Full builds or imported via `toli-voice-v2.zip` in Lite builds.
- **Favorites, History & Data Portability**: Offline favorites, recent lookup history, and dictionary/backup import-export (see [Import Guide](docs/import-guide.md)).

---

## Milestones & Ongoing Curation

- Expanded Khalkha Cyrillic coverage from an initial **26,679** correspondences to **51,035** (96.41%) and IPA pronunciation coverage to **40,632** (76.76%) in v1.5.0, alongside Route 1 Mongolian Unicode normalization and deduplication of 107 redundant optional-`n` redirect aliases.
- Engineered vertical selection handles and mixed Chinese/Mongolian inline rendering without external Android UI dependencies.
- Normalized Kuribayashi transliterations, optional-`n` nominal forms, historical scan typos, duplicate entries, and Chinese sense ordering.
- Compressed the 25,910-entry audio archive into `toli-voice-v2.zip` to support lightweight distribution alongside a complete offline APK.
- Continues systematic dual-transliteration convergence and print-dictionary verification in a separate private curation workflow.

---

## Lite vs. Full Edition

Both editions use the exact same offline SQLite dictionary (`dictionary.db`), search engine, UI, and favorites storage. Choose **Full** (`257.7 MB`) for instant offline pronunciation on install, or **Lite** (`20.2 MB`) if you prefer a compact APK and optional post-install import of `toli-voice-v2.zip`.

---

## Data Sources & Licensing Scope

Core dictionary records, transliterations, Chahar IPA, and voice recordings derive from Hitoshi Kuribayashi's online *Mongolian–Chinese Dictionary* (<http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12>), originally published in print by Inner Mongolia University Press (1999), cross-referenced against *Монгол хэлний их тайлбар толь*, *Bolor Toli*, and Mongolian Wiktionary.

- **Application Source Code**: Original Android source code and build tooling in this repository are licensed under the [Apache License 2.0](LICENSE) (`Copyright 2026 73wong`).
- **Third-Party Data, Audio & Fonts**: The `Apache-2.0` license applies only to original application code and tooling. Redistribution rights for third-party dictionary corpus and audio files remain unconfirmed; font licenses are preserved in `app/src/main/assets/fonts/`. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [Data Sources](docs/data-sources.md) before redistributing derived bundles.
