package studio.film400;

import java.io.*;
import java.util.*;

final class Lut {
  final int n;
  final byte[] data;

  Lut(int n) {
    this.n = n;
    data = new byte[3 * n * n * n];
  }

  static Lut read(InputStream in) throws IOException {
    Lut l = null;
    int p = 0, total = 0;
    try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
      String s;
      while ((s = r.readLine()) != null) {
        if ((total += s.length() + 1) > 32000000) throw new IOException();
        int pos = s.indexOf('#');
        if (pos >= 0) s = s.substring(0, pos);
        s = s.replace("\uFEFF", "").trim();
        if (s.isEmpty() || s.startsWith("TITLE")) continue;
        String[] f = s.split("\\s+");
        if (f[0].equals("LUT_3D_SIZE")) {
          int k = Integer.parseInt(f[1]);
          if (k < 2 || k > 65 || l != null) throw new IOException();
          l = new Lut(k);
          continue;
        }
        if (f[0].equals("DOMAIN_MIN") || f[0].equals("DOMAIN_MAX")) {
          for (int i = 1; i <= 3; i++)
            if (Float.parseFloat(f[i]) != (f[0].endsWith("MIN") ? 0 : 1)) throw new IOException();
          continue;
        }
        if (l == null || f.length != 3 || p + 3 > l.data.length) throw new IOException();
        for (String v : f) {
          float x = Float.parseFloat(v);
          if (!Float.isFinite(x)) throw new IOException();
          l.data[p++] = (byte) Math.round(255 * Math.max(0, Math.min(1, x)));
        }
      }
    }
    if (l == null || p != l.data.length) throw new IOException();
    return l;
  }

  float mix(int i, int j, float f) {
    int a = data[i] & 255;
    return a + ((data[j] & 255) - a) * f;
  }

  float plane(int i, float x, float y) {
    int j = i + n * 3;
    float a = mix(i, i + 3, x);
    return a + (mix(j, j + 3, x) - a) * y;
  }

  void applyFloat(float[] rgb, float amount) {
    if (amount == 0) return;
    float k = (n - 1) / 255f;
    float x = Math.max(0, Math.min(n - 1, rgb[0] * k)),
        y = Math.max(0, Math.min(n - 1, rgb[1] * k)),
        z = Math.max(0, Math.min(n - 1, rgb[2] * k));
    int i = Math.min(n - 2, (int) x), j = Math.min(n - 2, (int) y), h = Math.min(n - 2, (int) z);
    int o = 3 * (i + n * (j + n * h));
    for (int channel = 0; channel < 3; channel++, o++) {
      float a = plane(o, x - i, y - j), b = plane(o + n * n * 3, x - i, y - j);
      rgb[channel] += (a + (b - a) * (z - h) - rgb[channel]) * amount;
    }
  }

  void apply(int[] pixels, float amount) {
    if (amount == 0) return;
    float scale = (n - 1) / 255f;
    for (int k = 0; k < pixels.length; k++) {
      int c = pixels[k], out = 0xff000000;
      float x = ((c >> 16) & 255) * scale, y = ((c >> 8) & 255) * scale, z = (c & 255) * scale;
      int i = Math.min(n - 2, (int) x), j = Math.min(n - 2, (int) y), h = Math.min(n - 2, (int) z);
      x -= i;
      y -= j;
      z -= h;
      int o = 3 * (i + n * (j + n * h));
      for (int shift = 16; shift >= 0; shift -= 8, o++) {
        float a = plane(o, x, y), b = plane(o + n * n * 3, x, y);
        int v = (c >> shift) & 255;
        out |= Math.round(v + (a + (b - a) * z - v) * amount) << shift;
      }
      pixels[k] = out;
    }
  }
}
