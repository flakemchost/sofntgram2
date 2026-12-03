#!/bin/sh
# Checks the structure of the settings menu and the black and white matrix. Plain JDK, no Android needed.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
repo="$here/../.."
j="$repo/overlay/TMessagesProj/src/main/java/com/sofnt/messenger"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$j/menu/SofntMenuNode.java" "$j/menu/SofntMenuTree.java" "$j/filter/SofntBwMatrix.java" "$here/MenuTest.java"
java -cp "$out" MenuTest "$repo"
