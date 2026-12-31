package studio.film400;

import java.util.Arrays;

public class FrameTest {
  public static void main(String[] args) {
    int steps = Superellipse.STEPS;
    for (int i = 0; i <= steps; ++i) {
      double x = Superellipse.x(i), y = Superellipse.y(i);
      assert Math.abs(x * x * x + y * y * y - 1) < 1e-6;
      assert x == Superellipse.y(steps - i);
      if (i > 0) assert x > Superellipse.x(i - 1) && y < Superellipse.y(i - 1);
    }
    assert Superellipse.x(0) == 0 && Superellipse.y(0) == 1;
    assert Superellipse.photoRadius(3060, 4080) == Superellipse.photoRadius(4080, 3060);
    assert Superellipse.photoRadius(2000, 2600) == 2 * Superellipse.photoRadius(1000, 1300);
    int[] tile = {0, 0x80000000, 0x80000000, 0xff000000};
    for (int h : new int[] {7, 12}) {
      int w = 19 - h;
      for (int y = 0; y < h; y++) {
        short[] row = new short[(w + 2) * 3];
        Arrays.fill(row, (short) 65535);
        Superellipse.maskRow(row, 1, w, h, y, tile, 2);
        for (int x = -1; x <= w; x++) {
          int dx = Math.min(x, w - 1 - x), dy = Math.min(y, h - 1 - y);
          int expected = dx < 0 || dx + dy > 1 ? 65535 : dx + dy == 0 ? 0 : 32896;
          for (int c = 0; c < 3; c++) assert (row[(x + 1) * 3 + c] & 65535) == expected;
        }
      }
    }
    int[] pair = {0xff000000, 0xffffffff, 0xffff0000, 0, 0, 0, 0, 0};
    Planar420.extend(pair, 4, 3, 1);
    assert pair[2] == pair[3] && pair[3] == pair[7] && pair[4] == pair[0] && pair[5] == pair[1];
    byte[] yuv = new byte[12];
    Planar420.rows(pair, yuv, 4, 2, 0);
    assert (yuv[0] & 255) == 0 && (yuv[1] & 255) == 255 && (yuv[2] & 255) == 76;
    assert (yuv[8] & 255) == 128 && (yuv[10] & 255) == 128;
    assert (yuv[9] & 255) == 85 && (yuv[11] & 255) == 255;
    System.out.println("HEIF black, white, red, plane offsets and odd-size padding passed");
    System.out.println("Superellipse, portrait/landscape RGB48 coverage and unmoved border passed");
  }
}
