package studio.film400;

final class Creative {
  // Original display-referred, RGB-order creative tables. Preserve headroom near white.
  static Lut create(int style) {
    Lut lut = new Lut(33);
    int pos = 0;
    for (int b = 0; b < 33; b++)
      for (int g = 0; g < 33; g++)
        for (int r = 0; r < 33; r++) {
          double R = r / 32., G = g / 32., B = b / 32.;
          double y = .2126 * R + .7152 * G + .0722 * B,
              mid = 4 * y * (1 - y),
              shadow = (1 - y) * (1 - y);
          double base, sat, red, green, blue;
          switch (style) {
            case 3:
              base = .026 + .964 * y + .054 * mid;
              sat = .85 + .2 * Math.max(0, B - R);
              red = base + sat * (R - y) - .038 * mid;
              green = base + sat * (G - y) + .008 * mid;
              blue = base + sat * (B - y) + .073 * mid + .025 * shadow;
              break;
            case 4:
              base = .052 + .89 * y + .055 * mid;
              sat = .82;
              red = base + sat * (R - y) + .064 * mid + .031 * y;
              green = base + sat * (G - y) + .013 * mid;
              blue = base + sat * (B - y) - .06 * mid + .026 * shadow - .025 * y;
              break;
            case 5:
              base = .013 + .966 * y + .092 * mid * (2 * y - 1);
              sat = 1.1;
              red = base + sat * (R - y) + mid * (.27 * y - .126);
              green = base + sat * (G - y) + mid * (.078 - .115 * y) + .018 * shadow;
              blue = base + sat * (B - y) + mid * (.142 - .29 * y) + .041 * shadow;
              break;
            case 6:
              double mono = .31 * R + .59 * G + .10 * B;
              red = green = blue = .022 + .96 * mono + .42 * mono * (1 - mono) * (2 * mono - 1);
              break;
            default:
              throw new IllegalArgumentException();
          }
          lut.data[pos++] = (byte) Grade.clamp((float) (red * 255));
          lut.data[pos++] = (byte) Grade.clamp((float) (green * 255));
          lut.data[pos++] = (byte) Grade.clamp((float) (blue * 255));
        }
    return lut;
  }
}
