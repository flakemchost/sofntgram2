"""Exercise the manifest step without patching a whole exteraGram checkout."""
import ast
import xml.etree.ElementTree as ET
from pathlib import Path

source = Path("sofnt/prepare.py").read_text(encoding="utf-8")
ast.parse(source)
step = source[source.index('MFG = "TMessagesProj/src/main/AndroidManifest.xml"'):source.index('print("prepare: done")')]
android = "{http://schemas.android.com/apk/res/android}"
for existing in ("", '<service android:name="com.sofnt.messenger.gifts.wasm.app.SofntWasmService" '
                     'android:process=":sofntwasm" android:exported="false" android:isolatedProcess="true"/>'):
    files = {"TMessagesProj/src/main/AndroidManifest.xml":
             '<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application>'
             + existing + '</application></manifest>'}
    scope = dict(read=files.__getitem__, write=files.__setitem__)
    exec(step, scope)
    first = files.copy()
    exec(step, scope)
    assert first == files
    services = ET.fromstring(files[scope["MFG"]]).findall("application/service")
    assert len(services) == 2
    for kind in ("Svg", "Wasm"):
        name = "com.sofnt.messenger.gifts.wasm.app.Sofnt" + kind + "Service"
        service, = [s for s in services if s.get(android + "name") == name]
        assert service.get(android + "isolatedProcess") == "true"
        assert service.get(android + "exported") == "false"
        assert service.get(android + "process") == ":sofnt" + kind.lower()
print("SVG manifest OK (clean, WASM-only and repeated preparation)")
