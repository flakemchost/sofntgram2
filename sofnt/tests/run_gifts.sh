#!/bin/sh
# Compiles the gift core with org.json and runs the tests. Needs a JDK (javac) and a copy of https://github.com/stleary/JSON-java in $JSON_JAVA.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/gifts"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$json"/*.java "$core"/*.java "$core"/wasm/*.java "$here/GiftCoreTest.java" "$here/GiftStorageTest.java" "$here/GiftBuilderTest.java" "$here/GiftEditTest.java" "$here/GiftMediaTest.java" "$here/GiftReportsTest.java" "$here/GiftStatusTest.java"
java -cp "$out" GiftCoreTest
java -cp "$out" GiftStorageTest
java -cp "$out" GiftBuilderTest
java -cp "$out" GiftEditTest
java -cp "$out" GiftMediaTest
java -cp "$out" GiftReportsTest
java -cp "$out" GiftStatusTest
