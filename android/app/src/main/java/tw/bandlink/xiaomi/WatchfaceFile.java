// Header checks ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/xiaomi/XiaomiFWHelper.java
//   (parseAsWatchface, parseAsWatchfaceV3)
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: no Android/Uri; localized-name tables are not decoded (name falls back to the id).
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Recognises Xiaomi watchface files before anything is sent to the band. Anything that is not
 * clearly a watchface is rejected.
 */
public final class WatchfaceFile {
    private static final byte[] V3_HEADER = {0x00, 0x00, 0x06, 0x07, 0x00, 0x02, 0x00, 0x01};
    private static final Pattern NUMERIC_ID = Pattern.compile("^\\d+$");
    /** Sanity cap for a band watchface. */
    public static final int MAX_SIZE = 16 * 1024 * 1024;

    public final boolean valid;
    /** "v2" (5A A5) or "v3". */
    public final String format;
    /** Numeric id (v2 only; null for v3). */
    public final String id;
    public final String name;
    public final String error;

    private WatchfaceFile(final boolean valid, final String format, final String id, final String name, final String error) {
        this.valid = valid;
        this.format = format;
        this.id = id;
        this.name = name;
        this.error = error;
    }

    public static WatchfaceFile inspect(final byte[] fw) {
        if (fw == null || fw.length < 0x80) {
            return invalid("檔案太小，不是錶盤");
        }
        if (fw.length > MAX_SIZE) {
            return invalid("檔案太大（" + fw.length / 1024 + " KB）");
        }
        if ((fw[0] & 0xff) == 0x5A && (fw[1] & 0xff) == 0xA5) {
            final String id = untilNull(fw, 0x28);
            if (id == null || !NUMERIC_ID.matcher(id).matches()) {
                return invalid("錶盤 id 不是數字");
            }
            final boolean localized = (fw[0x68] & 0xff) == 0xff && (fw[0x69] & 0xff) == 0xff
                    && (fw[0x6a] & 0xff) == 0xff && (fw[0x6b] & 0xff) == 0xff;
            String name = localized ? null : untilNull(fw, 0x68);
            if (name == null || name.isEmpty()) {
                name = "錶盤 " + id;
            }
            return new WatchfaceFile(true, "v2", id, name, null);
        }
        boolean v3 = true;
        for (int i = 0; i < V3_HEADER.length; i++) {
            if (fw[i] != V3_HEADER[i]) {
                v3 = false;
                break;
            }
        }
        if (v3 && fw.length >= 100) {
            final int len = fw[20] & 0xff;
            final String name = (21 + len <= fw.length) ? new String(fw, 21, len, StandardCharsets.UTF_8) : "錶盤";
            return new WatchfaceFile(true, "v3", null, name, null);
        }
        return invalid("檔頭不是小米錶盤格式");
    }

    private static WatchfaceFile invalid(final String why) {
        return new WatchfaceFile(false, null, null, null, why);
    }

    private static String untilNull(final byte[] b, final int offset) {
        if (offset >= b.length) {
            return null;
        }
        int end = offset;
        while (end < b.length && b[end] != 0) {
            end++;
        }
        if (end == b.length) {
            return null;
        }
        return new String(b, offset, end - offset, StandardCharsets.UTF_8);
    }
}
