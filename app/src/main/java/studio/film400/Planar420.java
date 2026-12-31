package studio.film400;

// The HeifWriter buffer API expects concatenated full-range BT.601 Y, Cb and Cr.
// Average each 2 x 2 block before rounding its chroma samples.
final class Planar420 {
  // The chroma grid requires even dimensions. Extend the last sample for odd inputs.
  static void extend(int[] pair, int stride, int width, int count) {
    if (width != stride)
      for (int y = 0; y < count; y++) pair[y * stride + width] = pair[y * stride + width - 1];
    if (count == 1) System.arraycopy(pair, 0, pair, stride, stride);
  }

  static void rows(int[] src, byte[] dest, int width, int height, int y) {
    int first = y * width, u = width * height + first / 4, v = u + width * height / 4;
    for (int x = 0; x < width; x += 2) {
      int r = 0, g = 0, b = 0;
      for (int k = 0; k < 4; k++) {
        int i = x + (k & 1) + (k >> 1) * width;
        int p = src[i], red = (p >> 16) & 255, green = (p >> 8) & 255, blue = p & 255;
        r += red;
        g += green;
        b += blue;
        dest[first + i] = (byte) ((19595 * red + 38470 * green + 7471 * blue + 32768) >> 16);
      }
      dest[u++] = (byte) Math.min(255, 128 + ((-11059 * r - 21709 * g + 32768 * b + 131072) >> 18));
      dest[v++] = (byte) Math.min(255, 128 + ((32768 * r - 27439 * g - 5329 * b + 131072) >> 18));
    }
  }
}
