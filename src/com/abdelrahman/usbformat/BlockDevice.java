/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-usbformat-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.abdelrahman.usbformat;

public interface BlockDevice {
    int blockSize();
    long blockCount();
    void readBlocks(long lba, byte[] buf, int off, int count) throws Exception;
    void writeBlocks(long lba, byte[] buf, int off, int count) throws Exception;
    void flush() throws Exception;
}
