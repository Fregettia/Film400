package studio.film400;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class FilmFrame {
  static final int black = Color.BLACK, stamp = 0xffecad54;

  static final float BORDER = .059f;

  static int edge(int w, int h) {
    return Math.max(3, Math.round(Math.min(w, h) * BORDER));
  }

  static String serial(Roll a) {
    return String.format(Locale.US, "%02d", a.frameNo);
  }

  static void mark(Canvas c, int w, int h, int edge, Roll a) {
    SharedPreferences prefs = Recipe.studio(a.c);
    c.save();
    if (h > w) {
      c.translate(w, 0);
      c.rotate(90);
      int temp = w;
      w = h;
      h = temp;
    }
    labels(
        c,
        w,
        h,
        edge,
        serial(a),
        prefs.getBoolean("stampDate", false) ? a.dateCode() : "",
        prefs.getString("caption", ""));
    c.restore();
  }

  static void labels(Canvas c, int w, int h, int edge, String id, String date, String custom) {
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    p.setColor(stamp);
    p.setTextSize(edge * .44f);
    p.setLetterSpacing(.08f);
    p.setTypeface(Typeface.MONOSPACE);
    float start = w * .083f,
        top = edge * .5f - (p.ascent() + p.descent()) * .5f,
        bottom = h - edge + top;
    String brand = "FILM 400";
    c.drawText(brand, start, top, p);
    float right = w * .92f - p.measureText(id);
    c.drawText(id, right, top, p);
    if (!custom.isEmpty()) {
      float x = start + p.measureText(brand) + edge * .7f;
      float available = right - edge * .85f - x;
      float size = p.getTextSize();
      float width = p.measureText(custom);
      if (width > available) p.setTextSize(Math.max(edge * .27f, size * available / width));
      float y = edge * .5f - (p.ascent() + p.descent()) * .5f;
      String label =
          android.text.TextUtils.ellipsize(
                  custom,
                  new android.text.TextPaint(p),
                  Math.max(0, available),
                  android.text.TextUtils.TruncateAt.END)
              .toString();
      c.drawText(label, x, y, p);
      p.setTextSize(size);
    }
    if (!date.isEmpty()) arrow(c, p, start, bottom, edge, date);
    arrow(c, p, right - edge * .73f, bottom, edge, id);
  }

  static void arrow(Canvas c, Paint p, float x, float baseline, int edge, String label) {
    float y = baseline + (p.ascent() + p.descent()) * .5f;
    Path path = new Path();
    path.moveTo(x, y - edge * .21f);
    path.lineTo(x + edge * .5f, y);
    path.lineTo(x, y + edge * .21f);
    path.close();
    c.drawPath(path, p);
    c.drawText(label, x + edge * .73f, baseline, p);
  }

  static Bitmap add(Bitmap b, Roll r) {
    int e = edge(b.getWidth(), b.getHeight()), w = b.getWidth() + 2 * e, h = b.getHeight() + 2 * e;
    Bitmap framed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(framed);
    c.drawColor(black);
    mark(c, w, h, e, r);
    drawInside(c, b, new RectF(e, e, w - e, h - e), e);
    if (b != framed) b.recycle();
    return framed;
  }

  // Each arc uses the same normalized quarter, rotated clockwise.
  static Path outline(RectF r, float radius) {
    Path p = new Path();
    float rad = Math.min(radius, Math.min(r.width(), r.height()) * .5f);
    if (rad <= 0) {
      p.addRect(r, Path.Direction.CW);
      return p;
    }
    p.moveTo(r.left + rad, r.top);
    p.lineTo(r.right - rad, r.top);
    for (int i = 1; i <= Superellipse.STEPS; i++)
      p.lineTo(r.right - rad + rad * Superellipse.x(i), r.top + rad - rad * Superellipse.y(i));
    p.lineTo(r.right, r.bottom - rad);
    for (int i = 1; i <= Superellipse.STEPS; i++)
      p.lineTo(r.right - rad + rad * Superellipse.y(i), r.bottom - rad + rad * Superellipse.x(i));
    p.lineTo(r.left + rad, r.bottom);
    for (int i = 1; i <= Superellipse.STEPS; i++)
      p.lineTo(r.left + rad - rad * Superellipse.x(i), r.bottom - rad + rad * Superellipse.y(i));
    p.lineTo(r.left, r.top + rad);
    for (int i = 1; i <= Superellipse.STEPS; i++)
      p.lineTo(r.left + rad - rad * Superellipse.y(i), r.top + rad - rad * Superellipse.x(i));
    p.close();
    return p;
  }

  static Path opening(RectF r) {
    return outline(r, Superellipse.photoRadius(r.width(), r.height()));
  }

  // A shader fill anti-aliases the silhouette on both hardware and software canvases.
  static void drawInside(Canvas c, Bitmap b, RectF rect, float edge) {
    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    if (edge <= 0) {
      c.drawBitmap(b, null, rect, paint);
      return;
    }
    BitmapShader shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    Matrix matrix = new Matrix();
    matrix.setRectToRect(
        new RectF(0, 0, b.getWidth(), b.getHeight()), rect, Matrix.ScaleToFit.FILL);
    shader.setLocalMatrix(matrix);
    paint.setShader(shader);
    c.drawPath(opening(rect), paint);
  }

  // Export a single coverage tile for the streaming TIFF writer, not a full-frame bitmap.
  static int[] corner(int w, int h, int size) {
    Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(b);
    Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
    white.setColor(Color.WHITE);
    canvas.drawPath(opening(new RectF(0, 0, w, h)), white);
    int[] tile = new int[size * size];
    b.getPixels(tile, 0, size, 0, 0, size, size);
    b.recycle();
    return tile;
  }

  static final class Print extends View {
    Roll roll;
    Bitmap b;
    boolean selected, waiting = true, edge = true;
    float aspect = .75f;
    int maxH = Integer.MAX_VALUE;

    Print(Context c, Roll a) {
      super(c);
      roll = a;
      setContentDescription("第 " + a.frameNo + " 帧 " + a.name);
    }

    void show(Bitmap bitmap) {
      b = bitmap;
      waiting = false;
      if (b != null) {
        float ratio = b.getWidth() / (float) b.getHeight();
        if (Math.abs(ratio - aspect) > .001) {
          aspect = ratio;
          requestLayout();
        }
      }
      invalidate();
    }

    protected void onMeasure(int w, int h) {
      int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
      int desired = Math.max(1, Math.round(width / aspect));
      setMeasuredDimension(
          width, MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? height : Math.min(maxH, desired));
    }

    int previewEdge() {
      if (!edge) return 0;
      float side = Math.min(getWidth() / Math.max(1f, aspect), getHeight() * Math.min(1f, aspect));
      return Math.max(1, Math.round(side * BORDER / (1 + 2 * BORDER)));
    }

    RectF area() {
      float w = Math.min(getWidth(), getHeight() * aspect), h = w / aspect;
      float e = previewEdge();
      float iw = Math.min(w - 2 * e, (h - 2 * e) * aspect), ih = iw / aspect;
      return new RectF(
          (getWidth() - iw) / 2,
          (getHeight() - ih) / 2,
          (getWidth() + iw) / 2,
          (getHeight() + ih) / 2);
    }

    protected void onDraw(Canvas c) {
      if (b == null || b.isRecycled()) {
        Paint p = new Paint(3);
        p.setColor(waiting ? 0x22000000 : 0xff463d49);
        c.drawRect(0, 0, getWidth(), getHeight(), p);
        if (!waiting) {
          p.setColor(stamp);
          p.setTextSize(14 * getResources().getDisplayMetrics().density);
          p.setTextAlign(Paint.Align.CENTER);
          c.drawText("无法读取", getWidth() / 2, getHeight() / 2, p);
        }
        return;
      }
      RectF rect = area();
      float w = rect.width(), h = rect.height();
      int e = previewEdge();
      Paint p = new Paint(3);
      p.setColor(black);
      c.drawRect(rect.left - e, rect.top - e, rect.right + e, rect.bottom + e, p);
      if (edge) {
        c.save();
        c.translate(rect.left - e, rect.top - e);
        mark(c, Math.round(w) + e * 2, Math.round(h) + e * 2, e, roll);
        c.restore();
      }
      drawInside(c, b, rect, e);
      if (selected) {
        p.setColor(0x40000000);
        c.drawPath(opening(rect), p);
        p.setColor(Kit.gold);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(4, e * .32f));
        c.drawPath(opening(rect), p);
      }
    }
  }
}
