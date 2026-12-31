package studio.film400;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

// Single-strip baseline RGB. All samples are 16-bit unsigned; offsets are little endian.
final class Tiff16 {
  interface Rows {
    void row(int y, short[] rgb) throws IOException;
  }

  static void field(ByteBuffer b, int tag, int type, int count, int arg) {
    b.putShort((short) tag).putShort((short) type).putInt(count).putInt(arg);
  }

  static void write(OutputStream out, int w, int h, byte[] icc, Rows source) throws IOException {
    if (w <= 0 || h <= 0 || 6L * w * h > Integer.MAX_VALUE - 1024 * 1024)
      throw new IOException("尺寸超限");
    byte[] brand = "Film 400 Android 1.1.1\0".getBytes(StandardCharsets.US_ASCII);
    int n = icc.length == 0 ? 15 : 16;
    int bits = 8 + 2 + 12 * n + 4,
        res = bits + 6,
        sw = res + 8,
        prof = (sw + brand.length + 3) & ~3,
        header = (prof + icc.length + 3) & ~3;
    ByteBuffer b = ByteBuffer.allocate(header).order(ByteOrder.LITTLE_ENDIAN);
    b.putShort((short) 0x4949).putShort((short) 42).putInt(8).putShort((short) n);
    field(b, 256, 4, 1, w);
    field(b, 257, 4, 1, h);
    field(b, 258, 3, 3, bits);
    field(b, 259, 3, 1, 1);
    field(b, 262, 3, 1, 2);
    field(b, 273, 4, 1, header);
    field(b, 274, 3, 1, 1);
    field(b, 277, 3, 1, 3);
    field(b, 278, 4, 1, h);
    field(b, 279, 4, 1, w * h * 6);
    field(b, 282, 5, 1, res);
    field(b, 283, 5, 1, res);
    field(b, 284, 3, 1, 1);
    field(b, 296, 3, 1, 2);
    field(b, 305, 2, brand.length, sw);
    if (icc.length > 0) field(b, 34675, 7, icc.length, prof);
    b.putInt(0);
    for (int i = 0; i < 3; i++) b.putShort((short) 16);
    b.putInt(300).putInt(1).put(brand);
    b.position(prof);
    b.put(icc);
    out.write(b.array());
    short[] line = new short[3 * w];
    ByteBuffer bytes = ByteBuffer.allocate(6 * w).order(ByteOrder.LITTLE_ENDIAN);
    ShortBuffer sb = bytes.asShortBuffer();
    for (int y = 0; y < h; y++) {
      source.row(y, line);
      sb.rewind();
      sb.put(line);
      out.write(bytes.array());
    }
  }
}
