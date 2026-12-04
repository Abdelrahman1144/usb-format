import com.abdelrahman.usbformat.BlockDevice;
import java.io.RandomAccessFile;

public class FileBlockDevice implements BlockDevice {
    private final RandomAccessFile f;
    private final int bps;
    private final long blocks;
    public FileBlockDevice(String path, long bytes, int bps) throws Exception {
        this.bps = bps;
        this.blocks = bytes / bps;
        f = new RandomAccessFile(path, "rw");
        f.setLength(blocks * (long) bps);
    }
    public int blockSize() { return bps; }
    public long blockCount() { return blocks; }
    public void readBlocks(long lba, byte[] buf, int off, int count) throws Exception {
        f.seek(lba * (long) bps);
        f.readFully(buf, off, count * bps);
    }
    public void writeBlocks(long lba, byte[] buf, int off, int count) throws Exception {
        f.seek(lba * (long) bps);
        f.write(buf, off, count * bps);
    }
    public void flush() { }
    public void close() throws Exception { f.close(); }
}
