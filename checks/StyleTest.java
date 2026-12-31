package studio.film400;

import java.io.*;
import java.util.*;

class StyleTest {
  public static void main(String[] args) throws Exception {
    assert "241225".equals(StampDate.parse("2024:12:25 00:01:02"));
    assert "240229".equals(StampDate.parse("2024-02-29 23:59:59"));
    assert StampDate.parse(null) == null
        && StampDate.parse("2025:02:29 00:00:00") == null
        && StampDate.parse("0000:00:00") == null;
    Set<Integer> hashes = new HashSet<>();
    for (int i = 1; i <= 6; i++) {
      Lut l =
          i <= 2
              ? Lut.read(
                  new FileInputStream(
                      "app/src/main/assets/looks/"
                          + (i == 1 ? "hasselblad_xpan" : "leica_chrome")
                          + ".cube"))
              : Creative.create(i);
      assert l.n == (i < 3 ? 17 : 33);
      assert hashes.add(Arrays.hashCode(l.data));
      int[] p = {0xff2c5469, 0xffdeadbc, 0xff9a3531, 0xff424242};
      int[] saved = p.clone();
      l.apply(p, 0);
      assert Arrays.equals(saved, p);
      l.apply(p, 1);
      assert !Arrays.equals(saved, p);
      if (i == 6)
        for (int c : p) assert (c & 255) == (c >> 8 & 255) && (c & 255) == (c >> 16 & 255);
      for (int j = 0; j < 4; j++) {
        float[] rgb = {saved[j] >> 16 & 255, saved[j] >> 8 & 255, saved[j] & 255};
        l.applyFloat(rgb, 1);
        for (int channel = 0; channel < 3; channel++)
          assert Math.abs((p[j] >> (16 - 8 * channel) & 255) - rgb[channel]) < .51;
      }
    }
    System.out.println(
        "EXIF dates, six unique styles, bypass, monochrome and float consistency passed");
  }
}
