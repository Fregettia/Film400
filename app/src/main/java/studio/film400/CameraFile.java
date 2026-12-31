package studio.film400;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;

// File decoders are only invoked on local copies selected by the user.
final class CameraFile {
  static final String[] extensions = {
    "dng", "nef", "nrw", "raf", "arw", "cr2", "cr3", "orf", "rw2", "srw", "pef", "raw", "3fr",
    "iiq", "rwl", "dcr"
  };
  static final Set<String> rawExt = new HashSet<>(Arrays.asList(extensions));

  static String name(Context c, Uri u) {
    if ("file".equals(u.getScheme())) return u.getLastPathSegment();
    try (Cursor cur =
        c.getContentResolver().query(u, new String[] {"_display_name"}, null, null, null)) {
      if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
    } catch (Exception ignored) {
    }
    return "Photo";
  }

  static String suffix(String n) {
    int at = n.lastIndexOf('.');
    String x = at < 0 ? "" : n.substring(at + 1).toLowerCase(Locale.ROOT);
    return x.matches("[a-z0-9]{1,6}") ? x : "";
  }

  static int orientation(int exif) {
    switch (exif) {
      case 6:
        return 90;
      case 3:
        return 180;
      case 8:
        return 270;
      default:
        return 0;
    }
  }

  static Raw fromFile(File f) throws IOException {
    try (FileInputStream in = new FileInputStream(f)) {
      FileChannel ch = in.getChannel();
      long len = ch.size();
      if (len < 16 || len > 512000000L) throw new IOException("RAW 大小不支持");
      ByteBuffer head = ByteBuffer.allocate(4);
      ch.read(head);
      int magic = head.getInt(0);
      if (magic == 0x49492a00 || magic == 0x4d4d002a) {
        try {
          Bayer b = new Bayer(ch.map(FileChannel.MapMode.READ_ONLY, 0, len));
          if (b.tags.containsKey(50706)) {
            int rot = orientation(b.one(274, 1));
            return new Raw(Uri.fromFile(f), Raw.identity(), rot);
          }
        } catch (Exception ignored) {
        }
      }
    }
    Raw raw = new Raw(Uri.fromFile(f), Raw.identity(), 0);
    raw.external = true;
    return raw;
  }

  static native int[] decode(String source, String output, boolean small);

  interface Process<T> {
    T run(Plane plane) throws IOException;
  }

  static final class Plane {
    final int w, h;
    final ByteBuffer samples;
    final float trim;

    Plane(ByteBuffer b, int w, int h) {
      this.w = w;
      this.h = h;
      samples = b.order(ByteOrder.LITTLE_ENDIAN);
      double sum = 0;
      for (int y = 0; y < 32; y++)
        for (int x = 0; x < 32; x++) {
          float g = at((2 * x + 1) * w / 64, (2 * y + 1) * h / 64, 1);
          sum += Math.log(Math.max(.01, Math.min(.92, g)));
        }
      trim = (float) Math.max(.68, Math.min(2, Math.exp(.42 * (Math.log(.15) - sum / 1024))));
    }

    float at(int x, int y, int i) {
      return (samples.getShort((y * w + x) * 6 + 2 * i) & 65535) / 65535f;
    }

    void read(int x, int y, float[] v) {
      for (int i = 0; i < 3; i++) v[i] = at(x, y, i) * trim;
    }
  }

  static synchronized <T> T plane(Context context, Uri uri, boolean small, Process<T> use)
      throws IOException {
    if (!"file".equals(uri.getScheme())) throw new IOException("需要本地 RAW");
    File src = new File(uri.getPath());
    if (!src.getCanonicalFile().getParentFile().equals(context.getFilesDir().getCanonicalFile()))
      throw new IOException();
    try {
      System.loadLibrary("filmraw");
    } catch (LinkageError e) {
      throw new IOException("此架构未包含 RAW 解码器", e);
    }
    File cache = File.createTempFile("linear-", ".rgb", context.getCacheDir());
    try {
      int[] size = decode(src.getAbsolutePath(), cache.getAbsolutePath(), small);
      if (size == null || cache.length() != 6L * size[0] * size[1])
        throw new IOException("暂不支持此 RAW 编码");
      try (FileInputStream in = new FileInputStream(cache)) {
        return use.run(
            new Plane(
                in.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, cache.length()),
                size[0],
                size[1]));
      }
    } finally {
      cache.delete();
    }
  }

  static Raw.Linear preview(Context c, Uri u, int side) throws IOException {
    return plane(
        c,
        u,
        true,
        b -> {
          float step = Math.max(1, Math.max(b.w, b.h) / (float) side);
          Raw.Linear p =
              new Raw.Linear(
                  Math.max(1, (int) (b.w / step)),
                  Math.max(1, (int) (b.h / step)),
                  new float[] {1, 1, 1},
                  Raw.identity(),
                  0);
          float[] t = new float[3];
          int j = 0;
          for (int y = 0; y < p.height; y++)
            for (int x = 0; x < p.width; x++) {
              b.read((int) ((x + .5f) * step), (int) ((y + .5f) * step), t);
              p.rgb[j++] = t[0];
              p.rgb[j++] = t[1];
              p.rgb[j++] = t[2];
            }
          return p;
        });
  }

  static android.graphics.Bitmap full(Context c, Uri u, int[] values) throws IOException {
    return plane(
        c,
        u,
        false,
        p -> {
          int step = 1;
          while ((long) p.w * p.h / step / step
              > Math.min(24000000L, Runtime.getRuntime().maxMemory() / 14)) step++;
          int w = p.w / step, h = p.h / step;
          android.graphics.Bitmap dst =
              android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
          int[] row = new int[w];
          float[] sample = new float[3];
          Negative n = new Negative(Raw.identity(), new float[] {1, 1, 1}, values);
          for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
              p.read(x * step + step / 2, y * step + step / 2, sample);
              row[x] = n.pixel(sample[0], sample[1], sample[2]);
            }
            dst.setPixels(row, 0, w, 0, y, w, 1);
          }
          return dst;
        });
  }
}
