/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

/** Raw SCSI (Bulk-Only Transport) access to a USB mass-storage device. */
public class UsbMassStorage implements BlockDevice {
    private static final int CBW_SIG = 0x43425355;
    private static final int CSW_SIG = 0x53425355;
    private static final int MAX_XFER = 64 * 1024;
    private static final int TIMEOUT = 10000;

    private final UsbDeviceConnection conn;
    private final UsbInterface intf;
    private final UsbEndpoint epIn;
    private final UsbEndpoint epOut;
    private int bps;
    private long blocks;
    private String name = "USB";
    private int tag = 1;

    private UsbMassStorage(UsbDeviceConnection conn, UsbInterface intf, UsbEndpoint epIn, UsbEndpoint epOut) {
        this.conn = conn; this.intf = intf; this.epIn = epIn; this.epOut = epOut;
    }

    public static boolean isMassStorage(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++)
            if (d.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_MASS_STORAGE) return true;
        return false;
    }

    public static UsbMassStorage open(UsbManager mgr, UsbDevice dev) throws Exception {
        UsbInterface ms = null;
        for (int i = 0; i < dev.getInterfaceCount(); i++) {
            UsbInterface itf = dev.getInterface(i);
            if (itf.getInterfaceClass() == UsbConstants.USB_CLASS_MASS_STORAGE) { ms = itf; break; }
        }
        if (ms == null) throw new Exception("not a mass-storage device");
        UsbEndpoint in = null, out = null;
        for (int i = 0; i < ms.getEndpointCount(); i++) {
            UsbEndpoint ep = ms.getEndpoint(i);
            if (ep.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
            if (ep.getDirection() == UsbConstants.USB_DIR_IN) in = ep; else out = ep;
        }
        if (in == null || out == null) throw new Exception("bulk endpoints not found");
        UsbDeviceConnection c = mgr.openDevice(dev);
        if (c == null) throw new Exception("could not open device (permission?)");
        if (!c.claimInterface(ms, true)) { c.close(); throw new Exception("could not claim interface"); }
        UsbMassStorage u = new UsbMassStorage(c, ms, in, out);
        try {
            u.inquiry();
            u.readCapacity();
        } catch (Exception e) {
            u.close();
            throw e;
        }
        return u;
    }

    public String deviceName() { return name; }

    public void close() {
        try { conn.releaseInterface(intf); } catch (Exception ignored) {}
        try { conn.close(); } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------- SCSI

    private void scsi(byte[] cdb, byte[] data, boolean write) throws Exception {
        int dataLen = data == null ? 0 : data.length;
        byte[] cbw = new byte[31];
        putLe32(cbw, 0, CBW_SIG);
        putLe32(cbw, 4, tag++);
        putLe32(cbw, 8, dataLen);
        cbw[12] = (byte) (write ? 0x00 : 0x80);
        cbw[14] = (byte) cdb.length;
        System.arraycopy(cdb, 0, cbw, 15, cdb.length);
        int r = conn.bulkTransfer(epOut, cbw, cbw.length, TIMEOUT);
        if (r != cbw.length) throw new Exception("CBW transfer failed: " + r);
        if (dataLen > 0) {
            int off = 0;
            while (off < dataLen) {
                int chunk = Math.min(dataLen - off, MAX_XFER);
                int n = write ? conn.bulkTransfer(epOut, data, off, chunk, TIMEOUT)
                              : conn.bulkTransfer(epIn, data, off, chunk, TIMEOUT);
                if (n <= 0) { clearStalls(); throw new Exception("data transfer failed: " + n); }
                off += n;
            }
        }
        byte[] csw = new byte[13];
        int got = 0;
        while (got < 13) {
            int n = conn.bulkTransfer(epIn, csw, got, 13 - got, TIMEOUT);
            if (n <= 0) throw new Exception("CSW transfer failed: " + n);
            got += n;
        }
        if (getLe32(csw, 0) != CSW_SIG) throw new Exception("bad CSW signature");
        if (csw[12] != 0) {
            requestSense();
            throw new Exception("SCSI command failed (status " + csw[12] + ")");
        }
    }

    private void clearStalls() {
        try { conn.controlTransfer(0x02, 0x01, 0, epIn.getAddress(), null, 0, 1000); } catch (Exception ignored) {}
        try { conn.controlTransfer(0x02, 0x01, 0, epOut.getAddress(), null, 0, 1000); } catch (Exception ignored) {}
    }

    private void requestSense() {
        try {
            byte[] sense = new byte[18];
            scsi(new byte[]{0x03, 0, 0, 0, 18, 0}, sense, false);
        } catch (Exception ignored) {}
    }

    private void inquiry() throws Exception {
        byte[] buf = new byte[36];
        scsi(new byte[]{0x12, 0, 0, 0, 36, 0}, buf, false);
        StringBuilder sb = new StringBuilder();
        for (int i = 8; i < 36; i++) {
            char ch = (char) (buf[i] & 0xff);
            sb.append(ch >= 32 && ch < 127 ? ch : ' ');
        }
        String s = sb.toString().trim().replaceAll("\\s+", " ");
        if (!s.isEmpty()) name = s;
    }

    private void readCapacity() throws Exception {
        byte[] buf = new byte[8];
        scsi(new byte[]{0x25, 0, 0, 0, 0, 0, 0, 0, 0, 0}, buf, false);
        long last = be32(buf, 0);
        bps = (int) be32(buf, 4);
        if (last == 0xFFFFFFFFL) {
            byte[] buf16 = new byte[32];
            scsi(new byte[]{(byte) 0x9E, 0x10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 32, 0, 0}, buf16, false);
            last = be64(buf16, 0);
            bps = (int) be32(buf16, 8);
        }
        if (bps != 512 && bps != 1024 && bps != 2048 && bps != 4096)
            throw new Exception("unsupported sector size: " + bps);
        blocks = last + 1;
    }

    private static long be32(byte[] b, int o) {
        return ((long) (b[o] & 0xff) << 24) | ((b[o + 1] & 0xff) << 16) | ((b[o + 2] & 0xff) << 8) | (b[o + 3] & 0xff);
    }

    private static long be64(byte[] b, int o) {
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (b[o + i] & 0xff);
        return v;
    }

    private static void putLe32(byte[] b, int o, int v) { for (int i = 0; i < 4; i++) b[o + i] = (byte) (v >>> (8 * i)); }
    private static int getLe32(byte[] b, int o) {
        return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8) | ((b[o + 2] & 0xff) << 16) | ((b[o + 3] & 0xff) << 24);
    }

    // ------------------------------------------------------- BlockDevice

    public int blockSize() { return bps; }
    public long blockCount() { return blocks; }

    public void readBlocks(long lba, byte[] buf, int off, int count) throws Exception {
        int maxChunk = MAX_XFER / bps;
        while (count > 0) {
            int n = Math.min(count, maxChunk);
            byte[] cdb = new byte[10];
            cdb[0] = 0x28; // READ(10)
            putBe32(cdb, 2, lba);
            cdb[7] = (byte) (n >>> 8); cdb[8] = (byte) n;
            byte[] tmp = new byte[n * bps];
            scsi(cdb, tmp, false);
            System.arraycopy(tmp, 0, buf, off, tmp.length);
            off += tmp.length; lba += n; count -= n;
        }
    }

    public void writeBlocks(long lba, byte[] buf, int off, int count) throws Exception {
        int maxChunk = MAX_XFER / bps;
        while (count > 0) {
            int n = Math.min(count, maxChunk);
            byte[] cdb = new byte[10];
            cdb[0] = 0x2A; // WRITE(10)
            putBe32(cdb, 2, lba);
            cdb[7] = (byte) (n >>> 8); cdb[8] = (byte) n;
            byte[] tmp = new byte[n * bps];
            System.arraycopy(buf, off, tmp, 0, tmp.length);
            scsi(cdb, tmp, true);
            off += tmp.length; lba += n; count -= n;
        }
    }

    private static void putBe32(byte[] b, int o, long v) {
        b[o] = (byte) (v >>> 24); b[o + 1] = (byte) (v >>> 16); b[o + 2] = (byte) (v >>> 8); b[o + 3] = (byte) v;
    }

    public void flush() throws Exception {
        scsi(new byte[]{0x35, 0, 0, 0, 0, 0, 0, 0, 0, 0}, null, false); // SYNCHRONIZE CACHE
    }
}
