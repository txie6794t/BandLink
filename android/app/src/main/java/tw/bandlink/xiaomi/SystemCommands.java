// Command numbers from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiSystemService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
package tw.bandlink.xiaomi;

import tw.bandlink.proto.xiaomi.XiaomiProto;

/** System service (type 2): battery, device info, clock. */
public final class SystemCommands {
    public static final int TYPE = 2;
    public static final int CMD_BATTERY = 1;
    public static final int CMD_DEVICE_INFO = 2;
    public static final int CMD_CLOCK = 3;

    /** Battery charge states as reported by the band: 1 charging, 2/3 not charging. */
    public static final int CHARGE_STATE_CHARGING = 1;

    private SystemCommands() {
    }

    public static XiaomiProto.Command simple(final int type, final int subtype) {
        return XiaomiProto.Command.newBuilder().setType(type).setSubtype(subtype).build();
    }

    public static XiaomiProto.Command requestBattery() {
        return simple(TYPE, CMD_BATTERY);
    }

    public static XiaomiProto.Command requestDeviceInfo() {
        return simple(TYPE, CMD_DEVICE_INFO);
    }
}
