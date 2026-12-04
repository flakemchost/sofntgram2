#!/bin/sh
# Compiles the .ftheme core (FR-20) with org.json and runs the tests. Needs a JDK (javac) and a copy of https://github.com/stleary/JSON-java in $JSON_JAVA.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/theme"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$json"/*.java "$core"/*.java "$here/FThemeTest.java"
java -cp "$out" FThemeTest
