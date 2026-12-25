"""Host regression checks for the two phone bindings and collapsing native header."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess
import sys

base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
import profile_header

ui=next((base.parent/'overlay').rglob('LookStrip.java')).parent

# Deliberately minimal adapter-shaped fixture. Compile the generated Java, not
# just the replacement strings. Real Android classes are provided by CI.
fixture="""
    class Adapter {
        int phoneRow=1,numberRow=2,other=3;
        int VIEW_TYPE_TEXT_DETAIL=10,VIEW_TYPE_TEXT_DETAIL_MULTILINE=11;
        int type(int position) {
            if (position < 0) return -1;
            else if (position == phoneRow || position == other || position == numberRow) {
                return VIEW_TYPE_TEXT_DETAIL;
            }
            return VIEW_TYPE_TEXT_DETAIL_MULTILINE;
        }
        void bind(int position) {
            User user = new User();
            if (position == phoneRow) {
                String text = "+2000 0", phoneNumber="20000";
                DisplayResolver.Value shownPhone = null;
                detailCell.setTextAndValue(text, fallback(true, 1), false);
            } else if (position == numberRow) {
                String value = "+2000 0";
                DisplayResolver.Value shownNumber = null;
                if (!hide) shownNumber = new DisplayResolver.Value();
                detailCell.setTextAndValue(value, fallback(false, 2), true);
            }
        }
    }
    private int getHeaderOnlyExtraHeight() { return 152; }
    private int getActionsExtraHeight() { return 74; }
    class Top {
        Object sofntPattern;
        boolean hasEmoji,capturing;
        int getMeasuredWidth(){return 360;}
        void onDraw(Canvas canvas) {
            int y1=boundary;
            if (y1>0) {
                if ((sofntPattern != null || hasEmoji) && !capturing) {}
            }
        }
    }
"""
def body(file,start,end):
    src=(ui/file).read_text()
    a=src.index(start)
    return src[a:src.index(end,a)]

def test_variants():
    original="detailCell.setTextAndValue(text, fallback(true, 1), false);"
    styled="""// detailCell.setTextAndValue(text, fake, false); }
                if (position>0) { String tag="}"; }
                detailCell . setTextAndValue (
                  format(text, ",", ')'), fallback(true, call(1, 2)),
                  position == phoneRow && enabled(), flag
                );"""
    for first in [styled,'/*'+('x'*4000)+'*/'+styled]:
        output=profile_header.phone_rows(fixture.replace(original,first))
        assert output.count(profile_header.CALL)==2
        assert 'fallback(true, call(1, 2)), resourcesProvider)' in output
        assert 'position == phoneRow && enabled(), flag' in output
        assert 'fake, false); }' in output
        assert profile_header.phone_rows(output)==output
    for first in ['detailCell.setValue(format(text));', 'if (a) '+original+' else '+original]:
        output=profile_header.phone_rows(fixture.replace(original,first))
        i=output.index('final CharSequence sofntAlsoShownPhone')
        assert output.index(first)<i<output.index('} else if (position == numberRow)')
        assert output.count(profile_header.CALL)==2
        assert profile_header.phone_rows(output)==output


def test_header():
    with TemporaryDirectory() as tmp:
        profile=Path(tmp)/'ui/ProfileActivity.java'
        profile.parent.mkdir()
        # Version 50 failed on a decorated primary value, computed divider or overload.
        profile.write_text(fixture.replace("detailCell.setTextAndValue(text, fallback(true, 1), false);",
            'detailCell.setTextAndValue(text.trim(), fallback(true, (1 + 2)), position == 1, 0);').replace(
            'detailCell.setTextAndValue(value, fallback(false, 2), true);',
            'detailCell.setValue(fallback(false, 2));'))
        profile_header.install(tmp)
        first=profile.read_text()
        profile_header.install(tmp)
        assert profile.read_text()==first
        assert first.count(profile_header.CALL)==2
        split=fixture.replace('int type(int position)', 'int getItemViewType(int position)').replace(
            'position == phoneRow || position == other || position == numberRow',
            'position == phoneRow || position == other')
        assert 'position >= 0' in profile_header.phone_rows(split)
        assert 'ProfileActivity.this.getActionsExtraHeight()' in first
        assert 'sofntDecor.drawBanner(canvas, getMeasuredWidth(), y1,' in first
        code="""import java.util.*;
class ProfileActivity extends BaseFragment {
    int currentAccount, boundary;
    long userId=1;
    long getDialogId(){return 1;}
    String vcardPhone="";
    Theme.ResourcesProvider resourcesProvider;
    static boolean hide,stream;
    static class User {long id=1;}
    static class UserConfig {
        static UserConfig getInstance(int i){return new UserConfig();}
        long getClientUserId(){return 1;}
    }
    static class DisplayResolver {static class Value {String text="20000";boolean isHidden(){return false;}}}
    static class ExteraConfig {static boolean getHidePhoneNumber(){return hide;}}
    static class StreamerMask {static boolean active(){return stream;}}
    static class SofntConfig {static boolean isStreamerMode(){return stream;}}
    static class TextUtils {static boolean isEmpty(String s){return s.isEmpty();}}
    static class Theme {static int key_chat_messageLinkIn; static class ResourcesProvider{}}
    static class ForegroundColorSpanThemable {ForegroundColorSpanThemable(int a,Theme.ResourcesProvider b){}}
    static class View {}
    static class TextPaint {void setUnderlineText(boolean b){}}
    static abstract class ClickableSpan {
        public abstract void onClick(View v);
        public abstract void updateDrawState(TextPaint p);
    }
    static class Spanned {static final int SPAN_EXCLUSIVE_EXCLUSIVE=33;}
    static class SpannableStringBuilder implements CharSequence {
        StringBuilder value=new StringBuilder();
        SpannableStringBuilder(){}
        SpannableStringBuilder(String s){value.append(s);}
        public int length(){return value.length();}
        public char charAt(int i){return value.charAt(i);}
        public CharSequence subSequence(int a,int b){return value.subSequence(a,b);}
        public String toString(){return value.toString();}
        void append(String s){value.append(s);}
        SpannableStringBuilder replace(int i,int j,CharSequence s){value.replace(i,j,s.toString());return this;}
        void setSpan(Object obj,int start,int end,int mode){
            if(obj instanceof ClickableSpan) spans.add(value.substring(start,end));
        }
    }
    static final List<String> spans=new ArrayList<>();
    static class R {static class string {static int UsernameAlso=1,SofntStyleCollectible=2;}}
    static String getString(int key){return key==2 ? "Коллекционный номер" : "а также %1$s";}
    static class SofntPhone {
"""+body("../profile/SofntPhone.java","    public static String digits","    /** What is saved")+"""
    }
    static class Entry {long owner;}
    static class NumberBook {
        static NumberBook get(){return new NumberBook();}
        List<String> additional(long id,String shown){return id==2 ? List.of() : List.of("+7 777 123 45 67","+888 0000 00 00");}
        Entry search(String s){return null;}
    }
    static class NumberSheet {
        NumberBook book;
        NumberSheet(BaseFragment f,long id){}
        boolean active(){return false;}
        void value(Entry e){}
"""+body('NumberSheet.java','    public static CharSequence also','    private boolean active')+"""
    }
    static class Cell {
        String caption;
        class ValueView { void setText(CharSequence next){caption=next.toString();} }
        ValueView valueTextView=new ValueView();
        void setValue(CharSequence next){valueTextView.setText(next);}
        void setTextAndValue(String text,CharSequence value,boolean divider,int flags){caption=value.toString();}
        void setTextAndValue(String text,CharSequence value,boolean divider){caption=value.toString();}
    }
    Cell detailCell=new Cell();
    String fallback(boolean b,int t){return "Телефон";}
    static class Canvas {
        int height,saves;
        int save(){return ++saves;}
        boolean clipRect(int x,int y,int w,int h){height=h;return h>0;}
        void restoreToCount(int i){assert i==saves; saves--;}
    }
    static class Layer {
        int height,opacity;
        Layer host=this;
        int getHeight(){return 900;}
        void render(Canvas c,int w,int h){assert c.height==h && w==360; height=h;}
    }
    static class Strip {
        float edge;
        void setBottom(float y){edge=y;}
"""+body("LookStrip.java","    static int space","    static View artwork")+"""
    }
    static class Layout {
        void align(Layer layer){}
        void plate(Canvas c,int w,float edge,boolean b){}
    }
    class Decor {
        Layout layout;
        int requested,natural;
        int bannerPadding(int h,int a){return 0;}
        boolean hidePattern(){return true;}
        Strip strip=new Strip();
        Layer banner=new Layer();
        int lanes;
        int reserve(BaseFragment f,long id,long dialog){return Strip.space(lanes);}
"""+body("ProfileDecor.java","    public void drawBanner","    private static long owner")+"""
    }
    Decor sofntDecor=new Decor();
"""+first.replace(profile_header.UI,'')+"""
    static int dp(float x){return Math.round(x);}
    public static void main(String[] args) {
        ProfileActivity profile=new ProfileActivity();
        Adapter adapter=profile.new Adapter();
        for (int row:new int[]{1,2}) {
            spans.clear();
            adapter.bind(row);
            assert adapter.type(row)==11;
            assert profile.detailCell.caption.equals("а также +7\\u00a0777\\u00a0123\\u00a045\\u00a067, +888\\u00a00000\\u00a000\\u00a000");
            assert spans.equals(List.of("+7\\u00a0777\\u00a0123\\u00a045\\u00a067","+888\\u00a00000\\u00a000\\u00a000"));
            hide=true;
            adapter.bind(row);
            assert profile.detailCell.caption.equals("Телефон");
            hide=false; stream=true;
            adapter.bind(row);
            assert profile.detailCell.caption.equals("Телефон");
            stream=false;
        }
        spans.clear();
        CharSequence caption=NumberSheet.also(profile,1,"+888 0000 99 99","Телефон",null);
        assert caption.toString().equals("Коллекционный номер\\nа также +7\\u00a0777\\u00a0123\\u00a045\\u00a067, +888\\u00a00000\\u00a000\\u00a000");
        assert spans.equals(List.of("+7\\u00a0777\\u00a0123\\u00a045\\u00a067","+888\\u00a00000\\u00a000\\u00a000"));
        assert NumberSheet.also(profile,2,"88800000000",null,null).toString().equals("Коллекционный номер");
        assert NumberSheet.also(profile,2,"+7 888 123 45 67","Телефон",null).equals("Телефон");
        assert NumberSheet.also(profile,0,"+888 0000 99 99",null,null)==null;
        stream=true;
        assert NumberSheet.also(profile,1,"+888 0000 99 99","hidden",null).equals("hidden");
        stream=false;
        assert adapter.type(3)==10;
        profile.vcardPhone="12345";
        adapter.bind(1);
        assert profile.detailCell.caption.equals("Телефон");
        Top top=profile.new Top();
        Canvas canvas=new Canvas();
        for(int i=0;i<=2;i++){
            profile.sofntDecor.lanes=i;
            assert profile.getHeaderOnlyExtraHeight()==152+38*i;
            int lanes=Strip.space(i);
            assert Strip.fit(lanes+10,lanes)==1f;
            assert Strip.fit(lanes+3,lanes)>0 && Strip.fit(lanes+3,lanes)<1;
            assert Strip.fit(lanes-1,lanes)==0f;
            for(int edge:new int[]{370+38*i,241,88,1,910}) {
                profile.boundary=edge;
                top.onDraw(canvas);
                assert canvas.saves==0;
                assert profile.sofntDecor.banner.height==Math.min(edge,900);
                assert profile.sofntDecor.strip.edge==edge-74;
            }
        }
        profile.sofntDecor.banner.height=0;
        stream=true; top.onDraw(canvas);
        assert profile.sofntDecor.banner.height==0;
    }
}
class BaseFragment {int getCurrentAccount(){return 0;}}
"""
        java=Path(tmp)/'ProfileActivity.java'
        java.write_text(code+(ui/'ProfileGeometry.java').read_text().split(';',1)[1])
        subprocess.run(['java','-ea',str(java)],check=True)

if __name__=='__main__':
    test_variants()
    test_header()
    print('Profile header geometry, phone captions, spans and privacy checks passed')
