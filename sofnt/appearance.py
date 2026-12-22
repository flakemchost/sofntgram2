"""Generate Android launcher resources and register the FR-29/30 integration."""
from pathlib import Path
import json

# Keep indices stable: components remain enabled across Android package upgrades.
NAMES = ["SoFntGram", "SoFNT", "SFG", "Sora", "Lumen", "Nimbus", "Orbit", "Mica",
         "Vega", "Echo", "Prism", "Relay", "Astra", "Mistral", "Aurora"]
PALETTES = [
    ("Tide", "22CBB7", "1153BF", "A8FCED"),
    ("Dusk", "AB71FF", "4425AD", "E4CDFF"),
    ("Ember", "FF9A39", "DF284C", "FFE1A7"),
    ("Grove", "93CB49", "026B5C", "E9FFAC"),
    ("Ink", "48536C", "111523", "83D5FF"),
]
# Foreground paths fit the 66-unit adaptive icon safe zone.
SHAPES = [
    ("Flight", "M26,52 L78,30 Q81,29 80,33 L71,75 Q70,79 66,76 L48,63 L68,42 L41,59 L27,55 Q24,54 26,52Z", "M41,59 L68,42 L48,63 L45,73Z"),
    ("Chat", "M30,39 Q30,32 38,32 H70 Q78,32 78,40 V59 Q78,68 69,68 H51 L37,78 L39,68 Q30,68 30,60Z", "M39,48 H46 V55 H39Z M51,48 H58 V55 H51Z M63,48 H70 V55 H63Z"),
    ("Peak", "M26,69 L48,32 Q50,29 52,32 L75,72 H29 Q25,72 26,69Z", "M46,72 L64,42 L82,72Z M43,45 L50,33 L58,47 L50,44Z"),
    ("Spark", "M54,24 Q58,50 84,54 Q58,58 54,84 Q50,58 24,54 Q50,50 54,24Z", "M73,29 L76,36 L83,39 L76,42 L73,49 L70,42 L63,39 L70,36Z M33,62 L36,69 L43,72 L36,75 L33,82 L30,75 L23,72 L30,69Z"),
    ("Bolt", "M54,27 H72 L59,48 H77 L40,82 L49,58 H31Z", "M31,58 L59,48 H77 L49,58Z"),
    ("Gem", "M27,46 L40,32 H68 L81,46 L54,78Z", "M27,46 H81 L66,32 L54,46 L42,32Z M42,46 L54,78 L66,46Z"),
    ("Moon", "M57,28 C23,22 16,73 50,80 Q72,83 80,60 C56,73 36,45 57,28Z", "M67,30 L71,40 L81,44 L71,48 L67,58 L63,48 L53,44 L63,40Z"),
    ("Kite", "M54,24 L79,54 L54,84 L29,54Z", "M54,24 V54 H29Z M54,84 V54 H79Z"),
    ("Wave", "M28,46 Q40,32 54,43 T80,39 V51 Q68,64 54,54 T28,58Z", "M28,64 Q40,50 54,61 T80,57 V68 Q68,80 54,72 T28,76Z"),
    ("Leaf", "M32,73 Q21,43 53,36 Q68,34 76,27 Q87,73 47,76 L67,43Z", "M28,79 L67,43 L42,76Z"),
]
XML = 'xmlns:android="http://schemas.android.com/apk/res/android"'
PREFIX = 'com.exteragram.messenger.SofntPack'

def generate(main):
    res = main / 'res'
    def resource(folder, name, data):
        dest = res / folder / (name + '.xml')
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(data + '\n', encoding='utf-8')
    icons, aliases = [], []
    for palette, top, bottom, accent in PALETTES:
        for motif, path, detail in SHAPES:
            i = len(icons)
            key = 'sf_pack_' + str(i)
            icons.append((key, motif + " · " + palette))
            resource('drawable', key + '_bg', f'<shape {XML}><gradient android:angle="315" android:startColor="#{top}" android:endColor="#{bottom}"/></shape>')
            def vector(body):
                return f'<vector {XML} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">{body}</vector>'
            fg = f'<path android:fillColor="#FFFFFF" android:pathData="{path}"/><path android:fillColor="#{accent}" android:pathData="{detail}"/>'
            resource('drawable', key + '_fg', vector(fg))
            resource('drawable', key + '_mono', vector(f'<path android:fillColor="#FFFFFF" android:pathData="{path}"/>'))
            resource('mipmap', key, vector(f'<path android:fillColor="#{bottom}" android:pathData="M22,3 H86 Q105,3 105,22 V86 Q105,105 86,105 H22 Q3,105 3,86 V22 Q3,3 22,3Z"/>{fg}'))
            adaptive = f'<adaptive-icon {XML}><background android:drawable="@drawable/{key}_bg"/><foreground android:drawable="@drawable/{key}_fg"/>'
            resource('mipmap-anydpi-v26', key, adaptive + '</adaptive-icon>')
            resource('mipmap-anydpi-v33', key, adaptive + f'<monochrome android:drawable="@drawable/{key}_mono"/></adaptive-icon>')
            for n, label in enumerate(NAMES):
                aliases.append(f'''        <activity-alias android:name="{PREFIX}{n}_{i}" android:enabled="false"
            android:exported="true" android:targetActivity="org.telegram.ui.LaunchActivity"
            android:label="{label}" android:icon="@mipmap/{key}" android:roundIcon="@mipmap/{key}">
            <intent-filter>
                <action android:name="android.intent.action.MAIN"/>
                <category android:name="android.intent.category.LAUNCHER"/>
                <category android:name="android.intent.category.MULTIWINDOW_LAUNCHER"/>
            </intent-filter>
            <meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/>
        </activity-alias>''')
    manifest = main / 'AndroidManifest-appicons.xml'
    text = manifest.read_text(encoding='utf-8')
    begin, end = '<!-- sofnt pack -->', '<!-- /sofnt pack -->'
    if begin in text:
        text = text[:text.index(begin)] + text[text.index(end) + len(end):]
    if text.count('</application>') != 1:
        raise ValueError('Expected one application in appicons manifest')
    manifest.write_text(text.replace('</application>', begin + '\n' + '\n'.join(aliases) + '\n    ' + end + '</application>'), encoding='utf-8')
    target = main / 'java/com/sofnt/messenger/appearance/IconCatalog.java'
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open('w', encoding='utf-8') as out:
        out.write('''package com.sofnt.messenger.appearance;
import org.telegram.messenger.R;
public final class IconCatalog {
    private IconCatalog() {}
''')
        for name, items in [('NAMES', NAMES), ('TITLES', [title for _, title in icons])]:
            out.write('    public static final String[] ' + name + ' = {' + ', '.join(map(json.dumps, items)) + '};\n')
        for field, kind, suffix in [('ICONS','mipmap',''), ('BG','drawable','_bg'), ('FG','drawable','_fg'), ('MONO','drawable','_mono')]:
            out.write('    public static final int[] ' + field + ' = {' + ', '.join('R.' + kind + '.' + key + suffix for key,_ in icons) + '};\n')
        out.write('    public static final String PREFIX = "' + PREFIX + '";\n}\n')

def install(root, patch):
    generate(Path("TMessagesProj/src/main"))
    launch = root + 'ui/LaunchActivity.java'
    patch(launch, 'AndroidUtilities.setLightStatusBar(this, enable);',
          'AndroidUtilities.setLightStatusBar(this, com.sofnt.messenger.appearance.SofntBar.darkIcons(this, enable));', 'M')
    line = '        com.sofnt.messenger.ping.SofntPing.onResume(this);'
    patch(launch, line, line + '\n        com.sofnt.messenger.appearance.SofntBar.refresh(this);', 'M')
    controller = 'TMessagesProj/src/main/java/com/exteragram/messenger/appicons/AppIconController.java'
    helper = 'com.sofnt.messenger.appearance.LauncherPack'
    patch(controller, 'Arrays.asList(GeneratedAppIcons.create())', helper + '.expand(GeneratedAppIcons.create())', 'M')
    patch(controller, 'if (icon.isAvailable()) {', 'if (icon.isAvailable() && ' + helper + '.visible(icon)) {', 'M')
    patch(controller, '            for (AppIcon icon : getAllIcons()) {\n                if (isEnabled(icon)) {',
          '            for (AppIcon icon : ' + helper + '.active(ApplicationLoader.applicationContext, getAllIcons())) {\n                if (isEnabled(icon)) {', 'M')
    patch(controller, '                selectedIcon = getDefaultIcon();',
          '                selectedIcon = ' + helper + '.remembered(getDefaultIcon());', 'M')
    patch(controller, '            for (AppIcon icon : all) {\n                if (isEnabled(icon)) {',
          '            for (AppIcon icon : ' + helper + '.active(ApplicationLoader.applicationContext, all)) {\n                if (isEnabled(icon)) {', 'M')
    choice = '    public static void setIcon(AppIcon icon) {'
    patch(controller, choice, choice + '\n        ' + helper + '.onChoice(icon);', 'M')
    old = '''        PackageManager packageManager = context.getPackageManager();
        packageManager.setComponentEnabledSetting(icon.getComponentName(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (AppIcon other : all) {
            if (other == icon) {
                continue;
            }
            packageManager.setComponentEnabledSetting(other.getComponentName(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }'''
    patch(controller, old, '        if (!' + helper + '.select(context, icon, all)) {\n            AndroidUtilities.runOnUIThread(() -> selectedIcon = null);\n        }', 'M')
