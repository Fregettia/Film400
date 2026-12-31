package studio.film400;

import java.io.*;
import java.nio.*;
import java.util.*;

// Reader for single-plane, uncompressed, strip-based 16-bit Bayer DNGs.
final class Bayer {
  static final class Map2D {
    int nx, ny;
    float[] coeff;

    Map2D(ByteBuffer b, int phase, int w, int h) throws IOException {
      int n = b.getInt(0), p = 4;
      require(n > 0 && n <= 64);
      for (int i = 0; i < n; i++) {
        int id = b.getInt(p), len = b.getInt(p + 12);
        p += 16;
        require(len >= 0 && len <= b.limit() - p);
        if (id == 9 && len >= 76 && 2 * b.getInt(p) + b.getInt(p + 4) == phase) {
          require(b.getInt(p + 24) == 2 && b.getInt(p + 28) == 2 && b.getInt(p + 72) == 1);
          int rows = b.getInt(p + 32), cols = b.getInt(p + 36);
          require(
              rows > 1 && cols > 1 && rows <= 512 && cols <= 512 && 76 + 4 * rows * cols <= len);
          double dy = b.getDouble(p + 40),
              dx = b.getDouble(p + 48),
              oy = b.getDouble(p + 56),
              ox = b.getDouble(p + 64);
          require(dx > 0 && dy > 0 && Double.isFinite(oy) && Double.isFinite(ox));
          nx = cols;
          ny = rows;
          coeff = new float[nx * ny];
          for (int k = 0; k < coeff.length; k++) {
            float g = b.getFloat(p + 76 + 4 * k);
            require(g > 0 && g < 32);
            coeff[k] = Math.min(g, 4f);
          }
          xs = new int[w];
          ys = new int[h];
          xf = new float[w];
          yf = new float[h];
          for (int k = 0; k < w; k++) {
            float u = (float) Math.min(nx - 1, Math.max(0, ((k + .5) / w - ox) / dx));
            xs[k] = Math.min(nx - 2, (int) u);
            xf[k] = u - xs[k];
          }
          for (int k = 0; k < h; k++) {
            float u = (float) Math.min(ny - 1, Math.max(0, ((k + .5) / h - oy) / dy));
            ys[k] = Math.min(ny - 2, (int) u) * nx;
            yf[k] = u - ys[k] / nx;
          }
          return;
        }
        p += len;
      }
      throw new IOException();
    }

    int[] xs, ys;
    float[] xf, yf;

    float get(int x, int y) {
      int j = ys[y] + xs[x];
      float a = xf[x], b = yf[y];
      return (coeff[j] * (1 - a) + coeff[j + 1] * a) * (1 - b)
          + (coeff[j + nx] * (1 - a) + coeff[j + nx + 1] * a) * b;
    }
  }

  Map2D[] maps;

  void gainMaps() {
    try {
      Integer p = tags.get(0xc741);
      if (p == null) return;
      int pos = data.getInt(p + 8), len = data.getInt(p + 4);
      if (len <= 16 || pos < 0 || pos > data.limit() - len) return;
      ByteBuffer view = data.duplicate();
      view.position(pos);
      view.limit(pos + len);
      Map2D[] set = new Map2D[4];
      for (int i = 0; i < 4; i++)
        set[i] = new Map2D(view.slice().order(ByteOrder.BIG_ENDIAN), i, w, h);
      maps = set;
    } catch (IOException | RuntimeException unsupported) {
      maps = null;
    }
  }

  float[] forward(int tag) {
    Integer p = tags.get(tag);
    if (p == null || u16(p + 2) != 10 || data.getInt(p + 4) != 9) return null;
    int offset = data.getInt(p + 8);
    if (offset < 0 || offset > data.limit() - 72) return null;
    float[] m = new float[9];
    for (int i = 0; i < 9; i++, offset += 8) {
      m[i] = data.getInt(offset) / (float) data.getInt(offset + 4);
      if (!Float.isFinite(m[i]) || Math.abs(m[i]) > 8) return null;
    }
    return m;
  }

  float[] camera(float[] fallback) {
    float[] daylight = forward(0xc714), warm = forward(0xc715);
    if (daylight == null) return fallback;
    float f = warm == null ? 0 : Math.min(1, Math.max(0, (wb[2] / wb[0] - .65f) / 1.7f));
    if (warm != null) for (int i = 0; i < 9; i++) daylight[i] += f * (warm[i] - daylight[i]);
    float[] xyz = {
      3.13386f, -1.61687f, -.49061f, -.97877f, 1.91614f, .03345f, .07195f, -.22899f, 1.40524f
    };
    float[] out = new float[9];
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 3; j++)
        for (int k = 0; k < 3; k++) out[3 * i + j] += xyz[3 * i + k] * daylight[3 * k + j];
      float sum = out[i * 3] + out[i * 3 + 1] + out[i * 3 + 2];
      if (sum < .7 || sum > 1.3) return fallback;
      for (int j = 0; j < 3; j++) out[3 * i + j] /= sum;
    }
    return out;
  }

  // A rolling low-pass chroma guide, computed once for each four sensor lines.
  int guideRow = -99;
  float[] guide;

  void clean(int x, int y, float[] v) {
    sample(x, y, v);
    int gy = y / 4, nx = (w + 3) / 4;
    if (guideRow != gy) {
      if (guide == null) guide = new float[(nx + 1) * 6];
      for (int j = 0; j < 2; j++)
        for (int i = 0; i <= nx; i++) {
          float r = 0, g = 0, b = 0;
          for (int dy = -2; dy < 2; dy++)
            for (int dx = -2; dx < 2; dx++) {
              int xx = Math.max(0, Math.min(w - 2, i * 4 - 2)) + dx + 2,
                  yy = Math.max(0, Math.min(h - 2, (gy + j) * 4 - 2)) + dy + 2;
              xx = Math.min((w - 2) & ~1, xx & ~1) + (xx & 1);
              yy = Math.min((h - 2) & ~1, yy & ~1) + (yy & 1);
              float a = at(xx, yy);
              int c = cfa[(yy & 1) * 2 + (xx & 1)];
              if (c == 0) r += a;
              else if (c == 1) g += a;
              else b += a;
            }
          int k = (j * (nx + 1) + i) * 3;
          guide[k] = r * .25f;
          guide[k + 1] = g * .125f;
          guide[k + 2] = b * .25f;
        }
      guideRow = gy;
    }
    float u = (x % 4 + .5f) / 4, t = (y % 4 + .5f) / 4;
    int i = x / 4 * 3, k = i + 3 * (nx + 1);
    float r = interp(i, k, u, t) * wb[0],
        g = interp(i + 1, k + 1, u, t),
        b = interp(i + 2, k + 2, u, t) * wb[2];
    float avg = (r + 2 * g + b) * .25f;
    float lum = (v[0] * wb[0] + 2 * v[1] + v[2] * wb[2]) * .25f;
    float flat = 1 / (1 + Math.abs(lum - avg) / (.012f + avg * .22f));
    float amount = .94f * flat;
    float delta = (lum - avg) * (.58f + .34f * lum / (lum + .08f));
    v[0] = Math.max(0, v[0] * (1 - amount) + amount * (r + delta) / wb[0]);
    v[1] = Math.max(0, v[1] * (1 - amount) + amount * (g + delta));
    v[2] = Math.max(0, v[2] * (1 - amount) + amount * (b + delta) / wb[2]);
  }

  float interp(int a, int b, float x, float y) {
    return (guide[a] * (1 - x) + guide[a + 3] * x) * (1 - y)
        + (guide[b] * (1 - x) + guide[b + 3] * x) * y;
  }

  final ByteBuffer data;
  final Map<Integer, Integer> tags = new HashMap<>();
  int width, height, x0, y0, w, h;
  int[] rows, cfa = new int[4];
  float[] black = new float[4], scale = new float[4], wb = {1, 1, 1};

  static void require(boolean ok) throws IOException {
    if (!ok) throw new IOException("Unsupported DNG layout");
  }

  int u16(int i) {
    return data.getShort(i) & 65535;
  }

  int[] values(int id, int max) throws IOException {
    Integer p = tags.get(id);
    if (p == null) return new int[0];
    int n = data.getInt(p + 4), type = u16(p + 2);
    int size = type == 1 ? 1 : type == 3 ? 2 : type == 4 ? 4 : 0;
    require(n >= 1 && n <= max && size != 0);
    int off = n * size > 4 ? data.getInt(p + 8) : p + 8;
    require(off >= 0 && off <= data.limit() - n * size);
    int[] r = new int[n];
    for (int k = 0; k < n; k++, off += size)
      r[k] = size == 1 ? (data.get(off) & 255) : size == 2 ? u16(off) : data.getInt(off);
    return r;
  }

  float[] numbers(int tag) throws IOException {
    Integer p = tags.get(tag);
    if (p == null) return new float[0];
    if (u16(p + 2) != 5) {
      int[] v = values(tag, 16);
      float[] out = new float[v.length];
      for (int i = 0; i < v.length; i++) out[i] = v[i];
      return out;
    }
    int n = data.getInt(p + 4), off = data.getInt(p + 8);
    require(n > 0 && n <= 16 && off >= 0 && off <= data.limit() - 8 * n);
    float[] a = new float[n];
    for (int i = 0; i < n; i++, off += 8) {
      long d = data.getInt(off + 4) & 0xffffffffL;
      require(d > 0);
      a[i] = (data.getInt(off) & 0xffffffffL) / (float) d;
    }
    return a;
  }

  int one(int tag, int fallback) throws IOException {
    int[] x = values(tag, 1);
    return x.length == 0 ? fallback : x[0];
  }

  void directory(int pos) throws IOException {
    require(pos >= 8 && pos <= data.limit() - 2);
    int count = u16(pos);
    require(count <= 1024 && pos + 2L + count * 12L <= data.limit());
    tags.clear();
    for (int i = 0; i < count; i++) {
      int p = pos + 2 + 12 * i;
      tags.put(u16(p), p);
    }
  }

  Bayer(ByteBuffer source) throws IOException {
    data = source.duplicate();
    require(data.limit() >= 16);
    int mark = data.getShort(0) & 65535;
    require(mark == 0x4949 || mark == 0x4d4d);
    data.order(mark == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    require(u16(2) == 42);
    directory(data.getInt(4));
    if (one(262, 0) != 32803) {
      for (int sub : values(330, 16)) {
        directory(sub);
        if (one(262, 0) == 32803) break;
      }
    }
    require(one(262, 0) == 32803 && one(259, 1) == 1 && one(258, 0) == 16 && one(277, 1) == 1);
    width = one(256, 0);
    height = one(257, 0);
    require(
        width >= 4
            && height >= 4
            && width <= 24000
            && height <= 24000
            && (long) width * height <= 150000000);
    int[] offsets = values(273, height), lengths = values(279, height);
    int per = one(278, height);
    if (per == -1) per = height;
    require(
        per > 0 && offsets.length == 1 + (height - 1) / per && lengths.length == offsets.length);
    rows = new int[height];
    for (int y = 0; y < height; y++) {
      int k = y / per;
      long end = offsets[k] + 2L * width * (y % per + 1);
      require(offsets[k] >= 0 && end <= data.limit() && end - offsets[k] <= lengths[k]);
      rows[y] = (int) end - 2 * width;
    }
    int[] area = values(50829, 4);
    w = width;
    h = height;
    if (area.length == 4) {
      y0 = area[0];
      x0 = area[1];
      require(
          x0 >= 0
              && y0 >= 0
              && area[2] <= height
              && area[3] <= width
              && area[2] > y0 + 2L
              && area[3] > x0 + 2L);
      w = area[3] - x0;
      h = area[2] - y0;
    }
    cfa = values(33422, 4);
    require(cfa.length == 4);
    require(
        (cfa[0] == 1 && cfa[3] == 1 && cfa[1] + cfa[2] == 2 && cfa[1] != 1)
            || (cfa[1] == 1 && cfa[2] == 1 && cfa[0] + cfa[3] == 2 && cfa[0] != 1));
    float[] blacks = numbers(50714), white = numbers(50717), neutral = numbers(50728);
    require(white.length > 0);
    for (int i = 0; i < 4; i++) {
      black[i] = blacks.length == 0 ? 0 : blacks[i % blacks.length];
      require(white[0] > black[i]);
      scale[i] = 1f / (white[0] - black[i]);
    }
    if (neutral.length == 3)
      for (int i = 0; i < 3; i++) if (neutral[i] > 0) wb[i] = Math.min(8, neutral[1] / neutral[i]);
    gainMaps();
  }

  float at(int x, int y) {
    if (x < 0) x = 1;
    if (x >= w) x = w - 2;
    if (y < 0) y = 1;
    if (y >= h) y = h - 2;
    int j = (y & 1) * 2 + (x & 1);
    return (maps == null ? 1 : maps[j].get(x, y))
        * Math.max(0, (u16(rows[y + y0] + 2 * (x + x0)) - black[j]) * scale[j]);
  }

  void sample(int x, int y, float[] rgb) {
    int i = (y & 1) * 2 + (x & 1), ch = cfa[i];
    rgb[ch] = at(x, y);
    float a = at(x - 1, y), b = at(x + 1, y), c = at(x, y - 1), d = at(x, y + 1);
    if (ch == 1) {
      rgb[cfa[i ^ 1]] = (a + b) * .5f;
      rgb[cfa[i ^ 2]] = (c + d) * .5f;
    } else {
      float dx = Math.abs(a - b), dy = Math.abs(c - d);
      rgb[1] = dx * 2 < dy ? (a + b) * .5f : dy * 2 < dx ? (c + d) * .5f : (a + b + c + d) * .25f;
      rgb[2 - ch] =
          (at(x - 1, y - 1) + at(x + 1, y - 1) + at(x - 1, y + 1) + at(x + 1, y + 1)) * .25f;
    }
  }

  // Robust, bounded exposure trim from sparse green samples on the original frame.
  // Use exactly the same grid for thumbnails, the editor and full-resolution prints.
  float[] balance() {
    double total = 0;
    int count = 0;
    float[] rgb = new float[3];
    for (int j = 0; j < 32; j++)
      for (int i = 0; i < 32; i++) {
        sample((2 * i + 1) * w / 64, (2 * j + 1) * h / 64, rgb);
        total += Math.log(Math.max(.012, Math.min(.92, rgb[1])));
        count++;
      }
    float trim =
        (float) Math.max(.72, Math.min(1.45, Math.exp((Math.log(.15) - total / count) * .30)));
    return new float[] {wb[0] * trim, wb[1] * trim, wb[2] * trim};
  }
}
