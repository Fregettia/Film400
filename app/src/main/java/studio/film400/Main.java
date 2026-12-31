package studio.film400;

import static android.Manifest.permission.CAMERA;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
  Kit k;
  int[] recipe, shotRecipe;
  final int amber = 0xffffb900, white = 0xfff4f1e8;
  Handler ui = new Handler(Looper.getMainLooper());
  ExecutorService worker = Executors.newSingleThreadExecutor();
  Finder finder;
  SurfaceTexture source;
  Surface surface;
  CameraDevice device;
  CameraCaptureSession session;
  ImageReader reader;
  TextView mode, status, shoot, thumb;
  int power;
  final Controls controls = new Controls();
  LinearLayout zoomRow;
  Dial dial;
  CameraPanel panel;
  TextView evButton;
  boolean shotPublic, shotMirror;
  boolean front, ratio;
  Rect sensor;
  CaptureRequest.Builder preview;
  ImageView miniature;
  String current = "film", shotStyle;
  LookPicker looks;
  TextView signature;
  long shotTime;
  boolean shotEdge;

  void caption() {
    String label = Imprint.text(k);
    signature.setText(label);
    signature.setVisibility(label.isEmpty() ? View.GONE : View.VISIBLE);
  }

  void borders() {
    Imprint.edit(k, null, this::caption);
  }

  CameraCharacteristics cameraInfo;
  ImageReader rawReader;
  RawPair pending;
  boolean rawMode, blocked;

  void toggleRaw() {
    if (busy) return;
    if (session == null) {
      open();
      return;
    }
    if (front || RawPair.supported(cameraInfo) == null) {
      msg("当前镜头未提供 Bayer RAW，请使用支持 RAW 的后置镜头");
      return;
    }
    boolean enable = rawReader == null;
    if (enable) {
      new AlertDialog.Builder(this)
          .setTitle("RAW + JPEG")
          .setMessage("使用后置 1× 拍摄。DNG 原片保存在 Pictures/Film400。JPEG 按相册设置保存。灯箱会读取这份 DNG，请保留它。")
          .setPositiveButton("启用", (dlg, w) -> changeRaw(true))
          .setNegativeButton("取消", null)
          .show();
    } else changeRaw(false);
  }

  void changeRaw(boolean enable) {
    if (busy || session == null) return;
    rawMode = enable;
    blocked = false;
    getPreferences(0).edit().putBoolean("rawMode", enable).apply();
    controls.zoom = 1;
    close();
    open();
  }

  void fallback() {
    if (rawReader == null) {
      fail();
      return;
    }
    blocked = true;
    close();
    msg("当前设备无法同时输出 RAW 和 JPEG，已切回 JPEG");
    ui.postDelayed(this::open, 250);
  }

  boolean active, opening, busy;
  int generation, angle;
  Lut built, shot;
  float amount;

  int dp(int v) {
    return Math.round(getResources().getDisplayMetrics().density * v);
  }

  void msg(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  TextView label(String s, int size, int color) {
    TextView t = new TextView(this);
    t.setGravity(Gravity.CENTER);
    t.setTextColor(color);
    t.setTextSize(size);
    t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    t.setText(s);
    return t;
  }

  LinearLayout line(LinearLayout root, int h) {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER);
    root.addView(l, -1, dp(h));
    return l;
  }

  void add(LinearLayout l, View t) {
    l.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
  }

  void circle(TextView t, int color) {
    GradientDrawable d = new GradientDrawable();
    d.setShape(GradientDrawable.OVAL);
    d.setColor(color);
    d.setStroke(dp(2), white);
    GradientDrawable inner = new GradientDrawable();
    inner.setShape(GradientDrawable.OVAL);
    inner.setColor(color == white ? amber : white);
    d.setColor(0xff39333f);
    android.graphics.drawable.LayerDrawable layers =
        new android.graphics.drawable.LayerDrawable(
            new android.graphics.drawable.Drawable[] {d, inner});
    layers.setLayerInset(1, dp(6), dp(6), dp(6), dp(6));
    t.setBackground(layers);
  }

  protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    k = new Kit(this);
    recipe = Recipe.defaults(this);
    panel = new CameraPanel(this);
    k.system(k.light, k.bg);
    LinearLayout root = k.line(true);
    root.setBackgroundColor(k.bg);
    FrameLayout page = new FrameLayout(this);
    page.addView(root);
    setContentView(page);
    LinearLayout top = line(root, 56);
    k.pad(top, 19, 0);
    LinearLayout logo = k.line(false);
    add(top, logo);
    logo.addView(k.brand(k.accent), -2, -1);
    signature = k.title("", 11, k.accent);
    signature.setSingleLine();
    signature.setEllipsize(android.text.TextUtils.TruncateAt.END);
    signature.setBackground(k.shape(k.soft, 9));
    k.pad(signature, 6, 0);
    k.gap(logo, 5);
    logo.addView(signature, new LinearLayout.LayoutParams(0, dp(26), 1));
    caption();
    logo.setOnClickListener(v -> borders());
    logo.setContentDescription("Film 400 · 设置边框和文字");
    status = k.title("准备中", 12, k.fg);
    top.addView(status, dp(68), -1);
    rawMode = getPreferences(0).getBoolean("rawMode", false);
    status.setOnClickListener(v -> toggleRaw());
    top.addView(k.icon("colors", "色彩设置", k.fg, v -> palette(v)), dp(48), -1);
    top.addView(k.icon("settings", "相机设置", k.fg, v -> settingsMenu(v)), dp(42), -1);
    FrameLayout box =
        new FrameLayout(this) {
          protected void onMeasure(int x, int y) {
            super.onMeasure(x, y);
            int w = Math.min(getMeasuredWidth(), getMeasuredHeight() * 3 / 4);
            if (finder != null)
              finder.measure(
                  MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                  MeasureSpec.makeMeasureSpec(w * 4 / 3, MeasureSpec.EXACTLY));
          }
        };
    LinearLayout.LayoutParams frame = new LinearLayout.LayoutParams(-1, 0, 1);
    frame.setMargins(dp(12), 0, dp(12), 0);
    root.addView(box, frame);
    finder = new Finder(this);
    box.addView(finder, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    finder.paper = k.light;
    finder.grid = k.prefs.getBoolean("grid", false);
    finder.recipe = recipe.clone();
    finder.grain = recipe[6] / 100f;
    finder.glow = recipe[7] / 100f;
    develop = new Develop(this);
    page.addView(develop, -1, -1);
    try {
      built = Roll.load(this, "film");
      Styles.migrate(this);
      current = Styles.selected(this);
      finder.lut = Roll.load(this, current);
    } catch (Exception ex) {
      if (built == null) throw new IllegalStateException(ex);
      current = "film";
      finder.lut = built;
      k.prefs.edit().putString("selected", current).apply();
      msg("原 LUT 无法读取，已恢复 Film 400");
    }
    zoomRow = line(root, 60);
    k.pad(zoomRow, 12, 9);
    LinearLayout strip = line(root, 42);
    strip.setBackgroundColor(Kit.deck);
    panel.strip(strip);
    power = recipe[0];
    finder.strength = power / 100f;
    refresh();
    LinearLayout bottom = line(root, 111);
    bottom.setBackgroundColor(Kit.deck);
    LinearLayout gallery = new LinearLayout(this);
    gallery.setOrientation(1);
    gallery.setGravity(Gravity.CENTER);
    add(bottom, gallery);
    miniature = new ImageView(this);
    miniature.setScaleType(ImageView.ScaleType.CENTER_CROP);
    miniature.setBackground(chip(0xff332f39, 12));
    miniature.setClipToOutline(true);
    gallery.addView(miniature, dp(59), dp(59));
    thumb = label("灯箱", 11, white);
    gallery.addView(thumb, -1, dp(20));
    gallery.setOnClickListener(v -> thumb.performClick());
    thumb.setOnClickListener(
        v -> {
          if (busy) {
            msg("请等待显影完成");
            return;
          }
          startActivity(new Intent(this, Table.class));
        });
    shoot = label("", 16, Color.BLACK);
    circle(shoot, white);
    bottom.addView(shoot, dp(78), dp(78));
    shoot.setContentDescription("拍照");
    shoot.setOnClickListener(v -> capture());
    LinearLayout tools = k.line(true);
    tools.setGravity(Gravity.CENTER);
    add(bottom, tools);
    panel.buttons(tools);
    dial = new Dial(this);
    FrameLayout.LayoutParams panel =
        new FrameLayout.LayoutParams(dp(310), dp(310), Gravity.BOTTOM | Gravity.RIGHT);
    panel.bottomMargin = dp(102);
    page.addView(dial, panel);
    root.setOnApplyWindowInsetsListener(
        (v, in) -> {
          int left = in.getSystemWindowInsetLeft(),
              right = in.getSystemWindowInsetRight(),
              bottomInset = in.getSystemWindowInsetBottom();
          v.setPadding(left, in.getSystemWindowInsetTop(), right, bottomInset);
          if (panel.bottomMargin != dp(102) + bottomInset) {
            panel.bottomMargin = dp(102) + bottomInset;
            dial.setLayoutParams(panel);
          }
          return in;
        });
  }

  GradientDrawable chip(int color, int radius) {
    GradientDrawable shape = new GradientDrawable();
    shape.setColor(color);
    shape.setCornerRadius(dp(radius));
    return shape;
  }

  void thumbnail() {
    int token = animationId;
    worker.execute(
        () -> {
          try {
            List<Roll> list = Roll.list(this);
            Bitmap b = list.isEmpty() ? null : list.get(0).thumbnail(240);
            ui.post(
                () -> {
                  if (active && animationId == token) miniature.setImageBitmap(b);
                });
          } catch (Exception | OutOfMemoryError ignored) {
          }
        });
  }

  void refresh() {
    panel.describe();
    if (panel.wb != null) panel.updateWB();
    finder.requestRender();
  }

  void showDial(boolean film) {
    if (!film && (session == null || controls.lo == controls.hi)) {
      msg("当前相机不支持曝光补偿或尚未就绪");
      return;
    }
    if (dial.isShown() && dial.film == film) dial.hide();
    else dial.show(film);
  }

  void setPower(int k) {
    this.k.prefs.edit().putInt("amount." + current, k).apply();
    recipe[0] = k;
    Recipe.store(this, recipe);
    power = k;
    finder.strength = k / 100f;
    refresh();
    getPreferences(0).edit().putInt("amount", power).apply();
  }

  void setEv(int k) {
    controls.ev = controls.limit(k);
    evButton.setText(controls.value(controls.ev));
    repeat();
  }

  void switchCamera() {
    if (busy || opening) return;
    if (checkSelfPermission(CAMERA) != 0) {
      requestPermissions(new String[] {CAMERA}, 1);
      return;
    }
    try {
      CameraManager mgr = getSystemService(CameraManager.class);
      for (String id : mgr.getCameraIdList()) {
        if (mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
            == (front ? 1 : 0)) {
          dial.hide();
          close();
          front = !front;
          controls.zoom = 1;
          controls.ev = 0;
          open();
          return;
        }
      }
    } catch (Exception ignored) {
    }
    msg("没有可用的另一侧镜头");
  }

  void setup(CameraCharacteristics c) {
    android.util.Range<Integer> range = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
    android.util.Rational step = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
    sensor = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
    Float max = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
    android.util.Range<Float> z =
        Build.VERSION.SDK_INT >= 30 ? c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) : null;
    ratio = z != null;
    controls.configure(
        range == null ? 0 : range.getLower(),
        range == null ? 0 : range.getUpper(),
        step == null ? 0 : step.floatValue(),
        ratio ? z.getLower() : 1,
        ratio ? z.getUpper() : (max == null || sensor == null ? 1 : max));
    panel.setup(c);
    evButton.setText(controls.lo == controls.hi ? "EV —" : controls.value(controls.ev));
    panel.stops();
  }

  void settings(CaptureRequest.Builder b) {
    panel.apply(b);
    if (controls.lo != controls.hi)
      b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, controls.ev);
    if (ratio && Build.VERSION.SDK_INT >= 30)
      b.set(CaptureRequest.CONTROL_ZOOM_RATIO, controls.zoom);
    else if (sensor != null && controls.max > 1) {
      int x = controls.crop(sensor.width()) / 2, y = controls.crop(sensor.height()) / 2;
      b.set(
          CaptureRequest.SCALER_CROP_REGION,
          new Rect(
              sensor.centerX() - x,
              sensor.centerY() - y,
              sensor.centerX() + x,
              sensor.centerY() + y));
    }
  }

  void repeat() {
    if (session == null || preview == null) return;
    try {
      settings(preview);
      session.setRepeatingRequest(preview.build(), null, ui);
    } catch (Exception e) {
      msg("当前镜头无法应用此设置");
    }
  }

  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (result != RESULT_OK || data == null) return;
    if (code == Backup.CODE && data.getData() != null) Backup.write(this, data.getData());
    if (code == LookPicker.PICK) {
      if (looks == null) chooseLut();
      looks.receive(data);
    }
  }

  protected void onResume() {
    super.onResume();
    active = true;
    caption();
    if (looks == null && Styles.index(current) < 0 && !Styles.library(this).contains(current)) {
      current = "film";
      finder.lut = built;
      k.prefs.edit().putString("selected", current).apply();
      setPower(Styles.amount(this, current));
    } else refresh();
    thumbnail();
    finder.onResume();
    if (checkSelfPermission(CAMERA) != 0) requestPermissions(new String[] {CAMERA}, 1);
    else open();
  }

  public void onRequestPermissionsResult(int c, String[] p, int[] r) {
    super.onRequestPermissionsResult(c, p, r);
    if (checkSelfPermission(CAMERA) == 0) open();
    else status.setText("需要相机权限");
  }

  protected void onPause() {
    active = false;
    animationId++;
    develop.stop();
    dial.hide();
    close();
    finder.onPause();
    if (source != null) source.release();
    source = null;
    super.onPause();
  }

  protected void onDestroy() {
    worker.shutdown();
    super.onDestroy();
  }

  void ready(SurfaceTexture s) {
    if (!active) {
      s.release();
      return;
    }
    if (source != null && source != s) {
      close();
      source.release();
    }
    source = s;
    open();
  }

  boolean processing;
  Develop develop;
  float shotGrain, shotGlow;
  int animationId;

  String turnKey() {
    return front ? "v4_front" : "v4_back";
  }

  void palette(View anchor) {
    dial.hide();
    Sheet s = new Sheet(k, anchor, "色彩设置");
    Recipe.options(
        s,
        recipe,
        true,
        Styles.name(this, current),
        this::chooseLut,
        () -> {
          finder.recipe = recipe.clone();
          finder.grain = recipe[6] / 100f;
          finder.glow = recipe[7] / 100f;
          setPower(recipe[0]);
        });
    s.show();
  }

  void chooseLut() {
    dial.hide();
    looks =
        new LookPicker(
            k,
            worker,
            current,
            finder.lut,
            power,
            null,
            (id, l, n) -> {
              current = id;
              finder.lut = l;
              k.prefs.edit().putString("selected", id).apply();
              setPower(n);
            });
    looks.onClose = () -> looks = null;
  }

  void settingsMenu(View anchor) {
    Sheet s = new Sheet(k, anchor, "相机设置");
    s.item("胶片边框 · 日期与署名", "film", this::borders);
    s.item("胶片与 LUT", "colors", this::chooseLut);
    s.heading("相机配色");
    s.options(
        new String[] {"深梅紫", "奶油白"},
        k.light ? 1 : 0,
        i -> {
          if (k.light != (i == 1) && !busy) {
            k.prefs.edit().putBoolean("cream", i == 1).apply();
            s.close();
            recreate();
          }
        });
    s.note("只改变取景器界面，不影响照片的颜色。");
    s.heading("拍摄与存储");
    s.toggle("自动保存 JPEG 到相册", panel.auto(), x -> panel.auto(x == 1));
    s.note("关闭后，JPEG 仅保留在灯箱内。RAW 模式的 DNG 原片始终另存到 Pictures/Film400。");
    s.toggle(
        "前置成片镜像",
        k.prefs.getBoolean("selfie", false),
        x -> k.prefs.edit().putBoolean("selfie", x == 1).apply());
    s.toggle(
        "九宫格",
        finder.grid,
        x -> {
          finder.grid = x == 1;
          finder.requestRender();
          k.prefs.edit().putBoolean("grid", finder.grid).apply();
        });
    if (panel.faces)
      s.toggle(
          "人脸优先测光",
          k.prefs.getBoolean("faces", false),
          x -> {
            k.prefs.edit().putBoolean("faces", x == 1).apply();
            repeat();
          });
    s.space();
    s.item(rawReader == null ? "启用 RAW + JPEG" : "切换至 JPEG", "camera", this::toggleRaw);

    s.item("取景方向与镜像", "rotate", this::effects);
    s.heading("灯箱");
    s.item(
        "备份灯箱原片与配方",
        "save",
        () -> {
          if (!busy) Backup.pick(this);
          else msg("请等待显影完成");
        });
    s.note("输出 ZIP，包含灯箱中的原片与调整记录。不包含回收站。卸载应用会清除灯箱私有数据。");
    s.value("本版累计拍摄", Integer.toString(k.prefs.getInt("shots", 0)));
    s.value("版本", "1.1.1");
    s.show();
  }

  void effects() {
    dial.hide();
    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(1);
    panel.setPadding(dp(14), dp(14), dp(14), dp(6));
    panel.setBackgroundColor(0xff34303c);

    TextView turn = label("预览顺时针 90°  ·  当前 +" + finder.extraTurn + "°", 13, amber);
    turn.setOnClickListener(
        v -> {
          finder.extraTurn = (finder.extraTurn + 90) % 360;
          getPreferences(0).edit().putInt(turnKey(), finder.extraTurn).apply();
          finder.requestRender();
          turn.setText("预览顺时针 90°  ·  当前 +" + finder.extraTurn + "°");
        });
    panel.addView(turn, -1, dp(46));
    TextView flipPreview = label(finder.flip ? "水平镜像 · 开" : "水平镜像 · 关", 13, amber);
    flipPreview.setOnClickListener(
        v -> {
          finder.flip = !finder.flip;
          getPreferences(0).edit().putBoolean(turnKey() + "flip", finder.flip).apply();
          finder.requestRender();
          flipPreview.setText(finder.flip ? "水平镜像 · 开" : "水平镜像 · 关");
        });
    panel.addView(flipPreview, -1, dp(40));
    TextView reset = label("恢复自动方向", 12, white);
    reset.setOnClickListener(
        v -> {
          finder.extraTurn = 0;
          finder.flip = false;
          flipPreview.setText("水平镜像 · 关");
          getPreferences(0).edit().remove(turnKey() + "flip").remove(turnKey()).apply();
          finder.requestRender();
          turn.setText("预览顺时针 90°  ·  当前 +0°");
        });
    panel.addView(reset, -1, dp(36));
    AlertDialog dlg =
        new AlertDialog.Builder(this).setView(panel).setPositiveButton("完成", null).create();
    dlg.getWindow().setGravity(Gravity.BOTTOM);
    dlg.getWindow().setDimAmount(.12f);
    dlg.show();
  }

  void close() {
    generation++;
    opening = false;
    preview = null;
    if (session != null) session.close();
    session = null;
    if (device != null) device.close();
    device = null;
    if (pending != null) {
      if (pending.jpg != null || pending.raw != null && pending.result != null)
        pending.complete(true);
      else {
        pending.cancel();
        pending = null;
      }
    }
    if (rawReader != null) {
      ImageReader old = rawReader;
      rawReader = null;
      old.setOnImageAvailableListener(null, null);
      worker.execute(old::close);
    }
    if (reader != null) reader.close();
    reader = null;
    if (surface != null) surface.release();
    surface = null;
    if (!processing) {
      develop.stop();
      reset();
    }
  }

  Size choose(Size[] list, int max) {
    Size best = null;
    double cost = Double.MAX_VALUE;
    for (Size s : list) {
      int w = s.getWidth(), h = s.getHeight();
      double k =
          Math.abs(w / (double) h - 4. / 3) * 10
              + Math.abs(Math.log(w / (double) max))
              + (w > max ? 4 : 0);
      if (k < cost) {
        cost = k;
        best = s;
      }
    }
    return best;
  }

  void open() {
    if (!active || source == null || opening || device != null || checkSelfPermission(CAMERA) != 0)
      return;
    opening = true;
    int gen = ++generation;
    try {
      CameraManager mgr = getSystemService(CameraManager.class);
      for (String id : mgr.getCameraIdList()) {
        CameraCharacteristics c = mgr.getCameraCharacteristics(id);
        if (c.get(CameraCharacteristics.LENS_FACING)
            != (front
                ? CameraCharacteristics.LENS_FACING_FRONT
                : CameraCharacteristics.LENS_FACING_BACK)) continue;
        cameraInfo = c;
        Size rawSize = !front && rawMode && !blocked ? RawPair.supported(c) : null;
        if (rawSize != null) {
          try {
            rawReader =
                ImageReader.newInstance(
                    rawSize.getWidth(), rawSize.getHeight(), ImageFormat.RAW_SENSOR, 2);
            rawReader.setOnImageAvailableListener(
                r -> {
                  if (gen != generation) return;
                  Image frame = r.acquireNextImage();
                  if (frame == null) return;
                  if (pending == null || pending.raw != null) {
                    frame.close();
                    return;
                  }
                  pending.raw = frame;
                  pending.complete(false);
                },
                ui);
          } catch (Exception ex) {
            blocked = true;
            if (rawReader != null) rawReader.close();
            rawReader = null;
            msg("无法开启 RAW，已使用 JPEG");
          }
        }
        setup(c);
        finder.mirror = front;
        StreamConfigurationMap m = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size p = choose(m.getOutputSizes(SurfaceTexture.class), 1440),
            j = choose(m.getOutputSizes(ImageFormat.JPEG), 4000);
        panel.mp.setText(Kit.number("%.0f MP", j.getWidth() * j.getHeight() / 1e6));
        angle = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
        finder.rotation = angle;
        finder.flip = getPreferences(0).getBoolean(turnKey() + "flip", false);
        finder.extraTurn = getPreferences(0).getInt(turnKey(), 0);
        finder.aspect =
            angle % 180 == 0
                ? p.getWidth() / (float) p.getHeight()
                : p.getHeight() / (float) p.getWidth();
        source.setDefaultBufferSize(p.getWidth(), p.getHeight());
        surface = new Surface(source);
        reader = ImageReader.newInstance(j.getWidth(), j.getHeight(), ImageFormat.JPEG, 2);
        reader.setOnImageAvailableListener(
            r -> {
              if (gen == generation) receive(r);
            },
            ui);
        mgr.openCamera(
            id,
            new CameraDevice.StateCallback() {
              public void onOpened(CameraDevice d) {
                if (gen != generation) {
                  d.close();
                  return;
                }
                device = d;
                opening = false;
                try {
                  ArrayList<Surface> targets =
                      new ArrayList<>(Arrays.asList(surface, reader.getSurface()));
                  if (rawReader != null) targets.add(rawReader.getSurface());
                  d.createCaptureSession(
                      targets,
                      new CameraCaptureSession.StateCallback() {
                        public void onConfigured(CameraCaptureSession s) {
                          if (gen != generation) {
                            s.close();
                            return;
                          }
                          try {
                            CaptureRequest.Builder b =
                                d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                            b.addTarget(surface);
                            settings(b);
                            preview = b;
                            s.setRepeatingRequest(b.build(), null, ui);
                            session = s;
                            if (!busy) reset();
                          } catch (Exception e) {
                            fallback();
                          }
                        }

                        public void onConfigureFailed(CameraCaptureSession s) {
                          if (gen == generation) fallback();
                        }
                      },
                      ui);
                } catch (Exception e) {
                  fallback();
                }
              }

              public void onDisconnected(CameraDevice d) {
                d.close();
                if (gen == generation) fail();
              }

              public void onError(CameraDevice d, int e) {
                onDisconnected(d);
              }
            },
            ui);
        return;
      }
      fail();
    } catch (Exception e) {
      fail();
    }
  }

  void fail() {
    close();
    status.setText("点击快门重试");
  }

  void reset() {
    busy = false;
    circle(shoot, white);
    status.setText(
        session == null ? "准备中" : (front ? "前置" : rawReader == null ? "JPEG ▾" : "RAW ▾"));
  }

  public boolean onKeyDown(int code, KeyEvent e) {
    if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)
        && session != null) {
      if (e.getRepeatCount() == 0) capture();
      return true;
    }
    return super.onKeyDown(code, e);
  }

  void capture() {
    if (busy) return;
    dial.hide();
    if (checkSelfPermission(CAMERA) != 0) {
      requestPermissions(new String[] {CAMERA}, 1);
      return;
    }
    if (session == null) {
      open();
      return;
    }
    busy = true;
    shotPublic = panel.auto();
    shotStyle = current;
    shotTime = System.currentTimeMillis();
    shotEdge = k.prefs.getBoolean("shotEdge", false);
    shotMirror = front && k.prefs.getBoolean("selfie", false);
    shotRecipe = recipe.clone();
    animationId++;
    develop.shutter();
    shotGrain = finder.grain;
    shotGlow = finder.glow;
    shot = finder.lut;
    amount = finder.strength;
    circle(shoot, amber);
    status.setText("显影中…");
    int gen = generation;
    try {
      CaptureRequest.Builder b = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
      b.addTarget(reader.getSurface());
      if (rawReader != null) {
        pending = new RawPair(this, cameraInfo);
        b.addTarget(rawReader.getSurface());
      }
      RawPair pair = pending;
      settings(b);
      b.set(CaptureRequest.JPEG_ORIENTATION, 0);
      session.capture(
          b.build(),
          new CameraCaptureSession.CaptureCallback() {
            public void onCaptureCompleted(
                CameraCaptureSession s, CaptureRequest r, TotalCaptureResult res) {
              if (pair != null && pair == pending) {
                pair.result = res;
                pair.complete(false);
              }
            }

            public void onCaptureFailed(
                CameraCaptureSession s, CaptureRequest r, CaptureFailure f) {
              if (gen != generation) return;
              if (pair != null && pending == pair) {
                pair.complete(true);
                return;
              }
              if (pair == null) {
                develop.stop();
                reset();
                msg("拍摄失败");
              }
            }
          },
          ui);
    } catch (Exception e) {
      if (pending != null) {
        pending.cancel();
        pending = null;
      }
      develop.stop();
      reset();
      msg("拍摄失败");
    }
  }

  void receive(ImageReader r) {
    try (Image img = r.acquireNextImage()) {
      if (img == null || !busy) return;
      java.nio.ByteBuffer buf = img.getPlanes()[0].getBuffer();
      byte[] jpg = new byte[buf.remaining()];
      buf.get(jpg);
      if (rawReader != null) {
        if (pending != null) {
          pending.jpg = jpg;
          pending.jpgTime = img.getTimestamp();
          pending.complete(false);
        }
        return;
      }
      Lut l = shot;
      float f = amount;
      int degrees = angle;
      int token = animationId;
      float grain = shotGrain * f, glow = shotGlow * f;
      processing = true;
      worker.execute(() -> save(jpg, l, f, degrees, token, grain, glow, null));
    } catch (Exception e) {
      if (pending != null) {
        pending.cancel();
        pending = null;
      }
      processing = false;
      develop.stop();
      reset();
      msg("读取失败");
    }
  }

  void save(byte[] jpg, Lut l, float f, int degrees, int token, float grain, float glow, Raw dng) {
    ContentResolver cr = getContentResolver();
    Uri uri = null;
    try {
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inMutable = true;
      o.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB);
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(jpg, 0, jpg.length, o);
      o.inJustDecodeBounds = false;
      o.inSampleSize = 1;
      while ((long) o.outWidth * o.outHeight / o.inSampleSize / o.inSampleSize
          > Math.min(13000000, Runtime.getRuntime().maxMemory() / 14)) o.inSampleSize *= 2;
      Matrix matrix = new Matrix();
      matrix.postRotate(degrees);
      if (shotMirror) matrix.postScale(-1, 1);
      BitmapFactory.Options small = new BitmapFactory.Options();
      small.inSampleSize = 1;
      while (Math.max(o.outWidth, o.outHeight) / small.inSampleSize > 680) small.inSampleSize *= 2;
      Bitmap raw = BitmapFactory.decodeByteArray(jpg, 0, jpg.length, small);
      Bitmap negative =
          Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), matrix, true);
      if (raw != negative) raw.recycle();
      long started = SystemClock.uptimeMillis();
      ui.post(
          () -> {
            if (active && token == animationId) develop.start(negative);
          });
      Bitmap bmp = null;
      boolean developed = false;
      if (dng != null)
        try {
          bmp = dng.full(this, shotRecipe);
          developed = true;
        } catch (Exception | OutOfMemoryError e) {
          ui.post(() -> msg("DNG 已保存，当前使用 JPEG 冲洗"));
        }
      if (!developed) bmp = BitmapFactory.decodeByteArray(jpg, 0, jpg.length, o);
      int w = bmp.getWidth(), h = bmp.getHeight();
      Roll.process(bmp, l, developed ? Raw.finish(shotRecipe, l == built) : shotRecipe, token);
      Bitmap result = developed ? bmp : Bitmap.createBitmap(bmp, 0, 0, w, h, matrix, false);
      if (result != bmp) bmp.recycle();
      Roll a;
      if (shotPublic) {
        ContentValues v = new ContentValues();
        v.put("_display_name", "Film400_" + System.currentTimeMillis() + ".jpg");
        v.put("mime_type", "image/jpeg");
        v.put("relative_path", "Pictures/Film400");
        v.put("is_pending", 1);
        uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException();
        a = new Roll(this, "c" + uri.getLastPathSegment());
        a.date = shotTime;
        a.frameNo = Roll.number(this);
        if (shotEdge) result = FilmFrame.add(result, a);
        try (OutputStream out = cr.openOutputStream(uri)) {
          if (!result.compress(Bitmap.CompressFormat.JPEG, 96, out)) throw new IOException();
        }
      } else a = Roll.fresh(this, false);
      Bitmap print =
          Bitmap.createScaledBitmap(
              result, 180, Math.max(1, 180 * result.getHeight() / result.getWidth()), true);
      if (print != result) result.recycle();
      if (uri != null) {
        ContentValues done = new ContentValues();
        done.put("is_pending", 0);
        if (cr.update(uri, done, null, null) < 1) throw new IOException();
      }
      try {
        a.angle = degrees;
        a.date = shotTime;
        a.mirror = shotMirror;
        a.name = "Film400_" + a.date + ".jpg";
        a.values = shotRecipe.clone();
        a.raw = dng;
        a.useRaw = developed;
        a.profile = shotStyle;
        Roll.write(a.file, jpg);
        a.store();
      } catch (IOException | RuntimeException e) {
        if (uri == null) throw e;
        ui.post(() -> msg("成片已保存，未能保留原片"));
      }
      k.prefs.edit().putInt("shots", k.prefs.getInt("shots", 0) + 1).apply();
      ui.post(
          () -> {
            processing = false;
            reset();
            ui.postAtTime(
                () -> {
                  if (active && token == animationId) {
                    develop.reveal(print);
                    miniature.setImageBitmap(print);
                  }
                },
                Math.max(SystemClock.uptimeMillis(), started + 720));
            if (!isDestroyed() && (!active || token != animationId) && !worker.isShutdown())
              thumbnail();
          });
    } catch (Exception | OutOfMemoryError e) {
      if (uri != null)
        try {
          cr.delete(uri, null, null);
        } catch (Exception ignored) {
        }
      ui.post(
          () -> {
            processing = false;
            develop.stop();
            reset();
            msg(dng == null ? "保存失败，请检查可用空间" : "DNG 已保存，JPEG 保存失败");
          });
    }
  }
}
