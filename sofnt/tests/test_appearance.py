from pathlib import Path
from tempfile import TemporaryDirectory
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import appearance

android = '{http://schemas.android.com/apk/res/android}'
with TemporaryDirectory() as work:
    root = Path(work)
    manifest = root / 'AndroidManifest-appicons.xml'
    manifest.write_text(f'<manifest {appearance.XML}><application><activity android:name="keep"/></application></manifest>')
    appearance.generate(root)
    snapshot = {p: p.read_bytes() for p in root.rglob('*') if p.is_file()}
    appearance.generate(root)
    assert snapshot == {p: p.read_bytes() for p in root.rglob('*') if p.is_file()}
    app = ET.parse(manifest).find('application')
    assert app.find('activity').get(android + 'name') == 'keep'
    aliases = {a.get(android + 'name'): a for a in app.findall('activity-alias')}
    labels = appearance.NAMES
    count = len(appearance.SHAPES) * len(appearance.PALETTES)
    assert len(set(labels)) == len(labels) >= 15 and count >= 50
    assert len(aliases) == len(app.findall('activity-alias')) == len(labels) * count
    unique = set()
    for i in range(count):
        key = f'sf_pack_{i}'
        file = root / 'res/mipmap' / (key + '.xml')
        unique.add(file.read_bytes())
        for v in (26, 33):
            adaptive = ET.parse(root / f'res/mipmap-anydpi-v{v}' / (key + '.xml'))
            assert (adaptive.find('monochrome') is not None) == (v == 33)
            for layer in adaptive.getroot():
                ET.parse(root / 'res' / (layer.get(android + 'drawable')[1:] + '.xml'))
        for n, label in enumerate(labels):
            alias = aliases[f'{appearance.PREFIX}{n}_{i}']
            assert alias.get(android + 'label') == label
            assert alias.get(android + 'icon') == '@mipmap/' + key
            assert alias.get(android + 'enabled') == 'false'
            assert alias.get(android + 'targetActivity') == 'org.telegram.ui.LaunchActivity'
    assert len(unique) == count
    print(f'Appearance resources passed ({count} icons, {len(aliases)} aliases)')
