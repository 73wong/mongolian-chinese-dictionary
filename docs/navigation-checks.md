# Navigation verification

The app uses a single main `MainActivity` host with home/search results, entry detail, Settings, and the Input & Transliteration Guide. Settings opens from the gear button and returns cleanly to the preserved home or search state.

Run navigation regression checks on an isolated emulator with:

```sh
adb shell am instrument -w -e navigationOnly true org.example.mongoldictionary.test/org.example.mongoldictionary.RenderingChecks
```

The `navigationOnly` suite verifies:
- Warm Settings open/Back preserves the existing search tree and `query` text without rebuilding views.
- Opening an entry detail from search results and pressing Back restores both the search query and exact ListView scroll offset.
