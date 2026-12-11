import com.sofnt.messenger.bubbles.*;
import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;

public class BubblesCoreTest {
  static int fails=0; static final String A=System.getProperty("assets");
  static void check(boolean ok,String m){ if(!ok){fails++;System.out.println("FAIL "+m);} }
  public static void main(String[] a) throws Exception {
    // --- математика
    int c=0x6366f1;
    check(ColorMath.hex(ColorMath.mix(c,.5,0xffffff)).equals("#b1b3f8"),"mix 50% white "+ColorMath.hex(ColorMath.mix(c,.5,0xffffff)));
    double[] ok=ColorMath.toOklch(c); int back=ColorMath.fromOklch(ok[0],ok[1],ok[2]);
    check(ColorMath.hex(back).equals("#6366f1"),"oklch roundtrip "+ColorMath.hex(back));
    double[] hs=ColorMath.toHsl(c); check(ColorMath.hex(ColorMath.fromHsl(hs[0],hs[1],hs[2])).equals("#6366f1"),"hsl roundtrip");
    Map<String,Double> v=new HashMap<>(); v.put("l",.3);
    check(CssCalc.eval("calc(l + 0.2 - 0.4 * round(l - 0.1, 1))",v).format().equals("0.5"),"round темный: "+CssCalc.eval("calc(l + 0.2 - 0.4 * round(l - 0.1, 1))",v).format());
    v.put("l",.8);
    check(CssCalc.eval("calc(l + 0.2 - 0.4 * round(l - 0.1, 1))",v).format().equals("0.6"),"round светлый: "+CssCalc.eval("calc(l + 0.2 - 0.4 * round(l - 0.1, 1))",v).format());
    check(CssCalc.eval("calc(0*1px)",new HashMap<>()).format().equals("0px"),"единицы");
    check(CssCalc.eval("calc((1 + (1 * 1 + 0 * 1)) / 2 * 1 * 0.06)",new HashMap<>()).format().equals("0.06"),"3d opacity");
    check(CssCalc.eval("clamp(0, (0.3 - 0.1) * 10, 1)",new HashMap<>()).format().equals("1"),"clamp");

    // --- все стили, все слои, несколько цветов и направлений
    String[] pal={"#6366f1","#ef4444","#fde047","#f5f5f4","#111827","#000000","#ffffff"};
    String[] styles={"3d","blueprint","clay","drawed","glass","glitch","halftone","neon","origami","pixelate","tape","torn"};
    String[] layers={"shape","texture","outline","decorations"};
    String[] bad={"var(","calc(","oklch(","hsl(from","color-mix(","currentColor","@supports","transform:translateX"};
    int n=0;
    for(String st:styles) for(String ly:layers) for(String col:pal) for(int mir=0;mir<2;mir++) for(int ph=0;ph<2;ph++){
      String svg=Files.readString(Path.of(A+"/"+st+"/"+ly+".svg"));
      int rgb=ColorMath.parse(col);
      Map<String,Double> nv=new HashMap<>(); Map<String,Integer> tv=new HashMap<>();
      nv.put("--em-depth",1.0); nv.put("--em-grain",1.0); nv.put("--em-v",1.0); nv.put("--em-h",mir==1?-1.0:1.0);
      nv.put("--gl-b",ph*1.0); nv.put("--gl-1",ph*1.0); nv.put("--gl-2",ph*-0.7); nv.put("--gl-3",ph*0.5);
      tv.put("--tone-hi",ColorMath.shift(rgb,-.04,.08)); tv.put("--tone-lo",ColorMath.shift(rgb,0,-.08));
      tv.put("--tone-deep",ColorMath.shift(rgb,.02,-.15)); tv.put("--tone-back",ColorMath.shift(rgb,-.16,.17)); tv.put("--tone-backShade",ColorMath.shift(rgb,-.12,.08));
      String out;
      try{ out=SvgResolver.resolve(svg,rgb,nv,tv);}catch(Exception e){fails++;System.out.println("EXC "+st+"/"+ly+" "+col+": "+e);continue;}
      for(String b:bad) check(!out.contains(b),st+"/"+ly+" "+col+" остался «"+b+"»");
      try{ DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new java.io.ByteArrayInputStream(out.getBytes("UTF-8"))); }
      catch(Exception e){ check(false,"XML "+st+"/"+ly+" "+e.getMessage()); }
      n++;
    }
    { String sv=Files.readString(Path.of(A+"/pixelate/outline.svg"));
      String r=SvgResolver.crop(SvgResolver.resolve(sv,0x6366f1,null,null),0,0,48,24,96,48);
      check(r.contains("viewBox=\"0 0 48 24\"")&&r.contains("width=\"96\"")&&r.contains("fill=\"#6366f1\""),"crop сохраняет root-атрибуты: "+r.substring(0,Math.min(r.length(),260))); }
    System.out.println("проверено вариантов: "+n+", провалов: "+fails);
    if(fails>0) System.exit(1);
  }
}
