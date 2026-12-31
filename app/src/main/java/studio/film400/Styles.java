package studio.film400;

import android.content.*;
import java.io.*;
import java.util.*;

final class Styles {
  static final String[] ids = {
    "film", "hasselblad_xpan", "leica_chrome", "snow", "amber", "night", "silver"
  };
  static final String[] labels = {"Film 400", "XPan", "Chrome", "雪原", "蜜糖", "霓虹", "银盐"};
  static final String[] hints = {
    "V3 原始配方", "哈苏风格 · 冷影暖光", "徕卡风格 · 浓郁反差", "清透冷白 · 雪景", "暖肤柔光 · 人像", "青影橙光 · 夜景", "高反差黑白 · 街头"
  };
  static final int[] amounts = {100, 80, 50, 82, 75, 80, 100};

  static int index(String id) {
    return Arrays.asList(ids).indexOf(id);
  }

  static String name(Context c, String id) {
    int i = index(id);
    return i >= 0 ? labels[i] : Recipe.studio(c).getString("name." + id, "已存配方");
  }

  static String selected(Context c) {
    return Recipe.studio(c).getString("selected", "film");
  }

  static int amount(Context c, String id) {
    int i = index(id);
    return Recipe.studio(c).getInt("amount." + id, i < 0 ? 100 : amounts[i]);
  }

  static List<String> library(Context c) {
    String value = Recipe.studio(c).getString("library", "");
    return value.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(value.split(",")));
  }

  static void remove(Context c, String id) {
    List<String> list = library(c);
    list.remove(id);
    Recipe.studio(c).edit().putString("library", String.join(",", list)).apply();
  }

  static synchronized String add(Context c, InputStream in, String title) throws IOException {
    Lut lut = Lut.read(in);
    String id = Roll.snapshot(c, lut);
    List<String> list = library(c);
    String label = title.replaceFirst("(?i)\\.cube$", "").trim();
    SharedPreferences p = Recipe.studio(c);
    SharedPreferences.Editor e = p.edit();
    if (!p.contains("name." + id)) e.putString("name." + id, label.isEmpty() ? "我的 LUT" : label);
    list.remove(id);
    list.add(0, id);
    e.putString("library", String.join(",", list)).apply();
    return id;
  }

  static void migrate(Context c) {
    SharedPreferences p = Recipe.studio(c);
    if (p.contains("selected")) return;
    String active = "film";
    File f = new File(c.getFilesDir(), "custom.cube");
    if (f.isFile())
      try {
        String id = add(c, new FileInputStream(f), "原有自定义 LUT");
        if (c.getSharedPreferences("Main", 0).getBoolean("custom", false)) active = id;
      } catch (Exception ignored) {
      }
    p.edit()
        .putString("selected", active)
        .putInt("amount." + active, Recipe.defaults(c)[0])
        .apply();
  }

  static Lut builtIn(Context c, String id) throws IOException {
    int i = index(id);
    if (i == 1 || i == 2) return Lut.read(c.getAssets().open("looks/" + id + ".cube"));
    if (i < 3) throw new IOException("未知风格");
    return Creative.create(i);
  }
}
