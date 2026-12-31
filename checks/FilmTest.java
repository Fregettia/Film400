package studio.film400;

import java.util.Arrays;

public class FilmTest {
  public static void main(String[] args) {
    float[] plain = {1, 0, 0, 0, 0, -1}, rotated = {0, 1, 0, 0, 1, 0};
    for (int sensor : new int[] {90, 270}) {
      assert Optics.turn(plain, sensor, 0) == sensor;
      assert Optics.turn(rotated, sensor, 0) == 0;
      for (int e = 0; e < 360; e += 90) assert Optics.turn(rotated, sensor, e) == e;
    }
    assert !Optics.reflected(plain) && !Optics.reflected(rotated);
    assert Optics.reflected(new float[] {-1, 0, 0, 0, 0, -1});
    assert Emulsion.bright(0xffffffff) == 1 && Emulsion.bright(0xff999999) == 0;
    int w = 101, h = 97;
    Emulsion em = new Emulsion(w, h, 4, 55);
    em.light[12 * em.width + 12] = 1;
    em.blur();
    int[] b = new int[w * h];
    Arrays.fill(b, 0xff808080);
    int[] a = b.clone();
    em.finish(a, w, 0, h, 0, 0);
    assert Arrays.equals(a, b);
    em.finish(a, w, 0, h, 0, 1);
    int c = a[49 * w + 49];
    assert (c >> 16 & 255) > (c >> 8 & 255) && (c >> 8 & 255) > (c & 255) && a[0] == b[0];
    assert em.halo(49, 49) > em.halo(55, 49) && em.halo(55, 49) > 0;
    em.finish(b, w, 0, h, 1, 0);
    double sum = 0, sq = 0;
    for (int v : b) {
      int n = (v & 255) - 128;
      sum += n;
      sq += n * n;
      assert (v & 255) == (v >> 16 & 255);
    }
    assert Math.abs(sum / b.length) < .5 && sq / b.length > 90 && sq / b.length < 170;
    System.out.println("orientation, mirror, bypass, glow falloff, grain passed");
  }
}
