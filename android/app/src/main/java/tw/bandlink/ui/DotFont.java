package tw.bandlink.ui;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.HashMap;
import java.util.Map;

/**
 * A small dot-matrix font (7 rows high), drawn as circles. Our own glyphs: digits plus the few
 * symbols the app shows (: / - % . ° C k m).
 */
public final class DotFont {
    public static final int ROWS = 7;

    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        g('0', ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###.");
        g('1', "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###.");
        g('2', ".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####");
        g('3', "#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###.");
        g('4', "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#.");
        g('5', "#####", "#....", "####.", "....#", "....#", "#...#", ".###.");
        g('6', "..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###.");
        g('7', "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#...");
        g('8', ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###.");
        g('9', ".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##..");
        g(':', ".", ".", "#", ".", "#", ".", ".");
        g('/', "....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#....");
        g('-', "...", "...", "...", "###", "...", "...", "...");
        g('%', "##..#", "##.#.", "...#.", "..#..", ".#...", ".#.##", "#..##");
        g('.', ".", ".", ".", ".", ".", ".", "#");
        g('°', "###", "#.#", "###", "...", "...", "...", "...");
        g('C', ".###.", "#...#", "#....", "#....", "#....", "#...#", ".###.");
        g('k', "#...", "#...", "#..#", "#.#.", "##..", "#.#.", "#..#");
        g('m', ".....", ".....", "##.#.", "#.#.#", "#.#.#", "#.#.#", "#.#.#");
        g(' ', "..", "..", "..", "..", "..", "..", "..");
    }

    private static void g(final char c, final String... rows) {
        GLYPHS.put(c, rows);
    }

    private DotFont() {
    }

    private static String[] glyph(final char c) {
        final String[] rows = GLYPHS.get(c);
        return rows != null ? rows : GLYPHS.get(' ');
    }

    /** Width in dot columns, including one blank column between characters. */
    public static int columns(final CharSequence text) {
        int cols = 0;
        for (int i = 0; i < text.length(); i++) {
            cols += glyph(text.charAt(i))[0].length();
            if (i < text.length() - 1) {
                cols += 1;
            }
        }
        return cols;
    }

    /** Width in pixels for a given dot pitch. */
    public static float width(final CharSequence text, final float pitch) {
        return columns(text) * pitch;
    }

    /**
     * Draw {@code text} with its top-left corner at (x, y).
     *
     * @param pitch distance between dot centres; dots are 0.78 x pitch wide
     */
    public static void draw(final Canvas canvas, final CharSequence text, final float x, final float y,
                            final float pitch, final Paint paint) {
        final float r = pitch * 0.39f;
        float cx = x;
        for (int i = 0; i < text.length(); i++) {
            final String[] rows = glyph(text.charAt(i));
            final int w = rows[0].length();
            for (int row = 0; row < ROWS; row++) {
                for (int col = 0; col < w; col++) {
                    if (rows[row].charAt(col) == '#') {
                        canvas.drawCircle(cx + col * pitch + pitch / 2f, y + row * pitch + pitch / 2f, r, paint);
                    }
                }
            }
            cx += (w + 1) * pitch;
        }
    }
}
