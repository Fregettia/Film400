package studio.film400;

import java.io.*;

class LutTest {
  public static void main(String[] args) throws Exception {
    Lut l = Lut.read(new FileInputStream("app/src/main/assets/film.cube"));
    int[] p = new int[4096];
    for (int i = 0; i < p.length; i++)
      p[i] = 0xff000000 | ((i % 16) * 17 << 16) | ((i / 16 % 16) * 17 << 8) | i / 256 * 17;
    l.apply(p, 1);
    for (int i = 0; i < p.length; i++)
      for (int j = 0; j < 3; j++)
        if (((p[i] >> (16 - j * 8)) & 255) != (l.data[i * 3 + j] & 255)) throw new Error();
    int[] a = new int[65536];
    Lut id = new Lut(2);
    for (int i = 0; i < 24; i++) id.data[i] = (byte) (-((i / 3 >> (i % 3)) & 1));
    for (int i = 0; i < a.length; i++) a[i] = 0xff000000 | (i * 239);
    int[] b = a.clone();
    id.apply(b, 1);
    if (!java.util.Arrays.equals(a, b)) throw new Error();
    l.apply(b, 0);
    if (!java.util.Arrays.equals(a, b)) throw new Error();
    System.out.println("4096 nodes, identity and bypass OK");
  }
}
