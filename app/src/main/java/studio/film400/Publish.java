package studio.film400;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.heifwriter.HeifWriter;
import java.io.*;
import java.util.*;

final class Publish {
  static final String[] types = {"image/jpeg", "image/heic", "image/tiff"};
  static final String[] suffix = {".jpg", ".heic", ".tif"};

  interface Writer {
    void write(OutputStream out) throws Exception;
  }

  static Uri put(Context c, String name, int format, Writer task) throws Exception {
    ContentResolver cr = c.getContentResolver();
    ContentValues v = new ContentValues();
    v.put("_display_name", name + suffix[format]);
    v.put("mime_type", types[format]);
    v.put("relative_path", format == 2 ? "Download/Film400" : "Pictures/Film400");
    v.put("is_pending", 1);
    Uri u = cr.insert(format == 2 ? MediaStore.Downloads.EXTERNAL_CONTENT_URI : Roll.MEDIA, v);
    boolean success = false;
    if (u == null) throw new IOException("无权创建文件");
    try {
      try (OutputStream out = new BufferedOutputStream(cr.openOutputStream(u), 131072)) {
        task.write(out);
      }
      v.clear();
      v.put("is_pending", 0);
      if (cr.update(u, v, null, null) < 1) throw new IOException();
      success = true;
      return u;
    } finally {
      if (!success) cr.delete(u, null, null);
    }
  }

  static void heif(Context c, Bitmap bitmap, int q, OutputStream out) throws Exception {
    File tmp = File.createTempFile("film", ".heic", c.getCacheDir());
    try {
      int width = bitmap.getWidth(), height = bitmap.getHeight();
      // Feed planes directly so large framed images never need a full-size GPU texture.
      int w = (width + 1) & ~1, h = (height + 1) & ~1;
      try (HeifWriter heif =
          new HeifWriter.Builder(tmp.getAbsolutePath(), w, h, HeifWriter.INPUT_MODE_BUFFER)
              .setQuality(q)
              .setGridEnabled(true)
              .build()) {
        heif.start();
        byte[] yuv = new byte[w * h * 3 / 2];
        int[] row = new int[2 * w];
        for (int y = 0; y < h; y += 2) {
          int count = Math.min(2, height - y);
          bitmap.getPixels(row, 0, w, 0, y, width, count);
          Planar420.extend(row, w, width, count);
          Planar420.rows(row, yuv, w, h, y);
        }
        heif.addYuvBuffer(ImageFormat.YUV_420_888, yuv);
        heif.stop(60000);
      }
      if (tmp.length() < 128) throw new IOException("HEIF 编码失败");
      try (InputStream in = new FileInputStream(tmp)) {
        Roll.copy(in, out);
      }
    } finally {
      tmp.delete();
    }
  }

  static Uri frame(Roll a, int format, int quality, boolean edge) throws Exception {
    return put(
        a.c,
        "Print_" + System.currentTimeMillis(),
        format,
        out -> {
          if (format == 2) {
            Wide.write(a, out, edge);
            return;
          }
          Bitmap b = a.render(8192);
          if (edge) b = FilmFrame.add(b, a);
          try {
            if (format == 1) heif(a.c, b, quality, out);
            else if (!b.compress(Bitmap.CompressFormat.JPEG, quality, out)) throw new IOException();
          } finally {
            b.recycle();
          }
        });
  }

  static Uri sheet(Context c, List<Roll> list) throws Exception {
    if (list.size() > 60) throw new IOException("每张印样最多 60 帧");
    return put(
        c,
        "Contact_" + System.currentTimeMillis(),
        0,
        out -> {
          int cols = Math.min(5, Math.max(2, (int) Math.ceil(Math.sqrt(list.size() * .85)))),
              rows = (list.size() + cols - 1) / cols;
          int cell = Math.min(900, Math.min(3000 / cols, 4600 / rows)),
              w = cols * cell + 120,
              h = rows * cell + 240;
          Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
          Canvas canvas = new Canvas(b);
          canvas.drawColor(0xfff4f0e6);
          Paint p = new Paint(3);
          p.setColor(Kit.ink);
          p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
          p.setTextSize(56);
          canvas.drawText("FILM 400", 70, 92, p);
          p.setTextAlign(Paint.Align.RIGHT);
          p.setTextSize(32);
          p.setTypeface(Typeface.MONOSPACE);
          canvas.drawText(
              "CONTACT SHEET   /   " + String.format(Locale.US, "%02d", list.size()),
              w - 70,
              90,
              p);
          canvas.drawRect(70, 122, w - 70, 125, p);
          int i = 0;
          for (Roll a : list) {
            Bitmap photo = FilmFrame.add(a.thumbnail(cell), a);
            float sc = (cell - 24f) / Math.max(photo.getWidth(), photo.getHeight()),
                x = 60 + cell * (i % cols + .5f),
                y = 146 + cell * (i / cols + .5f);
            float dw = photo.getWidth() * sc / 2, dh = photo.getHeight() * sc / 2;
            canvas.drawBitmap(photo, null, new RectF(x - dw, y - dh, x + dw, y + dh), p);
            photo.recycle();
            i++;
          }
          p.setTextSize(27);
          canvas.drawText(
              new java.text.SimpleDateFormat("yyyy.MM.dd", Locale.US).format(new Date()),
              w - 70,
              h - 32,
              p);
          if (!b.compress(Bitmap.CompressFormat.JPEG, 97, out)) throw new IOException();
          b.recycle();
        });
  }
}
