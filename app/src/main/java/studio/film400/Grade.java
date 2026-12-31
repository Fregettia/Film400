package studio.film400;

import java.util.Locale;

final class Grade {
  static final int N = 12;
  static final String[] names = {
    "滤镜", "曝光", "白平衡", "色调", "高光", "肤色", "颗粒", "柔光", "暗角", "虚化", "中心 X", "中心 Y"
  };
  static final int[] low = {0, -300, -350, -50, 0, 0, 0, 0, 0, 0, 0, 0},
      high = {100, 300, 450, 50, 100, 150, 100, 100, 4, 100, 100, 100};
  static final String[] vignette = {"关", "镜头", "1/4", "1/2", "1"};
  static final float[] falloff = {0, .22f, .12f, .27f, .48f};

  static int[] empty() {
    int[] v = new int[N];
    v[10] = v[11] = 50;
    return v;
  }

  static int limit(int i, int val) {
    return Math.max(low[i], Math.min(high[i], val));
  }

  static int clamp(float x) {
    return Math.max(0, Math.min(255, Math.round(x)));
  }

  static float ev(int[] v) {
    return v[1] / (v.length == 8 ? 10f : 100f);
  }

  static float warmth(int[] v) {
    return v[2] / (v.length == 8 ? 1f : 5f);
  }

  static String label(int i, int value) {
    switch (i) {
      case 1:
        return value == 0 ? "0.00 EV" : String.format(Locale.US, "%+.2f EV", value * .01);
      case 2:
        return (5500 + value * 10) + " K";
      case 3:
        return value == 0 ? "0.00" : String.format(Locale.US, "%+.2f", value * .01);
      case 8:
        return vignette[limit(8, value)];
      default:
        return value + "%";
    }
  }

  static float skin(float r, float g, float b, float y, int power) {
    float chroma = r - b;
    float warmth = Math.min((r - g) / 24, (g - b) / 18);
    float confidence =
        Math.min(1, Math.max(0, warmth)) * Math.min(1, Math.max(0, (190 - chroma) / 50));
    return confidence * Math.max(0, 1 - Math.abs(y - 145) / 112) * power / 100f;
  }

  static void adjust(int[] px, int[] v) {
    if ((v[1] | v[2] | v[3] | v[4] | v[5]) == 0) return;
    float gain = (float) Math.pow(2, ev(v) / 2.2), temp = warmth(v) * .004f, tint = v[3] * .003f;
    for (int i = 0; i < px.length; i++) {
      int col = px[i];
      float r = (col >> 16 & 255) * gain * (1 + temp + tint * .5f),
          g = (col >> 8 & 255) * gain * (1 - tint),
          b = (col & 255) * gain * (1 - temp + tint * .5f);
      float y = .213f * r + .715f * g + .072f * b;
      float k = skin(r, g, b, y, v[5]);
      float h = Math.max(0, y - 135) / 120f;
      float a = 1 / (1 + .22f * h * h * v[4] / 100);
      px[i] =
          0xff000000
              | clamp((r + 9 * k) * a) << 16
              | clamp((g + 4 * k) * a) << 8
              | clamp((b + 12 * k) * a);
    }
  }
}
