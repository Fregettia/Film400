package studio.film400;

// Precompute the film response for each development, including negative transmission
// and a paper shoulder. Input is scene-linear, after camera white balance.
final class Negative {
  final float[] continuous = new float[16385];
  final int[] response = new int[16385];
  final float[] matrix;
  final float red, green, blue;

  Negative(float[] m, float[] neutral, int[] v) {
    matrix = m;
    float exposure = (float) Math.pow(2, Grade.ev(v));
    red = exposure * neutral[0] * (float) Math.pow(2, Grade.warmth(v) / 120. + v[3] / 320.);
    green = exposure * neutral[1] * (float) Math.pow(2, -v[3] / 170.);
    blue = exposure * neutral[2] * (float) Math.pow(2, -Grade.warmth(v) / 120. + v[3] / 320.);
    for (int i = 0; i < response.length; i++) {
      double x = i / 2048., log = Math.log10(.003 + x);
      double density = .12 + 2.35 / (1 + Math.exp(-2.25 * (log + .66)));
      double transmission = Math.pow(10, -density);
      double paper = 1 / (1 + Math.pow(transmission / .022, 1.17));
      double y = Math.max(0, (paper - .016) * 1.20);
      y = .55 * y + .45 * (1.25 * x / (x + .69));
      y += .014 * (1 - Math.exp(-x * 65)) * Math.exp(-x * 7);
      double mid = Math.max(0, Math.min(1, (x - .10) / .24));
      y += .14 * mid * mid * (3 - 2 * mid) * Math.exp(-Math.max(0, x - .34) * 2.2);
      y /= 1 + v[4] * .004 * Math.max(0, y - .28);
      double srgb = y <= .0031308 ? 12.92 * y : 1.055 * Math.pow(y, 1 / 2.4) - .055;
      continuous[i] = (float) Math.min(255, Math.max(0, srgb * 255));
      response[i] = Grade.clamp((float) (srgb * 255));
    }
  }

  int channel(float x) {
    return response[Math.max(0, Math.min(16384, Math.round(x * 2048)))];
  }

  float interpolate(float x) {
    float i = Math.max(0, Math.min(16384, x * 2048));
    int u = Math.min(16383, (int) i);
    return continuous[u] + (continuous[u + 1] - continuous[u]) * (i - u);
  }

  void rgb(float[] p) {
    float r = p[0] * red, g = p[1] * green, b = p[2] * blue;
    float x = matrix[0] * r + matrix[1] * g + matrix[2] * b;
    float y = matrix[3] * r + matrix[4] * g + matrix[5] * b;
    float z = matrix[6] * r + matrix[7] * g + matrix[8] * b;
    p[0] = interpolate(.984f * x + .016f * y);
    p[1] = interpolate(.012f * x + .976f * y + .012f * z);
    p[2] = interpolate(.977f * z + .023f * y);
  }

  int pixel(float r, float g, float b) {
    r *= red;
    g *= green;
    b *= blue;
    float x = matrix[0] * r + matrix[1] * g + matrix[2] * b;
    float y = matrix[3] * r + matrix[4] * g + matrix[5] * b;
    float z = matrix[6] * r + matrix[7] * g + matrix[8] * b;
    return 0xff000000
        | channel(.984f * x + .016f * y) << 16
        | channel(.012f * x + .976f * y + .012f * z) << 8
        | channel(.977f * z + .023f * y);
  }
}
