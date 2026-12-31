package studio.film400;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;

final class Imprint {
  static String fromFile(File file, long fallback) {
    try {
      ExifInterface ex = new ExifInterface(file);
      for (String term :
          new String[] {
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME
          }) {
        String v = ex.getAttribute(term);
        String stamp = StampDate.parse(v);
        if (stamp != null) return stamp;
      }
    } catch (Exception ignored) {
    }
    return StampDate.date(fallback);
  }

  static String text(Kit k) {
    return k.prefs.getString("caption", "");
  }

  static void edit(Kit k, Roll frame, Runnable update) {
    Activity a = k.c;
    Dialog dialog = new Dialog(a, android.R.style.Theme_Material_Dialog_NoActionBar);
    LinearLayout panel = k.line(true);
    k.pad(panel, 18, 16);
    panel.setBackground(k.shape(k.bg, 25));
    LinearLayout head = k.line(false);
    panel.addView(head, -1, k.d(43));
    TextView title = k.title("胶片边框", 18, k.fg);
    title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    k.stretch(head, title, 1);
    TextView ok = k.pill("完成", k.light ? Kit.snow : Kit.ink, k.accent, 13, v -> dialog.dismiss());
    head.addView(ok, -2, k.d(34));
    k.gap(panel, 10);
    EditText input = new EditText(a);
    input.setSingleLine();
    input.setHint("署名、地点或一句话");
    input.setTextColor(k.fg);
    input.setHintTextColor(k.secondary);
    input.setBackground(k.shape(k.card, 13));
    input.setTextSize(15);
    k.pad(input, 12, 0);
    input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
    input.setText(text(k));
    input.setSelection(input.length());
    Switch date = toggle(k, panel, "显示拍摄日期", k.prefs.getBoolean("stampDate", false));
    String when = frame != null ? frame.dateCode() : StampDate.date(System.currentTimeMillis());
    String serial = frame != null ? FilmFrame.serial(frame) : "01";
    View proof =
        new View(a) {
          protected void onDraw(Canvas c) {
            Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
            ink.setColor(FilmFrame.black);
            c.drawPath(FilmFrame.outline(new RectF(0, 0, getWidth(), getHeight()), k.d(15)), ink);
            int e = Math.min(getHeight() / 2, getWidth() / 15);
            c.save();
            c.translate(0, (getHeight() - e * 2) / 2f);
            FilmFrame.labels(
                c,
                getWidth(),
                e * 2,
                e,
                serial,
                date.isChecked() ? when : "",
                input.getText().toString().trim());
            c.restore();
          }
        };

    panel.addView(proof, -1, k.d(58));
    k.gap(panel, 12);
    TextView label = k.title("FILM 400 旁的文字", 13, k.secondary);
    label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    panel.addView(label, -1, k.d(28));
    panel.addView(input, -1, k.d(46));
    input.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            proof.invalidate();
          }

          public void afterTextChanged(Editable s) {}
        });
    date.setOnCheckedChangeListener((b, on) -> proof.invalidate());
    k.gap(panel, 8);
    Switch output = toggle(k, panel, "灯箱导出时加边框", k.prefs.getBoolean("edge", false));
    Switch shot = toggle(k, panel, "拍照自动保存时加边框", k.prefs.getBoolean("shotEdge", false));
    TextView note = k.text("日期按年月日各两位显示。导入照片优先使用拍摄日期，缺失时用导入日。文字留空即可隐藏。", 12, k.secondary);
    note.setGravity(Gravity.START);
    k.pad(note, 2, 7);
    panel.addView(note, -1, -2);
    ScrollView scroller = new ScrollView(a);
    scroller.addView(panel, -1, -2);
    dialog.setContentView(scroller);
    Window win = dialog.getWindow();
    win.setBackgroundDrawableResource(android.R.color.transparent);
    win.setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    ok.setOnClickListener(
        v -> {
          k.prefs
              .edit()
              .putBoolean("stampDate", date.isChecked())
              .putString("caption", input.getText().toString().trim())
              .putBoolean("edge", output.isChecked())
              .putBoolean("shotEdge", shot.isChecked())
              .apply();
          dialog.dismiss();
          update.run();
        });
    dialog.show();
    win.setLayout(Math.min(k.d(390), a.getWindow().getDecorView().getWidth() - k.d(28)), -2);
  }

  static Switch toggle(Kit k, LinearLayout panel, String text, boolean on) {
    Switch s = new Switch(k.c);
    s.setText(text);
    s.setTextSize(14);
    s.setTextColor(k.fg);
    s.setChecked(on);
    s.setThumbTintList(
        new android.content.res.ColorStateList(
            new int[][] {{android.R.attr.state_checked}, {}}, new int[] {Kit.gold, Color.WHITE}));
    s.setTrackTintList(
        new android.content.res.ColorStateList(
            new int[][] {{android.R.attr.state_checked}, {}},
            new int[] {k.accent, k.light ? 0xffb5ad9d : 0xff847c8a}));
    panel.addView(s, -1, k.d(44));
    return s;
  }
}
