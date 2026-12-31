package studio.film400;

import android.media.ExifInterface;
import java.io.*;

final class Meta {
  static void describe(Sheet s, Roll a) {
    try (android.os.ParcelFileDescriptor fd =
        a.c.getContentResolver().openFileDescriptor(a.original(), "r")) {
      if (fd == null) throw new IOException();
      long size = fd.getStatSize();
      if (size > 0) s.value("原片大小", Kit.number("%.1f MB", size / 1048576.));
      ExifInterface ex = new ExifInterface(fd.getFileDescriptor());
      String camera = ex.getAttribute(ExifInterface.TAG_MODEL),
          iso = ex.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS),
          when = ex.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
      if (camera != null) s.value("相机", camera);
      if (when != null) s.value("拍摄时间", when);
      int w = ex.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0),
          h = ex.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0);
      if (w * h > 0) s.value("像素", w + " × " + h + " · " + Kit.number("%.1f MP", w * h / 1000000.));
      double sec = ex.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0),
          f = ex.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0),
          fl = ex.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0);
      if (iso != null) s.value("感光度", "ISO " + iso);
      if (sec > 0)
        s.value("快门", sec < .5 ? "1/" + Math.round(1 / sec) + " s" : Kit.number("%.2f s", sec));
      if (f > 0) s.value("光圈", Kit.number("ƒ/%.1f", f));
      if (fl > 0) s.value("焦距", Kit.number("%.1f mm", fl));
      float[] gps = new float[2];
      s.value("位置", ex.getLatLong(gps) ? Kit.number("%.4f, %.4f", gps[0], gps[1]) : "未记录");
    } catch (Exception e) {
      s.note("没有更多可读的拍摄信息。");
    }
  }
}
