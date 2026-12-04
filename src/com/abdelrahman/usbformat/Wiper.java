/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Secure wipe over a raw block device: multi-pass overwrite + read-back verification. */
public final class Wiper {
    public enum Method { NIST, ISM, DOD, SCHNEIER, GUTMANN }
    public enum Verify { NONE, SAMPLED, FULL }

    public interface Progress {
        void stage(String s);
        void percent(int p);
    }

    public static final class CancelledException extends Exception {
        public CancelledException() { super("cancelled"); }
    }

    private volatile boolean cancelled;
    public void cancel() { cancelled = true; }

    private static final int KIND_ZERO = 0, KIND_FF = 1, KIND_RAND = 2, KIND_PAT = 3;

    private static final class Pass {
        int kind;
        int p0, p1, p2;   // 3-byte pattern for KIND_PAT
        long seed;        // for KIND_RAND
    }

    // Gutmann's 27 fixed patterns (3 bytes each), per his 1996 paper / shred(1)
    private static final int[][] GUTMANN_PATTERNS = {
            {0x55,0x55,0x55},{0xAA,0xAA,0xAA},{0x92,0x49,0x24},{0x49,0x24,0x92},
            {0x24,0x92,0x49},{0x00,0x00,0x00},{0x11,0x11,0x11},{0x22,0x22,0x22},
            {0x33,0x33,0x33},{0x44,0x44,0x44},{0x55,0x55,0x55},{0x66,0x66,0x66},
            {0x77,0x77,0x77},{0x88,0x88,0x88},{0x99,0x99,0x99},{0xAA,0xAA,0xAA},
            {0xBB,0xBB,0xBB},{0xCC,0xCC,0xCC},{0xDD,0xDD,0xDD},{0xEE,0xEE,0xEE},
            {0xFF,0xFF,0xFF},{0x92,0x49,0x24},{0x49,0x24,0x92},{0x24,0x92,0x49},
            {0x6D,0xB6,0xDB},{0xB6,0xDB,0x6D},{0xDB,0x6D,0xB6}
    };

    private static List<Pass> plan(Method m, Random rng) {
        List<Pass> passes = new ArrayList<>();
        switch (m) {
            case NIST:
                passes.add(mk(KIND_ZERO, rng));
                break;
            case ISM:
                passes.add(mk(KIND_RAND, rng));
                passes.add(mk(KIND_RAND, rng));
                break;
            case DOD:
                passes.add(mk(KIND_ZERO, rng));
                passes.add(mk(KIND_FF, rng));
                passes.add(mk(KIND_RAND, rng));
                break;
            case SCHNEIER:
                passes.add(mk(KIND_FF, rng));
                passes.add(mk(KIND_ZERO, rng));
                for (int i = 0; i < 5; i++) passes.add(mk(KIND_RAND, rng));
                break;
            case GUTMANN: {
                for (int i = 0; i < 4; i++) passes.add(mk(KIND_RAND, rng));
                List<int[]> pats = new ArrayList<>();
                Collections.addAll(pats, GUTMANN_PATTERNS);
                Collections.shuffle(pats, rng);
                for (int[] p : pats) {
                    Pass ps = new Pass();
                    ps.kind = KIND_PAT;
                    ps.p0 = p[0]; ps.p1 = p[1]; ps.p2 = p[2];
                    passes.add(ps);
                }
                for (int i = 0; i < 4; i++) passes.add(mk(KIND_RAND, rng));
                break;
            }
        }
        return passes;
    }

    private static Pass mk(int kind, Random rng) {
        Pass p = new Pass();
        p.kind = kind;
        if (kind == KIND_RAND) p.seed = rng.nextLong();
        return p;
    }

    public static int passCount(Method m) {
        switch (m) {
            case NIST: return 1;
            case ISM: return 2;
            case DOD: return 3;
            case SCHNEIER: return 7;
            default: return 35;
        }
    }

    /** ISM and DoD always run a full read-back of the last pass, whatever Verify says. */
    public static boolean forcesFullVerify(Method m) { return m == Method.ISM || m == Method.DOD; }

    public void wipe(BlockDevice d, Method m, Verify v, Progress pr) throws Exception {
        cancelled = false;
        int bps = d.blockSize();
        long total = d.blockCount();
        int chunkSec = Math.max(1, 131072 / bps);
        byte[] buf = new byte[chunkSec * bps];
        Random rng = new Random();
        List<Pass> passes = plan(m, rng);

        boolean fullVerify = forcesFullVerify(m) || v == Verify.FULL;
        long totalWork = total * passes.size() + (fullVerify ? total : 0);
        long done = 0;

        int pi = 0;
        for (Pass pass : passes) {
            pi++;
            if (pr != null) pr.stage("pass " + pi + "/" + passes.size());
            Random gen = pass.kind == KIND_RAND ? new Random(pass.seed) : null;
            long lba = 0;
            while (lba < total) {
                if (cancelled) throw new CancelledException();
                int n = (int) Math.min(chunkSec, total - lba);
                fill(buf, n * bps, pass, gen);
                d.writeBlocks(lba, buf, 0, n);
                lba += n;
                done += n;
                if (pr != null) pr.percent((int) (done * 100 / totalWork));
            }
            d.flush();
        }

        Pass last = passes.get(passes.size() - 1);
        if (fullVerify) {
            if (pr != null) pr.stage("full read-back verify");
            verifyRange(d, last, 0, total, chunkSec, buf, pr, done, totalWork);
        } else if (v == Verify.SAMPLED) {
            if (pr != null) pr.stage("sampled read-back verify");
            int samples = 64;
            long maxChunkStart = Math.max(1, total - chunkSec);
            Random pick = new Random(42);
            for (int i = 0; i < samples; i++) {
                if (cancelled) throw new CancelledException();
                long at = Math.abs(pick.nextLong()) % maxChunkStart;
                int n = (int) Math.min(chunkSec, total - at);
                verifyRange(d, last, at, at + n, chunkSec, buf, null, 0, 1);
                if (pr != null) pr.percent((int) (done * 100 / totalWork) + (i * 0 == 0 ? 0 : 0));
            }
        }
        if (pr != null) pr.percent(100);
    }

    private void verifyRange(BlockDevice d, Pass pass, long from, long to, int chunkSec, byte[] buf,
                             Progress pr, long doneBase, long totalWork) throws Exception {
        int bps = d.blockSize();
        byte[] actual = new byte[chunkSec * bps];
        // regenerate the exact sequence written in [from, to): the pass was written as one
        // continuous generator run from LBA 0, so replay generation up to `from` first.
        Random gen = pass.kind == KIND_RAND ? new Random(pass.seed) : null;
        long lba = 0;
        while (lba < to) {
            int n = (int) Math.min(chunkSec, to - lba);
            fill(buf, n * bps, pass, gen);
            if (lba + n > from) {
                if (cancelled) throw new CancelledException();
                int off = (int) Math.max(0, from - lba);
                int cmp = n - off;
                d.readBlocks(lba + off, actual, 0, cmp);
                for (int i = 0; i < cmp * bps; i++)
                    if (actual[i] != buf[off * bps + i])
                        throw new Exception("verification mismatch at sector " + (lba + off + i / bps));
                if (pr != null) {
                    doneBase += cmp;
                    pr.percent((int) (doneBase * 100 / totalWork));
                }
            }
            lba += n;
        }
    }

    private static void fill(byte[] buf, int len, Pass pass, Random gen) {
        switch (pass.kind) {
            case KIND_ZERO:
                java.util.Arrays.fill(buf, 0, len, (byte) 0);
                break;
            case KIND_FF:
                java.util.Arrays.fill(buf, 0, len, (byte) 0xFF);
                break;
            case KIND_PAT:
                for (int i = 0; i < len; i += 3) {
                    buf[i] = (byte) pass.p0;
                    if (i + 1 < len) buf[i + 1] = (byte) pass.p1;
                    if (i + 2 < len) buf[i + 2] = (byte) pass.p2;
                }
                break;
            default:
                gen.nextBytes(buf); // fills whole buffer; len == buf.length for full chunks
                break;
        }
    }
}
