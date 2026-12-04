#!/bin/sh
# Compiles the Android-free music core (FR-48) and the fix30 additions of the .ftheme core, and runs their tests.
# Needs a JDK and a copy of https://github.com/stleary/JSON-java in $JSON_JAVA.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
base="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -encoding UTF-8 -d "$out" "$json"/*.java "$base"/theme/*.java "$base"/music/*.java "$here/MusicTest.java" "$here/FThemeMusicTest.java"
java -cp "$out" MusicTest
java -cp "$out" FThemeMusicTest
