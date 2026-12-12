#!/usr/bin/env bash
# Prints the sample export files (base64) so the reports can be reviewed from the CI log.
DIR=/sdcard/Android/data/com.smartexpense.pro/files
for f in $(adb shell ls $DIR 2>/dev/null | tr -d '\r' | grep sample_); do
  adb pull "$DIR/$f" "/tmp/$f" >/dev/null 2>&1 || continue
  echo "=== SAMPLE_FILE $f"
  base64 -w 0 "/tmp/$f"; echo
  echo "=== END_SAMPLE_FILE"
done
