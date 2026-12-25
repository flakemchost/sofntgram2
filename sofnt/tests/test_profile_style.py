"""Exercise real geometry, icon discovery, translated controls and both drawer source variants."""
import re
import subprocess
import sys
from pathlib import Path
from tempfile import TemporaryDirectory
import xml.etree.ElementTree as ET

base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
import look_hooks
import profile_header

ui=next((base.parent/'overlay').rglob('LookActivity.java')).parent

def test_controls():
    controls=set()
    for path in ui.glob('*.java'):
        controls.update(re.findall(r'R.string.(SofntStyle\w+)',path.read_text()))
    for lang in ('en','ru'):
        lines=(base/('strings_'+lang+'.xml')).read_text().splitlines()
        rows=[ET.fromstring(line) for line in lines if 'name="SofntStyle' in line]
        local={node.attrib['name']:node.text for node in rows}
        assert len(local)==len(rows) and controls==local.keys()
        for key,n in [('Plate',3),('Bubble',5),('Blend',5),('Height',5),('Crop',3),('Base',4)]:
            assert len(local['SofntStyle'+key+'List'].split('|'))==n
    for name in ('ChatTags','NumberSheet','ContactLog','ProfileDecor','LookActivity','SofntProfileExtras'):
        source=(ui/(name+'.java')).read_text()
        assert 'android.app.AlertDialog' not in source and 'new ProfileSheet.Builder' in source
    assert 'android.R.drawable.ic_menu_share' not in (ui/'LookStrip.java').read_text()

def test_layout():
    src=(ui/'SiteIcon.java').read_text()
    parser=src[src.index('    static boolean publicName'):src.index('    private static byte[] get')]
    geometry=(ui/'ProfileGeometry.java').read_text().split(';',1)[1]
    code='import java.net.*; import java.util.*; import java.util.regex.*; class Styles {\n'+parser+r'''
    public static void main(String[] args) {
        int standard=446;
        int[] sizes={321,446,498,305,480};
        for(int preset=0;preset<5;preset++) {
            int wanted=ProfileGeometry.height(preset,305,60,800,standard,52);
            assert wanted==sizes[preset];
            int expanded=standard+ProfileGeometry.padding(wanted,standard,800);
            int prev=0;
            for(int edge=0;edge<=expanded;edge++) {
                int height=ProfileGeometry.bannerClip(wanted,standard,edge);
                assert height>=prev && height<=edge && height<=wanted;
                prev=height;
            }
            assert prev==wanted;
        }
        assert ProfileGeometry.padding(2000,446,800)==354;
        assert ProfileGeometry.ringOuter(96,6,2,true)==56;
        assert ProfileGeometry.ringOuter(96,6,2,false)==48;
        assert ProfileGeometry.scale(360,400,200,100,true)==4f;
        assert ProfileGeometry.scale(360,400,200,100,false)==1.8f;
        assert !publicName("127.0.0.1") && !publicName("a.local") && publicName("example.org");
        String head="<link rel='shortcut icon' href='/old.ico'><link rel=stylesheet href='/bad.png'>"
               +"<link rel=icon href='//evil.invalid/a.png'><link rel=icon href='http://example.org/plain.png'>"
               +"<link rel=icon href='https://user@example.org/no.svg'><link rel='apple-touch-icon' href='/apple.png'>"
               +"<LINK HREF=\"/icon.svg\" REL=\"icon\"><link href='/asset?v=1' type='image/webp' rel=icon>";
        List<URI> items=candidates("example.org",head);
        assert items.size()==5 : items;
        assert items.get(0).getPath().equals("/apple.png");
        assert items.get(1).getPath().equals("/icon.svg");
        assert items.get(2).getPath().equals("/asset");
        for(URI uri:items) assert uri.getHost().equals("example.org") && uri.getUserInfo()==null && uri.getScheme().equals("https");
        assert candidates("example.org","").get(0).getPath().equals("/favicon.png");
        assert allowed(URI.create("https://github.githubassets.com/icon.png"),"github.com");
        assert !allowed(URI.create("https://attacker.githubassets.com/icon.png"),"github.com");
        byte[] ico=new byte[30];
        ico[2]=1; ico[4]=1; ico[14]=8; ico[18]=22;
        ico[22]=(byte)137; ico[23]=80; ico[24]=78; ico[25]=71;
        assert pngEntry(ico).length==8;
        ico[21]=127;
        assert pngEntry(ico)==ico;
    }
}
'''+geometry
    with TemporaryDirectory() as tmp:
        path=Path(tmp)/'Styles.java'
        path.write_text(code)
        subprocess.run(['java','-ea',str(path)],check=True)

def test_hooks():
    for ext,body in [('java','''class DrawerProfileCell extends FrameLayout {
    private BackupImageView avatarImageView;
    protected void dispatchDraw(final Canvas c) { super.dispatchDraw(c); }
}'''),('kt','''class DrawerHeaderView(ctx: Context): FrameLayout(ctx) {
    override fun dispatchDraw(c: Canvas) { super.dispatchDraw(c) }
}''')]:
        with TemporaryDirectory() as tmp:
            root=Path(tmp)/'org/telegram'
            path=root/'ui/ProfileActivity.java'
            path.parent.mkdir(parents=True)
            path.write_text('''class ProfileActivity {
    private SimpleTextView nameTextView;
    private SimpleTextView onlineTextView;
    private StarRatingView ratingView;
    private RecyclerListView listView;
    void init(){
        giftsView.post(() -> sofntDecor.bind(this, userId, getDialogId(), avatarImage, topView));
        nameTextView.setScrollNonFitText(true);
        nameTextView.setEllipsizeByGradient(true);
        float w=nameTextView.getExactWidth();
    }
}''')
            drawer=path.with_name('DrawerProfileCell.'+ext)
            drawer.write_text(body)
            look_hooks.install(root)
            first=(path.read_text(),drawer.read_text())
            look_hooks.install(root)
            assert first==(path.read_text(),drawer.read_text())
            assert first[1].count('dispatchDraw(')==2
            assert first[1].index('drawBackdrop(c)')<first[1].index('super.dispatchDraw(c)')
            for field in ('nameAnchor','statusAnchor','ratingAnchor','listAnchor','nameWidth'):
                assert first[0].count('sofntDecor.'+field+' =')==1
            output=profile_header.header(first[0]+'\n// sofntDecor.drawBanner(')
            assert 'setScrollNonFitText(false)' in output and 'setEllipsizeByGradient(false)' in output

if __name__=='__main__':
    test_controls()
    test_layout()
    test_hooks()
    print('Profile controls, geometry, icon selection and drawer bindings passed')
