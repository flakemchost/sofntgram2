from pathlib import Path
from tempfile import TemporaryDirectory
import sys,re
from xml.etree import ElementTree as ET
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
import look_hooks,profile_decor

def test_integration():
    with TemporaryDirectory() as tmp:
        root=Path(tmp)/'org/telegram'
        ui=root/'ui'
        ui.mkdir(parents=True)
        profile=ui/'ProfileActivity.java'
        drawer=ui/'DrawerProfileCell.java'
        drawer.write_text('public class DrawerProfileCell extends FrameLayout { private final BackupImageView avatarImageView; }')
        profile.write_text('    private SimpleTextView[] onlineTextView;\n    private void sofntRefresh() {\n    }\n        giftsView.sofntOwner = this;')
        def patch(path,old,new,tag):
            text=profile.read_text()
            if new not in text:
                assert text.count(old)==1
                profile.write_text(text.replace(old,new))
        for _ in range(2):
            profile_decor.install(str(root)+'/',patch)
            look_hooks.install(root)
        assert profile.read_text().count('sofntDecor.bind(')==2
        assert profile.read_text().count('sofntDecor.statusAnchor =')==1
        assert drawer.read_text().count('LookStrip.watchDrawer(this, avatarImageView)')==1

def test_drawer_variants():
    with TemporaryDirectory() as tmp:
        root=Path(tmp)/'java/org/telegram'
        (root/'ui').mkdir(parents=True)
        (root/'ui/ProfileActivity.java').write_text('class ProfileActivity {}')
        other=root/'ui/DrawerHeader.java'
        other.write_text('class DrawerHeader extends RecyclerView.ViewHolder {}')
        drawer=Path(tmp)/'kotlin/com/exteragram/DrawerLayout.kt'
        drawer.parent.mkdir(parents=True)
        drawer.write_text('class DrawerHeaderView(ctx: Context): FrameLayout(ctx) { val avatarView = BackupImageView(ctx) }')
        for _ in range(2):
            look_hooks.install(root)
        assert drawer.read_text().count('LookStrip.watchDrawer(this, avatarView)')==1
        assert 'sofntDrawerBind' not in other.read_text()

def test_strings():
    java=next((base.parent/'overlay').rglob('LookActivity.java')).read_text()
    names=set(re.findall(r'R.string.(SofntArt\w+)',java))
    assert len(names)==13
    for lang in ('ru','en'):
        text=(base/('strings_'+lang+'.xml')).read_text().splitlines()
        for name in names:
            line,=[s for s in text if f'name="{name}"' in s]
            assert ET.fromstring(line).text

if __name__=='__main__':
    test_integration()
    test_drawer_variants()
    test_strings()
    print('Look menu translations and repeatable header and drawer hooks OK')
