package studio.film400;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import java.util.*;

final class Wheel extends View {
  final Table t;
  final Paint p = new Paint(3);
  float r, offset, origin, last, velocity;
  int base, option = 5;
  long time;
  ValueAnimator momentum;
  boolean drag;

  Wheel(Table host) {
    super(host);
    t = host;
    setContentDescription("沿弧形刻度旋转，调节照片");
    setLayerType(LAYER_TYPE_SOFTWARE, null);
  }

  int d(int i) {
    return t.d(i);
  }

  void text(Canvas c, String name, float x, float y, float size, int color) {
    p.setColor(color);
    p.setTextSize(size);
    p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(Typeface.create("sans-serif-medium", 0));
    c.drawText(name, x, y - (p.ascent() + p.descent()) / 2, p);
  }

  float spacing() {
    return t.key == 1 ? .21f : t.key == 2 ? .16f : t.key == 3 ? 1.12f : .73f;
  }

  int value() {
    return t.edit.values[t.key];
  }

  void stop() {
    if (momentum != null) momentum.cancel();
    drag = false;
    offset = 0;
  }

  void change(int key) {
    stop();
    if (t.key == key && (key == 5 || key == 9)) key = key == 5 ? 9 : 5;
    if (key == 5 || key == 9) option = key;
    t.key = key;
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    invalidate();
  }

  final float[][] buttons = {{.3f, .11f}, {.105f, .31f}, {.31f, .31f}, {.11f, .11f}, {.505f, .11f}};
  final int[] keys = {3, 1, 2, 5, 4};
  final String[] icons = {"tint", "ev", "wb", "face", "sun"};

  void circle(Canvas c, float x, float y, float rad, int fill) {
    p.setColor(fill);
    p.setShadowLayer(d(5), 0, d(1), 0x19000000);
    c.drawCircle(x, y, rad, p);
    p.clearShadowLayer();
  }

  protected void onDraw(Canvas c) {
    if (t.edit == null) return;
    r = Math.min(getWidth(), getHeight()) - d(13);
    c.translate(getWidth(), getHeight());
    circle(c, 0, 0, r, 0xfff6f0e4);
    int key = t.key;
    float n = value() + offset;
    for (int i = Grade.low[key]; i <= Grade.high[key]; i++) {
      int step = key == 1 ? 10 : key == 2 ? 10 : key == 3 ? 1 : 5,
          major = key == 1 || key == 2 ? 100 : key == 3 ? 10 : 25;
      if (i % step != 0) continue;
      float a = 45 + (i - n) * spacing();
      if (a < 1 || a > 89) continue;
      boolean big = i % major == 0;
      c.save();
      c.rotate(a);
      p.setStrokeWidth(big ? d(2) : Math.max(1, d(1) * .65f));
      p.setColor(big ? 0xffd18c2f : 0xff9c9995);
      c.drawLine(-r + r * .018f, 0, -r + r * (big ? .073f : .044f), 0, p);
      if (big && a > 5 && a < 85) {
        c.translate(-r * .866f, 0);
        c.rotate(-a);
        String v =
            key == 1
                ? (i > 0 ? "+" : "") + i / 100 + " EV"
                : key == 2
                    ? "" + (5500 + i * 10)
                    : key == 3 ? Kit.number("%+.1f", i / 100f) : i + "%";
        text(c, v, 0, 0, r * .031f, Kit.ink);
      }
      c.restore();
    }
    c.save();
    c.rotate(45);
    p.setColor(Kit.gold);
    p.setStrokeWidth(d(2));
    c.drawLine(-r, 0, -r * .875f, 0, p);
    Path arrow = new Path();
    arrow.moveTo(-r, 0);
    arrow.lineTo(-r - d(11), -d(8));
    arrow.lineTo(-r - d(11), d(8));
    arrow.close();
    c.drawPath(arrow, p);
    c.restore();
    text(c, Grade.names[key], -r * .55f, -r * .52f, .044f * r, Kit.ink);
    text(c, Grade.label(key, value()), -r * .55f, -r * .445f, r * .072f, Kit.ink);
    circle(c, -r * .15f, -r * .746f, .07f * r, Color.WHITE);
    c.save();
    c.translate(-r * .15f, -r * .746f);
    p.setColor(Kit.ink);
    p.setStrokeWidth(d(2));
    p.setStrokeCap(Paint.Cap.ROUND);
    c.drawLine(-r * .02f, -r * .02f, r * .02f, r * .02f, p);
    c.drawLine(0, r * .02f, r * .02f, r * .02f, p);
    c.drawLine(r * .02f, 0, r * .02f, r * .02f, p);
    c.restore();
    for (int i = 0; i < 5; i++) {
      int k = i == 3 ? option : keys[i];
      float x = -buttons[i][0] * r, y = -buttons[i][1] * r;
      circle(c, x, y, r * .089f, key == k ? Kit.gold : Color.WHITE);
      c.save();
      c.translate(x - r * .028f, y - r * .053f);
      float scale = r * .057f / 24;
      c.scale(scale, scale);
      Kit.Mark mark = marks[i];
      if (i == 3) mark.kind = option == 9 ? "lens" : "face";
      mark.onDraw(c);
      c.restore();
      text(c, Grade.names[k], x, y + r * .031f, r * .035f, Kit.ink);
    }
    for (int i = 0; i < 2; i++) {
      p.setColor((i == 0) == (option == 5) ? Kit.ink : 0xffb9b4ad);
      c.drawCircle((-0.122f + i * .022f) * r, -.042f * r, .006f * r, p);
    }
  }

  Kit.Mark[] marks = new Kit.Mark[5];

  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    for (int i = 0; i < 5; i++) {
      marks[i] = new Kit.Mark(getContext(), icons[i], Kit.ink);
      marks[i].layout(0, 0, 24, 24);
    }
  }

  protected void onDetachedFromWindow() {
    stop();
    super.onDetachedFromWindow();
  }

  void adjust(float f) {
    int k = t.key;
    f = Math.max(Grade.low[k], Math.min(Grade.high[k], f));
    int v = Math.round(f);
    offset = f - v;
    if (v != value()) {
      t.edit.values[k] = v;
      if (v % 5 == 0 || k == 3) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
      t.render();
    }
    invalidate();
  }

  public boolean onTouchEvent(MotionEvent event) {
    if (!t.ready || t.working || r < 1) return false;
    float x = getWidth() - event.getX(),
        y = getHeight() - event.getY(),
        a = (float) Math.toDegrees(Math.atan2(y, x));
    switch (event.getActionMasked()) {
      case 0:
        if (Math.hypot(x, y) > r + d(8)) return false;
        stop();
        if (Math.hypot(x - r * .15f, y - r * .746f) < r * .1f) {
          t.collapse(true);
          return true;
        }
        for (int i = 0; i < 5; i++)
          if (Math.hypot(x - r * buttons[i][0], y - r * buttons[i][1]) < r * .098f) {
            change(i == 3 ? option : keys[i]);
            return true;
          }
        drag = true;
        origin = last = a;
        base = value();
        time = event.getEventTime();
        velocity = 0;
        return true;
      case 2:
        if (drag) {
          long dt = event.getEventTime() - time;
          if (dt > 0) velocity = .56f * velocity + .44f * (last - a) / dt;
          time = event.getEventTime();
          last = a;
          adjust(base + (origin - a) / spacing());
        }
        return true;
      case 1:
        if (drag) {
          drag = false;
          float carry =
              event.getEventTime() - time > 65 ? 0 : Math.max(-8, Math.min(8, velocity * 42));
          momentum =
              ValueAnimator.ofFloat(value() + offset, Math.round(value() + carry / spacing()));
          momentum.setInterpolator(new DecelerateInterpolator());
          momentum.setDuration(175);
          momentum.addUpdateListener(
              v -> {
                if (t.edit != null && !t.working) adjust((float) v.getAnimatedValue());
              });
          momentum.start();
        }
        return true;
      case 3:
        stop();
        return true;
    }
    return true;
  }
}
