from pathlib import Path
import sys
import re
import xml.etree.ElementTree as ET

base = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(base))
import profile_decor

def test_hooks():
    source = '    private void sofntRefresh() {\n        updateRowsIds();\n    }\n        giftsView.sofntOwner = this;'
    def patch(path, old, new, marker):
        nonlocal source
        if new not in source:
            assert source.count(old) == 1
            source = source.replace(old, new)
    profile_decor.install('', patch)
    once = source
    profile_decor.install('', patch)
    assert source == once and source.count('sofntDecor.bind(') == 2
    assert source.count('giftsView.sofntOwner = this;') == 1

def test_strings():
    java = next((base.parent / 'overlay').rglob('ProfileDecor.java')).read_text()
    keys = set(re.findall(r'R.string.(Sofnt\w+)', java))
    assert len(keys) == 6
    for lang in ('ru','en'):
        lines = (base / ('strings_'+lang+'.xml')).read_text().splitlines()
        for key in keys:
            line, = [s for s in lines if f'name="{key}"' in s]
            assert ET.fromstring(line).text

if __name__ == '__main__':
    test_hooks()
    test_strings()
    print('Decoration hooks and strings OK')
