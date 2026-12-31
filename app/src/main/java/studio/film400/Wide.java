package studio.film400;

import android.graphics.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;

// RAW to RGB48. The camera samples and film response stay floating point through
// the last LUT interpolation. An on-disk raster limits peak Java heap usage.
final class Wide {
  interface Pixel {
    void at(int x, int y, float[] v);
  }

  static byte[] icc(Roll a) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (InputStream in = a.c.getAssets().open("sRGB.icc")) {
      Roll.copy(in, out);
    }
    return out.toByteArray();
  }

  static void write(Roll a, OutputStream out, boolean edge) throws IOException {
    byte[] profile = icc(a);
    if (!a.useRaw) {
      Bitmap b = a.render(8192);
      final Bitmap image = edge ? FilmFrame.add(b, a) : b;
      int w = image.getWidth(), h = image.getHeight();
      int[] px = new int[w];
      try {
        Tiff16.write(
            out,
            w,
            h,
            profile,
            (y, line) -> {
              image.getPixels(px, 0, w, 0, y, w, 1);
              for (int i = 0; i < w; i++)
                for (int j = 0; j < 3; j++)
                  line[3 * i + j] = (short) ((px[i] >> (16 - j * 8) & 255) * 257);
            });
      } finally {
        image.recycle();
      }
      return;
    }
    if (a.raw.external)
      CameraFile.plane(
          a.c,
          a.raw.uri,
          false,
          p -> {
            raw(
                a,
                out,
                p.w,
                p.h,
                new Negative(Raw.identity(), new float[] {1, 1, 1}, a.values),
                p::read,
                edge,
                profile);
            return null;
          });
    else
      a.raw.read(
          a.c,
          b -> {
            try {
              raw(
                  a,
                  out,
                  b.w,
                  b.h,
                  new Negative(b.camera(a.raw.matrix), b.balance(), a.values),
                  b::clean,
                  edge,
                  profile);
            } catch (IOException e) {
              throw new UncheckedIOException(e);
            }
            return null;
          });
  }

  static void raw(
      Roll a, OutputStream out, int sw, int sh, Negative n, Pixel src, boolean edge, byte[] profile)
      throws IOException {
    int[] v = Raw.finish(a.values, a.profile.equals("film"));
    Lut lut = a.lut();
    int angle = (a.raw.angle + a.rotate()) % 360;
    int w = angle % 180 == 0 ? sw : sh, h = angle % 180 == 0 ? sh : sw;
    int e = edge ? FilmFrame.edge(w, h) : 0;
    long bytes = (long) w * h * 6;
    if (bytes > 700000000) throw new IOException("原片尺寸过大");
    File scratch = File.createTempFile("print", ".rgb", a.c.getCacheDir());
    try (RandomAccessFile f = new RandomAccessFile(scratch, "rw")) {
      try {
        android.system.Os.posix_fallocate(f.getFD(), 0, bytes);
      } catch (android.system.ErrnoException ex) {
        throw new IOException("临时空间不足", ex);
      }
      ByteBuffer image =
          f.getChannel()
              .map(FileChannel.MapMode.READ_WRITE, 0, bytes)
              .order(ByteOrder.LITTLE_ENDIAN);
      Emulsion em = new Emulsion(sw, sh, Math.max(2, Math.min(sw, sh) / 225), a.id.hashCode() | 1);
      float[] rgb = new float[3];
      if (v[7] > 0)
        for (int j = 0; j < em.height; j++)
          for (int i = 0; i < em.width; i++) {
            src.at((int) ((i + .5) * sw / em.width), (int) ((j + .5) * sh / em.height), rgb);
            n.rgb(rgb);
            em.light[j * em.width + i] =
                Emulsion.bright(
                    Grade.clamp(rgb[0]) << 16 | Grade.clamp(rgb[1]) << 8 | Grade.clamp(rgb[2]));
          }
      if (v[7] > 0) em.blur();
      for (int y = 0; y < sh; y++)
        for (int x = 0; x < sw; x++) {
          src.at(x, y, rgb);
          n.rgb(rgb);
          float l = rgb[0] * .213f + rgb[1] * .715f + rgb[2] * .072f;
          float skin = Grade.skin(rgb[0], rgb[1], rgb[2], l, v[5]);
          rgb[0] += skin * 9;
          rgb[1] += skin * 4;
          rgb[2] += skin * 12;
          lut.applyFloat(rgb, v[0] * .01f);
          float glow = v[7] == 0 ? 0 : em.halo(x, y) * v[7] * .01f;
          float y1 = (rgb[0] + 2 * rgb[1] + rgb[2]) / 1020f;
          float grain =
              v[6] == 0
                  ? 0
                  : (em.random() + em.random() + em.random() - 1.5f)
                      * v[6]
                      * .23f
                      * (.22f + 3.12f * y1 * (1 - y1));
          int u = angle == 0 ? x : angle == 90 ? sh - 1 - y : angle == 180 ? sw - 1 - x : y;
          int t = angle == 0 ? y : angle == 90 ? x : angle == 180 ? sh - 1 - y : sw - 1 - x;
          if (a.mirror) {
            if (a.rotate() % 180 == 0) u = w - u - 1;
            else t = h - t - 1;
          }
          int index = (t * w + u) * 6;
          float mul = Optical.vignette((x + .5f) / sw, (y + .5f) / sh, v[8]);
          for (int c = 0; c < 3; c++) {
            float value =
                (rgb[c] + (255 - rgb[c]) * glow * (c == 0 ? .48f : c == 1 ? .255f : .145f) + grain)
                    * mul;
            image.putShort(
                index + c * 2, (short) Math.min(65535, Math.max(0, Math.round(value * 257))));
          }
        }
      int width = w + 2 * e, height = h + 2 * e;
      Bitmap stamp = null;
      if (edge) {
        float sc = Math.min(1, 1500f / Math.max(width, height));
        stamp =
            Bitmap.createBitmap(
                Math.round(width * sc), Math.round(height * sc), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(stamp);
        canvas.drawColor(FilmFrame.black);
        canvas.scale(sc, sc);
        FilmFrame.mark(canvas, width, height, e, a);
      }
      Bitmap border = stamp;
      int size = edge ? (int) Math.ceil(Superellipse.photoRadius(w, h)) : 0;
      int[] corner = edge ? FilmFrame.corner(w, h, size) : null;
      ShortBuffer samples = image.asShortBuffer();
      Tiff16.write(
          out,
          width,
          height,
          profile,
          (y, line) -> {
            if (edge)
              for (int x = 0; x < width; ) {
                if (x == e && y >= e && y < e + h) {
                  x += w;
                  continue;
                }
                int p =
                    border.getPixel(x * border.getWidth() / width, y * border.getHeight() / height);
                for (int c = 0; c < 3; c++)
                  line[x * 3 + c] = (short) ((p >> (16 - 8 * c) & 255) * 257);
                x++;
              }
            if (y >= e && y < h + e) {
              samples.position((y - e) * w * 3);
              samples.get(line, e * 3, w * 3);
              if (v[9] > 0) {
                int radius = Math.max(2, Math.min(w, h) / 250);
                for (int x = 0; x < w; x++) {
                  float alpha = Optical.blur(x / (float) w, (y - e) / (float) h, w, h, v);
                  if (alpha <= 0) continue;
                  for (int c = 0; c < 3; c++) {
                    int sum = 0;
                    for (int j = -1; j <= 1; j++)
                      for (int i = -1; i <= 1; i++) {
                        int dx = Math.max(0, Math.min(w - 1, x + radius * i)),
                            dy = Math.max(0, Math.min(h - 1, y - e + radius * j));
                        sum += samples.get(3 * (dy * w + dx) + c) & 65535;
                      }
                    int at = (x + e) * 3 + c;
                    line[at] =
                        (short) Math.round((line[at] & 65535) * (1 - alpha) + alpha * sum / 9);
                  }
                }
              }
              if (edge) Superellipse.maskRow(line, e, w, h, y - e, corner, size);
            }
          });
      if (border != null) border.recycle();
    } finally {
      scratch.delete();
    }
  }
}
