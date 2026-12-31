package studio.film400;

import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.media.*;
import android.util.Size;
import java.io.ByteArrayOutputStream;
import java.util.*;

final class RawPair {
  final Main host;
  final int token, angle;
  final CameraCharacteristics camera;
  long jpgTime;
  byte[] jpg;
  Image raw;
  TotalCaptureResult result;
  boolean finished;
  final Runnable timer = () -> complete(true);

  RawPair(Main host, CameraCharacteristics c) {
    this.host = host;
    camera = c;
    token = host.animationId;
    angle = host.angle;
    host.ui.postDelayed(timer, 12000);
  }

  static Size supported(CameraCharacteristics c) {
    int[] caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
    Integer pattern = c.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT);
    if (caps == null || pattern == null || pattern < 0 || pattern > 3) return null;
    for (int k : caps)
      if (k == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) {
        Size[] sizes =
            c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                .getOutputSizes(ImageFormat.RAW_SENSOR);
        if (sizes == null) return null;
        Size best = null;
        for (Size s : sizes)
          if (best == null
              || (long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight())
            best = s;
        return best;
      }
    return null;
  }

  void cancel() {
    host.ui.removeCallbacks(timer);
    finished = true;
    if (raw != null) raw.close();
    raw = null;
  }

  void complete(boolean timeout) {
    if (finished) return;
    if (result != null) {
      Long stamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
      if (stamp != null && raw != null && raw.getTimestamp() != stamp) {
        raw.close();
        raw = null;
      }
      if (stamp != null && jpg != null && jpgTime > 0 && jpgTime != stamp) jpg = null;
    }
    if (!timeout && (jpg == null || raw == null || result == null)) return;
    finished = true;
    host.ui.removeCallbacks(timer);
    host.pending = null;
    Image frame = raw;
    raw = null;
    byte[] bytes = jpg;
    if (bytes == null && frame == null) {
      host.develop.stop();
      host.reset();
      host.msg("没有收到照片，请重试");
      return;
    }
    host.processing = true;
    Lut l = host.shot;
    float f = host.amount, grain = host.shotGrain * f, glow = host.shotGlow * f;
    host.worker.execute(
        () -> {
          Raw saved = null;
          try {
            if (frame != null && result != null)
              saved = Raw.save(host, camera, result, frame, angle);
          } catch (Exception | OutOfMemoryError e) {
            android.util.Log.w("Film400", "DNG", e);
          } finally {
            if (frame != null) frame.close();
          }
          byte[] proxy = bytes;
          if (proxy == null && saved != null) {
            try {
              Raw.Linear data = saved.preview(host, 1920);
              Bitmap b = Raw.rotate(data.render(new int[8]), (360 - angle) % 360);
              ByteArrayOutputStream buffer = new ByteArrayOutputStream();
              if (b.compress(Bitmap.CompressFormat.JPEG, 94, buffer)) proxy = buffer.toByteArray();
              b.recycle();
              host.ui.post(() -> host.msg("相机 JPEG 缺失，备用预览由 DNG 生成"));
            } catch (Exception | OutOfMemoryError ignored) {
            }
          }
          if (proxy == null) {
            String text = saved != null ? "仅 DNG 已保存至 Pictures/Film400" : "RAW 拍摄失败";
            host.ui.post(
                () -> {
                  host.processing = false;
                  host.develop.stop();
                  host.reset();
                  host.msg(text);
                });
            return;
          }
          if (saved == null) host.ui.post(() -> host.msg("DNG 未保存，本张使用 JPEG"));
          host.save(proxy, l, f, angle, token, grain, glow, saved);
        });
  }
}
