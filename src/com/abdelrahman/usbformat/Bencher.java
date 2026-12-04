/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

import java.util.Random;

/**
 * Speed test over a raw block device. Read/Write mode writes back the exact
 * bytes it just read to the same LBA, so the drive's contents are preserved.
 */
public final class Bencher {
    public enum Mode { SEQ, RAND, BOTH }

    public interface Progress {
        void stage(String s);
        void percent(int p);
    }

    public static final class CancelledException extends Exception {
        public CancelledException() { super("cancelled"); }
    }

    public static final class Result {
        public double seqReadMBs = -1, seqWriteMBs = -1;
        public double randReadIOPS = -1, randWriteIOPS = -1;
    }

    private volatile boolean cancelled;
    public void cancel() { cancelled = true; }

    public Result run(BlockDevice d, Mode mode, boolean doWrite, Progress pr) throws Exception {
        cancelled = false;
        int bps = d.blockSize();
        long total = d.blockCount();
        Result r = new Result();
        int steps = (mode != Mode.RAND ? 1 : 0) + (mode != Mode.SEQ ? 1 : 0);
        int step = 0;

        if (mode == Mode.SEQ || mode == Mode.BOTH) {
            step++;
            if (pr != null) pr.stage("sequential read");
            long bytesToRead = Math.min(total * (long) bps, 256L * 1024 * 1024);
            byte[] buf = new byte[1024 * 1024];
            int chunkSec = buf.length / bps;
            long t0 = System.nanoTime();
            long lba = 0, left = bytesToRead / bps;
            while (left > 0) {
                if (cancelled) throw new CancelledException();
                int n = (int) Math.min(chunkSec, left);
                d.readBlocks(lba, buf, 0, n);
                lba += n; left -= n;
                if (pr != null) pr.percent(pct(step, steps, bytesToRead / bps - left, bytesToRead / bps));
            }
            double sec = (System.nanoTime() - t0) / 1e9;
            r.seqReadMBs = bytesToRead / 1048576.0 / sec;

            if (doWrite) {
                if (pr != null) pr.stage("sequential write (same data back)");
                long wbytes = Math.min(bytesToRead, 64L * 1024 * 1024);
                double wsec = 0;
                lba = 0; left = wbytes / bps;
                while (left > 0) {
                    if (cancelled) throw new CancelledException();
                    int n = (int) Math.min(chunkSec, left);
                    d.readBlocks(lba, buf, 0, n);           // read original data
                    long w0 = System.nanoTime();
                    d.writeBlocks(lba, buf, 0, n);          // write it back unchanged
                    wsec += (System.nanoTime() - w0) / 1e9;
                    lba += n; left -= n;
                }
                d.flush();
                r.seqWriteMBs = wbytes / 1048576.0 / wsec;
            }
        }

        if (mode == Mode.RAND || mode == Mode.BOTH) {
            step++;
            if (pr != null) pr.stage("random read (4KB)");
            int blk = Math.max(1, 4096 / bps);
            byte[] buf = new byte[blk * bps];
            Random rnd = new Random();
            long maxLba = total - blk;
            long t0 = System.nanoTime();
            long ops = 0;
            while (System.nanoTime() - t0 < 5e9) {
                if (cancelled) throw new CancelledException();
                long at = Math.abs(rnd.nextLong()) % maxLba;
                d.readBlocks(at, buf, 0, blk);
                ops++;
                if (pr != null) pr.percent(pct(step, steps, System.nanoTime() - t0, (long) 5e9));
            }
            r.randReadIOPS = ops / ((System.nanoTime() - t0) / 1e9);

            if (doWrite) {
                if (pr != null) pr.stage("random write (same data back)");
                t0 = System.nanoTime();
                ops = 0;
                double wsec = 0;
                while (wsec < 3e9) {
                    if (cancelled) throw new CancelledException();
                    long at = Math.abs(rnd.nextLong()) % maxLba;
                    d.readBlocks(at, buf, 0, blk);
                    long w0 = System.nanoTime();
                    d.writeBlocks(at, buf, 0, blk);
                    wsec += System.nanoTime() - w0;
                    ops++;
                }
                d.flush();
                r.randWriteIOPS = ops / (wsec / 1e9);
            }
        }
        if (pr != null) pr.percent(100);
        return r;
    }

    private static int pct(int step, int steps, long part, long whole) {
        return (int) (((step - 1) * 100L + (whole > 0 ? part * 100 / whole : 0)) / steps);
    }
}
