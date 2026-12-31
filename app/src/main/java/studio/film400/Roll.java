package studio.film400;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;

final class Roll {
  static final Uri MEDIA = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
  final Context c;
  final String id;
  final File file;
  final SharedPreferences prefs;
  long date;
  int angle, turns, frameNo;
  boolean star, mirror, hidden;
  String profile, name, dateStamp;

  String dateCode() {
    return dateStamp != null ? dateStamp : StampDate.date(date);
  }

  Raw raw;
  boolean useRaw;
  int[] values;

  Roll(Context context, String id) {
    c = context.getApplicationContext();
    this.id = id;
    file = new File(c.getFilesDir(), id + ".original");
    prefs = c.getSharedPreferences("roll", 0);
    dateStamp = prefs.getString(id + "stamp", null);
    date = prefs.getLong(id + "date", file.lastModified());
    angle = prefs.getInt(id + "angle", 0);
    star = prefs.getBoolean(id + "star", false);
    raw = Raw.find(prefs, id, angle);
    useRaw = raw != null && prefs.getBoolean(id + "useRaw", true);
    profile = prefs.getString(id + "lut", "film");
    name = prefs.getString(id + "name", id.startsWith("i") ? "导入照片" : "Film 400");
    turns = prefs.getInt(id + "turns", 0);
    mirror = prefs.getBoolean(id + "mirror", false);
    hidden = prefs.getBoolean(id + "hidden", false);
    frameNo = prefs.getInt(id + "frame", 0);
    values = Recipe.load(prefs, id);
  }

  void store() {
    SharedPreferences.Editor e =
        prefs
            .edit()
            .putLong(id + "date", date)
            .putString(id + "stamp", dateCode())
            .putInt(id + "angle", angle)
            .putBoolean(id + "star", star)
            .putString(id + "lut", profile)
            .putInt(id + "schema", 1)
            .putString(id + "name", name)
            .putInt(id + "turns", turns)
            .putBoolean(id + "mirror", mirror)
            .putBoolean(id + "hidden", hidden)
            .putInt(id + "frame", frameNo);
    if (raw != null) {
      raw.link(e, id);
      e.putBoolean(id + "useRaw", useRaw);
    }
    for (int i = 0; i < values.length; i++) e.putInt(id + "v" + i, values[i]);
    e.apply();
  }

  boolean legacy() {
    return id.startsWith("j");
  }

  Uri source() {
    return legacy()
        ? ContentUris.withAppendedId(MEDIA, Long.parseLong(id.substring(1)))
        : Uri.fromFile(file);
  }

  String originalName() {
    return raw == null || id.startsWith("i") ? name : CameraFile.name(c, raw.uri);
  }

  Uri original() {
    return raw != null ? raw.uri : source();
  }

  int rotate() {
    return (turns % 4 + 4) % 4 * 90;
  }

  Bitmap orient(Bitmap source, boolean release) {
    if (!mirror && rotate() == 0) return source;
    Matrix m = new Matrix();
    if (mirror) m.setScale(-1, 1);
    m.postRotate(rotate());
    Bitmap out = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), m, false);
    if (release && out != source) source.recycle();
    return out;
  }

  static synchronized int number(Context c) {
    SharedPreferences prefs = Recipe.studio(c);
    int n = prefs.getInt("frames", 0) + 1;
    prefs.edit().putInt("frames", n).apply();
    return n;
  }

  static Roll fresh(Context c, boolean imported) {
    Roll a = new Roll(c, (imported ? "i" : "s") + UUID.randomUUID());
    a.date = System.currentTimeMillis();
    a.values = Recipe.defaults(c);
    a.frameNo = number(c);
    return a;
  }

  static void copy(InputStream in, OutputStream out) throws IOException {
    if (in == null || out == null) throw new IOException("无法打开文件");
    byte[] buffer = new byte[65536];
    int n;
    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
  }

  static void write(File f, byte[] bytes) throws IOException {
    File tmp = new File(f.getPath() + ".part");
    try {
      try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tmp))) {
        o.write(bytes);
      }
      if (!tmp.renameTo(f)) throw new IOException("保存失败");
    } finally {
      tmp.delete();
    }
  }

  static synchronized String snapshot(Context c, Lut l) throws IOException {
    byte[] digest;
    try {
      digest = java.security.MessageDigest.getInstance("SHA-256").digest(l.data);
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IOException(ex);
    }
    String name = "lut" + l.n + "_" + new java.math.BigInteger(1, digest).toString(16);
    File f = new File(c.getFilesDir(), name);
    if (f.length() != l.data.length + 1) {
      byte[] table = new byte[l.data.length + 1];
      table[0] = (byte) l.n;
      System.arraycopy(l.data, 0, table, 1, l.data.length);
      write(f, table);
    }
    return name;
  }

  static final android.util.LruCache<String, Lut> builtins = new android.util.LruCache<>(6);

  private static volatile Lut standard;

  static Lut load(Context c, String name) throws IOException {
    if ("film".equals(name)) {
      if (standard == null) standard = Lut.read(c.getAssets().open("film.cube"));
      return standard;
    }
    if (Styles.index(name) > 0) {
      Lut cached = builtins.get(name);
      if (cached == null) {
        cached = Styles.builtIn(c, name);
        builtins.put(name, cached);
      }
      return cached;
    }
    if (!name.matches("lut[0-9]+_[0-9a-f]+")) throw new IOException("LUT 不可用");
    try (DataInputStream in = new DataInputStream(c.openFileInput(name))) {
      int n = in.readUnsignedByte();
      if (n < 2 || n > 65) throw new IOException();
      Lut l = new Lut(n);
      in.readFully(l.data);
      return l;
    }
  }

  Lut lut() throws IOException {
    return load(c, profile);
  }

  static List<Roll> list(Context c) {
    return list(c, false);
  }

  static List<Roll> list(Context c, boolean hidden) {
    List<Roll> all = new ArrayList<>();
    File[] files = c.getFilesDir().listFiles();
    if (files != null)
      for (File f : files)
        if (f.getName().endsWith(".original")) {
          Roll a = new Roll(c, f.getName().replace(".original", ""));
          if (a.hidden == hidden) {
            if (a.dateStamp == null && a.id.startsWith("i")) {
              File src =
                  a.raw != null && "file".equals(a.raw.uri.getScheme())
                      ? new File(a.raw.uri.getPath())
                      : a.file;
              a.dateStamp = Imprint.fromFile(src, a.date);
              a.prefs.edit().putString(a.id + "stamp", a.dateStamp).apply();
            }
            all.add(a);
          }
        }
    try (Cursor cur =
        c.getContentResolver()
            .query(
                MEDIA,
                new String[] {"_id", "date_added", "_display_name"},
                "relative_path=? AND _display_name LIKE ? AND is_pending=0",
                new String[] {"Pictures/Film400/", "Film400_%.jpg"},
                null)) {
      while (cur != null && cur.moveToNext()) {
        String key = "c" + cur.getLong(0);
        if (new File(c.getFilesDir(), key + ".original").exists()) continue;
        Roll r = new Roll(c, "j" + cur.getLong(0));
        r.date = cur.getLong(1) * 1000;
        r.name = cur.getString(2);
        if (r.hidden == hidden) all.add(r);
      }
    } catch (Exception ignored) {
    }
    Collections.sort(all, (a, b) -> Long.compare(b.date, a.date));
    for (int i = all.size() - 1; i >= 0; i--) {
      Roll a = all.get(i);
      if (a.frameNo == 0) {
        a.frameNo = number(c);
        a.prefs.edit().putInt(a.id + "frame", a.frameNo).apply();
      }
    }
    return all;
  }

  static Roll take(Context c, Uri u) throws IOException {
    Roll a = fresh(c, true);
    a.name = CameraFile.name(c, u);
    String ext = CameraFile.suffix(a.name);
    String mime = c.getContentResolver().getType(u);
    boolean isRaw =
        CameraFile.rawExt.contains(ext)
            || (mime != null && mime.toLowerCase(Locale.ROOT).contains("dng"));
    File tmp = new File(c.getFilesDir(), a.id + ".part");
    File negative = new File(c.getFilesDir(), a.id + "." + (ext.isEmpty() ? "dng" : ext));
    boolean success = false;
    try {
      try (InputStream in = c.getContentResolver().openInputStream(u);
          FileOutputStream out = new FileOutputStream(tmp)) {
        copy(in, out);
      }
      a.dateStamp = Imprint.fromFile(tmp, a.date);
      if (isRaw) {
        if (!tmp.renameTo(negative)) throw new IOException();
        a.raw = CameraFile.fromFile(negative);
        a.useRaw = true;
        Raw.Linear frame = a.raw.preview(c, 2048);
        Bitmap backup = frame.render(Grade.empty());
        try (FileOutputStream out = new FileOutputStream(tmp)) {
          if (!backup.compress(Bitmap.CompressFormat.JPEG, 96, out)) throw new IOException();
        } finally {
          backup.recycle();
        }
      } else {
        decode(ImageDecoder.createSource(tmp), 160).recycle();
      }
      a.profile = Styles.selected(c);
      if (!tmp.renameTo(a.file)) throw new IOException();
      a.store();
      success = true;
      return a;
    } finally {
      tmp.delete();
      if (!success && isRaw) negative.delete();
    }
  }

  static Bitmap decode(ImageDecoder.Source src, int side) throws IOException {
    return ImageDecoder.decodeBitmap(
        src,
        (d, info, s) -> {
          int w = info.getSize().getWidth(), h = info.getSize().getHeight();
          double scale =
              Math.min(
                  1,
                  Math.min(
                      (double) side / Math.max(w, h),
                      Math.sqrt(
                          Math.min(24000000, Runtime.getRuntime().maxMemory() / 15)
                              / (double) w
                              / h)));
          d.setTargetSize(
              Math.max(1, (int) Math.round(w * scale)), Math.max(1, (int) Math.round(h * scale)));
          d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
          d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
          d.setMutableRequired(true);
        });
  }

  Bitmap read(int side) throws IOException {
    Bitmap b =
        decode(
            legacy()
                ? ImageDecoder.createSource(c.getContentResolver(), source())
                : ImageDecoder.createSource(file),
            side);
    return Raw.rotate(b, angle);
  }

  Bitmap render(int side) throws IOException {
    Bitmap src;
    int[] params = values;
    if (useRaw) {
      src = (side <= 2200 ? raw.preview(c, side).render(params) : raw.full(c, params));
      params = Raw.finish(params, profile.equals("film"));
    } else src = read(side);
    return orient(process(src, lut(), params, id.hashCode()), true);
  }

  Bitmap thumbnail(int side) throws IOException {
    if (useRaw)
      try {
        return render(side);
      } catch (Exception ignored) {
      }
    return orient(process(read(side), lut(), values, id.hashCode()), true);
  }

  static Bitmap process(Bitmap b, Lut l, int[] v, int seed) {
    int w = b.getWidth(), h = b.getHeight();
    Emulsion em = new Emulsion(w, h, Math.max(2, Math.min(w, h) / 225), seed | 1);
    if (v[7] > 0) {
      Bitmap tiny = Bitmap.createScaledBitmap(b, em.width, em.height, true);
      int[] bins = new int[em.light.length];
      tiny.getPixels(bins, 0, em.width, 0, 0, em.width, em.height);
      for (int i = 0; i < bins.length; i++) em.light[i] = Emulsion.bright(bins[i]);
      if (tiny != b) tiny.recycle();
      em.blur();
    }
    int[] block = new int[w * 32];
    for (int y = 0; y < h; y += 32) {
      int rows = Math.min(32, h - y);
      b.getPixels(block, 0, w, 0, y, w, rows);
      Grade.adjust(block, v);
      if (v[0] > 0) l.apply(block, v[0] / 100f);
      if (v[6] + v[7] > 0) em.finish(block, w, y, rows, v[6] / 100f, v[7] / 100f);
      b.setPixels(block, 0, w, 0, y, w, rows);
    }
    if (v.length > 8) Optical.apply(b, v);
    return b;
  }
}
