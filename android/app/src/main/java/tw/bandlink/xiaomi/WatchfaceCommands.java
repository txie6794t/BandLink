// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiWatchfaceService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import tw.bandlink.proto.xiaomi.Watchface;
import tw.bandlink.proto.xiaomi.WatchfaceInstallStart;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/** Watchface service (type 4). */
public final class WatchfaceCommands {
    public static final int TYPE = 4;
    public static final int CMD_LIST = 0;
    public static final int CMD_SET = 1;
    public static final int CMD_DELETE = 2;
    public static final int CMD_INSTALL = 4;

    private WatchfaceCommands() {
    }

    public static XiaomiProto.Command list() {
        return SystemCommands.simple(TYPE, CMD_LIST);
    }

    public static XiaomiProto.Command set(final String id) {
        return XiaomiProto.Command.newBuilder()
                .setType(TYPE)
                .setSubtype(CMD_SET)
                .setWatchface(Watchface.newBuilder().setWatchfaceId(id))
                .build();
    }

    public static XiaomiProto.Command delete(final String id) {
        return XiaomiProto.Command.newBuilder()
                .setType(TYPE)
                .setSubtype(CMD_DELETE)
                .setWatchface(Watchface.newBuilder().setWatchfaceId(id))
                .build();
    }

    /** Announce an install; the band answers 4/4 with installStatus 0 when ready for upload. */
    public static XiaomiProto.Command installStart(final String id, final int size) {
        return XiaomiProto.Command.newBuilder()
                .setType(TYPE)
                .setSubtype(CMD_INSTALL)
                .setWatchface(Watchface.newBuilder().setWatchfaceInstallStart(
                        WatchfaceInstallStart.newBuilder().setId(id).setSize(size)))
                .build();
    }
}
