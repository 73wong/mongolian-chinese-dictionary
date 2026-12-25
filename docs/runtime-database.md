# Indexed runtime dictionary

The Gradle `buildDictionaryDatabase` task runs `tools/build_dictionary_db.py` before packaging. Restore the [pinned text snapshot](building.md) first. It includes supplements, corrected headwords, pronunciations and Cyrillic spellings. Keep intermediate alias IDs until reference resolution completes. The generated SQLite database and SHA-256 version file are build artifacts, not source files to upload manually.

The builder applies the same supplemental entries, headword/pronunciation corrections, reviewed reference definitions, definition corrections, and confirmed aliases as the legacy Java loader. Original fields and stable entry IDs are retained in each JSON payload. Search normalization uses NFC; transliteration equivalences are limited to u/o, U/O, d/t, and g/k. Non-transliteration fields remain literal. Cyrillic alternatives are searched separately.

On first use, the bundled database is copied to private storage through a temporary file and verified against its packaged SHA-256. Later process starts reopen it. Rows are fetched on demand with a bounded 512-row cache. Exact and prefix lookups have B-tree indexes; contains and suffix operations scan normalized SQLite columns, preserving short queries and literal percent/underscore characters. This is not an FTS tokenizer migration. Candidate results are verified with the original Java SearchRules.

Imported dictionary JSON remains the authoritative editable data. A versioned sidecar index is generated once after an import or when the source timestamp, size, or bundled corrections change. Failed index construction does not overwrite source data. Import commits invalidate the current in-process index. CSV import and export retain their formats, and Favorites retain their existing storage and IDs.

## Validation

Run the instrumentation runner with `-e indexedOnly true` to compare every field in all compiled entries with the legacy loader, compare search results, validate the lazy ID map, and test imported-index invalidation and CSV updates. Run `-e searchUiOnly true` and `-e navigationOnly true` for search and navigation UI regression coverage.

Measure first database installation separately from reopening an installed database. Emulator debug timings are diagnostic comparisons, not release-build or physical-device performance guarantees. The compiled database adds storage; the full APK includes the merged base JSON for validation. The [lite APK](offline-distribution.md) omits that JSON and rebuilds the four search indexes after verifying the packaged database. Import previews retain a reference to the base list and store edits by position, so unchanged indexed rows stay on disk.
