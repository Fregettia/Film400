package studio.film400;

import android.content.*;
import android.widget.SeekBar;

final class Recipe {
  static SharedPreferences studio(Context c) {
    return c.getSharedPreferences("studio", 0);
  }

  static int[] defaults(Context c) {
    SharedPreferences old = c.getSharedPreferences("Main", 0), pref = studio(c);
    int[] v = Grade.empty();
    v[0] = old.getInt("amount", 100);
    v[6] = old.getInt("grain", 0);
    v[7] = old.getInt("glow", 0);
    for (int i = 0; i < v.length; i++) v[i] = Grade.limit(i, pref.getInt("default" + i, v[i]));
    v[1] = 0;
    return v;
  }

  static void store(Context c, int[] values) {
    SharedPreferences.Editor e = studio(c).edit();
    for (int i = 0; i < values.length; i++) e.putInt("default" + i, values[i]);
    e.apply();
  }

  static int[] load(SharedPreferences p, String id) {
    int[] v = Grade.empty();
    boolean old = !p.contains(id + "schema");
    for (int i = 0; i < v.length; i++) {
      int x = p.getInt(id + "v" + i, v[i]);
      if (old) {
        if (i == 1) x *= 10;
        if (i == 2) x *= 5;
      }
      v[i] = Grade.limit(i, x);
    }
    return v;
  }

  static void options(
      Sheet s, int[] v, boolean global, String lutName, Sheet.Action profile, Sheet.Action onEdit) {
    s.item("滤镜库  ·  " + lutName, "colors", profile);
    s.heading("独立肤色调整");
    SeekBar skin =
        s.slider(
            "肤色",
            0,
            150,
            v[5],
            x -> x + "%",
            x -> {
              v[5] = x;
              onEdit.go();
            });
    s.preset(skin, new String[] {"原色 0", "轻微 50", "标准 100", "浓郁 150"}, new int[] {0, 50, 100, 150});
    s.note("轻提肤色，保留面部的亮度层次和纹理。");
    s.slider(
        "高光细节",
        0,
        100,
        v[4],
        x -> x + "%",
        x -> {
          v[4] = x;
          onEdit.go();
        });
    s.note("增加高光过渡。已经过曝成纯白的 JPEG 区域无法恢复。");
    for (int ix : new int[] {7, 6}) {
      final int i = ix;
      int[] previous = {v[i] > 0 ? v[i] : (i == 7 ? 36 : 38)};
      SeekBar[] adjust = new SeekBar[1];
      android.widget.Switch enabled =
          s.toggle(
              i == 6 ? "胶片颗粒" : "柔光扩散",
              v[i] > 0,
              k -> {
                if (k == 0 && v[i] > 0) previous[0] = v[i];
                if (k > 0 && v[i] == 0) v[i] = previous[0];
                if (k == 0) v[i] = 0;
                adjust[0].setProgress(v[i]);
                onEdit.go();
              });
      adjust[0] =
          s.slider(
              "强度",
              0,
              100,
              v[i],
              x -> x + "%",
              x -> {
                v[i] = x;
                enabled.setChecked(x > 0);
                onEdit.go();
              });
      s.space();
    }
    s.heading("镜头暗角");
    s.options(
        Grade.vignette,
        v[8],
        x -> {
          v[8] = x;
          onEdit.go();
        });
    s.note("「镜头」模拟自然边缘衰减。选择 1 获得更明显的暗角。");
    s.heading("色彩配置");

    s.slider(
        "滤镜强度",
        0,
        100,
        v[0],
        x -> x + "%",
        x -> {
          v[0] = x;
          onEdit.go();
        });
    s.slider(
        "白平衡参考",
        -350,
        450,
        v[2],
        x -> Grade.label(2, x),
        x -> {
          v[2] = x;
          onEdit.go();
        });
    s.slider(
        "色调",
        -50,
        50,
        v[3],
        x -> Grade.label(3, x),
        x -> {
          v[3] = x;
          onEdit.go();
        });
    s.note("以自动白平衡为基础，5500 K 为中性参考。" + (global ? "只影响新拍摄和新导入的照片。" : "仅保存到此张底片。"));
  }
}
