package studio.film400;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;
import java.util.concurrent.*;

// The user opts in by placing a widget. Only starred, visible frames may be shown.
public final class Favorites extends AppWidgetProvider {
  private static final ExecutorService queue = Executors.newSingleThreadExecutor();

  public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
    PendingResult result = goAsync();
    queue.execute(
        () -> {
          try {
            paint(context.getApplicationContext());
          } finally {
            if (result != null) result.finish();
          }
        });
  }

  static void refresh(Context c) {
    Context app = c.getApplicationContext();
    queue.execute(() -> paint(app));
  }

  private static void paint(Context c) {
    AppWidgetManager manager = AppWidgetManager.getInstance(c);
    if (manager == null) return;
    int[] ids = manager.getAppWidgetIds(new ComponentName(c, Favorites.class));
    if (ids.length == 0) return;
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.favorites);
    v.setOnClickPendingIntent(
        R.id.gallery,
        PendingIntent.getActivity(c, 1, new Intent(c, Table.class), PendingIntent.FLAG_IMMUTABLE));
    v.setOnClickPendingIntent(
        R.id.shutter,
        PendingIntent.getActivity(c, 2, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE));
    try {
      List<Roll> frames = Roll.list(c);
      frames.removeIf(a -> !a.star);
      if (!frames.isEmpty()) {
        int i = (int) (System.currentTimeMillis() / 3600000L % frames.size());
        Bitmap b = frames.get(i).thumbnail(384);
        v.setImageViewBitmap(R.id.photo, b);
        v.setViewVisibility(R.id.empty, View.GONE);
      } else {
        v.setViewVisibility(R.id.empty, View.VISIBLE);
        v.setImageViewBitmap(R.id.photo, null);
      }
    } catch (Exception | OutOfMemoryError e) {
      v.setImageViewBitmap(R.id.photo, null);
      v.setViewVisibility(R.id.empty, View.VISIBLE);
    }
    manager.updateAppWidget(ids, v);
  }
}
