import ast
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
base = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(base))
import profile_extras

def test_install():
    # Reuse the actual before/after snippets for the pinned upstream revision.
    tree = ast.parse((base / 'prepare.py').read_text())
    snippets = []
    for node in tree.body:
        if isinstance(node, ast.Import) and node.names[0].name == 'profile_extras':
            break
        if isinstance(node, ast.Expr) and isinstance(node.value, ast.Call):
            call = node.value
            if ast.unparse(call.func) == 'patch' and ast.unparse(call.args[0]) == 'PA':
                snippets.append(tuple(map(ast.literal_eval, call.args[1:3])))
    source = "\n".join(new for old, new in snippets)
    def patch(path, old, new, marker):
        nonlocal source
        if new not in source:
            assert source.count(old) == 1, old
            source = source.replace(old, new)
    profile_extras.install('', patch)
    once = source
    profile_extras.install('', patch)
    assert source == once and all(new in source for old, new in snippets)
    assert source.count('isSofntExtra(position)') == 4

def test_strings():
    keys = []
    for lang in ('ru', 'en'):
        lines = [x for x in (base / ('strings_'+lang+'.xml')).read_text().splitlines() if 'name="SofntExtra' in x]
        keys.append([ET.fromstring(x).attrib['name'] for x in lines])
    assert keys[0] == keys[1] and len(set(keys[0])) == 7

if __name__ == '__main__':
    test_install()
    test_strings()
    print('Profile hooks and translations OK')
