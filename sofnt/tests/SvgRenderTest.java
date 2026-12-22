import com.sofnt.messenger.gifts.wasm.SvgRender;

public final class SvgRenderTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        for (int bad : new int[]{Integer.MIN_VALUE, -1, 0, 513, Integer.MAX_VALUE}) {
            check(SvgRender.size(bad, 1) == 0 && SvgRender.size(1, bad) == 0);
        }
        int full = SvgRender.size(512, 512);
        check(full == 1048576 && SvgRender.CHUNK == 196608);
        check(SvgRender.chunk(full, 5 * SvgRender.CHUNK) == 65536);
        for (int bad : new int[]{-1, 1, full, Integer.MAX_VALUE}) {
            check(SvgRender.chunk(full, bad) == 0);
        }
        check(SvgRender.chunk(full + 1, 0) == 0);
        for (int w = 1; w <= 512; w++) {
            for (int h = 1; h <= 512; h++) {
                int size = SvgRender.size(w, h), pos = 0;
                check(size == w * h * 4);
                while (pos < size) {
                    int n = SvgRender.chunk(size, pos);
                    check(n > 0 && n <= 192 * 1024 && n % 4 == 0);
                    pos += n;
                }
                check(pos == size && SvgRender.chunk(size, pos) == 0);
            }
        }
        SvgRender.Budget b = new SvgRender.Budget();
        check(b.allowance(123) == 4000);
        b.failed();
        check(b.allowance(2623) == 4000);
        check(b.allowance(8122) == 1);
        check(b.allowance(8123) == 0);
        b = new SvgRender.Budget();
        b.failed();
        check(b.allowance(1) == 4000);
        b.failed();
        check(b.allowance(2) == 0);
        check(SvgRender.HEAP_BYTES == 160L * 1024 * 1024 && SvgRender.WATCHDOG_MS == 2500);
        System.out.println("SVG render limits OK (262144 sizes, chunks, deadlines and failures)");
    }
}
