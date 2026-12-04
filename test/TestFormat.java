import com.abdelrahman.usbformat.Formatter;

public class TestFormat {
    static Formatter.Progress PR = new Formatter.Progress() {
        public void stage(String s) { }
        public void percent(int p) { }
    };

    static boolean run(String img, long bytes, Formatter.Fs fs, Formatter.Pt pt, int cluster, boolean expectOk) throws Exception {
        Formatter.Options o = new Formatter.Options();
        o.fs = fs; o.pt = pt; o.clusterBytes = cluster; o.label = "TESTUSB";
        try {
            FileBlockDevice d = new FileBlockDevice(img, bytes, 512);
            Formatter.format(d, o, PR);
            Formatter.Plan p = Formatter.plan(512, d.blockCount(), o);
            d.close();
            System.out.println("FORMAT  " + img + "  fs=" + fs + " pt=" + pt + " clus=" + p.clusterBytes
                    + " clusters=" + p.clusters + " fatSec=" + p.fatSectors + " partStart=" + p.partStart
                    + " partSectors=" + p.partSectors + (fs == Formatter.Fs.EXFAT ? (" root=" + p.rootCluster + " upcaseBytes=" + p.upcaseTable.length) : ""));
            return expectOk;
        } catch (IllegalArgumentException e) {
            System.out.println("REJECT  " + img + "  fs=" + fs + " pt=" + pt + " -> " + e.getMessage());
            return !expectOk;
        }
    }

    public static void main(String[] a) throws Exception {
        boolean ok = true;
        long MB = 1024 * 1024, GB = 1024 * MB;
        ok &= run("/tmp/t1-fat16-64m.img", 64 * MB, Formatter.Fs.FAT16, Formatter.Pt.MBR, 0, true);
        ok &= run("/tmp/t2-fat32-8g.img", 8 * GB, Formatter.Fs.FAT32, Formatter.Pt.MBR, 0, true);
        ok &= run("/tmp/t3-fat32-512m-gpt.img", 512 * MB, Formatter.Fs.FAT32, Formatter.Pt.GPT, 0, true);
        ok &= run("/tmp/t4-exfat-32g-gpt.img", 32 * GB, Formatter.Fs.EXFAT, Formatter.Pt.GPT, 0, true);
        ok &= run("/tmp/t5-exfat-2g-mbr.img", 2 * GB, Formatter.Fs.EXFAT, Formatter.Pt.MBR, 0, true);
        ok &= run("/tmp/t6-fat16-2g.img", 2 * GB, Formatter.Fs.FAT16, Formatter.Pt.MBR, 0, true);
        ok &= run("/tmp/t7-fat32-64m.img", 64 * MB, Formatter.Fs.FAT32, Formatter.Pt.MBR, 512, true);
        ok &= run("/tmp/t8-fat16-toobig.img", 8 * GB, Formatter.Fs.FAT16, Formatter.Pt.MBR, 0, false);
        ok &= run("/tmp/t9-fat32-toosmall.img", 32 * MB, Formatter.Fs.FAT32, Formatter.Pt.MBR, 0, false);
        ok &= run("/tmp/t10-mbr-toobig.img", 3L * 1024 * GB, Formatter.Fs.EXFAT, Formatter.Pt.MBR, 0, false);
        System.out.println(ok ? "ALL-FORMATS-OK" : "SOME-UNEXPECTED");
    }
}
