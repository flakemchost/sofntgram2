#!/bin/sh
# Programmable skins. Needs a JDK, $JSON_JAVA; with cargo also the real sandbox through JNI.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
core="$here/../../overlay/TMessagesProj/src/main/java/com/sofnt/messenger/gifts"
json="${JSON_JAVA:-$HOME/json-java}/src/main/java/org/json"
out="$(mktemp -d)"
lib=""
if command -v cargo >/dev/null 2>&1; then
  cargo build --manifest-path "$here/../giftwasm-jni/Cargo.toml" --target-dir "$out/cargo"
  lib="$out/cargo/debug"
fi
javac -encoding utf-8 -d "$out/classes" "$json"/*.java "$core"/*.java "$core"/wasm/*.java "$here/SkinTest.java" "$here/AospTokenizerModel.java"
java -Djava.library.path="$lib" -cp "$out/classes" SkinTest "$here/../../examples/absolute_solver"
# the same archive code with a small heap: running out of memory must be an error of the import
java -Xmx32m -cp "$out/classes" SkinTest "$here/../../examples/absolute_solver" oom
