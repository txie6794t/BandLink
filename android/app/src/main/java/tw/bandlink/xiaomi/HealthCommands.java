// Command numbers ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiHealthService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo, Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import tw.bandlink.proto.xiaomi.XiaomiProto;

/** Health service (type 8): realtime stats. */
public final class HealthCommands {
    public static final int TYPE = 8;
    public static final int CMD_REALTIME_START = 45;
    public static final int CMD_REALTIME_STOP = 46;
    public static final int CMD_REALTIME_EVENT = 47;

    private HealthCommands() {
    }

    public static XiaomiProto.Command realtime(final boolean start) {
        return SystemCommands.simple(TYPE, start ? CMD_REALTIME_START : CMD_REALTIME_STOP);
    }
}
