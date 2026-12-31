package studio.film400;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;

class Dial extends View {
  final Main host;
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  final int ink = 0xff312e33, gold = 0xffffb900;
  float radius, start, origin, lastAngle, position, velocity;
  long time;
  boolean film;
  ValueAnimator fling;

  int d(int i) {
    return host.dp(i);
  }

  Controls c() {
    return host.controls;
  }

  Dial(Main m) {
    super(m);
    host = m;
    setVisibility(GONE);
    setLayerType(LAYER_TYPE_SOFTWARE, null);
  }

  int low() {
    return film ? 0 : c().lo;
  }

  int high() {
    return film ? 100 : c().hi;
  }

  int current() {
    return film ? host.power : c().ev;
  }

  float spacing() {
    return film ? 1.35f : Math.max(1.8f, Math.min(12f, c().step * 20));
  }

  void show(boolean filter) {
    if (fling != null) fling.cancel();
    film = filter;
    position = current();
    setVisibility(VISIBLE);
    invalidate();
    setContentDescription(filter ? "滤镜强度拨轮" : "曝光补偿拨轮");
  }

  void hide() {
    if (fling != null) fling.cancel();
    setVisibility(GONE);
  }

  void text(Canvas b, String s, float x, float y, int size, int col) {
    p.setColor(col);
    p.setTextSize(d(size));
    p.setTypeface(Typeface.DEFAULT_BOLD);
    p.setTextAlign(Paint.Align.CENTER);
    b.drawText(s, x, y - (p.ascent() + p.descent()) / 2, p);
  }

  void button(Canvas b, float x, float y, String s, boolean on) {
    p.setColor(on ? gold : Color.WHITE);
    b.drawCircle(x, y, d(23), p);
    text(b, s, x, y, 12, ink);
  }

  protected void onDraw(Canvas b) {
    float w = getWidth(), h = getHeight();
    radius = Math.min(w, h) - d(15);
    b.translate(w, h);
    p.setColor(0xfff6f2e9);
    p.setShadowLayer(d(9), 0, 0, 0x55000000);
    b.drawCircle(0, 0, radius, p);
    p.clearShadowLayer();
    for (int i = low(); i <= high(); i++) {
      float a = (i - position) * spacing();
      if (Math.abs(a) > 45) continue;
      boolean big = film ? i % 10 == 0 : Math.abs(i * c().step - Math.round(i * c().step)) < .01f;
      b.save();
      b.rotate(45 + a);
      p.setStrokeWidth(d(big ? 2 : 1));
      p.setColor(big ? 0xffb37d24 : 0xffaba79f);
      b.drawLine(-radius + d(4), 0, -radius + d(big ? 22 : 12), 0, p);
      if (big && Math.abs(a) < 39) {
        b.translate(-radius + d(40), 0);
        b.rotate(-45 - a);
        text(b, film ? "" + i : "" + Math.round(i * c().step), 0, 0, 11, ink);
      }
      b.restore();
    }
    b.save();
    b.rotate(45);
    p.setColor(gold);
    p.setStrokeWidth(d(3));
    b.drawLine(-radius - d(10), 0, -radius + d(28), 0, p);
    b.restore();
    float at = -radius * .48f;
    text(b, film ? "滤镜强度" : "曝光补偿", at, at - d(11), 11, ink);
    text(b, film ? current() + "%" : c().value(current()), at, at + d(12), 18, ink);
    button(b, -d(32), -d(87), "EV", !film);
    button(b, -d(87), -d(32), "滤镜", film);
    button(b, -d(32), -d(32), "收起", false);
    button(b, -d(32), -radius + d(77), "复位", false);
  }

  void move(float v) {
    position = Math.max(low(), Math.min(high(), v));
    int k = Math.round(position);
    if (current() != k) {
      if (film) host.setPower(k);
      else host.setEv(k);
      if (!film || k % 5 == 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
    invalidate();
  }

  float angle(float x, float y) {
    return (float) Math.toDegrees(Math.atan2(y, x));
  }

  public boolean onTouchEvent(MotionEvent e) {
    float x = getWidth() - e.getX(), y = getHeight() - e.getY(), a = angle(x, y);
    switch (e.getActionMasked()) {
      case 0:
        if (fling != null) fling.cancel();
        if (Math.hypot(x, y) > radius + d(12)) {
          hide();
          return true;
        }
        if (x < d(58) && y < d(58)) {
          hide();
          return true;
        }
        if (x < d(58) && y < d(112)) {
          host.showDial(false);
          return true;
        }
        if (y < d(58) && x < d(112)) {
          show(true);
          return true;
        }
        if (x < d(58) && Math.abs(y - radius + d(77)) < d(25)) {
          move(film ? 100 : 0);
          return true;
        }
        origin = position = current();
        start = lastAngle = a;
        time = e.getEventTime();
        velocity = 0;
        drag = true;
        break;
      case 2:
        if (drag) {
          long dt = e.getEventTime() - time;
          if (dt > 0) velocity = .6f * velocity + .4f * (lastAngle - a) / spacing() / dt;
          lastAngle = a;
          time = e.getEventTime();
          move(origin + (start - a) / spacing());
        }
        break;
      case 1:
      case 3:
        if (drag) {
          drag = false;
          float carry = e.getEventTime() - time > 90 ? 0 : velocity * 65;
          int end =
              Math.round(
                  Math.max(low(), Math.min(high(), position + Math.max(-12, Math.min(12, carry)))));
          fling = ValueAnimator.ofFloat(position, end);
          fling.setDuration(190);
          fling.setInterpolator(new DecelerateInterpolator());
          fling.addUpdateListener(v -> move((Float) v.getAnimatedValue()));
          fling.start();
        }
        break;
    }
    return true;
  }

  boolean drag;
}
