package io.github.brickback;

import android.graphics.Color;

/** Colours of the app. Controls look like bricks clipped on a dark baseplate. */
final class Palette {
    private Palette() { }

    static final int PLATE = 0xFF23282B, PLATE_STUD = 0xFF2C3236, BAR = 0xFF181C1E, CARD = 0xFF30373B, LINE = 0xFF464F54;
    static final int TEXT = 0xFFF4F1E8, MUTED = 0xFFABB5B8, ACCENT = 0xFFF5C518, STOP = 0xFFD62D20, OK = 0xFF7BC67B, WARN = 0xFFFFA45C;

    static final int[] BRICKS = {0xFFC9372C, 0xFFF2C230, 0xFF2F7FC1, 0xFF3C9A4E, 0xFFE8842A, 0xFF7E57A8, 0xFFE9E6DC, 0xFF6F7B80};
    static final int[] NAMES = {R.string.c_red, R.string.c_yellow, R.string.c_blue, R.string.c_green,
            R.string.c_orange, R.string.c_purple, R.string.c_white, R.string.c_grey};

    static int brick(int i) { return BRICKS[Math.floorMod(i, BRICKS.length)]; }

    static int shade(int c, float f) {
        return Color.rgb(Math.min(255, Math.round(Color.red(c) * f)), Math.min(255, Math.round(Color.green(c) * f)),
                Math.min(255, Math.round(Color.blue(c) * f)));
    }

    /** Dark or light text, whichever reads best on this colour. */
    static int on(int c) {
        double l = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
        return l > 140 ? 0xFF1B1F21 : 0xFFFFFFFF;
    }
}
