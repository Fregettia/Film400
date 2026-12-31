package studio.film400;

// Normalized quarter of x³ + y³ = 1. It meets both straight edges with zero
// curvature. Sampling by slope avoids the infinite derivative at either end.
final class Superellipse {
  static final int STEPS = 96;
  private static final float[] axis = new float[STEPS + 1];

  static {
    for (int i = 0; i <= STEPS; i++) {
      double x = (double) i / STEPS, y = 1 - x;
      axis[i] = (float) (x / Math.cbrt(x * x * x + y * y * y));
    }
  }

  static float x(int step) {
    return axis[step];
  }

  static float y(int step) {
    return axis[STEPS - step];
  }

  static float photoRadius(float w, float h) {
    return Math.min(w, h) * .06f;
  }

  static final float FINDER_RADIUS = .14f;

  // Mirror one anti-aliased corner over all four corners of a 16-bit RGB raster.
  // alpha holds the first quadrant's ARGB pixels. No color conversion is involved.
  static void maskRow(short[] line, int offset, int w, int h, int y, int[] alpha, int size) {
    int row = Math.min(y, h - 1 - y);
    if (row >= size) return;
    for (int x = 0; x < size; x++) {
      int coverage = alpha[row * size + x] >>> 24;
      if (coverage == 255) continue;
      int left = (offset + x) * 3, right = (offset + w - 1 - x) * 3;
      for (int c = 0; c < 3; c++) {
        line[left + c] = (short) (((line[left + c] & 65535) * coverage + 127) / 255);
        line[right + c] = (short) (((line[right + c] & 65535) * coverage + 127) / 255);
      }
    }
  }
}
