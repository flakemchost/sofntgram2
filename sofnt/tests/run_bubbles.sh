#!/bin/sh
# FR-22: tests of the bubble style core (colors, CSS functions, SVG preparation). Needs only a JDK.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/bubbles"
assets="$here/../../overlay/TMessagesProj/src/main/assets/sofnt/bubbles"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$core/ColorMath.java" "$core/CssCalc.java" "$core/SvgResolver.java" "$here/BubblesCoreTest.java"
java -Dassets="$assets" -cp "$out" BubblesCoreTest
