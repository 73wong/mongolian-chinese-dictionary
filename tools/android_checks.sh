#!/bin/sh
# Use an isolated emulator. Instrumentation writes test data inside the app.
set -eu
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to an isolated emulator}"
runner=org.example.mongoldictionary.test/org.example.mongoldictionary.RenderingChecks
if [ "$#" = 0 ]; then
    set -- default searchOnly guideOnly studyOnly searchUiOnly navigationOnly offlineOnly performanceOnly indexedOnly storageOnly
fi
status=0
for suite do
    echo "=== $suite ==="
    if [ "$suite" = default ]; then
        output=$(adb shell am instrument -w -r "$runner")
    else
        output=$(adb shell am instrument -w -r -e "$suite" true "$runner")
    fi
    echo "$output"
    echo "$output" | grep -q '^INSTRUMENTATION_CODE: -1' || status=1
done
exit "$status"
