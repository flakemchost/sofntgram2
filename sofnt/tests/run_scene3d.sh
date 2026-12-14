#!/bin/sh
# 3D background core (GLB / OBJ readers, camera, orbit). Needs a JDK and a copy of https://github.com/stleary/JSON-java in $JSON_JAVA.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/scene3d"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
# only the pure-Java files: the ones that need Android are named Sofnt* / Scene3dRenderer and are left out
$JAVAC -d "$out" "$json"/*.java "$core/Mat4.java" "$core/Scene3d.java" "$core/OrbitCamera.java" "$core/GlbParser.java" "$core/ObjParser.java" "$core/SceneSpec.java" "$here/Scene3dTest.java" "$here/SceneSpecTest.java"
java -cp "$out" Scene3dTest
java -cp "$out" SceneSpecTest
