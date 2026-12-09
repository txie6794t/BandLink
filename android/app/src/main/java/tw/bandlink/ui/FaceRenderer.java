package tw.bandlink.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.LruCache;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Draws a BandLink watchface .bin (runtime format 5A A5 34 12, as packed by tools/watchface/xface.py)
 * with live values, so the phone shows what the band shows. Handles what our packer emits: static images,
 * number widgets and image lists, palette images with RLE v2. Images are decoded lazily: a face can hold
 * hundreds of frames but only a few are on screen at a time.
 */
public final class FaceRenderer {
    public static final int W = 212;
    public static final int H = 520;

    private static final int MAIN_HEADER = 0xA8;
    private static final int DEF_SIZE = 16;
    private static final int IMG_HEADER = 12;
    private static final int PALETTE = 1024;

    /** One image block: a single image (count 1) or a list; payload offsets into the file. */
    private static final class Block {
        int w, h;
        int[] payloadOff;
        int[] payloadLen;
    }

    private static final class Element {
        int x, y;
        int staticIdx = -1;  // static image
        // widgets
        String source;
        boolean number;
        int listIdx;
        int count;
        boolean leadingZero;
        int align;  // 0 right, 1 left, 2 center
        int spacing;
        int[] values;  // image list values, ascending
    }

    private final ByteBuffer buf;
    private final List<Block> singles = new ArrayList<>();
    private final List<Block> lists = new ArrayList<>();
    private final List<Element> elements = new ArrayList<>();
    private final LruCache<Integer, Bitmap> cache = new LruCache<Integer, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(final Integer key, final Bitmap b) {
            return b.getByteCount();
        }
    };
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    public FaceRenderer(final byte[] data) {
        buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if ((data[0] & 0xFF) != 0x5A || (data[1] & 0xFF) != 0xA5 || data[2] != 0x34 || data[3] != 0x12) {
            throw new IllegalArgumentException("not a runtime watchface");
        }
        final int fh = MAIN_HEADER;
        final int nEl = buf.getInt(fh + 0x08), elOff = buf.getInt(fh + 0x0C);
        final int nSingle = buf.getInt(fh + 0x18), singleOff = buf.getInt(fh + 0x1C);
        final int nList = buf.getInt(fh + 0x20), listOff = buf.getInt(fh + 0x24);
        final int nWid = buf.getInt(fh + 0x40), widOff = buf.getInt(fh + 0x44);

        for (int k = 0; k < nSingle; k++) {
            singles.add(block(buf.getInt(singleOff + k * DEF_SIZE + 8)));
        }
        for (int k = 0; k < nList; k++) {
            lists.add(block(buf.getInt(listOff + k * DEF_SIZE + 8)));
        }
        final int[] widTarget = new int[nWid];
        final int[] widLen = new int[nWid];
        for (int k = 0; k < nWid; k++) {
            widTarget[k] = buf.getInt(widOff + k * DEF_SIZE + 8);
            widLen[k] = buf.getInt(widOff + k * DEF_SIZE + 12);
        }
        for (int k = 0; k < nEl; k++) {
            final int p = buf.getInt(elOff + k * DEF_SIZE + 8);
            final int ref = u24(p);
            final int type = data[p + 3] & 0xFF;
            final Element e = new Element();
            e.x = buf.getShort(p + 4);
            e.y = buf.getShort(p + 6);
            if (type == 2) {
                e.staticIdx = ref;
            } else if (type == 7 && ref < nWid) {
                widget(e, widTarget[ref], widLen[ref]);
            } else {
                continue;
            }
            elements.add(e);
        }
    }

    private int u24(final int at) {
        return (buf.get(at) & 0xFF) | (buf.get(at + 1) & 0xFF) << 8 | (buf.get(at + 2) & 0xFF) << 16;
    }

    private Block block(final int off) {
        final Block b = new Block();
        final int flag1 = buf.get(off + 1) & 0xFF;
        final int flag2 = buf.get(off + 2) & 0xFF;
        b.w = buf.getShort(off + 4) & 0xFFFF;
        b.h = buf.getShort(off + 6) & 0xFFFF;
        final int plen = buf.getInt(off + 8);
        final int body = off + IMG_HEADER;
        if (flag2 == 4) {  // list: size table, then payloads
            final int n = flag1;
            b.payloadOff = new int[n];
            b.payloadLen = new int[n];
            int q = body + 4 * n;
            for (int i = 0; i < n; i++) {
                b.payloadLen[i] = buf.getInt(body + 4 * i);
                b.payloadOff[i] = q;
                q += b.payloadLen[i];
            }
        } else {
            b.payloadOff = new int[]{body};
            b.payloadLen = new int[]{plen};
        }
        return b;
    }

    private void widget(final Element e, final int p, final int len) {
        final int kind = buf.get(p + 3) & 0xFF;
        e.listIdx = u24(p + 8);
        if ((kind & 0xF0) == 0x10) {
            e.number = true;
            e.source = hex(p, 2);
            e.count = buf.get(p + 2) & 0xFF;
            e.leadingZero = (kind & 0x04) != 0;
            e.align = kind & 0x03;
            e.spacing = buf.get(p + 13);
        } else {
            e.number = false;
            e.source = buf.get(p + 2) == 0 ? hex(p, 2) : hex(p, 3);
            final int n = (len - 16) / 4;
            e.values = new int[n];
            for (int k = 0; k < n; k++) {
                e.values[k] = buf.getShort(p + 16 + 4 * k) & 0xFFFF;
            }
        }
    }

    private String hex(final int p, final int n) {
        final StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) {
            s.append(String.format(java.util.Locale.ROOT, "%02x", buf.get(p + i) & 0xFF));
        }
        // Sources are written without a leading zero nibble when odd ("209031" -> 20 90 31).
        return s.toString();
    }

    /**
     * Copy of a face with image-list thresholds {@code from[i]} replaced by {@code to[i]} (the Words face's
     * heart-zone placeholders become the wearer's own thresholds). Other bytes are untouched.
     */
    public static byte[] replaceListValues(final byte[] data, final int[] from, final int[] to) {
        final byte[] out = data.clone();
        final ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        final int nWid = b.getInt(MAIN_HEADER + 0x40), widOff = b.getInt(MAIN_HEADER + 0x44);
        for (int k = 0; k < nWid; k++) {
            final int p = b.getInt(widOff + k * DEF_SIZE + 8);
            final int len = b.getInt(widOff + k * DEF_SIZE + 12);
            if ((out[p + 3] & 0xF0) != 0x20) {
                continue;
            }
            for (int v = 16; v + 2 <= len; v += 4) {
                final int value = b.getShort(p + v) & 0xFFFF;
                for (int i = 0; i < from.length; i++) {
                    if (value == from[i]) {
                        b.putShort(p + v, (short) to[i]);
                    }
                }
            }
        }
        return out;
    }

    /** Composite the face for these values (keys: data source hex ids, e.g. "0811" hour). */
    public Bitmap render(final Map<String, Integer> values) {
        final Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(out);
        c.drawColor(0xFF000000);
        for (final Element e : elements) {
            if (e.staticIdx >= 0) {
                if (e.staticIdx < singles.size()) {
                    draw(c, singles.get(e.staticIdx), 0, e.x, e.y);
                }
                continue;
            }
            if (e.listIdx >= lists.size()) {
                continue;
            }
            final Block list = lists.get(e.listIdx);
            final Integer boxed = values.get(e.source);
            final int v = boxed == null ? 0 : boxed;
            if (e.number) {
                drawNumber(c, e, list, v);
            } else {
                int pick = 0;
                for (int k = 0; k < e.values.length; k++) {
                    if (e.values[k] <= v) {
                        pick = k;
                    }
                }
                draw(c, list, pick, e.x, e.y);
            }
        }
        return out;
    }

    private void drawNumber(final Canvas c, final Element e, final Block digits, final int v) {
        String s = String.valueOf(Math.abs(v));
        if (e.leadingZero) {
            while (s.length() < e.count) {
                s = "0" + s;
            }
        }
        if (s.length() > e.count) {
            s = s.substring(s.length() - e.count);
        }
        if (v < 0) {
            s = "-" + s;
        }
        final int width = s.length() * digits.w + e.spacing * (s.length() - 1);
        int x = e.align == 0 ? e.x - width : e.align == 2 ? e.x - width / 2 : e.x;
        for (int i = 0; i < s.length(); i++) {
            final char ch = s.charAt(i);
            draw(c, digits, ch == '-' ? 10 : ch - '0', x, e.y);
            x += digits.w + e.spacing;
        }
    }

    private void draw(final Canvas c, final Block b, final int index, final int x, final int y) {
        if (index < 0 || index >= b.payloadOff.length) {
            return;
        }
        final int key = b.payloadOff[index];
        Bitmap bm = cache.get(key);
        if (bm == null) {
            bm = decode(b.payloadOff[index], b.payloadLen[index], b.w, b.h);
            if (bm == null) {
                return;
            }
            cache.put(key, bm);
        }
        c.drawBitmap(bm, x, y, paint);
    }

    /** Payload: E0 21 A5 5A, u32 (raw length << 4 | 1), RLE v2 of [1024-byte BGRA palette + one index per pixel]. */
    private Bitmap decode(final int off, final int len, final int w, final int h) {
        if (len < 8 || (buf.get(off) & 0xFF) != 0xE0 || (buf.get(off + 1) & 0xFF) != 0x21) {
            return null;
        }
        final int expected = buf.getInt(off + 4) >>> 4;
        final byte[] raw = new byte[expected];
        int i = off + 8;
        final int end = off + len;
        int o = 0;
        while (i < end && o < expected) {
            final int ctl = buf.get(i++) & 0xFF;
            final int cnt = ctl & 0x7F;
            if (cnt == 0) {
                return null;
            }
            if ((ctl & 0x80) != 0) {
                for (int k = 0; k < cnt && o < expected; k++) {
                    raw[o++] = buf.get(i++);
                }
            } else {
                final byte b = buf.get(i++);
                for (int k = 0; k < cnt && o < expected; k++) {
                    raw[o++] = b;
                }
            }
        }
        if (o != expected || expected != PALETTE + w * h) {
            return null;
        }
        final int[] pal = new int[256];
        for (int k = 0; k < 256; k++) {
            final int b = raw[k * 4] & 0xFF, g = raw[k * 4 + 1] & 0xFF, r = raw[k * 4 + 2] & 0xFF, a = raw[k * 4 + 3] & 0xFF;
            pal[k] = a << 24 | r << 16 | g << 8 | b;
        }
        final int[] px = new int[w * h];
        for (int k = 0; k < px.length; k++) {
            px[k] = pal[raw[PALETTE + k] & 0xFF];
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }
}
