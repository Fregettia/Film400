package studio.film400;

import java.io.*;
import java.nio.*;
import java.util.*;

public class RawTest {
  static void field(ByteBuffer b, int tag, int type, int n, int value) {
    b.putShort((short) tag).putShort((short) type).putInt(n);
    if (type == 3 && n == 1) b.putShort((short) value).putShort((short) 0);
    else b.putInt(value);
  }

  static ByteBuffer tile(ByteOrder order, int[] cfa, int compression) {
    ByteBuffer b = ByteBuffer.allocate(640).order(order);
    b.putShort((short) (order == ByteOrder.LITTLE_ENDIAN ? 0x4949 : 0x4d4d))
        .putShort((short) 42)
        .putInt(8)
        .putShort((short) 14);
    field(b, 256, 4, 1, 8);
    field(b, 257, 4, 1, 8);
    field(b, 258, 3, 1, 16);
    field(b, 259, 3, 1, compression);
    field(b, 262, 3, 1, 32803);
    field(b, 273, 4, 2, 230);
    field(b, 277, 3, 1, 1);
    field(b, 278, 4, 1, 4);
    field(b, 279, 4, 2, 238);
    b.putShort((short) 33422).putShort((short) 1).putInt(4);
    for (int i : cfa) b.put((byte) i);
    field(b, 50714, 5, 4, 250);
    field(b, 50717, 4, 1, 1064);
    field(b, 50728, 5, 3, 282);
    field(b, 50829, 4, 4, 310);
    b.putInt(0);
    b.position(230);
    b.putInt(400).putInt(520).putInt(64).putInt(64);
    b.position(250);
    for (int i = 0; i < 4; i++) b.putInt(64).putInt(1);
    b.putInt(1).putInt(2).putInt(1).putInt(1).putInt(2).putInt(3);
    b.position(310);
    b.putInt(0).putInt(0).putInt(8).putInt(8);
    for (int y = 0; y < 8; y++)
      for (int x = 0; x < 8; x++) {
        int color = cfa[2 * (y % 2) + x % 2];
        b.putShort((y < 4 ? 400 : 520) + (y % 4 * 8 + x) * 2, (short) (64 + 100 * (color + 1)));
      }
    b.rewind();
    return b;
  }

  public static void main(String[] args) throws Exception {
    int[][] patterns = {{0, 1, 1, 2}, {1, 0, 2, 1}, {1, 2, 0, 1}, {2, 1, 1, 0}};
    for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
      for (int[] pattern : patterns) {
        Bayer b = new Bayer(tile(order, pattern, 1));
        assert b.w == 8 && b.h == 8;
        assert b.wb[0] == 2 && b.wb[1] == 1 && b.wb[2] == 1.5f;
        float[] adapted = b.balance();
        assert adapted[1] >= .72f && adapted[1] <= 1.45f && adapted[0] == 2 * adapted[1];
        assert Arrays.equals(adapted, b.balance());
        float[] t = new float[3];
        for (int y = 0; y < 8; y++)
          for (int x = 0; x < 8; x++) {
            b.sample(x, y, t);
            for (int j = 0; j < 3; j++) assert Math.abs(t[j] - .1f * (j + 1)) < .00001f;
          }
        for (int k = 0; k < 2; k++) {
          ByteBuffer bb = tile(order, pattern, k == 0 ? 7 : 1);
          if (k == 1) bb.limit(560);
          try {
            new Bayer(bb);
            throw new AssertionError();
          } catch (IOException expected) {
          }
        }
      }
    float[] m = {1, 0, 0, 0, 1, 0, 0, 0, 1}, wb = {1, 1, 1};
    int[] v = new int[8];
    Negative n = new Negative(m, wb, v);
    for (int i = 1; i < n.response.length; i++) assert n.response[i] >= n.response[i - 1];
    int mid = n.pixel(.18f, .18f, .18f);
    assert (mid & 255) > 120 && (mid & 255) < 150;
    v[1] = 10;
    Negative plus = new Negative(m, wb, v);
    assert plus.pixel(.09f, .09f, .09f) == mid;
    v[1] = 0;
    v[4] = 100;
    Negative protect = new Negative(m, wb, v);
    assert (protect.pixel(1, 1, 1) & 255) < (n.pixel(1, 1, 1) & 255);
    System.out.println(
        "DNG: both endian orders x four Bayer layouts, two strips, black/white/WB, edges,"
            + " rejection, paper curve and linear EV passed");
  }
}
