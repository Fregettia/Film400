package studio.film400;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.ExecutorService;

final class LookPicker {
  static final int PICK = 71;

  interface Listener {
    void apply(String id, Lut lut, int strength);
  }

  final Kit k;
  final Activity a;
  final Listener listener;
  final ExecutorService worker;
  final String original;
  final int originalPower;
  final Lut first;
  final Table table;
  final int[] settings;
  final Map<String, Integer> powers = new HashMap<>();
  Bitmap photo;
  Runnable onClose;
  final Dialog dialog;
  final TextView built, mine, hint, number, manage;
  final HorizontalScrollView scroll;
  final LinearLayout cards;
  final SeekBar seek;
  final Map<String, View> tiles = new LinkedHashMap<>();
  String selected;
  Lut lut;
  int strength, request;
  volatile int generation;
  boolean library, importing;

  LookPicker(
      Kit k,
      ExecutorService worker,
      String id,
      Lut current,
      int value,
      Table table,
      Listener change) {
    this.k = k;
    a = k.c;
    this.worker = worker;
    listener = change;
    this.table = table;
    powers.put(id, value);
    settings = table == null ? null : table.edit.values.clone();
    if (table != null) {
      Bitmap ref = table.reference;
      Raw.Linear source = table.linear;
      Roll roll = table.edit;
      worker.execute(
          () -> {
            try {
              Bitmap input = source == null ? ref : roll.orient(source.render(settings), true);
              int w = 192, h = 132;
              Bitmap dest = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
              float sc = Math.max(w / (float) input.getWidth(), h / (float) input.getHeight());
              float x = (w - input.getWidth() * sc) / 2, y = (h - input.getHeight() * sc) / 2;
              new Canvas(dest).drawBitmap(input, null, new RectF(x, y, w - x, h - y), new Paint(3));
              photo = dest;
              if (input != ref) input.recycle();
            } catch (Exception | OutOfMemoryError ignored) {
            }
          });
    }
    original = selected = id;
    first = lut = current;
    originalPower = strength = value;
    dialog = new Dialog(a, android.R.style.Theme_Material_Dialog_NoActionBar);
    LinearLayout body = k.line(true);
    k.pad(body, 14, 12);
    body.setBackground(k.shape(k.bg, 24));
    LinearLayout header = k.line(false);
    body.addView(header, -1, k.d(40));
    built = k.title("预设", 15, k.fg);
    mine = k.title("我的 LUT", 14, k.fg);
    header.addView(built, k.d(52), k.d(34));
    header.addView(mine, k.d(74), k.d(34));
    built.setOnClickListener(v -> show(false));
    mine.setOnClickListener(v -> show(true));
    k.stretch(header, new Space(a), 1);
    TextView plus = k.pill("＋ 导入", k.fg, k.soft, 13, v -> pick());
    k.pad(plus, 7, 0);
    header.addView(plus, -2, k.d(34));
    k.gap(header, 6);
    TextView done = k.pill("完成", k.light ? Kit.snow : Kit.ink, k.accent, 13, v -> dialog.dismiss());
    k.pad(done, 8, 0);
    header.addView(done, -2, k.d(34));
    k.gap(body, 10);
    scroll = new HorizontalScrollView(a);
    scroll.setHorizontalScrollBarEnabled(false);
    cards = k.line(false);
    scroll.addView(cards, -2, -1);
    body.addView(scroll, -1, k.d(91));
    LinearLayout detail = k.line(false);
    body.addView(detail, -1, k.d(41));
    hint = k.title("", 13, k.fg);
    hint.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    hint.setSingleLine();
    hint.setEllipsize(TextUtils.TruncateAt.END);
    k.stretch(detail, hint, 1);
    manage = k.title("管理", 13, k.accent);
    detail.addView(manage, k.d(48), -1);
    manage.setOnClickListener(v -> manage(selected));
    TextView undo = k.title("还原", 13, k.secondary);
    detail.addView(undo, k.d(46), -1);
    undo.setOnClickListener(
        v -> {
          request++;
          apply(original, first, originalPower);
          show(Styles.index(original) < 0);
        });
    LinearLayout row = k.line(false);
    body.addView(row, -1, k.d(40));
    row.addView(k.title("强度", 13, k.fg), k.d(38), -1);
    seek = new SeekBar(a);
    seek.setContentDescription("LUT 强度");
    seek.setMax(100);
    android.content.res.ColorStateList tint = android.content.res.ColorStateList.valueOf(k.accent);
    seek.setThumbTintList(tint);
    seek.setProgressTintList(tint);
    k.stretch(row, seek, 1);
    number = k.title("", 13, k.fg);
    row.addView(number, k.d(50), -1);
    seek.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {}

          public void onProgressChanged(SeekBar b, int n, boolean user) {
            if (user) {
              strength = n;
              powers.put(selected, n);
              number.setText(n + "%");
              listener.apply(selected, lut, n);
            }
          }
        });
    dialog.setContentView(body);
    Window win = dialog.getWindow();
    win.setGravity(Gravity.BOTTOM);
    win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    win.setDimAmount(0f);
    WindowManager.LayoutParams params = win.getAttributes();
    params.y = k.d(10);
    win.setAttributes(params);
    dialog.setOnDismissListener(
        q -> {
          generation++;
          request++;
          if (onClose != null) onClose.run();
        });
    dialog.show();
    win.setLayout(Math.min(k.d(490), a.getWindow().getDecorView().getWidth() - k.d(18)), -2);
    show(Styles.index(id) < 0);
  }

  void pick() {
    if (importing) return;
    a.startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
        PICK);
  }

  void receive(Intent data) {
    LinkedHashSet<Uri> uris = new LinkedHashSet<>();
    if (data.getData() != null) uris.add(data.getData());
    ClipData items = data.getClipData();
    if (items != null)
      for (int i = 0; i < items.getItemCount(); i++) uris.add(items.getItemAt(i).getUri());
    if (uris.isEmpty()) return;
    importing = true;
    hint.setText("正在读取 " + uris.size() + " 个文件…");
    worker.execute(
        () -> {
          LinkedHashSet<String> success = new LinkedHashSet<>();
          int bad = 0;
          for (Uri u : uris)
            try {
              String name = CameraFile.name(a, u);
              success.add(Styles.add(a, a.getContentResolver().openInputStream(u), name));
            } catch (Exception | OutOfMemoryError e) {
              bad++;
            }
          String msg =
              success.isEmpty()
                  ? "未导入，请选择 2–65 阶标准 3D .cube"
                  : "已载入 " + success.size() + " 款" + (bad == 0 ? "" : "，跳过 " + bad + " 个无效文件");
          a.runOnUiThread(
              () -> {
                importing = false;
                if (a.isDestroyed()) return;
                Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
                if (!dialog.isShowing()) return;
                if (!success.isEmpty()) {
                  show(true);
                  String imported = success.iterator().next();
                  choose(imported);
                  View tile = tiles.get(imported);
                  if (tile != null) scroll.post(() -> scroll.scrollTo(tile.getLeft(), 0));
                } else paint();
              });
        });
  }

  void manage(String id) {
    if (Styles.index(id) >= 0) return;
    EditText input = new EditText(a);
    input.setPadding(k.d(20), k.d(13), k.d(20), k.d(12));
    input.setText(Styles.name(a, id));
    input.setSingleLine();
    input.selectAll();
    input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(48)});
    new AlertDialog.Builder(a)
        .setTitle("管理 LUT")
        .setView(input)
        .setMessage("从列表移除不会改变已拍摄的照片。")
        .setPositiveButton(
            "改名",
            (q, i) -> {
              String n = input.getText().toString().trim();
              if (!n.isEmpty()) {
                k.prefs.edit().putString("name." + id, n).apply();
                show(true);
                if (selected.equals(id)) listener.apply(id, lut, strength);
              }
            })
        .setNegativeButton("取消", null)
        .setNeutralButton(
            "移出列表",
            (q, i) -> {
              Styles.remove(a, id);
              show(true);
              if (selected.equals(id)) choose("film");
            })
        .show();
  }

  void show(boolean custom) {
    library = custom;
    int gen = ++generation;
    request++;
    built.setBackground(custom ? null : k.shape(k.card, 17));
    mine.setBackground(custom ? k.shape(k.card, 17) : null);
    cards.removeAllViews();
    tiles.clear();
    List<String> entries = custom ? Styles.library(a) : Arrays.asList(Styles.ids);
    if (entries.isEmpty()) {
      TextView empty = k.title("＋  选择一个或多个 .cube 文件", 14, k.fg);
      empty.setBackground(k.shape(k.card, 15));
      empty.setOnClickListener(v -> pick());
      cards.addView(empty, k.d(258), k.d(82));
    }
    for (String id : entries) {
      LinearLayout card = k.line(true);
      k.pad(card, 4, 4);
      cards.addView(card, k.d(90), k.d(90));
      k.gap(cards, 7);
      tiles.put(id, card);
      ImageView preview = new ImageView(a);
      preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
      preview.setBackground(k.shape(k.soft, 9));
      preview.setClipToOutline(true);
      card.addView(preview, -1, k.d(54));
      TextView name = k.title(Styles.name(a, id), 12, k.fg);
      name.setSingleLine();
      name.setEllipsize(TextUtils.TruncateAt.END);
      card.addView(name, -1, k.d(28));
      card.setOnClickListener(v -> choose(id));
      if (custom)
        card.setOnLongClickListener(
            v -> {
              manage(id);
              return true;
            });
      int value = powers.containsKey(id) ? powers.get(id) : Styles.amount(a, id);
      boolean raw = table != null && table.linear != null;
      worker.execute(
          () -> {
            if (gen != generation) return;
            try {
              Lut l = Roll.load(a, id);
              Bitmap swatch;
              if (photo != null) {
                int[] v = settings.clone();
                v[0] = value;
                if (raw) v = Raw.finish(v, id.equals("film"));
                swatch = Roll.process(photo.copy(Bitmap.Config.ARGB_8888, true), l, v, 17);
              } else {
                int[] pix = {
                  0xff26303f, 0xff4a7072, 0xff93abbc, 0xffebdcc4, 0xffe4ac76, 0xffb1533d
                };
                l.apply(pix, 1);
                swatch = Bitmap.createBitmap(180, 120, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(swatch);
                Paint p = new Paint();
                c.skew(-.32f, 0);
                for (int i = 0; i < 6; i++) {
                  p.setColor(pix[i]);
                  c.drawRect(i * 36, 0, (i + 1) * 36 + 1, 120, p);
                }
              }
              a.runOnUiThread(
                  () -> {
                    if (gen == generation) preview.setImageBitmap(swatch);
                  });
            } catch (Exception | OutOfMemoryError ignored) {
            }
          });
    }
    paint();
    View target = tiles.get(selected);
    scroll.post(
        () -> scroll.scrollTo(target == null ? 0 : Math.max(0, target.getLeft() - k.d(8)), 0));
  }

  void choose(String id) {
    int ticket = ++request;
    worker.execute(
        () -> {
          try {
            Lut next = Roll.load(a, id);
            a.runOnUiThread(
                () -> {
                  if (ticket != request || !dialog.isShowing()) return;
                  apply(id, next, powers.containsKey(id) ? powers.get(id) : Styles.amount(a, id));
                });
          } catch (Exception e) {
            a.runOnUiThread(
                () -> {
                  if (ticket == request) hint.setText("无法读取此 LUT");
                });
          }
        });
  }

  void apply(String id, Lut next, int n) {
    powers.put(id, n);
    selected = id;
    lut = next;
    strength = n;
    listener.apply(id, next, n);
    paint();
  }

  void paint() {
    for (Map.Entry<String, View> entry : tiles.entrySet()) {
      boolean active = entry.getKey().equals(selected);
      View v = entry.getValue();
      GradientDrawable shape = k.shape(k.card, 13);
      if (active) shape.setStroke(k.d(2), Kit.gold);
      v.setBackground(shape);
      v.setSelected(active);
    }
    int i = Styles.index(selected);
    manage.setVisibility(library && tiles.containsKey(selected) ? View.VISIBLE : View.GONE);
    hint.setText(i < 0 ? Styles.name(a, selected) + "  ·  " + lut.n + "³" : Styles.hints[i]);
    seek.setProgress(strength);
    number.setText(strength + "%");
  }
}
