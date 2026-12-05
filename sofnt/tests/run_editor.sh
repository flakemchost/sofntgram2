#!/bin/sh
# FR-50: compiles the .ftheme core with org.json and runs the editor tests. Needs a JDK and a copy of https://github.com/stleary/JSON-java in $JSON_JAVA.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/theme"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -encoding UTF-8 -d "$out" "$json"/*.java "$core"/*.java "$here/ThemeEditorTest.java"
java -cp "$out" ThemeEditorTest
