package studio.film400;

import android.app.ProgressDialog;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class Backup {
  static final int CODE = 63;

  static void pick(Main a) {
    a.startActivityForResult(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_TITLE, "Film400_" + System.currentTimeMillis() + ".zip"),
        CODE);
  }

  static void add(ZipOutputStream zip, String name, InputStream input) throws IOException {
    try (InputStream in = input) {
      zip.putNextEntry(new ZipEntry(name));
      Roll.copy(in, zip);
      zip.closeEntry();
    }
  }

  static void write(Main a, Uri dest) {
    ProgressDialog dialog = new ProgressDialog(a);
    dialog.setMessage("正在备份灯箱…");
    dialog.setCancelable(false);
    dialog.show();
    a.worker.execute(
        () -> {
          int missing = 0, count = 0;
          try {
            ContentResolver cr = a.getContentResolver();
            List<Roll> photos = Roll.list(a);
            try (ZipOutputStream zip =
                new ZipOutputStream(new BufferedOutputStream(cr.openOutputStream(dest, "wt")))) {
              zip.setLevel(1);
              HashSet<String> profiles = new HashSet<>();
              add(zip, "film.cube", a.getAssets().open("film.cube"));
              for (Roll photo : photos) {
                String dir = Kit.number("%04d/", ++count);
                String ext = CameraFile.suffix(photo.name);
                if (ext.isEmpty() || photo.raw != null || !photo.id.startsWith("i")) ext = "jpg";
                add(zip, dir + "photo." + ext, cr.openInputStream(photo.source()));
                JSONObject data =
                    new JSONObject()
                        .put("name", photo.name)
                        .put("date", photo.date)
                        .put("stamp", photo.dateCode())
                        .put("profileName", Styles.name(a, photo.profile))
                        .put("mirror", photo.mirror)
                        .put("angle", photo.angle)
                        .put("turns", photo.turns)
                        .put("star", photo.star)
                        .put("frame", photo.frameNo)
                        .put("profile", photo.profile)
                        .put("useRaw", photo.useRaw)
                        .put("values", new JSONArray(photo.values));
                if (photo.raw != null) {
                  Raw raw = photo.raw;
                  String suffix = CameraFile.suffix(photo.originalName());
                  data.put("rawAngle", raw.angle).put("matrix", new JSONArray(raw.matrix));
                  InputStream in = null;
                  try {
                    in = cr.openInputStream(raw.uri);
                  } catch (IOException | SecurityException e) {
                  }
                  if (in == null) {
                    missing++;
                    data.put("missingRaw", true);
                  } else add(zip, dir + "negative." + (suffix.isEmpty() ? "dng" : suffix), in);
                }
                if (!photo.profile.equals("film") && profiles.add(photo.profile)) {
                  Lut lut = Roll.load(a, photo.profile);
                  zip.putNextEntry(new ZipEntry("profiles/" + photo.profile));
                  zip.write(lut.n);
                  zip.write(lut.data);
                  zip.closeEntry();
                }
                add(
                    zip,
                    dir + "recipe.json",
                    new ByteArrayInputStream(
                        data.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
              }
            }
            String result =
                "已备份 " + count + " 帧" + (missing == 0 ? "" : "，其中 " + missing + " 份 RAW 缺失");
            a.ui.post(
                () -> {
                  if (!a.isDestroyed()) {
                    dialog.dismiss();
                    a.msg(result);
                  }
                });
          } catch (Exception | OutOfMemoryError e) {
            a.ui.post(
                () -> {
                  if (!a.isDestroyed()) {
                    dialog.dismiss();
                    a.msg("备份未完成，请检查原片和可用空间");
                  }
                });
          }
        });
  }
}
