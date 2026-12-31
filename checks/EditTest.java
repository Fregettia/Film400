package studio.film400;

import java.util.*;

public class EditTest {
  public static void main(String[] args) {
    for (float[] m : new float[][] {{1, 0, 0, 0, 0, -1}, {0, 1, 0, 0, 1, 0}, {0, -1, 0, 0, 1, 0}}) {
      for (boolean front : new boolean[] {false, true}) {
        float old = (front != Optics.reflected(m)) ? -1 : 1;
        assert Optics.horizontal(m, front, false, 0) == old;
        assert Optics.vertical(0) == -1;
        for (int x = 0; x < 360; x += 90) {
          assert Optics.horizontal(m, front, true, x) == -Optics.horizontal(m, front, false, x);
          assert Optics.horizontal(m, front, false, x) * Optics.vertical(x) == -old;
        }
      }
    }
    int[] orig = {0xff000000, 0xff808080, 0xffeeeeee, 0xffd08055, 0xffffffff};
    int[] a = orig.clone();
    Grade.adjust(a, new int[8]);
    assert Arrays.equals(orig, a);
    for (int i = 1; i <= 5; i++) {
      int[] v = new int[8];
      v[i] = Grade.high[i];
      a = orig.clone();
      Grade.adjust(a, v);
      assert !Arrays.equals(a, orig);
      for (int c : a) assert (c >>> 24) == 255;
      if (i == 1) assert (a[1] & 255) > 128;
      if (i == 2) assert (a[1] >> 16 & 255) > (a[1] & 255);
      if (i == 4) assert (a[2] & 255) < 238 && a[1] == orig[1];
    }
    System.out.println(
        "v0.4 vertical correction, independent mirror, grade bypass, EV, temperature, tint,"
            + " highlights, skin passed");
  }
}
