// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiSystemService.java
//   (setCurrentTime)
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: pure function of (calendar, 24h flag) so it can be unit-tested; no device prefs.
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo, LuK1337, Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.util.Calendar;

import tw.bandlink.proto.xiaomi.WearCommon;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.proto.xiaomi.XiaomiSystem;

/** Builds the "set clock" system command (type 2 / subtype 3). */
public final class ClockSync {
    public static final int CMD_CLOCK = SystemCommands.CMD_CLOCK;

    private ClockSync() {
    }

    /**
     * @param now      the current time; its time zone is what the band will show
     * @param is24Hour true for 24-hour display on the band
     */
    public static XiaomiProto.Command buildSetTime(final Calendar now, final boolean is24Hour) {
        final XiaomiSystem.Clock clock = XiaomiSystem.Clock.newBuilder()
                .setTime(WearCommon.Time.newBuilder()
                        .setHour(now.get(Calendar.HOUR_OF_DAY))
                        .setMinute(now.get(Calendar.MINUTE))
                        .setSecond(now.get(Calendar.SECOND))
                        .setMillisecond(now.get(Calendar.MILLISECOND)))
                .setDate(WearCommon.Date.newBuilder()
                        .setYear(now.get(Calendar.YEAR))
                        .setMonth(now.get(Calendar.MONTH) + 1)
                        .setDay(now.get(Calendar.DATE)))
                .setTimezone(WearCommon.TimeZone.newBuilder()
                        // offsets are counted in 15-minute blocks
                        .setZoneOffset(now.get(Calendar.ZONE_OFFSET) / 1000 / 60 / 15)
                        .setDstOffset(now.get(Calendar.DST_OFFSET) / 1000 / 60 / 15)
                        .setName(now.getTimeZone().getID()))
                .setIsNot24Hour(!is24Hour)
                .build();

        return XiaomiProto.Command.newBuilder()
                .setType(SystemCommands.TYPE)
                .setSubtype(CMD_CLOCK)
                .setSystem(XiaomiSystem.System.newBuilder().setClock(clock))
                .build();
    }
}
