package studio.film400;

import java.util.*;

final class Controls {
  int lo, hi, ev;
  float step, min = 1, max = 1, zoom = 1;

  void configure(int low, int high, float increment, float from, float to) {
    lo = low;
    hi = high;
    step = increment;
    if (!(step > 0) || !Float.isFinite(step)) {
      lo = hi = 0;
      step = 1;
    }
    ev = limit(ev);
    min = from;
    max = to;
    zoom = Math.max(min, Math.min(max, zoom));
  }

  int limit(int v) {
    return Math.min(hi, Math.max(lo, v));
  }

  String value(int index) {
    return index == 0 ? "0 EV" : String.format(Locale.US, "%+.2f EV", index * step);
  }

  List<Float> stops() {
    List<Float> list = new ArrayList<>();
    if (min < 1) list.add(min);
    for (float z : new float[] {1, 1.5f, 2, 3, 5}) if (z >= min && z <= max) list.add(z);
    if (max > 1 && max < 1.5) list.add(max);
    return list;
  }

  int crop(int size) {
    return Math.max(2, 2 * (int) (size / (2 * zoom)));
  }
}
