package studio.film400;

import android.hardware.camera2.*;
import android.util.SizeF;
import android.view.*;
import android.widget.*;
import java.util.*;

final class CameraPanel {
  final Main a;
  final Kit k;
  TextView save, wb, flash, mp;
  Kit.Mark bolt;
  int flashMode = 1, mm;
  boolean hasFlash, faces;
  final List<Integer> modes = new ArrayList<>();

  CameraPanel(Main a) {
    this.a = a;
    k = a.k;
  }

  void strip(LinearLayout strip) {
    k.pad(strip, 10, 0);
    a.mode = k.title("", 11, a.white);
    a.mode.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    a.mode.setSingleLine(true);
    a.mode.setAutoSizeTextTypeUniformWithConfiguration(
        8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    k.stretch(strip, a.mode, 1.6f);
    a.mode.setOnClickListener(v -> a.chooseLut());
    a.mode.setEllipsize(android.text.TextUtils.TruncateAt.END);
    a.mode.setOnLongClickListener(
        v -> {
          a.showDial(true);
          return true;
        });
    save = k.pill("", Kit.ink, a.amber, 11, v -> auto(!auto()));
    k.pad(save, 9, 0);
    strip.addView(save, -2, k.d(32));
    paintSave();
    a.evButton = a.label("0 EV", 12, a.amber);
    k.stretch(strip, a.evButton, 1);
    a.evButton.setOnClickListener(v -> a.showDial(false));
    mp = k.title("— MP", 11, a.white);
    mp.setBackground(k.shape(0x11ffffff, 9));
    mp.setContentDescription("按住查看原图");
    strip.addView(mp, k.d(53), k.d(31));
    mp.setOnTouchListener(
        (v, e) -> {
          boolean active = e.getActionMasked() == 0 || e.getActionMasked() == 2;
          a.finder.compare = active;
          v.setAlpha(active ? .55f : 1);
          a.finder.requestRender();
          return true;
        });
  }

  boolean auto() {
    return k.prefs.getBoolean("saveJpeg", true);
  }

  void auto(boolean on) {
    k.prefs.edit().putBoolean("saveJpeg", on).apply();
    paintSave();
  }

  void paintSave() {
    save.setText(auto() ? "存入相册" : "仅灯箱");
    save.setTextColor(auto() ? Kit.ink : Kit.milk);
    save.setBackground(k.shape(auto() ? a.amber : 0x22ffffff, 18));
  }

  void buttons(LinearLayout tools) {
    LinearLayout white = k.line(false), light = k.line(false);
    for (LinearLayout line : new LinearLayout[] {white, light}) {
      line.setGravity(Gravity.CENTER);
      tools.addView(line, -1, k.d(46));
    }
    white.addView(k.icon("wb", "白平衡", Kit.milk, null).size(19), k.d(28), -1);
    wb = k.title("", 11, Kit.milk);
    white.addView(wb, k.d(67), -1);
    updateWB();
    Kit.touch(white, this::balance);
    bolt = k.icon("flashOff", "闪光灯", Kit.milk, null).size(19);
    light.addView(bolt, k.d(28), -1);
    flash = k.title("闪光灯", 11, Kit.milk);
    light.addView(flash, k.d(67), -1);
    Kit.touch(
        light,
        v -> {
          if (a.busy || !hasFlash || modes.size() < 2) {
            a.msg("当前镜头无法切换闪光灯");
            return;
          }
          flashMode = modes.get((modes.indexOf(flashMode) + 1) % modes.size());
          showFlash();
          a.repeat();
        });
  }

  void updateWB() {
    wb.setText(a.recipe[2] == 0 && a.recipe[3] == 0 ? "自动白平衡" : Grade.label(2, a.recipe[2]));
  }

  void adjust(int i, int n) {
    a.recipe[i] = n;
    Recipe.store(a, a.recipe);
    a.finder.recipe = a.recipe.clone();
    a.finder.requestRender();
    updateWB();
  }

  void balance(View anchor) {
    Sheet s = new Sheet(k, anchor, "白平衡");
    int[] v = a.recipe;
    s.slider("色温参考", -350, 450, v[2], x -> Grade.label(2, x), x -> adjust(2, x));
    s.slider("色调", -50, 50, v[3], x -> Grade.label(3, x), x -> adjust(3, x));
    s.space();
    s.item(
        "恢复自动白平衡",
        "reset",
        () -> {
          adjust(2, 0);
          adjust(3, 0);
        });
    s.note("在相机自动白平衡基础上调整颜色。5500 K 为中性参考。");
    s.show();
  }

  void showFlash() {
    bolt.set(flashMode == 2 ? "autoFlash" : flashMode == 3 ? "flash" : "flashOff");
    flash.setText(!hasFlash ? "无闪光灯" : flashMode == 2 ? "自动闪光" : flashMode == 3 ? "闪光开启" : "闪光关闭");
    bolt.tint(flashMode == 1 ? Kit.milk : Kit.gold);
    flash.setAlpha(hasFlash ? 1 : .55f);
    bolt.setAlpha(hasFlash ? 1 : .55f);
  }

  void setup(CameraCharacteristics c) {
    int[] ae = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
    modes.clear();
    modes.add(1);
    hasFlash = Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE));
    if (hasFlash && ae != null) for (int x : ae) if (x == 2 || x == 3) modes.add(x);
    flashMode = 1;
    showFlash();
    faces = false;
    int[] scenes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES);
    if (scenes != null)
      for (int x : scenes) if (x == CaptureRequest.CONTROL_SCENE_MODE_FACE_PRIORITY) faces = true;
    SizeF size = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
    float[] focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
    mm = 0;
    if (size != null && size.getWidth() > 0 && focal != null && focal.length > 0)
      mm = (int) Math.round(43.267 * focal[0] / Math.hypot(size.getWidth(), size.getHeight()));
  }

  void apply(CaptureRequest.Builder b) {
    if (hasFlash && modes.size() > 1) b.set(CaptureRequest.CONTROL_AE_MODE, flashMode);
    if (faces) {
      boolean enable = k.prefs.getBoolean("faces", false);
      b.set(
          CaptureRequest.CONTROL_MODE,
          enable ? CaptureRequest.CONTROL_MODE_USE_SCENE_MODE : CaptureRequest.CONTROL_MODE_AUTO);
      b.set(
          CaptureRequest.CONTROL_SCENE_MODE,
          enable
              ? CaptureRequest.CONTROL_SCENE_MODE_FACE_PRIORITY
              : CaptureRequest.CONTROL_SCENE_MODE_DISABLED);
    }
  }

  String ratio(float z) {
    return String.format(Locale.US, "%.2f", z).replaceAll("0+$", "").replaceAll("[.]$", "") + "×";
  }

  void stops() {
    a.zoomRow.removeAllViews();
    if (a.rawReader != null) {
      a.controls.zoom = 1;
      a.add(a.zoomRow, a.label("1×    ·    RAW + JPEG", 13, k.accent));
    } else
      for (float z : a.controls.stops()) {
        boolean chosen = z == a.controls.zoom;
        String tag = mm > 0 ? String.valueOf(Math.round(mm * z)) : ratio(z);
        TextView t = k.title(tag, 15, chosen ? Kit.ink : k.fg);
        t.setBackground(k.shape(chosen ? a.amber : k.soft, 11));
        String desc = ratio(z) + (mm > 0 ? " · 约 " + tag + " mm" : "");
        t.setContentDescription(desc);
        t.setTooltipText(desc);
        t.setSelected(chosen);
        LinearLayout.LayoutParams par = new LinearLayout.LayoutParams(0, -1, 1);
        par.setMargins(k.d(3), 0, k.d(3), 0);
        a.zoomRow.addView(t, par);
        t.setOnClickListener(
            v -> {
              if (a.busy || a.session == null) return;
              a.controls.zoom = z;
              a.repeat();
              stops();
              v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            });
      }
    k.gap(a.zoomRow, 3);
    View flip = k.icon("flip", "前后镜头切换", k.fg, v -> a.switchCamera());
    flip.setBackground(k.shape(k.soft, 11));
    a.zoomRow.addView(flip, k.d(49), -1);
    a.refresh();
  }

  void describe() {
    String focal = mm > 0 ? " · " + Math.round(mm * a.controls.zoom) + " mm" : "";
    String name = Styles.name(a, a.current);
    if (name.codePointCount(0, name.length()) > 10)
      name = name.substring(0, name.offsetByCodePoints(0, 9)) + "…";
    a.mode.setText((a.current.equals("film") ? "F 400" + focal : name) + " · " + a.power + "% ▾");
  }
}
