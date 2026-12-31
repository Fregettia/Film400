package studio.film400;

import static studio.film400.Kit.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class Table extends Activity {
  final Handler ui = new Handler(Looper.getMainLooper());
  final ExecutorService work = Executors.newSingleThreadExecutor();
  Kit k;
  FrameLayout root, stage;
  LinearLayout page, tool, side;
  TextView info;
  ListView list;
  int columns, top, offset, key = 1;
  boolean favorites, compare, working, selecting, trash, ready, closed;
  volatile int generation, revision;
  List<Roll> sequence = new ArrayList<>();
  LinkedHashSet<Roll> selected = new LinkedHashSet<>();
  Raw.Linear linear;
  Roll edit;
  Bitmap base, print, reference;
  FilmFrame.Print image;
  Wheel wheel;
  Lut lut;
  String initial;
  int[] original;
  int originalTurns;
  Kit.Mark expand;
  LookPicker looks;

  int d(int v) {
    return k.d(v);
  }

  void msg(String t) {
    Toast.makeText(this, t, Toast.LENGTH_SHORT).show();
  }

  protected void onCreate(Bundle state) {
    super.onCreate(state);
    k = new Kit(this);
    k.theme(true);
    k.system(true, paper);
    root = new FrameLayout(this);
    root.setBackgroundColor(paper);
    k.insets(root);
    setContentView(root);
    columns = getPreferences(0).getInt("layout", 1);
    table();
  }

  protected void onDestroy() {
    generation++;
    revision++;
    work.shutdown();
    super.onDestroy();
  }

  protected void onPause() {
    if (ready && edit != null) edit.store();
    Favorites.refresh(this);
    super.onPause();
  }

  public void onBackPressed() {
    if (working) {
      msg("正在处理，请稍候");
      return;
    }
    if (edit != null) leave();
    else if (selecting || trash || favorites) {
      selecting = trash = favorites = false;
      table();
    } else finish();
  }

  void leave() {
    if (ready) edit.store();
    table();
  }

  void scaffold(boolean editing) {
    root.removeAllViews();
    page = k.line(true);
    root.addView(page, -1, -1);
    LinearLayout bar = k.line(false);
    k.pad(bar, 13, 7);
    page.addView(bar, -1, d(62));
    info = k.title("", 12, ink);
    info.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    info.setMaxLines(2);
    if (!editing) k.stretch(bar, info, 1);
    tool = k.line(false);
    tool.setBackground(k.shape(milk, 22));
    tool.setElevation(d(5));
    k.pad(tool, 4, 0);
    bar.addView(
        tool,
        editing ? -1 : d(Math.min(245, getResources().getConfiguration().screenWidthDp - 102)),
        d(43));
    stage = new FrameLayout(this);
    k.stretch(page, stage, 1);
  }

  Kit.Mark icon(String name, String title, View.OnClickListener click) {
    Kit.Mark v =
        k.icon(
                name,
                title,
                ink,
                b -> {
                  if (working) {
                    msg("处理中");
                    return;
                  }
                  click.onClick(b);
                })
            .size(20);
    k.stretch(tool, v, 1);
    return v;
  }

  void scrollTop() {
    top = offset = 0;
  }

  void table() {
    int g = ++generation;
    revision++;
    edit = null;
    linear = null;
    image = null;
    print = base = reference = null;
    ready = false;
    compare = false;
    selected.clear();
    scaffold(false);
    buttons();
    list = new ListView(this);
    list.setDivider(null);
    list.setSelector(android.R.color.transparent);
    list.setVerticalScrollBarEnabled(false);
    list.setClipToPadding(false);
    list.setPadding(d(5), 0, d(5), d(32));
    stage.addView(list, -1, -1);
    work.execute(
        () -> {
          List<Roll> all = Roll.list(this, trash);
          if (favorites) all.removeIf(a -> !a.star);
          ui.post(
              () -> {
                if (g != generation) return;
                sequence = all;
                count();
                if (all.isEmpty()) {
                  TextView empty =
                      k.text(
                          trash ? "回收站是空的" : favorites ? "还没有收藏的照片" : "灯箱里还没有照片\n\n轻点 ＋ 导入底片",
                          16,
                          0xff776e6a);
                  empty.setOnClickListener(
                      v -> {
                        if (!favorites && !trash) pick();
                      });
                  stage.addView(empty, -1, -1);
                }
                list.setAdapter(new Strips(all, g));
                if (top > 0 || offset != 0)
                  list.setSelectionFromTop(Math.min(top, Math.max(0, list.getCount() - 1)), offset);
              });
        });
  }

  void count() {
    info.setText(
        selecting
            ? "选中 " + selected.size()
            : (trash ? "回收站" : favorites ? "收藏" : "灯箱") + " · " + sequence.size());
  }

  void buttons() {
    tool.removeAllViews();
    if (selecting) {
      icon(
          "close",
          "结束选择",
          v -> {
            selecting = false;
            selected.clear();
            buttons();
            redraw();
          });
      icon(
          "select",
          "全选或取消",
          v -> {
            if (selected.size() == sequence.size()) selected.clear();
            else selected.addAll(sequence);
            redraw();
          });
      if (!trash) {
        icon(
            "star",
            "收藏选中项",
            v -> {
              if (!need()) return;
              for (Roll a : selected) {
                a.star = true;
                a.store();
              }
              msg("已收藏");
              redraw();
            });
        icon(
            "sheet",
            "导出接触印样",
            v -> {
              if (need()) output(new ArrayList<>(selected), true, false);
            });
        icon(
            "export",
            "批量导出",
            v -> {
              if (need()) exportMenu(v, new ArrayList<>(selected));
            });
      }
      icon(
          trash ? "reset" : "trash",
          trash ? "恢复选中项" : "移到回收站",
          v -> {
            if (need()) remove(new ArrayList<>(selected));
          });
    } else {
      icon("grid", "排列与筛选", this::layout);
      icon(
          "select",
          "选择照片",
          v -> {
            selecting = true;
            buttons();
            redraw();
          });
      icon("add", "导入照片或 RAW", v -> pick());
      icon(
          "sheet",
          "接触印样",
          v -> {
            if (sequence.isEmpty()) msg("请先导入或拍摄照片");
            else if (!trash) output(new ArrayList<>(sequence), true, false);
            else msg("请先恢复照片");
          });
      icon("camera", "返回相机", v -> finish());
    }
    count();
  }

  void layout(View anchor) {
    Sheet s = new Sheet(k, anchor, "灯箱");
    s.heading("每行张数");
    s.options(
        new String[] {"单列", "双列", "三列"},
        columns - 1,
        i -> {
          columns = i + 1;
          getPreferences(0).edit().putInt("layout", columns).apply();
          s.close();
          scrollTop();
          table();
        });
    s.heading("浏览");
    s.item("全部照片", "grid", () -> filter(false, false));
    s.item("收藏", "star", () -> filter(true, false));
    s.item("回收站", "trash", () -> filter(false, true));
    s.note("长按胶片可收藏。回收站中的照片不会出现在灯箱和桌面小组件。");
    s.show();
  }

  void filter(boolean fav, boolean deleted) {
    trash = deleted;
    favorites = fav;
    scrollTop();
    table();
  }

  boolean need() {
    if (selected.isEmpty()) msg("请先选择照片");
    return !selected.isEmpty();
  }

  void redraw() {
    count();
    if (list != null && list.getAdapter() != null)
      ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
  }

  void remove(List<Roll> items) {
    new AlertDialog.Builder(this)
        .setTitle((trash ? "恢复到灯箱" : "移到回收站") + " · " + items.size() + " 张")
        .setMessage(trash ? "调整参数和原片会一起恢复。" : "只从灯箱移除，手机相册里的照片不会改变。可在排列菜单的回收站中恢复。")
        .setPositiveButton(
            trash ? "恢复" : "移除",
            (q, z) -> {
              for (Roll r : items) {
                r.hidden = !trash;
                r.store();
              }
              selecting = false;
              table();
            })
        .setNegativeButton("取消", null)
        .show();
  }

  void pick() {
    if (!working)
      startActivityForResult(
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .setType("*/*")
              .addCategory(Intent.CATEGORY_OPENABLE)
              .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
          40);
  }

  Uri copyFrom;

  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (result != RESULT_OK || data == null) return;
    if (code == LookPicker.PICK) {
      if (looks != null) looks.receive(data);
      return;
    }
    if (code == 55) {
      Uri dest = data.getData(), src = copyFrom;
      if (dest == null || src == null || src.equals(dest)) return;
      working = true;
      work.execute(
          () -> {
            try (InputStream in = getContentResolver().openInputStream(src);
                OutputStream out = getContentResolver().openOutputStream(dest)) {
              Roll.copy(in, out);
              ui.post(() -> msg("原片已保存"));
            } catch (Exception e) {
              ui.post(() -> msg("无法保存原片"));
            } finally {
              ui.post(() -> working = false);
            }
          });
      return;
    }
    if (code != 40) return;
    List<Uri> items = new ArrayList<>();
    ClipData clip = data.getClipData();
    if (clip != null) {
      for (int j = 0; j < clip.getItemCount(); j++) items.add(clip.getItemAt(j).getUri());
    } else if (data.getData() != null) items.add(data.getData());
    if (items.isEmpty()) return;
    working = true;
    generation++;
    info.setText("正在导入…");
    work.execute(
        () -> {
          ArrayList<Roll> good = new ArrayList<>();
          for (Uri u : items)
            try {
              good.add(Roll.take(this, u));
            } catch (Exception | OutOfMemoryError e) {
              android.util.Log.w("Film400", "Import failed", e);
            }
          ui.post(
              () -> {
                if (isDestroyed()) return;
                working = false;
                favorites = trash = false;
                scrollTop();
                msg(
                    "已导入 "
                        + good.size()
                        + " 张"
                        + (good.size() < items.size() ? "，部分格式无法读取或空间不足" : ""));
                if (items.size() == 1 && !good.isEmpty()) {
                  sequence.add(0, good.get(0));
                  open(good.get(0));
                } else table();
              });
        });
  }

  final android.util.LruCache<String, Bitmap> cache =
      new android.util.LruCache<String, Bitmap>(20 * 1024 * 1024) {
        protected int sizeOf(String id, Bitmap b) {
          return b.getByteCount();
        }
      };

  void thumbnail(FilmFrame.Print im, Roll a, int g, int w) {
    String token =
        a.id
            + ":"
            + Arrays.hashCode(a.values)
            + ":"
            + a.profile
            + ":"
            + a.turns
            + ":"
            + a.useRaw
            + ":"
            + w;
    Bitmap existing = cache.get(token);
    if (existing != null) {
      im.show(existing);
      return;
    }
    im.post(
        () -> {
          if (g != generation || !im.isAttachedToWindow() || work.isShutdown()) return;
          work.execute(
              () -> {
                if (g != generation) return;
                try {
                  Bitmap b = cache.get(token);
                  if (b == null) {
                    b = a.thumbnail(w);
                    cache.put(token, b);
                  }
                  Bitmap result = b;
                  ui.post(
                      () -> {
                        if (g == generation && im.isAttachedToWindow()) im.show(result);
                      });
                } catch (Exception | OutOfMemoryError e) {
                  ui.post(() -> im.show(null));
                }
              });
        });
  }

  class Strips extends BaseAdapter {
    final ArrayList<Object> rows = new ArrayList<>();
    final int g;

    Strips(List<Roll> source, int gen) {
      g = gen;
      SimpleDateFormat fmt = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
      String last = "";
      ArrayList<Roll> group = null;
      for (Roll a : source) {
        String date = fmt.format(new Date(a.date));
        if (!date.equals(last)) {
          rows.add(date);
          last = date;
          group = null;
        }
        if (group == null || group.size() == columns) {
          group = new ArrayList<>();
          rows.add(group);
        }
        group.add(a);
      }
    }

    public int getCount() {
      return rows.size();
    }

    public Object getItem(int n) {
      return rows.get(n);
    }

    public long getItemId(int n) {
      return n;
    }

    public View getView(int n, View old, ViewGroup parent) {
      Object data = rows.get(n);
      LinearLayout line = k.line(false);
      line.setGravity(Gravity.TOP);
      if (data instanceof String) {
        TextView title = k.title((String) data, 12, ink);
        title.setBackground(k.shape(0xfffaf9f5, 3));
        title.setElevation(d(1));
        line.setPadding(d(5), d(6), 0, d(7));
        line.addView(title, d(103), d(31));
        return line;
      }
      int w = (parent.getWidth() - d(10)) / columns;
      for (Object item : (List<?>) data) {
        Roll a = (Roll) item;
        FrameLayout card = new FrameLayout(Table.this);
        FilmFrame.Print im = new FilmFrame.Print(Table.this, a);
        im.selected = selected.contains(a);
        im.maxH = columns == 1 ? Math.round(w * .67f) : Math.round(w * 1.32f);
        card.addView(im, -1, -2);
        LinearLayout.LayoutParams par =
            new LinearLayout.LayoutParams(columns == 1 ? (int) (w * .88) : w - d(10), -2);
        par.setMargins(d(5), 0, d(5), d(8));
        line.addView(card, par);
        if (columns == 1) {
          im.addOnLayoutChangeListener(
              (v, l, t, r, b, ol, ot, or, ob) -> {
                float width = Math.min(v.getWidth(), v.getHeight() * im.aspect);
                v.setTranslationX((width - v.getWidth()) * .5f);
              });
        }
        if (a.raw != null || a.star || selecting) {
          TextView tag =
              k.title(
                  (a.star ? "★ " : "")
                      + (a.raw != null ? "RAW " : "")
                      + (selecting ? (im.selected ? "✓" : "○") : ""),
                  10,
                  im.selected ? ink : gold);
          tag.setBackground(k.shape(im.selected ? gold : 0xbc121013, 6));
          k.pad(tag, 5, 3);
          FrameLayout.LayoutParams lp = k.fl(-2, -2, Gravity.TOP | Gravity.LEFT);
          lp.leftMargin = d(9);
          lp.topMargin = d(9);
          card.addView(tag, lp);
        }
        card.setOnClickListener(
            v -> {
              if (working) return;
              if (selecting) {
                if (!selected.add(a)) selected.remove(a);
                redraw();
                return;
              }
              if (trash) {
                remove(Collections.singletonList(a));
                return;
              }
              top = list.getFirstVisiblePosition();
              offset = list.getChildAt(0).getTop();
              open(a);
            });
        card.setOnLongClickListener(
            v -> {
              if (!working) {
                a.star = !a.star;
                a.store();
                if (favorites) table();
                else redraw();
              }
              return true;
            });
        thumbnail(im, a, g, Math.min(840, Math.max(290, w)));
      }
      return line;
    }
  }

  TextView sideButton(String icon, String label) {
    TextView b = k.title(label, 11, ink);
    b.setBackground(k.shape(milk, 15));
    b.setElevation(d(4));
    b.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
    b.setPadding(0, 0, 0, d(5));
    FrameLayout holder = new FrameLayout(this);
    holder.setClipChildren(false);
    holder.addView(b, -1, -1);
    Kit.Mark mark = k.icon(icon, label, ink, null).size(18);
    FrameLayout.LayoutParams at = k.fl(24, 24, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    at.topMargin = d(4);
    mark.setElevation(d(5));
    holder.addView(mark, at);
    side.addView(holder, d(48), d(50));
    k.gap(side, 12);
    return b;
  }

  void collapse(boolean on) {
    closed = on;
    if (wheel != null) wheel.stop();
    wheel.setVisibility(on ? View.GONE : View.VISIBLE);
    side.setVisibility(on ? View.GONE : View.VISIBLE);
    expand.setVisibility(on ? View.VISIBLE : View.GONE);
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) image.getLayoutParams();
    lp.height = on ? -1 : Math.max(d(120), stage.getHeight() - wheel.getWidth() + d(9));
    image.setLayoutParams(lp);
  }

  void open(Roll a) {
    int g = ++generation;
    revision++;
    compare = false;
    print = base = reference = null;
    linear = null;
    edit = a;
    ready = false;
    original = a.values.clone();
    initial = a.profile;
    originalTurns = a.turns;
    key = 1;
    scaffold(true);
    icon("index", "返回灯箱", v -> leave());
    icon(
        "colors",
        "色彩设置",
        v -> {
          if (!ready) return;
          Sheet s = new Sheet(k, v, "色彩设置");
          Recipe.options(
              s,
              a.values,
              false,
              Styles.name(this, a.profile),
              this::choose,
              () -> {
                wheel.invalidate();
                render();
              });
          s.show();
        });
    icon(
        "rotate",
        "向左旋转",
        v -> {
          if (ready) {
            a.turns = (a.turns + 3) % 4;
            reference = a.orient(base, false);
            render();
          }
        });
    icon(
        "export",
        "导出照片",
        v -> {
          if (ready) exportMenu(v, Collections.singletonList(a));
        });
    icon("info", "照片信息", this::details);
    icon("trash", "移到回收站", v -> remove(Collections.singletonList(a)));
    icon(
        "camera",
        "相机",
        v -> {
          if (ready) a.store();
          finish();
        });
    image = new FilmFrame.Print(this, a);
    image.aspect = .75f;
    FrameLayout.LayoutParams pic = k.fl(-1, -1, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    pic.leftMargin = pic.rightMargin = d(15);
    pic.bottomMargin = d(6);
    stage.addView(image, pic);
    int index = sequence.indexOf(a);
    FilmFrame.Print next = null;
    if (index >= 0 && index + 1 < sequence.size()) {
      Roll following = sequence.get(index + 1);
      next = new FilmFrame.Print(this, following);
      FrameLayout.LayoutParams lp = k.fl(-1, -2, Gravity.TOP);
      lp.leftMargin = lp.rightMargin = d(16);
      stage.addView(next, 0, lp);
    }
    FilmFrame.Print under = next;
    image.addOnLayoutChangeListener(
        (v, l, t, r, b, ll, tt, rr, bb) -> {
          if (under != null) {
            under.setTranslationY(b + d(10));
            under.setVisibility(closed || looks != null ? View.GONE : View.VISIBLE);
          }
        });
    wheel = new Wheel(this);
    stage.addView(wheel, k.fl(300, 300, Gravity.END | Gravity.BOTTOM));
    side = k.line(true);
    side.setClipChildren(false);
    FrameLayout.LayoutParams sp = k.fl(56, -2, Gravity.BOTTOM | Gravity.LEFT);
    sp.leftMargin = d(12);
    sp.bottomMargin = d(36);
    stage.addView(side, sp);
    TextView comp = sideButton("compare", "对比");
    comp.setOnTouchListener(
        (v, e) -> {
          if (ready && !working) {
            compare = e.getActionMasked() == 0 || e.getActionMasked() == 2;
            v.setAlpha(compare ? .6f : 1);
            image.show(compare || print == null ? reference : print);
          }
          return true;
        });
    TextView reset = sideButton("reset", "复位");
    reset.setOnClickListener(
        v -> {
          if (ready && !working) {
            wheel.stop();
            a.values = original.clone();
            a.turns = originalTurns;
            reference = a.orient(base, false);
            profile(initial);
            wheel.invalidate();
          }
        });
    reset.setOnLongClickListener(
        v -> {
          if (ready && !working) {
            wheel.stop();
            a.values = Grade.empty();
            wheel.invalidate();
            render();
          }
          return true;
        });
    expand = k.icon("expand", "打开拨轮", ink, v -> collapse(false));
    expand.setBackground(k.shape(milk, 30));
    expand.setElevation(d(4));
    expand.setVisibility(View.GONE);
    FrameLayout.LayoutParams ep = k.fl(48, 48, Gravity.END | Gravity.BOTTOM);
    ep.rightMargin = ep.bottomMargin = d(15);
    stage.addView(expand, ep);
    stage.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          if (g != generation || r == or && b == ob) return;
          int dim = (int) Math.min((r - l) * .81, (b - t) * .487);
          wheel.setLayoutParams(
              new FrameLayout.LayoutParams(dim, dim, Gravity.RIGHT | Gravity.BOTTOM));
          pic.height = closed ? -1 : b - t - dim + d(9);
          image.setLayoutParams(pic);
        });
    closed = false;
    GestureDetector gestures =
        new GestureDetector(
            this,
            new GestureDetector.SimpleOnGestureListener() {
              public boolean onDown(MotionEvent e) {
                return true;
              }

              public boolean onSingleTapConfirmed(MotionEvent e) {
                if (a == edit && ready && !working) collapse(!closed);
                return true;
              }

              public boolean onDoubleTap(MotionEvent e) {
                if (ready && !working) {
                  a.star = !a.star;
                  a.store();
                  msg(a.star ? "已收藏" : "已取消收藏");
                }
                return true;
              }

              public void onLongPress(MotionEvent e) {
                if (ready && !working) fullScreen();
              }

              public boolean onFling(MotionEvent first, MotionEvent end, float vx, float vy) {
                if (a != edit
                    || !ready
                    || working
                    || first == null
                    || Math.max(
                            Math.abs(end.getX() - first.getX()),
                            Math.abs(end.getY() - first.getY()))
                        < d(48)) return false;
                int i =
                    sequence.indexOf(a) + ((Math.abs(vx) > Math.abs(vy) ? vx : vy) < 0 ? 1 : -1);
                if (i < 0 || i >= sequence.size()) {
                  msg(i < 0 ? "第一张" : "最后一张");
                  return true;
                }
                a.store();
                open(sequence.get(i));
                return true;
              }
            });
    image.setOnTouchListener((v, e) -> gestures.onTouchEvent(e));
    work.execute(
        () -> {
          try {
            Raw.Linear rawData = null;
            if (a.useRaw)
              try {
                rawData = a.raw.preview(this, 1200);
              } catch (Exception | OutOfMemoryError e) {
                ui.post(
                    () -> {
                      if (g == generation) msg("RAW 不可用，已切回备用图");
                    });
              }
            Raw.Linear prepared = rawData;
            Bitmap src = prepared == null ? a.read(1200) : prepared.render(Grade.empty());
            Lut l = a.lut();
            ui.post(
                () -> {
                  if (g != generation) return;
                  lut = l;
                  base = src;
                  linear = prepared;
                  a.useRaw = prepared != null;
                  reference = a.orient(src, false);
                  image.show(reference);
                  ready = true;
                  render();
                  if (under != null) thumbnail(under, under.roll, g, 480);
                });
          } catch (Exception | OutOfMemoryError e) {
            ui.post(
                () -> {
                  if (g == generation) {
                    msg("这张照片无法读取");
                    table();
                  }
                });
          }
        });
  }

  void fullScreen() {
    Dialog dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
    ImageView view = new ImageView(this);
    view.setBackgroundColor(Color.BLACK);
    view.setImageBitmap(print == null ? base : print);
    view.setScaleType(ImageView.ScaleType.FIT_CENTER);
    dialog.setContentView(view);
    view.setOnClickListener(v -> dialog.dismiss());
    dialog.show();
  }

  void choose() {
    if (!ready || working) return;
    wheel.stop();
    Roll target = edit;
    int oldHeight = image.getLayoutParams().height;
    int[] visibility = new int[stage.getChildCount()];
    for (int i = 0; i < visibility.length; i++) {
      View child = stage.getChildAt(i);
      visibility[i] = child.getVisibility();
      if (child != image) child.setVisibility(View.INVISIBLE);
    }
    ViewGroup.LayoutParams pic = image.getLayoutParams();
    pic.height = Math.max(d(100), stage.getHeight() - d(266));
    image.setLayoutParams(pic);
    looks =
        new LookPicker(
            k,
            work,
            edit.profile,
            lut,
            edit.values[0],
            this,
            (id, l, n) -> {
              if (target != edit || !ready) return;
              edit.profile = id;
              lut = l;
              edit.values[0] = n;
              render();
            });
    looks.onClose =
        () -> {
          if (edit == target) {
            target.store();
            pic.height = oldHeight;
            image.setLayoutParams(pic);
            for (int i = 0; i < visibility.length; i++)
              stage.getChildAt(i).setVisibility(visibility[i]);
          }
          looks = null;
        };
  }

  void details(View anchor) {
    if (!ready) return;
    Roll a = edit;
    Sheet s = new Sheet(k, anchor, "照片信息");
    s.value("时间", new SimpleDateFormat("yyyy.MM.dd  HH:mm:ss", Locale.US).format(new Date(a.date)));
    s.value("原片", a.originalName());
    s.value(
        "冲洗来源", a.useRaw ? "RAW · 线性冲洗" : a.raw != null ? "JPEG 备用图" : a.legacy() ? "旧版成片" : "照片");
    if (a.raw != null)
      s.item(
          a.useRaw ? "切换至 JPEG" : "从 RAW 重新冲洗",
          "film",
          () -> {
            a.useRaw = !a.useRaw;
            a.store();
            open(a);
          });
    s.item("保存原片到文件", "save", () -> copy(a));
    s.heading("拍摄信息");
    Meta.describe(s, a);
    s.value("输出色彩", "sRGB");
    s.note("轻点照片收起拨轮，长按全屏，双击收藏。长按复位可清零调整。");
    s.show();
  }

  void copy(Roll a) {
    copyFrom = a.original();
    String n = a.originalName();
    if (!n.contains(".")) n = "Film400_" + a.date + (a.raw != null ? ".dng" : ".jpg");
    startActivityForResult(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_TITLE, n),
        55);
  }

  void profile(String name) {
    int g = generation;
    working = true;
    wheel.setEnabled(false);
    work.execute(
        () -> {
          try {
            String id = name;
            Lut l = Roll.load(this, id);
            ui.post(
                () -> {
                  working = false;
                  wheel.setEnabled(true);
                  if (g == generation) {
                    edit.profile = id;
                    lut = l;
                    render();
                  }
                });
          } catch (Exception e) {
            ui.post(
                () -> {
                  working = false;
                  wheel.setEnabled(true);
                  msg("无法读取 LUT");
                });
          }
        });
  }

  void render() {
    if (!ready) return;
    Roll a = edit;
    int seq = ++revision;
    int[] values = a.values.clone();
    Bitmap src = base;
    Lut l = lut;
    Raw.Linear rawData = linear;
    work.execute(
        () -> {
          if (seq != revision) return;
          try {
            Bitmap b =
                rawData != null
                    ? Roll.process(
                        rawData.render(values),
                        l,
                        Raw.finish(values, a.profile.equals("film")),
                        a.id.hashCode())
                    : Roll.process(
                        src.copy(Bitmap.Config.ARGB_8888, true), l, values, a.id.hashCode());
            ui.post(
                () -> {
                  if (seq != revision) {
                    b.recycle();
                    return;
                  }
                  print = a.orient(b, true);
                  if (!compare) image.show(print);
                });
          } catch (Exception | OutOfMemoryError e) {
            ui.post(
                () -> {
                  if (seq == revision) msg("预览处理失败");
                });
          }
        });
  }

  void exportMenu(View anchor, List<Roll> items) {
    Sheet s = new Sheet(k, anchor, "导出照片");
    SharedPreferences p = k.prefs;
    s.toggle(
        "保留胶片边框", p.getBoolean("edge", false), x -> p.edit().putBoolean("edge", x == 1).apply());
    s.item(
        "边框日期与署名",
        "film",
        () ->
            Imprint.edit(
                k,
                items.get(0),
                () -> {
                  if (edit != null) {
                    image.invalidate();
                    stage.invalidate();
                  } else redraw();
                  if (anchor.isAttachedToWindow()) exportMenu(anchor, items);
                }));
    s.space();
    s.item("保存到相册", "export", () -> output(items, false, false));
    s.item("导出并分享", "share", () -> output(items, false, true));
    if (items.size() == 1)
      s.item(items.get(0).raw == null ? "保存原片" : "导出 RAW 原片", "film", () -> copy(items.get(0)));
    s.heading("格式与质量");
    s.options(
        new String[] {"JPEG", "HEIF", "TIFF 16"},
        p.getInt("format", 0),
        i -> p.edit().putInt("format", i).apply());
    s.slider(
        "压缩质量",
        50,
        100,
        p.getInt("quality", 96),
        x -> x + "%",
        x -> p.edit().putInt("quality", x).apply());
    s.note("TIFF 输出 16 位 RGB 到下载目录。HEIF 为 8 位，需要手机支持编码。分享前会保存一份成片。");
    s.show();
  }

  void output(List<Roll> items, boolean sheet, boolean share) {
    if (items.isEmpty() || working) return;
    if (edit != null) {
      wheel.stop();
      edit.store();
    }
    working = true;
    int format = k.prefs.getInt("format", 0), quality = k.prefs.getInt("quality", 96);
    boolean edge = k.prefs.getBoolean("edge", false);
    ProgressDialog progress = new ProgressDialog(this);
    progress.setCancelable(false);
    progress.setMessage(sheet ? "正在排版接触印样…" : "正在冲洗…");
    progress.show();
    work.execute(
        () -> {
          ArrayList<Uri> done = new ArrayList<>();
          String reason = "";
          try {
            if (sheet) done.add(Publish.sheet(this, items));
            else
              for (Roll a : items) {
                int at = done.size() + 1;
                ui.post(() -> progress.setMessage("正在冲洗  " + at + " / " + items.size()));
                done.add(Publish.frame(a, format, quality, edge));
              }
          } catch (Exception | OutOfMemoryError e) {
            android.util.Log.e("Film400", "export", e);
            reason = "导出中断，请检查原片、空间或换用 JPEG";
          }
          String error = reason;
          ui.post(
              () -> {
                if (isDestroyed()) return;
                progress.dismiss();
                working = false;
                if (!error.isEmpty()) {
                  msg(error + "，已保存 " + done.size() + " 张");
                  return;
                }
                msg("已保存到 " + (format == 2 && !sheet ? "Downloads/Film400" : "Pictures/Film400"));
                if (share) {
                  Intent send =
                      new Intent(
                              done.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE)
                          .setType("image/*")
                          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                  if (done.size() == 1) send.putExtra(Intent.EXTRA_STREAM, done.get(0));
                  else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, done);
                  try {
                    startActivity(Intent.createChooser(send, "分享成片"));
                  } catch (Exception e) {
                    msg("系统无法分享");
                  }
                }
              });
        });
  }
}
