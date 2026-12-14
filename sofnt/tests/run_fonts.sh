#!/bin/sh
# FR-21 / FR-24: tests of the font slots and the parallax math. Needs only a JDK.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
j="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$j/fonts/SofntFontSlots.java" "$j/parallax/SofntParallax.java" "$here/FontsParallaxTest.java"
java -cp "$out" FontsParallaxTest
