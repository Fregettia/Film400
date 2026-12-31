package studio.film400;

import java.io.*;
import java.nio.*;

class PrintTest {
  public static void main(String[] args) throws Exception {
    int[] v = Grade.empty();
    assert v.length == 12 && v[10] == 50 && v[11] == 50;
    v[1] = 72;
    assert Math.abs(Grade.ev(v) - .72f) < 1e-6f;
    assert Grade.label(2, 0).equals("5500 K");
    float[] identity = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    Negative neg = new Negative(identity, new float[] {1, 1, 1}, v);
    assert neg.interpolate(.081f) < neg.interpolate(.0811f);
    Lut lut = Lut.read(new FileInputStream("app/src/main/assets/film.cube"));
    for (int i = 0; i < 4096; i++) {
      float[] rgb = {(i % 16) * 17, (i / 16 % 16) * 17, i / 256 * 17};
      lut.applyFloat(rgb, 1);
      for (int c = 0; c < 3; c++) assert Math.abs(rgb[c] - (lut.data[i * 3 + c] & 255)) < .001;
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    Tiff16.write(
        output,
        2,
        2,
        new byte[] {0, 0, 0, 0},
        (y, line) -> {
          for (int j = 0; j < line.length; j++) line[j] = (short) (y * 32768 + 1234 + j);
        });
    byte[] data = output.toByteArray();
    ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    assert b.getInt(0) == 0x002a4949;
    assert b.getShort(8) == 16;
    int start = b.getInt(10 + 5 * 12 + 8);
    assert start + 24 == data.length;
    assert (b.getShort(start + 12) & 65535) == 32768 + 1234;
    System.out.println("EV, floating-point LUT, RGB48 TIFF passed");
  }
}
