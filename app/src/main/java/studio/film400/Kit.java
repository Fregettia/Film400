package studio.film400;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class Kit {
  static final int plum = 0xff302933,
      deck = 0xff49404f,
      nightCard = 0xff403846,
      cream = 0xffeee4d2,
      milk = 0xfff7f1e5,
      paper = 0xffe7e7e7,
      ink = 0xff28242b,
      gold = 0xffffb412,
      snow = 0xfffdfaf5,
      muted = 0xff817b80,
      danger = 0xffb84136;
  final Activity c;
  final float scale;
  final SharedPreferences prefs;
  boolean light;
  int bg, fg, card, soft, accent, secondary;

  Kit(Activity c) {
    this.c = c;
    scale = c.getResources().getDisplayMetrics().density;
    prefs = c.getSharedPreferences("studio", 0);
    theme(prefs.getBoolean("cream", false));
  }

  void theme(boolean day) {
    light = day;
    bg = day ? cream : plum;
    fg = day ? ink : snow;
    card = day ? milk : nightCard;
    soft = day ? 0xffe0d6c6 : 0xff413a46;
    accent = day ? deck : gold;
    secondary = day ? 0xff665c56 : 0xffd7cfd8;
  }

  int d(float v) {
    return Math.round(scale * v);
  }

  GradientDrawable shape(int color, float r) {
    GradientDrawable s = new GradientDrawable();
    s.setColor(color);
    s.setCornerRadius(d(r));
    return s;
  }

  static String number(String pattern, Object... args) {
    return String.format(Locale.US, pattern, args);
  }

  LinearLayout line(boolean column) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(column ? 1 : 0);
    l.setGravity(column ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
    return l;
  }

  void pad(View v, int x, int y) {
    v.setPadding(d(x), d(y), d(x), d(y));
  }

  TextView text(String s, float size, int color) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setGravity(Gravity.CENTER);
    t.setIncludeFontPadding(false);
    t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    return t;
  }

  TextView title(String s, float size, int color) {
    TextView t = text(s, size, color);
    t.setTypeface(Typeface.create("sans-serif-medium", 0));
    return t;
  }

  TextView brand(int color) {
    TextView logo = title("FILM 400", 23, color);
    logo.setTypeface(Typeface.create("sans-serif-condensed-medium", 0));
    logo.setTextScaleX(.89f);
    logo.setLetterSpacing(.018f);
    logo.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    return logo;
  }

  void stretch(LinearLayout parent, View v, float weight) {
    parent.addView(
        v,
        parent.getOrientation() == 1
            ? new LinearLayout.LayoutParams(-1, 0, weight)
            : new LinearLayout.LayoutParams(0, -1, weight));
  }

  LinearLayout.LayoutParams lp(int w, int h) {
    return new LinearLayout.LayoutParams(w < 0 ? w : d(w), h < 0 ? h : d(h));
  }

  void gap(LinearLayout p, int height) {
    p.addView(new Space(c), d(height), d(height));
  }

  FrameLayout.LayoutParams fl(int w, int h, int gravity) {
    return new FrameLayout.LayoutParams(w < 0 ? w : d(w), h < 0 ? h : d(h), gravity);
  }

  Mark icon(String name, String label, int color, View.OnClickListener action) {
    Mark v = new Mark(c, name, color);
    v.setContentDescription(label);
    if (action != null) {
      touch(v, action);
      v.setTooltipText(label);
    }
    return v;
  }

  static void touch(View v, View.OnClickListener action) {
    v.setOnClickListener(action);
    v.setFocusable(true);
    v.setOnTouchListener(
        (q, e) -> {
          int a = e.getActionMasked();
          if (a == 0) q.setAlpha(.56f);
          else if (a == 1 || a == 3) q.setAlpha(1);
          return false;
        });
  }

  TextView pill(String label, int color, int fill, int size, View.OnClickListener click) {
    TextView t = title(label, size, color);
    pad(t, 12, 0);
    t.setBackground(shape(fill, 22));
    touch(t, click);
    return t;
  }

  void system(boolean darkIcons, int bg) {
    Window win = c.getWindow();
    win.getDecorView();
    win.setStatusBarColor(bg);
    win.setNavigationBarColor(bg);
    if (android.os.Build.VERSION.SDK_INT >= 30) {
      win.setDecorFitsSystemWindows(false);
      WindowInsetsController controller = win.getInsetsController();
      if (controller != null) controller.setSystemBarsAppearance(darkIcons ? 24 : 0, 24);
    } else win.getDecorView().setSystemUiVisibility(darkIcons ? 8192 | 16 : 0);
  }

  void insets(View target) {
    if (android.os.Build.VERSION.SDK_INT < 30) return;
    target.setOnApplyWindowInsetsListener(
        (v, in) -> {
          Insets a =
              in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          v.setPadding(a.left, a.top, a.right, a.bottom);
          return in;
        });
  }

  static class Mark extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    String kind;
    int color;
    float size = 22;

    Mark(Context c, String name, int col) {
      super(c);
      color = col;
      kind = name;
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
    }

    void tint(int col) {
      color = col;
      invalidate();
    }

    void set(String name) {
      kind = name;
      invalidate();
    }

    Mark size(float s) {
      size = s;
      return this;
    }

    void line(Canvas c, float... a) {
      Path path = new Path();
      path.moveTo(a[0], a[1]);
      for (int i = 2; i < a.length; i += 2) path.lineTo(a[i], a[i + 1]);
      c.drawPath(path, p);
    }

    void dot(Canvas c, float x, float y, float r) {
      p.setStyle(Paint.Style.FILL);
      c.drawCircle(x, y, r, p);
      p.setStyle(Paint.Style.STROKE);
    }

    void rect(Canvas c, float l, float t, float r, float b, float k) {
      c.drawRoundRect(l, t, r, b, k, k, p);
    }

    protected void onDraw(Canvas c) {
      float z =
          Math.min(
                  size * getResources().getDisplayMetrics().density,
                  Math.min(getWidth(), getHeight()))
              / 24;
      c.translate(getWidth() / 2f - 12 * z, getHeight() / 2f - 12 * z);
      c.scale(z, z);
      p.setColor(color);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.55f);
      switch (kind) {
        case "colors":
          p.setStrokeWidth(1.65f);
          p.setColor(0xffd38a17);
          c.drawCircle(12, 7.8f, 5.9f, p);
          p.setColor(color);
          c.drawCircle(7.3f, 15.3f, 5.9f, p);
          p.setColor(0xff6ca9d4);
          c.drawCircle(16.7f, 15.3f, 5.9f, p);
          break;
        case "settings":
          Path gear = new Path();
          for (int k = 0; k < 8; k++)
            for (int j = 0; j < 4; j++) {
              double a = (k + (j - 1.5) * .22) * Math.PI / 4;
              float r = (j == 1 || j == 2) ? 10 : 8;
              float x = 12 + r * (float) Math.sin(a), y = 12 + r * (float) Math.cos(a);
              if (k + j == 0) gear.moveTo(x, y);
              else gear.lineTo(x, y);
            }
          gear.close();
          c.drawPath(gear, p);
          c.drawCircle(12, 12, 3.2f, p);
          break;
        case "flip":
        case "camera":
          line(
              c, 4, 20, 2, 18, 2, 7, 4, 5.5f, 8, 5.5f, 9.5f, 3, 14.5f, 3, 16, 5.5f, 20, 5.5f, 22, 7,
              22, 18, 20, 20, 4, 20);
          if (kind.equals("camera")) c.drawCircle(12, 12.6f, 4.1f, p);
          else {
            c.drawArc(7, 8, 17, 18, 197, 135, false, p);
            line(c, 16, 8, 16.8f, 11.4f, 13.6f, 11.2f);
            c.drawArc(7, 8, 17, 18, 15, 140, false, p);
            line(c, 8, 17, 7.2f, 13.9f, 10.5f, 14);
          }
          break;
        case "grid":
        case "index":
          int count = kind.equals("grid") ? 3 : 2;
          float step = 18f / count;
          for (int i = 0; i < count; i++)
            for (int j = 0; j < count; j++)
              rect(
                  c,
                  3 + i * step,
                  3 + j * step,
                  3 + (i + 1) * step - (count == 3 ? 0 : 2),
                  3 + (j + 1) * step - (count == 3 ? 0 : 2),
                  count == 3 ? .55f : 1.2f);
          break;
        case "select":
          c.drawCircle(12, 12, 9, p);
          line(c, 8, 12, 11, 15, 16, 9);
          break;
        case "check":
          line(c, 4, 12, 10, 18, 20, 6);
          break;
        case "minus":
          line(c, 3, 12, 21, 12);
          break;
        case "add":
          line(c, 3, 12, 21, 12);
          line(c, 12, 3, 12, 21);
          break;
        case "sheet":
          rect(c, 2, 4, 22, 20, 2);
          line(c, 2, 9, 22, 9);
          for (int i = 4; i < 21; i += 4) {
            dot(c, i, 6.4f, .65f);
            dot(c, i, 17, .7f);
          }
          break;
        case "import":
        case "export":
        case "share":
          line(c, 3, 13, 3, 20, 21, 20, 21, 13);
          line(c, 12, 2.5f, 12, 15);
          if (kind.equals("share")) line(c, 7, 8, 12, 3, 17, 8);
          else line(c, 7, 10, 12, 15, 17, 10);
          break;
        case "rotate":
          rect(c, 8, 8, 21, 21, 2);
          line(c, 3, 7, 3, 5, 5, 3, 9, 3);
          line(c, 6, 1, 3, 4, 6, 6);
          break;
        case "info":
          c.drawCircle(12, 12, 9.5f, p);
          line(c, 12, 11, 12, 17);
          dot(c, 12, 7.4f, 1.1f);
          break;
        case "trash":
          line(c, 4, 6, 20, 6);
          line(c, 9, 5, 9, 3, 15, 3, 15, 5);
          line(c, 6, 6, 7, 21, 17, 21, 18, 6);
          line(c, 10, 10, 10.5f, 17);
          line(c, 14, 10, 13.5f, 17);
          break;
        case "compare":
          rect(c, 3, 3, 21, 21, 3);
          line(c, 12, 3, 12, 21);
          break;
        case "reset":
          line(c, 9, 2, 4, 7, 9, 12);
          line(c, 4, 7, 14, 7);
          c.drawArc(7, 7, 20, 20, -90, 180, false, p);
          line(c, 14, 20, 6, 20);
          break;
        case "wb":
          c.drawArc(5, 12, 14, 21, -58, 296, false, p);
          line(c, 7, 13, 7, 5);
          c.drawArc(7, 2, 12, 7, 180, 180, false, p);
          line(c, 12, 5, 12, 13);
          for (int i = 0; i < 3; i++) line(c, 15, 5 + 4 * i, 19, 5 + 4 * i);
          line(c, 9.5f, 10, 9.5f, 17);
          dot(c, 9.5f, 17, 1.5f);
          break;
        case "flash":
        case "flashOff":
        case "autoFlash":
          line(c, 13, 2, 5, 14, 11, 14, 10, 22, 19, 10, 13, 10, 13, 2);
          if (kind.equals("flashOff")) line(c, 3, 3, 21, 21);
          if (kind.equals("autoFlash")) line(c, 16, 8, 18.6f, 2, 21, 8);
          break;
        case "loc":
        case "locOff":
          line(c, 3, 11, 21, 3, 13, 21, 11, 13, 3, 11);
          if (kind.equals("locOff")) line(c, 3, 3, 21, 21);
          break;
        case "face":
          c.drawCircle(12, 8, 4, p);
          c.drawArc(4, 13, 20, 26, 180, 180, false, p);
          break;
        case "ev":
          line(c, 8, 7, 16, 7);
          line(c, 12, 3, 12, 11);
          line(c, 8, 17, 16, 17);
          break;
        case "sun":
          c.drawCircle(12, 12, 4.5f, p);
          for (int j = 0; j < 8; j++) {
            line(c, 12, 2, 12, 4.5f);
            c.rotate(45, 12, 12);
          }
          break;
        case "tint":
          c.drawCircle(12, 12, 8, p);
          p.setStyle(Paint.Style.FILL);
          c.drawArc(4, 4, 20, 20, 90, 180, true, p);
          break;
        case "lens":
          c.drawCircle(12, 12, 9, p);
          for (int j = 0; j < 6; j++) {
            line(c, 9, 4, 14, 9);
            c.rotate(60, 12, 12);
          }
          break;
        case "save":
          rect(c, 2, 5, 22, 20, 2);
          line(c, 3, 18, 9, 12, 13, 16, 17, 13, 22, 18);
          c.drawCircle(15.5f, 9.5f, 1.5f, p);
          break;
        case "shrink":
          line(c, 5, 5, 18, 18);
          line(c, 9, 18, 18, 18, 18, 9);
          break;
        case "expand":
          line(c, 19, 19, 6, 6);
          line(c, 6, 15, 6, 6, 15, 6);
          break;
        case "close":
          line(c, 5, 5, 19, 19);
          line(c, 5, 19, 19, 5);
          break;
        case "left":
          line(c, 15, 4, 7, 12, 15, 20);
          break;
        case "right":
          line(c, 9, 4, 17, 12, 9, 20);
          break;
        case "timer":
          c.drawCircle(12, 13, 8, p);
          line(c, 10, 2, 14, 2);
          line(c, 12, 8, 12, 13, 15, 14);
          line(c, 18, 6, 20, 4);
          break;
        case "star":
        case "filled":
          Path s = new Path();
          for (int k = 0; k < 10; k++) {
            double a = k * Math.PI / 5;
            float r = k % 2 == 0 ? 10 : 4.6f;
            float x = 12 + r * (float) Math.sin(a), y = 12 - r * (float) Math.cos(a);
            if (k == 0) s.moveTo(x, y);
            else s.lineTo(x, y);
          }
          s.close();
          if (kind.equals("filled")) p.setStyle(Paint.Style.FILL);
          c.drawPath(s, p);
          break;
        case "film":
          rect(c, 3, 4, 21, 20, 2);
          for (int i = 7; i < 20; i += 5) {
            dot(c, 5.5f, i, .8f);
            dot(c, 18.5f, i, .8f);
          }
          line(c, 8, 4, 8, 20);
          line(c, 16, 4, 16, 20);
          break;
      }
    }
  }
}
