/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

import java.io.ByteArrayOutputStream;
import java.util.zip.CRC32;

public final class Formatter {

    public enum Fs { FAT16, FAT32, EXFAT }
    public enum Pt { MBR, GPT }

    public interface Progress {
        void stage(String s);
        void percent(int p);
    }

    public static final class Options {
        public Fs fs = Fs.FAT32;
        public Pt pt = Pt.MBR;
        public int clusterBytes = 0;   // 0 = default
        public String label = "USB";
    }

    public static final class Plan {
        public int bps;
        public long totalSectors;
        public long partStart;
        public long partSectors;
        public int spc;
        public int clusterBytes;
        // FAT
        public int reserved;
        public int fats;
        public long fatSectors;
        public long rootDirSectors;
        public long clusters;
        // exFAT
        public long fatOffsetLba;
        public long heapOffsetLba;
        public int bpsShift;
        public int spcShift;
        public long bitmapClusters;
        public long upcaseClusters;
        public long rootCluster;
        public long bitmapBytes;
        public byte[] upcaseTable;
        public long upcaseChecksum;
        public String fsName;
    }

    public static int defaultClusterBytes(Fs fs, long partBytes) {
        long mb = partBytes / (1024 * 1024);
        switch (fs) {
            case FAT16:
                if (mb <= 4) return 512;
                if (mb <= 16) return 1024;
                if (mb <= 128) return 2048;
                if (mb <= 256) return 4096;
                if (mb <= 512) return 8192;
                if (mb <= 1024) return 16384;
                if (mb <= 2048) return 32768;
                return 65536;
            case FAT32:
                if (mb <= 64) return 512;
                if (mb <= 128) return 1024;
                if (mb <= 256) return 2048;
                if (mb <= 8192) return 4096;
                if (mb <= 16384) return 8192;
                if (mb <= 32768) return 16384;
                return 32768;
            default: // EXFAT
                if (mb <= 256) return 4096;
                if (mb <= 32768) return 32768;
                return 131072;
        }
    }

    public static Plan plan(int bps, long totalSectors, Options o) {
        Plan p = new Plan();
        p.bps = bps;
        p.totalSectors = totalSectors;
        long align = 1048576L / bps;
        if (o.pt == Pt.MBR) {
            if (totalSectors - 1 > 0xFFFFFFFFL)
                throw new IllegalArgumentException("MBR supports up to 2 TB only");
            if (totalSectors <= align + 2048)
                throw new IllegalArgumentException("disk too small");
            p.partStart = align;
            p.partSectors = Math.min(totalSectors - align, 0xFFFFFFFFL);
        } else {
            long entriesSec = (128L * 128 + bps - 1) / bps;
            long first = roundUp(2 + entriesSec, align);
            long last = totalSectors - entriesSec - 2;
            if (last < first + 2048)
                throw new IllegalArgumentException("disk too small for GPT");
            p.partStart = first;
            p.partSectors = last - first + 1;
        }
        long partBytes = p.partSectors * (long) bps;
        p.clusterBytes = o.clusterBytes > 0 ? o.clusterBytes : defaultClusterBytes(o.fs, partBytes);
        if (p.clusterBytes % bps != 0 || (p.clusterBytes & (p.clusterBytes - 1)) != 0)
            throw new IllegalArgumentException("invalid cluster size");
        p.spc = p.clusterBytes / bps;

        switch (o.fs) {
            case FAT16: {
                p.fsName = "FAT16";
                if (partBytes > 4L * 1024 * 1024 * 1024)
                    throw new IllegalArgumentException("FAT16 supports up to 4 GB only");
                if (partBytes < 8 * 1024 * 1024)
                    throw new IllegalArgumentException("disk too small for FAT16");
                if (p.clusterBytes > 65536)
                    throw new IllegalArgumentException("FAT16 max cluster is 64 KB");
                p.reserved = 4;
                p.fats = 2;
                p.rootDirSectors = (512L * 32 + bps - 1) / bps;
                long fatSz = 1;
                for (int i = 0; i < 30; i++) {
                    long data = p.partSectors - p.reserved - p.rootDirSectors - p.fats * fatSz;
                    if (data <= 0) throw new IllegalArgumentException("disk too small");
                    long cl = data / p.spc;
                    long nf = ((cl + 2) * 2 + bps - 1) / bps;
                    if (nf == fatSz) { p.clusters = cl; break; }
                    fatSz = nf;
                    if (i == 29) { p.clusters = cl; }
                }
                p.fatSectors = fatSz;
                if (p.clusters < 4085)
                    throw new IllegalArgumentException("too small for FAT16 (choose a bigger cluster size)");
                if (p.clusters >= 65525)
                    throw new IllegalArgumentException("FAT16 max 65525 clusters (choose a bigger cluster size)");
                break;
            }
            case FAT32: {
                p.fsName = "FAT32";
                if (p.clusterBytes > 65536)
                    throw new IllegalArgumentException("FAT32 max cluster is 64 KB");
                p.reserved = 32;
                p.fats = 2;
                long fatSz = 1;
                for (int i = 0; i < 30; i++) {
                    long data = p.partSectors - p.reserved - p.fats * fatSz;
                    if (data <= 0) throw new IllegalArgumentException("disk too small");
                    long cl = data / p.spc;
                    long nf = ((cl + 2) * 4 + bps - 1) / bps;
                    if (nf == fatSz) { p.clusters = cl; break; }
                    fatSz = nf;
                }
                p.fatSectors = fatSz;
                if (p.clusters < 65525)
                    throw new IllegalArgumentException("too small for FAT32 (use FAT16 or a smaller cluster)");
                if (p.clusters >= 268435445L)
                    throw new IllegalArgumentException("FAT32 cluster count too high (choose a bigger cluster size)");
                break;
            }
            default: { // EXFAT
                p.fsName = "EXFAT";
                p.fats = 1;
                p.bpsShift = Integer.numberOfTrailingZeros(bps);
                p.spcShift = Integer.numberOfTrailingZeros(p.spc);
                if (p.bpsShift + p.spcShift > 25)
                    throw new IllegalArgumentException("exFAT max cluster is 32 MB");
                p.upcaseTable = buildUpcaseTable();
                p.upcaseChecksum = checksum(p.upcaseTable, p.upcaseTable.length);
                long fatOff = 24;
                long fatLen = 1;
                for (int i = 0; i < 30; i++) {
                    long heapOff = fatOff + fatLen;
                    if (p.partSectors <= heapOff + 64) throw new IllegalArgumentException("disk too small");
                    long cl = (p.partSectors - heapOff) >> p.spcShift;
                    long nf = ((cl + 2) * 4 + bps - 1) / bps;
                    if (nf == fatLen) { p.clusters = cl; p.heapOffsetLba = p.partStart + heapOff; break; }
                    fatLen = nf;
                }
                p.fatSectors = fatLen;
                p.fatOffsetLba = p.partStart + fatOff;
                long clusBytes = (long) p.spc * bps;
                p.bitmapBytes = (p.clusters + 7) / 8;
                p.bitmapClusters = (p.bitmapBytes + clusBytes - 1) / clusBytes;
                p.upcaseClusters = (p.upcaseTable.length + clusBytes - 1) / clusBytes;
                p.rootCluster = 2 + p.bitmapClusters + p.upcaseClusters;
                if (p.rootCluster + 1 > p.clusters + 2)
                    throw new IllegalArgumentException("disk too small");
                if (p.clusters > 0xFFFFFFFFL - 2)
                    throw new IllegalArgumentException("exFAT cluster count too high (choose a bigger cluster size)");
                break;
            }
        }
        return p;
    }

    private static long roundUp(long v, long a) { return (v + a - 1) / a * a; }

    // ---------------------------------------------------------------- format

    public static void format(BlockDevice d, Options o, Progress pr) throws Exception {
        Plan p = plan(d.blockSize(), d.blockCount(), o);
        byte[] zbuf = new byte[256 * p.bps];
        if (pr != null) pr.stage("partition table");
        if (o.pt == Pt.MBR) writeMbr(d, p, o); else writeGpt(d, p, o);
        switch (o.fs) {
            case FAT16: writeFat(d, p, o, false, zbuf, pr); break;
            case FAT32: writeFat(d, p, o, true, zbuf, pr); break;
            default:      writeExfat(d, p, o, zbuf, pr); break;
        }
        if (pr != null) pr.stage("flush");
        d.flush();
        // read-back verify
        byte[] sec = new byte[p.bps];
        d.readBlocks(p.partStart, sec, 0, 1);
        if ((sec[p.bps - 2] & 0xff) != 0x55 || (sec[p.bps - 1] & 0xff) != 0xAA)
            throw new Exception("verification failed: no boot signature");
    }

    // ---------------------------------------------------------- partitions

    private static int mbrType(Options o, Plan p) {
        switch (o.fs) {
            case FAT16: return p.partSectors * (long) p.bps >= 32L * 1024 * 1024 ? 0x06 : 0x04;
            case FAT32: return 0x0C;
            default:    return 0x07;
        }
    }

    private static void writeMbr(BlockDevice d, Plan p, Options o) throws Exception {
        byte[] m = new byte[p.bps];
        int e = 446;
        m[e + 1] = (byte) 0xFE; m[e + 2] = (byte) 0xFF; m[e + 3] = (byte) 0xFF; // start CHS (LBA mode)
        m[e + 4] = (byte) mbrType(o, p);
        m[e + 5] = (byte) 0xFE; m[e + 6] = (byte) 0xFF; m[e + 7] = (byte) 0xFF; // end CHS
        LE.p32(m, e + 8, p.partStart);
        LE.p32(m, e + 12, Math.min(p.partSectors, 0xFFFFFFFFL));
        m[510] = 0x55; m[511] = (byte) 0xAA;
        d.writeBlocks(0, m, 0, 1);
    }

    private static void guid(byte[] out, int o, long t1, int t2, int t3, long rest) {
        // mixed-endian on-disk GUID
        out[o] = (byte) t1; out[o + 1] = (byte) (t1 >> 8); out[o + 2] = (byte) (t1 >> 16); out[o + 3] = (byte) (t1 >> 24);
        out[o + 4] = (byte) t2; out[o + 5] = (byte) (t2 >> 8);
        out[o + 6] = (byte) t3; out[o + 7] = (byte) (t3 >> 8);
        for (int i = 0; i < 8; i++) out[o + 8 + i] = (byte) (rest >> (56 - 8 * i));
    }

    private static long crc32(byte[] b, int off, int len) {
        CRC32 c = new CRC32();
        c.update(b, off, len);
        return c.getValue();
    }

    private static void writeGpt(BlockDevice d, Plan p, Options o) throws Exception {
        int bps = p.bps;
        long entriesSec = (128L * 128 + bps - 1) / bps;
        long lastLba = p.totalSectors - 1;
        long backupEntriesLba = lastLba - entriesSec;

        // protective MBR
        byte[] m = new byte[bps];
        m[446 + 4] = (byte) 0xEE;
        m[446 + 2] = (byte) 0xFF; m[446 + 3] = (byte) 0xFF; m[446 + 1] = (byte) 0xFF;
        m[446 + 5] = (byte) 0xFF; m[446 + 6] = (byte) 0xFF; m[446 + 7] = (byte) 0xFF;
        LE.p32(m, 446 + 8, 1);
        LE.p32(m, 446 + 12, Math.min(lastLba, 0xFFFFFFFFL));
        m[510] = 0x55; m[511] = (byte) 0xAA;
        d.writeBlocks(0, m, 0, 1);

        // partition entries
        byte[] entries = new byte[(int) entriesSec * bps];
        guid(entries, 0, 0xEBD0A0A2L, 0xB9E5, 0x4433, 0x87C068B6B72699C7L); // Microsoft Basic Data
        byte[] uniq = new byte[16];
        new java.util.Random().nextBytes(uniq);
        System.arraycopy(uniq, 0, entries, 16, 16);
        LE.p64(entries, 32, p.partStart);
        LE.p64(entries, 40, p.partStart + p.partSectors - 1);
        LE.p64(entries, 48, 0);
        String name = o.label == null || o.label.isEmpty() ? "USB" : o.label;
        for (int i = 0; i < name.length() && i < 36; i++) LE.p16(entries, 56 + i * 2, name.charAt(i));
        long entriesCrc = crc32(entries, 0, entries.length);
        d.writeBlocks(2, entries, 0, (int) entriesSec);
        d.writeBlocks(backupEntriesLba, entries, 0, (int) entriesSec);

        byte[] diskGuid = new byte[16];
        new java.util.Random().nextBytes(diskGuid);

        writeGptHeader(d, p, 1, lastLba, 2, entriesCrc, diskGuid);
        writeGptHeader(d, p, lastLba, 1, backupEntriesLba, entriesCrc, diskGuid);
    }

    private static void writeGptHeader(BlockDevice d, Plan p, long lba, long otherLba, long entriesLba,
                                       long entriesCrc, byte[] diskGuid) throws Exception {
        byte[] h = new byte[p.bps];
        byte[] sig = {'E', 'F', 'I', ' ', 'P', 'A', 'R', 'T'};
        System.arraycopy(sig, 0, h, 0, 8);
        LE.p32(h, 8, 0x00010000);
        LE.p32(h, 12, 92);
        LE.p64(h, 24, lba);
        LE.p64(h, 32, otherLba);
        LE.p64(h, 40, p.partStart);
        LE.p64(h, 48, p.partStart + p.partSectors - 1);
        System.arraycopy(diskGuid, 0, h, 56, 16);
        LE.p64(h, 72, entriesLba);
        LE.p32(h, 80, 128);
        LE.p32(h, 84, 128);
        LE.p32(h, 88, entriesCrc);
        long crc = crc32(h, 0, 92);
        LE.p32(h, 16, crc);
        d.writeBlocks(lba, h, 0, 1);
    }

    // ---------------------------------------------------------------- FAT

    private static void writeFat(BlockDevice d, Plan p, Options o, boolean fat32, byte[] zbuf, Progress pr) throws Exception {
        int bps = p.bps;
        long base = p.partStart;

        // boot sector
        byte[] bs = new byte[bps];
        bs[0] = (byte) 0xEB; bs[1] = (byte) (fat32 ? 0x58 : 0x3C); bs[2] = (byte) 0x90;
        byte[] oem = "MSDOS5.0".getBytes("ASCII");
        System.arraycopy(oem, 0, bs, 3, 8);
        LE.p16(bs, 11, bps);
        bs[13] = (byte) p.spc;
        LE.p16(bs, 14, p.reserved);
        bs[16] = (byte) p.fats;
        LE.p16(bs, 17, fat32 ? 0 : 512);
        bs[21] = (byte) 0xF8;
        LE.p16(bs, 24, 63);
        LE.p16(bs, 26, 255);
        LE.p32(bs, 28, p.partStart & 0xFFFFFFFFL);
        if (fat32) {
            LE.p32(bs, 32, p.partSectors & 0xFFFFFFFFL);
            LE.p32(bs, 36, p.fatSectors);
            LE.p32(bs, 44, 2);          // root cluster
            LE.p16(bs, 48, 1);          // FSInfo
            LE.p16(bs, 50, 6);          // backup boot
            bs[64] = (byte) 0x80;
            bs[66] = 0x29;
            LE.p32(bs, 67, System.currentTimeMillis() & 0xFFFFFFFFL);
            putFatLabel(bs, 71, o.label);
            byte[] fst = "FAT32   ".getBytes("ASCII");
            System.arraycopy(fst, 0, bs, 82, 8);
        } else {
            if (p.partSectors < 65536) LE.p16(bs, 19, (int) p.partSectors);
            else LE.p32(bs, 32, p.partSectors);
            LE.p16(bs, 22, (int) p.fatSectors);
            bs[36] = (byte) 0x80;
            bs[38] = 0x29;
            LE.p32(bs, 39, System.currentTimeMillis() & 0xFFFFFFFFL);
            putFatLabel(bs, 43, o.label);
            byte[] fst = "FAT16   ".getBytes("ASCII");
            System.arraycopy(fst, 0, bs, 54, 8);
        }
        bs[bps - 2] = 0x55; bs[bps - 1] = (byte) 0xAA;
        if (pr != null) pr.stage("boot sector");
        d.writeBlocks(base, bs, 0, 1);

        if (fat32) {
            // FSInfo
            byte[] fi = new byte[bps];
            LE.p32(fi, 0, 0x41615252L);
            LE.p32(fi, 484, 0x61417272L);
            LE.p32(fi, 488, p.clusters - 1);
            LE.p32(fi, 492, 3);
            LE.p32(fi, 508, 0xAA550000L);
            d.writeBlocks(base + 1, fi, 0, 1);
            d.writeBlocks(base + 6, bs, 0, 1);   // backup boot
            d.writeBlocks(base + 7, fi, 0, 1);   // backup FSInfo
        }

        // zero FATs + root area
        long zeroTotal = p.fats * p.fatSectors + (fat32 ? p.spc : p.rootDirSectors);
        long done = 0;
        if (pr != null) pr.stage("file allocation tables");
        for (int f = 0; f < p.fats; f++) {
            long fatLba = base + p.reserved + f * p.fatSectors;
            long left = p.fatSectors;
            while (left > 0) {
                int chunk = (int) Math.min(left, zbuf.length / bps);
                d.writeBlocks(fatLba, zbuf, 0, chunk);
                fatLba += chunk; left -= chunk; done += chunk;
                if (pr != null) pr.percent((int) (done * 100 / zeroTotal));
            }
        }
        long rootLba = base + p.reserved + p.fats * p.fatSectors;
        long rootSec = fat32 ? p.spc : p.rootDirSectors;
        long left = rootSec;
        while (left > 0) {
            int chunk = (int) Math.min(left, zbuf.length / bps);
            d.writeBlocks(rootLba, zbuf, 0, chunk);
            rootLba += chunk; left -= chunk; done += chunk;
            if (pr != null) pr.percent((int) (done * 100 / zeroTotal));
        }

        // first FAT entries (both copies)
        byte[] f0 = new byte[bps];
        if (fat32) { LE.p32(f0, 0, 0x0FFFFFF8L); LE.p32(f0, 4, 0xFFFFFFFFL); LE.p32(f0, 8, 0x0FFFFFFFL); }
        else       { f0[0] = (byte) 0xF8; f0[1] = (byte) 0xFF; f0[2] = (byte) 0xFF; f0[3] = (byte) 0xFF; }
        for (int f = 0; f < p.fats; f++)
            d.writeBlocks(base + p.reserved + f * p.fatSectors, f0, 0, 1);
    }

    private static void putFatLabel(byte[] bs, int off, String label) {
        String s = label == null ? "" : label.trim().toUpperCase();
        if (s.isEmpty()) s = "USB";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (sb.length() >= 11) break;
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || " $%'-_@~`!(){}^#&".indexOf(c) >= 0) sb.append(c);
            else sb.append('_');
        }
        while (sb.length() < 11) sb.append(' ');
        for (int i = 0; i < 11; i++) bs[off + i] = (byte) sb.charAt(i);
    }

    // --------------------------------------------------------------- exFAT

    private static void writeExfat(BlockDevice d, Plan p, Options o, byte[] zbuf, Progress pr) throws Exception {
        int bps = p.bps;
        long base = p.partStart;

        // main + backup boot regions (12 sectors each)
        byte[] region = new byte[12 * bps];
        byte[] bs = new byte[bps];
        bs[0] = (byte) 0xEB; bs[1] = 0x76; bs[2] = (byte) 0x90;
        byte[] oem = "EXFAT   ".getBytes("ASCII");
        System.arraycopy(oem, 0, bs, 3, 8);
        LE.p64(bs, 64, base);                    // partition offset
        LE.p64(bs, 72, p.partSectors);           // volume length
        LE.p32(bs, 80, 24);                      // FAT offset
        LE.p32(bs, 84, p.fatSectors);            // FAT length
        LE.p32(bs, 88, p.heapOffsetLba - base);  // cluster heap offset
        LE.p32(bs, 92, p.clusters);              // cluster count
        LE.p32(bs, 96, p.rootCluster);           // root dir cluster
        LE.p32(bs, 100, System.currentTimeMillis() & 0xFFFFFFFFL);
        LE.p16(bs, 104, 0x0100);                 // revision
        bs[108] = (byte) p.bpsShift;
        bs[109] = (byte) p.spcShift;
        bs[110] = 1;                             // number of FATs
        bs[111] = (byte) 0x80;
        bs[bps - 2] = 0x55; bs[bps - 1] = (byte) 0xAA;
        System.arraycopy(bs, 0, region, 0, bps);
        for (int s = 1; s <= 8; s++) LE.p32(region, (s + 1) * bps - 4, 0xAA550000L);
        // sector 9 (OEM params) and 10 (reserved) stay zero
        // checksum sector 11 over sectors 0..10 excluding offsets 106,107,112
        long sum = 0;
        for (int i = 0; i < 11 * bps; i++) {
            if (i == 106 || i == 107 || i == 112) continue;
            sum = ((sum & 1) == 1 ? 0x80000000L : 0) + (sum >>> 1) + (region[i] & 0xff);
            sum &= 0xFFFFFFFFL;
        }
        for (int i = 0; i < bps; i += 4) LE.p32(region, 11 * bps + i, sum);
        if (pr != null) pr.stage("boot region");
        d.writeBlocks(base, region, 0, 12);
        d.writeBlocks(base + 12, region, 0, 12); // backup

        // FAT: first sector carries media + allocated chain entries; rest zero
        if (pr != null) pr.stage("file allocation table");
        byte[] f0 = new byte[bps];
        LE.p32(f0, 0, 0xFFFFFFF8L);
        LE.p32(f0, 4, 0xFFFFFFFFL);
        long c = 2;
        long end = 2 + p.bitmapClusters + p.upcaseClusters + 1; // +1 root
        while (c < end) {
            long next = (c == end - 1) ? 0xFFFFFFFFL : c + 1;
            LE.p32(f0, (int) (c * 4), next);
            c++;
        }
        d.writeBlocks(p.fatOffsetLba, f0, 0, 1);
        long left = p.fatSectors - 1;
        long lba = p.fatOffsetLba + 1;
        long zeroTotal = left + p.bitmapClusters * p.spc + p.upcaseClusters * p.spc + p.spc;
        long done = 0;
        while (left > 0) {
            int chunk = (int) Math.min(left, zbuf.length / bps);
            d.writeBlocks(lba, zbuf, 0, chunk);
            lba += chunk; left -= chunk; done += chunk;
            if (pr != null) pr.percent((int) (done * 50 / Math.max(1, zeroTotal)));
        }

        // allocation bitmap (clusters 2 .. 2+bc-1)
        if (pr != null) pr.stage("allocation bitmap");
        byte[] bm = new byte[(int) (p.bitmapClusters * p.spc * bps)];
        long used = p.bitmapClusters + p.upcaseClusters + 1;
        for (long i = 0; i < used; i++) bm[(int) (i >> 3)] |= (byte) (1 << (i & 7));
        d.writeBlocks(clusterLba(p, 2), bm, 0, bm.length / bps);
        done += p.bitmapClusters * p.spc;

        // upcase table
        if (pr != null) pr.stage("upcase table");
        byte[] up = new byte[(int) (p.upcaseClusters * p.spc * bps)];
        System.arraycopy(p.upcaseTable, 0, up, 0, p.upcaseTable.length);
        d.writeBlocks(clusterLba(p, 2 + p.bitmapClusters), up, 0, up.length / bps);
        done += p.upcaseClusters * p.spc;

        // root directory: label, bitmap, upcase entries
        if (pr != null) pr.stage("root directory");
        byte[] root = new byte[p.spc * bps];
        int r = 0;
        String label = o.label == null ? "" : o.label.trim();
        if (!label.isEmpty()) {
            root[r] = (byte) 0x83;
            root[r + 1] = (byte) Math.min(label.length(), 11);
            for (int i = 0; i < Math.min(label.length(), 11); i++) LE.p16(root, r + 2 + i * 2, label.charAt(i));
            r += 32;
        }
        root[r] = (byte) 0x81;
        LE.p32(root, r + 20, 2);              // bitmap first cluster
        LE.p64(root, r + 24, p.bitmapBytes);
        r += 32;
        root[r] = (byte) 0x82;
        LE.p32(root, r + 4, p.upcaseChecksum);
        LE.p32(root, r + 20, 2 + p.bitmapClusters);
        LE.p64(root, r + 24, p.upcaseTable.length);
        d.writeBlocks(clusterLba(p, p.rootCluster), root, 0, p.spc);
        if (pr != null) pr.percent(100);
    }

    private static long clusterLba(Plan p, long cluster) {
        return p.heapOffsetLba + (cluster - 2) * p.spc;
    }

    private static byte[] buildUpcaseTable() {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        int run = 0;
        for (int ch = 0; ch <= 0xFFFF; ch++) {
            char up = Character.toUpperCase((char) ch);
            if (up == ch) {
                run++;
                if (run == 0xFFFF) { emit16(out, 0xFFFF); emit16(out, 0xFFFF); run = 0; }
            } else {
                if (run > 0) { emit16(out, 0xFFFF); emit16(out, run); run = 0; }
                emit16(out, up);
            }
        }
        if (run > 0) { emit16(out, 0xFFFF); emit16(out, run); }
        return out.toByteArray();
    }

    private static void emit16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xff);
        out.write((v >>> 8) & 0xff);
    }

    private static long checksum(byte[] data, int len) {
        long sum = 0;
        for (int i = 0; i < len; i++) {
            sum = ((sum & 1) == 1 ? 0x80000000L : 0) + (sum >>> 1) + (data[i] & 0xff);
            sum &= 0xFFFFFFFFL;
        }
        return sum;
    }

    private Formatter() {}
}
