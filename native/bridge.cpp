// Local bridge to the unmodified CDDL distribution of LibRaw.
// Decode into an app-owned, short-lived linear sRGB cache (16 bits per plane).
#include <fcntl.h>
#include <jni.h>
#include <sys/mman.h>
#include <unistd.h>

#include <cstdint>
#include <memory>

#include "libraw/libraw.h"

struct Path {
  JNIEnv *env;
  jstring s;
  const char *value;
  Path(JNIEnv *e, jstring j)
      : env(e), s(j), value(e->GetStringUTFChars(j, nullptr)) {}
  ~Path() {
    if (value) env->ReleaseStringUTFChars(s, value);
  }
};

extern "C" JNIEXPORT jintArray JNICALL Java_studio_film400_CameraFile_decode(
    JNIEnv *env, jclass, jstring src, jstring dst, jboolean small) {
  Path a(env, src), b(env, dst);
  if (!a.value || !b.value) return nullptr;
  try {
    auto raw = std::make_unique<LibRaw>();
    raw->imgdata.rawparams.max_raw_memory_mb = 360;
    auto &p = raw->imgdata.params;
    p.use_camera_wb = 1;
    p.output_color = 1;
    p.gamm[0] = p.gamm[1] = 1.;
    p.no_auto_bright = 1;
    p.output_bps = 16;
    p.highlight = 1;
    p.user_qual = 2;
    if (raw->open_file(a.value) != LIBRAW_SUCCESS) return nullptr;
    auto &s = raw->imgdata.sizes;
    uint64_t pixels = uint64_t(s.raw_width) * s.raw_height;
    if (!pixels || pixels > 80000000ULL) return nullptr;
    p.half_size = small || pixels > 31000000ULL;
    if (raw->unpack() != LIBRAW_SUCCESS ||
        raw->dcraw_process() != LIBRAW_SUCCESS)
      return nullptr;
    int w = 0, h = 0, channels = 0, bits = 0;
    raw->get_mem_image_format(&w, &h, &channels, &bits);
    if (w < 1 || h < 1 || w > 30000 || h > 30000 ||
        uint64_t(w) * h > 33000000 || channels != 3 || bits != 16)
      return nullptr;
    auto length = size_t(w) * h * 6;
    int fd = open(b.value, O_RDWR | O_TRUNC | O_CREAT | O_CLOEXEC, 0600);
    if (fd < 0) return nullptr;
    if (posix_fallocate(fd, 0, length) != 0) {
      close(fd);
      return nullptr;
    }
    void *out =
        mmap(nullptr, length, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    close(fd);
    if (out == MAP_FAILED) return nullptr;
    int rc = -1;
    try {
      rc = raw->copy_mem_image(out, w * 6, 0);
    } catch (...) {
    }
    munmap(out, length);
    if (rc != 0) return nullptr;
    jint dims[] = {w, h};
    auto arr = env->NewIntArray(2);
    if (arr) env->SetIntArrayRegion(arr, 0, 2, dims);
    return arr;
  } catch (...) {
    return nullptr;
  }
}
