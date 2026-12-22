#!/bin/sh
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
python3 -B "$here/test_appearance.py"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/appearance"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -d "$out" "$json"/*.java "$core/BarStyle.java" "$here/BarStyleTest.java"
java -cp "$out" BarStyleTest
