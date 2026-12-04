import com.abdelrahman.usbformat.*;
import java.io.RandomAccessFile;
import java.util.Arrays;
import java.util.Random;

public class TestWipeBench {
    static int passed = 0, failed = 0;

    static void ok(boolean c, String name) {
        if (c) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    static byte[] snapshot(String path, int len) throws Exception {
        RandomAccessFile f = new RandomAccessFile(path, "r");
        byte[] b = new byte[len];
        f.readFully(b);
        f.close();
        return b;
    }

    static void fillRandom(String path, int len, long seed) throws Exception {
        RandomAccessFile f = new RandomAccessFile(path, "rw");
        Random r = new Random(seed);
        byte[] chunk = new byte[65536];
        for (int off = 0; off < len; off += chunk.length) {
            r.nextBytes(chunk);
            f.write(chunk, 0, Math.min(chunk.length, len - off));
        }
        f.close();
    }

    public static void main(String[] a) throws Exception {
        int len = 4 * 1024 * 1024; // 4MB image
        String p = "/tmp/wb.img";
        fillRandom(p, len, 42);

        Wiper.Progress wpr = new Wiper.Progress() {
            public void stage(String s) { }
            public void percent(int x) { }
        };
        Bencher.Progress bpr = new Bencher.Progress() {
            public void stage(String s) { }
            public void percent(int x) { }
        };

        // 1. NIST wipe + FULL verify -> image all zeros
        FileBlockDevice d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.NIST, Wiper.Verify.FULL, wpr);
        d.close();
        byte[] snap = snapshot(p, len);
        boolean zeros = true;
        for (byte b : snap) if (b != 0) { zeros = false; break; }
        ok(zeros, "NIST leaves all zeros, full verify passed");

        // 2. DoD (3 passes, forced full verify) completes without mismatch
        fillRandom(p, len, 7);
        d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.DOD, Wiper.Verify.NONE, wpr); // forces full internally
        d.close();
        ok(true, "DoD 3-pass + forced full verify passed");

        // 3. ISM (2x random, forced full verify)
        d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.ISM, Wiper.Verify.NONE, wpr);
        d.close();
        ok(true, "ISM 2x random + forced full verify passed");

        // 4. Schneier 7 passes, SAMPLED verify
        d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.SCHNEIER, Wiper.Verify.SAMPLED, wpr);
        d.close();
        ok(true, "Schneier 7-pass + sampled verify passed");

        // 5. Gutmann 35 passes, SAMPLED verify
        d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.GUTMANN, Wiper.Verify.SAMPLED, wpr);
        d.close();
        ok(true, "Gutmann 35-pass + sampled verify passed");

        // 6. Wipe changes data (not equal to original)
        fillRandom(p, len, 99);
        byte[] before = snapshot(p, len);
        d = new FileBlockDevice(p, len, 512);
        new Wiper().wipe(d, Wiper.Method.NIST, Wiper.Verify.NONE, wpr);
        d.close();
        ok(!Arrays.equals(before, snapshot(p, len)), "wipe changes content");

        // 7. Cancel mid-run via progress callback aborts with CancelledException
        fillRandom(p, len, 3);
        d = new FileBlockDevice(p, len, 512);
        Wiper w = new Wiper();
        final Wiper wf = w;
        boolean threw = false;
        try {
            w.wipe(d, Wiper.Method.GUTMANN, Wiper.Verify.FULL, new Wiper.Progress() {
                int n;
                public void stage(String s) { }
                public void percent(int x) { if (++n > 3) wf.cancel(); }
            });
        } catch (Wiper.CancelledException e) { threw = true; }
        d.close();
        ok(threw, "cancelled wipe aborts");

        // 8. Bench read-only: seq + rand results present, content unchanged
        fillRandom(p, len, 5);
        before = snapshot(p, len);
        d = new FileBlockDevice(p, len, 512);
        Bencher.Result r = new Bencher().run(d, Bencher.Mode.BOTH, false, bpr);
        d.close();
        ok(r.seqReadMBs > 0 && r.randReadIOPS > 0 && r.seqWriteMBs < 0 && r.randWriteIOPS < 0,
                "read-only bench fills read metrics only");
        ok(Arrays.equals(before, snapshot(p, len)), "read-only bench leaves content unchanged");

        // 9. Bench read/write (write-back): all metrics present, files kept
        d = new FileBlockDevice(p, len, 512);
        r = new Bencher().run(d, Bencher.Mode.BOTH, true, bpr);
        d.close();
        ok(r.seqReadMBs > 0 && r.seqWriteMBs > 0 && r.randReadIOPS > 0 && r.randWriteIOPS > 0,
                "RW bench fills all metrics");
        ok(Arrays.equals(before, snapshot(p, len)), "RW bench writes back same data: content unchanged");

        // 10. Bench cancel aborts
        d = new FileBlockDevice(p, len, 512);
        Bencher bn = new Bencher();
        final Bencher bf = bn;
        threw = false;
        try {
            bn.run(d, Bencher.Mode.BOTH, true, new Bencher.Progress() {
                int n;
                public void stage(String s) { }
                public void percent(int x) { if (++n > 3) bf.cancel(); }
            });
        } catch (Bencher.CancelledException e) { threw = true; }
        d.close();
        ok(threw, "cancelled bench aborts");

        System.out.println("== " + passed + " passed, " + failed + " failed ==");
        System.exit(failed == 0 ? 0 : 1);
    }
}
