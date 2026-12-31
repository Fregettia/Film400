package studio.film400;

final class Emulsion {
  final int width, height, pitch;
  final float[] light;
  int seed;

  Emulsion(int w, int h, int scale, int seed) {
    width = (w + scale - 1) / scale;
    height = (h + scale - 1) / scale;
    pitch = scale;
    this.seed = seed;
    light = new float[width * height];
  }

  static float bright(int c) {
    float y = ((c >> 16 & 255) * .2126f + (c >> 8 & 255) * .7152f + (c & 255) * .0722f) / 255;
    float a = Math.min(1, Math.max(0, (y - .69f) / .30f));
    return a * a * (3 - 2 * a);
  }

  void blur() {
    float[] tmp = new float[light.length];
    for (int pass = 0; pass < 3; pass++) {
      for (int y = 0; y < height; y++)
        for (int x = 0; x < width; x++) {
          int i = y * width + x;
          tmp[i] =
              .25f * (light[x == 0 ? i : i - 1] + 2 * light[i] + light[x == width - 1 ? i : i + 1]);
        }
      for (int y = 0; y < height; y++)
        for (int x = 0; x < width; x++) {
          int i = y * width + x;
          light[i] =
              .25f
                  * (tmp[y == 0 ? i : i - width]
                      + 2 * tmp[i]
                      + tmp[y == height - 1 ? i : i + width]);
        }
    }
  }

  float halo(int x, int y) {
    float a = Math.max(0, (x + .5f) / pitch - .5f), b = Math.max(0, (y + .5f) / pitch - .5f);
    int i = (int) a,
        j = (int) b,
        k = j * width + i,
        l = i == width - 1 ? k : k + 1,
        m = j == height - 1 ? 0 : width;
    a -= i;
    b -= j;
    return (light[k] * (1 - a) + light[l] * a) * (1 - b)
        + (light[k + m] * (1 - a) + light[l + m] * a) * b;
  }

  float random() {
    seed ^= seed << 13;
    seed ^= seed >>> 17;
    seed ^= seed << 5;
    return (seed >>> 8) * (1f / 16777216f);
  }

  static int channel(int v, float add, float noise) {
    return Math.min(255, Math.max(0, Math.round(v + (255 - v) * add + noise)));
  }

  void finish(int[] pixels, int w, int base, int rows, float grain, float glow) {
    for (int i = 0; i < w * rows; i++) {
      int c = pixels[i], r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
      float h = glow == 0 ? 0 : halo(i % w, base + i / w) * glow;
      float y = (r + 2 * g + b) / 1020f;
      float n =
          grain == 0
              ? 0
              : (random() + random() + random() - 1.5f) * grain * 23 * (.22f + 3.12f * y * (1 - y));
      pixels[i] =
          0xff000000
              | channel(r, h * .48f, n) << 16
              | channel(g, h * .255f, n) << 8
              | channel(b, h * .145f, n);
    }
  }
}
