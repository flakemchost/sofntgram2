#!/bin/sh
# Run from the project checkout. Pass the API 31 android.jar to include the Android compile check.
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
cd "$here/../.."
m=overlay/TMessagesProj/src/main/java/com/sofnt/messenger
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
if command -v javac >/dev/null 2>&1; then JAVAC="javac"; else JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$JAVAC -d "$out" "$m/gifts/wasm/SvgRender.java" "$here/SvgRenderTest.java"
java -cp "$out" SvgRenderTest
python3 "$here/svg_manifest_test.py"
if [ "$#" -eq 0 ]; then exit 0; fi

# Only Telegram dependencies are stubbed. Use the SDK's android.* and org.json classes.
stub() {
    echo "package org.telegram.messenger; public class $1 { $2 }" > "$out/$1.java"
}
stub ApplicationLoader 'public static android.content.Context applicationContext;'
stub LocaleController 'public static String getString(int id) { return ""; }'
stub AndroidUtilities 'public static void runOnUIThread(Runnable r) {}'
# Use the actual resource names from both snippets so missing translations fail before Gradle.
python3 - "$out/R.java" <<'PYTHON'
import sys
from pathlib import Path
from xml.etree import ElementTree as ET

def strings(lang):
    snippet = Path("sofnt/strings_" + lang + ".xml").read_text(encoding="utf-8")
    root = ET.fromstring("<resources>" + snippet + "</resources>")
    return {s.attrib["name"] for s in root.findall("string")}

names = sorted(strings("en") & strings("ru"))
Path(sys.argv[1]).write_text("package org.telegram.messenger; public class R { public static class string {"
                            + "".join("public static int " + name + ";" for name in names) + "}}")
PYTHON
$JAVAC -source 8 -target 8 -encoding UTF-8 -classpath "$1" -d "$out" "$out"/*.java \
    "$m"/gifts/*.java "$m"/gifts/wasm/*.java "$m"/gifts/wasm/app/SofntSvg*.java \
    "$m"/gifts/wasm/app/SofntWasm*.java "$m"/gifts/app/SofntGifts.java \
    "$m"/bubbles/SofntResvg.java "$m"/ui/SofntSceneView.java "$m"/ui/SofntSkinSettings.java "$m"/ui/SofntGiftErrors.java
echo "SVG Android compile OK ($1)"
