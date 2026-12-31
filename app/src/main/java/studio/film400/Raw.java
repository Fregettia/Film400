package studio.film400;

import android.content.*;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.Image;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;

final class Raw {
  final Uri uri;
  boolean external;
  final float[] matrix;
  final int angle;

  Raw(Uri u, float[] m, int a) {
    uri = u;
    matrix = m;
    angle = a;
  }

  static float[] identity() {
    return new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1};
  }

  static Raw save(
      Context c, CameraCharacteristics camera, TotalCaptureResult result, Image image, int angle)
      throws IOException {
    Long time = result.get(CaptureResult.SENSOR_TIMESTAMP);
    if (time == null || time != image.getTimestamp()) throw new IOException("Unmatched capture");
    float[] m = identity();
    ColorSpaceTransform transform = result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM);
    if (transform != null)
      for (int i = 0; i < 9; i++) {
        float value = transform.getElement(i % 3, i / 3).floatValue();
        if (!Float.isFinite(value) || Math.abs(value) > 16) {
          m = identity();
          break;
        }
        m[i] = value;
      }
    ContentResolver cr = c.getContentResolver();
    ContentValues values = new ContentValues();
    values.put("_display_name", "Film400_" + System.currentTimeMillis() + ".dng");
    values.put("relative_path", "Pictures/Film400");
    values.put("mime_type", "image/x-adobe-dng");
    values.put("is_pending", 1);
    Uri u = cr.insert(Roll.MEDIA, values);
    if (u == null) throw new IOException();
    boolean saved = false;
    try {
      try (OutputStream out = cr.openOutputStream(u);
          DngCreator d = new DngCreator(camera, result)) {
        d.setOrientation(angle == 90 ? 6 : angle == 270 ? 8 : angle == 180 ? 3 : 1);
        d.writeImage(out, image);
      }
      values.clear();
      values.put("is_pending", 0);
      if (cr.update(u, values, null, null) < 1) throw new IOException();
      saved = true;
      return new Raw(u, m, angle);
    } finally {
      if (!saved) cr.delete(u, null, null);
    }
  }

  void link(SharedPreferences.Editor e, String id) {
    e.putString(id + "dng", uri.toString())
        .putInt(id + "rawAngle", angle)
        .putBoolean(id + "external", external);
    for (int i = 0; i < 9; i++) e.putFloat(id + "m" + i, matrix[i]);
  }

  static Raw find(SharedPreferences prefs, String id, int angle) {
    String u = prefs.getString(id + "dng", null);
    if (u == null) return null;
    float[] m = identity();
    for (int i = 0; i < 9; i++) m[i] = prefs.getFloat(id + "m" + i, m[i]);
    Raw a = new Raw(Uri.parse(u), m, prefs.getInt(id + "rawAngle", angle));
    a.external = prefs.getBoolean(id + "external", false);
    return a;
  }

  // A preview caches linear RGB, never the embedded JPEG.
  static class Linear {
    final int width, height;
    final float[] rgb, gain, m;
    final int rotation;

    Linear(int w, int h, float[] wb, float[] matrix, int angle) {
      width = w;
      height = h;
      rgb = new float[w * h * 3];
      gain = wb;
      m = matrix;
      rotation = angle;
    }

    Bitmap render(int[] v) {
      Negative n = new Negative(m, gain, v);
      Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
      int[] line = new int[width];
      int i = 0;
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++, i += 3) line[x] = n.pixel(rgb[i], rgb[i + 1], rgb[i + 2]);
        b.setPixels(line, 0, width, 0, y, width, 1);
      }
      return rotate(b, rotation);
    }
  }

  static Bitmap rotate(Bitmap b, int angle) {
    if (angle == 0) return b;
    Matrix m = new Matrix();
    m.postRotate(angle);
    Bitmap out = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, false);
    if (b != out) b.recycle();
    return out;
  }

  interface Use<T> {
    T run(Bayer b);
  }

  <T> T read(Context c, Use<T> action) throws IOException {
    try (ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(uri, "r")) {
      if (fd == null) throw new IOException();
      try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
        FileChannel ch = in.getChannel();
        long len = ch.size();
        if (len < 16 || len > 400000000L) throw new IOException();
        return action.run(new Bayer(ch.map(FileChannel.MapMode.READ_ONLY, 0, len)));
      }
    }
  }

  Linear preview(Context c, int side) throws IOException {
    if (external) return CameraFile.preview(c, uri, side);
    return read(
        c,
        b -> {
          float factor = Math.max(1, Math.max(b.w, b.h) / (float) side);
          Linear p =
              new Linear(
                  Math.max(1, (int) (b.w / factor)),
                  Math.max(1, (int) (b.h / factor)),
                  b.balance(),
                  b.camera(matrix),
                  angle);
          float[] t = new float[3];
          int i = 0;
          for (int y = 0; y < p.height; y++)
            for (int x = 0; x < p.width; x++) {
              b.clean((int) ((x + .5f) * factor), (int) ((y + .5f) * factor), t);
              p.rgb[i++] = t[0];
              p.rgb[i++] = t[1];
              p.rgb[i++] = t[2];
            }
          return p;
        });
  }

  Bitmap full(Context c, int[] v) throws IOException {
    if (external) return CameraFile.full(c, uri, v);
    return read(
        c,
        b -> {
          int step = 1;
          while ((long) b.w * b.h / step / step
              > Math.min(24000000L, Runtime.getRuntime().maxMemory() / 14)) step++;
          int w = b.w / step, h = b.h / step;
          Bitmap dst = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
          int[] row = new int[w];
          float[] t = new float[3];
          Negative n = new Negative(b.camera(matrix), b.balance(), v);
          for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
              b.clean(x * step + step / 2, y * step + step / 2, t);
              row[x] = n.pixel(t[0], t[1], t[2]);
            }
            dst.setPixels(row, 0, w, 0, y, w, 1);
          }
          return rotate(dst, angle);
        });
  }

  static int[] finish(int[] values, boolean builtin) {
    int[] v = values.clone();
    Arrays.fill(v, 1, 5, 0);
    if (builtin) v[0] = Math.round(v[0] * .52f);
    v[6] = Math.round(v[6] * .50f);
    return v;
  }
}
