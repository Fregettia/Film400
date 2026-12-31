package studio.film400;

import static studio.film400.Kit.*;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;

// An anchored, scrollable popover. The header always stays accessible.
final class Sheet {
  interface Action {
    void go();
  }

  interface Change {
    void call(int value);
  }

  interface Label {
    String label(int value);
  }

  final Kit k;
  final Activity a;
  final View anchor;
  final PopupWindow popup;
  final LinearLayout shell, body;
  final ScrollView scroller;
  final TextView done;
  LinearLayout group;
  Action onClose;
  final int dark, light, txt;
  int tip;

  Sheet(Kit ui, View anchor, String title) {
    this.k = ui;
    this.a = k.c;
    this.anchor = anchor;
    dark = k.fg;
    light = k.card;
    txt = k.secondary;
    FrameLayout frame = new FrameLayout(a);
    frame.setPadding(k.d(12), k.d(12), k.d(12), k.d(16));
    shell = k.line(true);
    shell.setBackground(k.shape(k.bg, 31));
    shell.setElevation(k.d(9));
    shell.setClipToOutline(true);
    frame.addView(shell, -1, -1);
    FrameLayout head = new FrameLayout(a);
    head.addView(k.title(title, 16, dark), -1, -1);
    done = k.pill("完成", k.light ? snow : ink, k.accent, 13, v -> close());
    FrameLayout.LayoutParams dp = k.fl(-2, 33, Gravity.END | Gravity.CENTER_VERTICAL);
    dp.rightMargin = k.d(16);
    head.addView(done, dp);
    shell.addView(head, -1, k.d(53));
    scroller = new ScrollView(a);
    scroller.setVerticalScrollBarEnabled(true);
    body = k.line(true);
    body.setPadding(k.d(16), 0, k.d(16), k.d(19));
    scroller.addView(body, -1, -2);
    shell.addView(scroller, -1, -2);
    popup = new PopupWindow(frame, -2, -2, true);
    popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    popup.setOutsideTouchable(true);
    popup.setOnDismissListener(
        () -> {
          if (onClose != null) onClose.go();
        });
    popup.setAnimationStyle(android.R.style.Animation_Dialog);
  }

  int d(int v) {
    return k.d(v);
  }

  void close() {
    popup.dismiss();
  }

  void show() {
    View root = a.getWindow().getDecorView();
    int w = root.getWidth(), h = root.getHeight();
    if (w == 0 || h == 0 || a.isFinishing()) return;
    int top = d(24), bottom = d(23);
    WindowInsets safe = root.getRootWindowInsets();
    if (safe != null) {
      top = safe.getSystemWindowInsetTop();
      bottom = safe.getSystemWindowInsetBottom();
    }
    int width = Math.min(d(405), w - d(30));
    int[] pos = {w / 2, top + d(48)};
    if (anchor != null) anchor.getLocationInWindow(pos);
    int center = pos[0] + (anchor == null ? 0 : anchor.getWidth() / 2);
    int x = Math.min(w - width - d(9), Math.max(d(9), center - width / 2));
    int y = pos[1] + (anchor == null ? 0 : anchor.getHeight()) - d(9);
    if (y > h * .36f || y < top) y = top + d(44);
    int limit = Math.max(d(180), Math.min((int) (h * .59f), h - bottom - y - d(10)));
    shell.measure(
        View.MeasureSpec.makeMeasureSpec(width - d(24), View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(limit - d(28), View.MeasureSpec.AT_MOST));
    int height = Math.min(limit, shell.getMeasuredHeight() + d(28));
    View caret = new View(a);
    caret.setBackground(k.shape(k.bg, 2));
    caret.setRotation(45);
    caret.setElevation(k.d(4));
    FrameLayout.LayoutParams par = k.fl(18, 18, Gravity.TOP | Gravity.START);
    par.leftMargin = Math.max(d(40), Math.min(width - d(58), center - x - d(9)));
    par.topMargin = d(-6);
    ((FrameLayout) popup.getContentView()).addView(caret, 0, par);
    popup.setWidth(width);
    popup.setHeight(height);
    popup.showAtLocation(root, Gravity.TOP | Gravity.LEFT, x, y);
  }

  void heading(String title) {
    group = null;
    TextView label = k.title(title, 16, dark);
    label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    label.setPadding(d(12), d(12), 0, d(8));
    body.addView(label, -1, -2);
  }

  void note(String s) {
    group = null;
    TextView t = k.text(s, 12, txt);
    t.setGravity(Gravity.START);
    k.pad(t, 12, 9);
    t.setLineSpacing(0, 1.2f);
    body.addView(t, -1, -2);
  }

  void space() {
    group = null;
    k.gap(body, 9);
  }

  LinearLayout group() {
    if (group == null) {
      group = k.line(true);
      group.setBackground(k.shape(light, 22));
      body.addView(group, -1, -2);
    } else {
      View v = new View(a);
      v.setBackgroundColor(k.light ? 0x14000000 : 0x20ffffff);
      LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, 1);
      l.leftMargin = l.rightMargin = d(15);
      group.addView(v, l);
    }
    return group;
  }

  LinearLayout row(String name, String icon) {
    LinearLayout line = k.line(false);
    line.setMinimumHeight(d(49));
    k.pad(line, 15, 6);
    if (icon != null) {
      line.addView(k.icon(icon, name, dark, null).size(18), d(21), d(26));
      k.gap(line, 9);
    }
    TextView t = k.text(name, 14, dark);
    t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    line.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    group().addView(line, -1, -2);
    return line;
  }

  void item(String title, String icon, Action action) {
    LinearLayout l = row(title, icon);
    l.addView(k.icon("right", title, txt, null).size(14), d(20), d(20));
    touch(
        l,
        v -> {
          close();
          action.go();
        });
  }

  void value(String title, String value) {
    LinearLayout l = row(title, null);
    TextView t = k.text(value, 13, txt);
    t.setMaxWidth(d(175));
    t.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    l.addView(t, -2, -2);
  }

  Switch toggle(String title, boolean checked, Change changed) {
    LinearLayout l = row(title, null);
    Switch s = new Switch(a);
    s.setContentDescription(title);
    s.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
    s.setSwitchMinWidth(d(48));
    s.setChecked(checked);
    s.setTrackTintList(
        new ColorStateList(
            new int[][] {{android.R.attr.state_checked}, {}},
            new int[] {k.accent, k.light ? 0xffb6ab99 : 0xff77707d}));
    s.setOnCheckedChangeListener((v, on) -> changed.call(on ? 1 : 0));
    l.addView(s, -2, -2);
    l.setOnClickListener(v -> s.toggle());
    return s;
  }

  void options(String[] names, int selected, Change change) {
    LinearLayout row = k.line(false);
    k.pad(row, 8, 8);
    group().addView(row, -1, d(53));
    TextView[] options = new TextView[names.length];
    for (int i = 0; i < names.length; i++) {
      final int at = i;
      TextView t = k.title(names[i], names.length > 4 ? 12 : 13, dark);
      options[i] = t;
      t.setSingleLine(true);
      t.setAutoSizeTextTypeUniformWithConfiguration(
          9, names.length > 4 ? 12 : 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      k.stretch(row, t, 1);
      t.setOnClickListener(
          v -> {
            for (TextView b : options) {
              b.setBackground(null);
              b.setSelected(false);
            }
            t.setBackground(k.shape(k.light ? 0xffffffff : 0xff726b79, 18));
            t.setSelected(true);
            change.call(at);
          });
      if (i == selected) {
        t.setBackground(k.shape(k.light ? 0xffffffff : 0xff726b79, 18));
        t.setSelected(true);
      }
    }
  }

  SeekBar slider(String title, int min, int max, int value, Label desc, Change change) {
    LinearLayout box = k.line(true);
    box.setPadding(d(8), d(9), d(8), d(5));
    group().addView(box, -1, -2);
    LinearLayout header = k.line(false);
    k.pad(header, 7, 0);
    box.addView(header, -1, d(26));
    TextView name = k.title(title, 14, dark);
    name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    k.stretch(header, name, 1);
    TextView tag = k.text(desc.label(value), 13, txt);
    header.addView(tag, -2, -1);
    SeekBar b = new SeekBar(a);
    b.setContentDescription(title);
    b.setMax(max - min);
    b.setProgress(value - min);
    b.setProgressTintList(ColorStateList.valueOf(k.accent));
    b.setThumbTintList(ColorStateList.valueOf(k.light ? ink : gold));
    b.setProgressBackgroundTintList(ColorStateList.valueOf(k.light ? 0xffd9d1c4 : 0xff6c6374));
    b.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar s) {}

          public void onStopTrackingTouch(SeekBar s) {}

          public void onProgressChanged(SeekBar s, int v, boolean u) {
            tag.setText(desc.label(v + min));
            change.call(v + min);
          }
        });
    box.addView(b, -1, d(38));
    return b;
  }

  void preset(SeekBar b, String[] names, int[] stops) {
    LinearLayout strip = k.line(false);
    k.pad(strip, 6, 6);
    group().addView(strip, -1, d(45));
    for (int i = 0; i < names.length; i++) {
      int ix = i;
      TextView t = k.title(names[i], 11, dark);
      t.setTextScaleX(.94f);
      t.setOnClickListener(
          v -> {
            b.setProgress(stops[ix]);
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
          });
      k.stretch(strip, t, 1);
    }
  }
}
