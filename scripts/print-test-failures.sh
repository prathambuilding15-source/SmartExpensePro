#!/usr/bin/env bash
# Prints full failure messages and stack traces from the device test XML results.
for f in app/build/outputs/androidTest-results/connected/debug/*.xml app/build/outputs/androidTest-results/connected/*/*.xml; do
  [ -f "$f" ] || continue
  python3 - "$f" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for tc in root.iter('testcase'):
    for fail in list(tc.findall('failure')) + list(tc.findall('error')):
        print("=== TEST FAILURE:", tc.get('classname'), tc.get('name'))
        print((fail.text or fail.get('message') or '')[:6000])
PY
done
echo "=== end of test failures"
