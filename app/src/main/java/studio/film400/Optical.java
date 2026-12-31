package studio.film400;

import android.graphics.Bitmap;

final class Optical {
  static float vignette(float u, float v, int mode) {
    float dx = u * 2 - 1, dy = v * 2 - 1, r = (dx * dx + dy * dy) * .5f;
    return 1 - Grade.falloff[mode] * r * r;
  }

  static float blur(float u, float v, int w, int h, int[] vals) {
    float dx = (u - vals[10] * .01f) * w, dy = (v - vals[11] * .01f) * h;
    float d = (float) Math.sqrt(dx * dx + dy * dy) / Math.min(w, h);
    float a = Math.max(0, Math.min(1, (d - .13f) * 2.15f));
    return vals[9] * .01f * a * a * (3 - 2 * a);
  }

  static void apply(Bitmap b, int[] v) {
    if (v[8] == 0 && v[9] == 0) return;
    int w = b.getWidth(), h = b.getHeight();
    Bitmap blurred = null;
    if (v[9] > 0) {
      int scale = Math.max(2, Math.min(w, h) / 155);
      Bitmap tiny =
          Bitmap.createScaledBitmap(b, Math.max(1, w / scale), Math.max(1, h / scale), true);
      blurred = Bitmap.createScaledBitmap(tiny, w, h, true);
      if (tiny != b && tiny != blurred) tiny.recycle();
    }
    int[] line = new int[w], other = new int[w];
    for (int y = 0; y < h; y++) {
      b.getPixels(line, 0, w, 0, y, w, 1);
      if (blurred != null) blurred.getPixels(other, 0, w, 0, y, w, 1);
      float t = (y + .5f) / h;
      for (int x = 0; x < w; x++) {
        float s = (x + .5f) / w,
            k = vignette(s, t, v[8]),
            a = blurred == null ? 0 : blur(s, t, w, h, v);
        int c = 0xff000000;
        for (int bit = 0; bit < 24; bit += 8)
          c |=
              Grade.clamp(k * ((line[x] >> bit & 255) * (1 - a) + (other[x] >> bit & 255) * a))
                  << bit;
        line[x] = c;
      }
      b.setPixels(line, 0, w, 0, y, w, 1);
    }
    if (blurred != null && blurred != b) blurred.recycle();
  }
}
