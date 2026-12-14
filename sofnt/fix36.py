#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix36.zip (it comes after fix35):  python3 sofnt/fix36.py
Step 2 of the 3D chat background: scene editor, pictures in 2.5D, own camera (also for OBJ), and the scene inside an .ftheme.
New files come in the zip. This script edits files that are yours, only at known places, and stops without writing anything if a place
is not found:
 - SofntFTheme.java: new block "scene3d" (scene.json, model, pictures) in the .ftheme file; older readers skip it
 - SofntThemeEdit.java / SofntThemeLogic.java: the scene is copied / merged together with the other parts of a theme
 - SofntThemeRuntime.java: applying a theme that has a scene takes the scene into the settings
 - strings_en.xml / strings_ru.xml: new texts;  build.yml: runs the new test
Safe to run twice.
"""
import json, sys

B = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/"
FT = B + "theme/SofntFTheme.java"
TE = B + "theme/SofntThemeEdit.java"
TL = B + "theme/SofntThemeLogic.java"
TR = B + "ui/SofntThemeRuntime.java"
WF = ".github/workflows/build.yml"


def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def fail(msg):
    print("STOPPED, nothing was changed:", msg)
    sys.exit(1)


def once(text, path, old, new):
    if text.count(old) != 1:
        fail("%s: place not found exactly once: %r" % (path, old[:70]))
    return text.replace(old, new)


out = {}

s = rd(FT)
if "Scene3dData" not in s:
    s = once(s, FT, "    public static final int IMAGES_BLOCK_VERSION = 1;\n",
             "    public static final int IMAGES_BLOCK_VERSION = 1;\n    public static final int SCENE3D_BLOCK_VERSION = 1;\n")
    s = once(s, FT, '    static final String IMAGE_PREFIX = "files/images/";\n',
             '    static final String IMAGE_PREFIX = "files/images/";\n'
             '    static final String BLOCK_SCENE3D = "blocks/scene3d.json";\n'
             '    static final String SCENE3D_PREFIX = "files/scene3d/";\n'
             '    public static final long MAX_SCENE_MODEL_BYTES = 24L * 1024 * 1024;\n'
             '    public static final int MAX_SCENE_IMAGES = 8;\n')
    s = once(s, FT, '    public static final class Theme {\n        public String name = "Theme";\n',
             '''    /** The 3D chat background of a theme: scene.json, the model (.glb / .obj, optional) and the pictures ("id.ext" -> bytes). */
    public static final class Scene3dData {
        public byte[] spec;
        public byte[] model;
        public String modelExt = "glb";
        public final Map<String, byte[]> images = new LinkedHashMap<>();

        public boolean valid() {
            return spec != null && spec.length > 0;
        }

        public Scene3dData copy() {
            Scene3dData c = new Scene3dData();
            c.spec = spec;
            c.model = model;
            c.modelExt = modelExt;
            c.images.putAll(images); // the bytes are never changed in place
            return c;
        }
    }

    public static final class Theme {
        public String name = "Theme";
''')
    s = once(s, FT, "        public final List<Image> images = new ArrayList<>();\n",
             "        public final List<Image> images = new ArrayList<>();\n        /** The 3D chat background (block \"scene3d\"); null when the theme has none. */\n        public Scene3dData scene3d;\n")
    s = once(s, FT, '            manifest.put("blocks", blocks);\n',
             '            Scene3dData sceneOut = theme.scene3d != null && theme.scene3d.valid() ? theme.scene3d : null;\n'
             '            if (sceneOut != null) {\n                blocks.put("scene3d", SCENE3D_BLOCK_VERSION);\n            }\n'
             '            manifest.put("blocks", blocks);\n')
    s = once(s, FT, '            putText(zip, END, "{\\"end\\":true}");\n            zip.finish();\n',
             '''            if (sceneOut != null) {
                putBytes(zip, BLOCK_SCENE3D, sceneOut.spec);
                if (sceneOut.model != null && sceneOut.model.length <= MAX_SCENE_MODEL_BYTES) {
                    putBytes(zip, SCENE3D_PREFIX + "model." + ("obj".equals(sceneOut.modelExt) ? "obj" : "glb"), sceneOut.model);
                }
                int sceneImages = 0;
                for (Map.Entry<String, byte[]> e : sceneOut.images.entrySet()) {
                    String k = e.getKey();
                    int dot = k.lastIndexOf('.');
                    if (sceneImages < MAX_SCENE_IMAGES && dot > 0 && validId(k.substring(0, dot)) && k.substring(dot + 1).matches("[a-z0-9]{2,5}")
                            && e.getValue() != null && e.getValue().length <= MAX_IMAGE_BYTES) {
                        putBytes(zip, SCENE3D_PREFIX + k, e.getValue());
                        sceneImages++;
                    }
                }
            }
            putText(zip, END, "{\\"end\\":true}");
            zip.finish();
''')
    s = once(s, FT, '                                    || "images".equals(b) && v <= IMAGES_BLOCK_VERSION;\n',
             '                                    || "images".equals(b) && v <= IMAGES_BLOCK_VERSION\n'
             '                                    || "scene3d".equals(b) && v <= SCENE3D_BLOCK_VERSION;\n')
    s = once(s, FT, '                } else if (END.equals(name)) {\n',
             '''                } else if (BLOCK_SCENE3D.equals(name)) {
                    byte[] spec = readLimited(zip, MAX_JSON_BYTES);
                    parseObject(spec, "broken");
                    if (theme.scene3d == null) {
                        theme.scene3d = new Scene3dData();
                    }
                    theme.scene3d.spec = spec;
                } else if (name.startsWith(SCENE3D_PREFIX)) {
                    String file = name.substring(SCENE3D_PREFIX.length());
                    byte[] data = readLimited(zip, MAX_SCENE_MODEL_BYTES);
                    if (theme.scene3d == null) {
                        theme.scene3d = new Scene3dData();
                    }
                    int dot = file.lastIndexOf('.');
                    if (file.equals("model.glb") && data.length >= 4 && data[0] == 'g' && data[1] == 'l' && data[2] == 'T' && data[3] == 'F') {
                        theme.scene3d.model = data;
                        theme.scene3d.modelExt = "glb";
                    } else if (file.equals("model.obj")) {
                        theme.scene3d.model = data;
                        theme.scene3d.modelExt = "obj";
                    } else if (dot > 0 && validId(file.substring(0, dot)) && file.substring(dot + 1).matches("[a-z0-9]{2,5}") && imageExt(data) != null
                            && data.length <= MAX_IMAGE_BYTES && theme.scene3d.images.size() < MAX_SCENE_IMAGES) {
                        theme.scene3d.images.put(file, data);
                    } else {
                        result.blocksSkipped++;
                    }
                } else if (END.equals(name)) {
''')
    s = once(s, FT, '        if (theme.variants.isEmpty()) {\n            throw new FThemeException("empty");\n        }\n',
             '        if (theme.scene3d != null && !theme.scene3d.valid()) {\n            theme.scene3d = null; // pictures or a model without scene.json\n            result.blocksSkipped++;\n        }\n'
             '        if (theme.variants.isEmpty()) {\n            throw new FThemeException("empty");\n        }\n')
    out[FT] = s

s = rd(TE)
if "scene3d" not in s:
    out[TE] = once(s, TE, "        for (SofntFTheme.Image im : t.images) {\n            SofntFTheme.Image n = new SofntFTheme.Image();\n",
                   "        if (t.scene3d != null) {\n            c.scene3d = t.scene3d.copy();\n        }\n        for (SofntFTheme.Image im : t.images) {\n            SofntFTheme.Image n = new SofntFTheme.Image();\n")

s = rd(TL)
if "scene3d" not in s:
    s = once(s, TL, "        out.images.addAll(base.images);\n", "        out.images.addAll(base.images);\n        out.scene3d = base.scene3d;\n")
    s = once(s, TL, "            if (o.reactive != null) {\n                out.reactive = o.reactive;\n            }\n",
             "            if (o.reactive != null) {\n                out.reactive = o.reactive;\n            }\n            if (o.scene3d != null) {\n                out.scene3d = o.scene3d;\n            }\n")
    out[TL] = s

s = rd(TR)
if "SofntSceneStore" not in s:
    out[TR] = once(s, TR, "        final SofntFTheme.Theme copy = SofntThemeEdit.copyTheme(theme);\n",
                   "        final SofntFTheme.Theme copy = SofntThemeEdit.copyTheme(theme);\n        com.sofnt.messenger.scene3d.SofntSceneStore.applyFromTheme(copy.scene3d); // the 3D background of the theme, when it has one\n")

TEXT = json.load(open("sofnt/fix36_strings.json", encoding="utf-8"))
for lang in ("en", "ru"):
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    if "SofntSceneEdit" in x:
        continue
    if not x.endswith("\n"):
        x += "\n"
    for name, text in TEXT[lang].items():
        x += '    <string name="%s">%s</string>\n' % (name, text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'"))
    out[p] = x

s = rd(WF)
if "run_scene_theme.sh" not in s:
    out[WF] = once(s, WF, '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_scene3d.sh\n',
                   '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_scene3d.sh\n'
                   '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_scene_theme.sh\n')

for path, text in out.items():
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print("edited:", path)
print("done" if out else "already applied")
