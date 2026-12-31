package studio.film400;

final class Optics {
  static boolean swapped(float[] st) {
    return Math.abs(st[1]) > Math.abs(st[0]);
  }

  static int turn(float[] st, int sensor, int extra) {
    // Some camera producers include the quarter turn in their texture mapping.
    return ((swapped(st) && sensor % 180 != 0 ? 0 : sensor) + extra) % 360;
  }

  static boolean reflected(float[] m) {
    return m[0] * m[5] - m[1] * m[4] > 0;
  }

  // Correct the vertical reflection in display coordinates, before the texture rotation.
  static float vertical(int extra) {
    return extra % 180 == 0 ? -1f : 1f;
  }

  static float horizontal(float[] m, boolean front, boolean flip, int extra) {
    return (front ^ reflected(m) ^ flip ^ (extra % 180 != 0)) ? -1f : 1f;
  }
}
