#!/bin/sh
# SVG of gift skins: nothing from outside, nothing that makes the renderer work for ever. Needs only a JDK.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/gifts/wasm"
assets="$here/../../overlay/TMessagesProj/src/main/assets/sofnt/bubbles"
examples="$here/../../examples"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -encoding utf-8 -d "$out" "$core/SvgCheck.java" "$here/SvgCheckTest.java"
java -Dassets="$assets" -Dexamples="$examples" -cp "$out" SvgCheckTest
