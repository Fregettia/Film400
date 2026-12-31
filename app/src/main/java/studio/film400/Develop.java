package studio.film400;

import android.animation.*;
import android.graphics.*;
import android.view.*;

final class Develop extends View {
  final Main host;
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final RectF from = new RectF(), to = new RectF(), frame = new RectF();
  final ColorMatrixColorFilter negative =
      new ColorMatrixColorFilter(
          new float[] {
            -.73f, 0, 0, 0, 248, 0, -.62f, 0, 0, 172, 0, 0, -.54f, 0, 133, 0, 0, 0, 1, 0
          });
  Bitmap film, print;
  ValueAnimator anim;
  float progress, exposure;

  Develop(Main m) {
    super(m);
    host = m;
    setVisibility(GONE);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void bounds(View v, RectF dst) {
    int[] a = new int[2], b = new int[2];
    v.getLocationInWindow(a);
    getLocationInWindow(b);
    dst.set(a[0] - b[0], a[1] - b[1], a[0] - b[0] + v.getWidth(), a[1] - b[1] + v.getHeight());
  }

  void stop() {
    if (anim != null) anim.cancel();
    setVisibility(GONE);
    film = print = null;
  }

  void shutter() {
    stop();
    progress = exposure = 0;
    setVisibility(VISIBLE);
    bounds(host.finder, from);
    bounds(host.miniature, to);
    play(165, 0);
  }

  void play(int ms, int phase) {
    if (anim != null) anim.cancel();
    anim = ValueAnimator.ofFloat(0, 1);
    anim.setDuration(ms);
    anim.addUpdateListener(
        v -> {
          float t = (float) v.getAnimatedValue();
          if (phase == 0) progress = t;
          else if (phase == 1) progress = 1 + t;
          else {
            exposure = t;
            if (t >= 1) stop();
          }
          invalidate();
        });
    anim.start();
  }

  void start(Bitmap b) {
    film = b;
    play(690, 1);
  }

  void reveal(Bitmap b) {
    print = b;
    progress = 2;
    play(800, 2);
  }

  protected void onDraw(Canvas c) {
    if (progress < 1) {
      p.setColor(Color.argb((int) (195 * (1 - progress)), 12, 9, 13));
      c.drawPath(FilmFrame.outline(from, from.width() * Superellipse.FINDER_RADIUS), p);
      return;
    }
    if (film == null) return;
    float t = progress - 1, arc = (float) Math.sin(t * Math.PI);
    float x = from.centerX() * (1 - t) + to.centerX() * t,
        y = from.centerY() * (1 - t) + to.centerY() * t - arc * host.dp(54);
    float w = from.width() * (1 - t) + to.width() * t,
        h = from.height() * (1 - t) + to.height() * t;
    c.save();
    c.translate(x, y);
    c.rotate(-9 * arc);
    frame.set(-w / 2, -h / 2, w / 2, h / 2);
    p.setColor(0xff27150e);
    c.drawPath(FilmFrame.opening(frame), p);
    p.setColor(0xffdb994a);
    for (int k = 0; k < 9; k++)
      for (int side : new int[] {-1, 1}) {
        float dx = side * w * .464f, dy = h * (k - 4) / 10;
        c.drawRoundRect(
            dx - .018f * w, dy - .03f * w, dx + .018f * w, dy + .03f * w, w * .006f, w * .006f, p);
      }
    frame.inset(w * .07f, h * .06f);
    c.clipPath(FilmFrame.opening(frame));
    p.setColor(Color.WHITE);
    p.setColorFilter(negative);
    c.drawBitmap(film, null, frame, p);
    p.setColorFilter(null);
    if (print != null) {
      p.setAlpha((int) (255 * exposure));
      c.drawBitmap(print, null, frame, p);
      p.setAlpha(255);
    }
    c.restore();
  }
}
