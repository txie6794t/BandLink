// Command layout ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiRpkService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import com.google.protobuf.ByteString;

import tw.bandlink.proto.xiaomi.Rpk;
import tw.bandlink.proto.xiaomi.RpkInfo;
import tw.bandlink.proto.xiaomi.RpkInfoList;
import tw.bandlink.proto.xiaomi.RpkLaunch;
import tw.bandlink.proto.xiaomi.RpkMessage;
import tw.bandlink.proto.xiaomi.RpkSessionEnd;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/**
 * Third-party band apps (Vela JS quick apps, .rpk), command type 20:
 * 0 list, 1 install (band answers 1 with a status, then the file goes up as data upload kind 64,
 * band announces 2 when installed), 3 delete, 4 launch.
 *
 * Interconnect (meaning worked out by analysing how the official app handles these packets, for
 * compatibility; no code copied): the band asks 6 "is the phone-side app {package, fingerprint}
 * there?" whenever a band app opens interconnect, and the phone answers 7 {same app, status}.
 * Only status 1 makes the band app see the phone as connected. Messages: 8 phone to band,
 * 9 band to phone, both {app, payload}. GB's "session end" (7 with value 1) is this status.
 */
public final class WearAppCommands {
    public static final int TYPE = 20;
    public static final int CMD_LIST = 0;
    public static final int CMD_INSTALL = 1;
    public static final int CMD_INSTALLED = 2;
    public static final int CMD_DELETE = 3;
    public static final int CMD_LAUNCH = 4;
    /** Band asks whether the phone-side app is there (also sent after a 4 launch). */
    public static final int CMD_STATUS_REQUEST = 6;
    /** Phone tells the band the status of its phone-side app. */
    public static final int CMD_PHONE_APP_STATUS = 7;
    public static final int CMD_MESSAGE = 8;
    public static final int CMD_BAND_MESSAGE = 9;
    /** Band reports the state of a band app (seen in the official app, not used yet). */
    public static final int CMD_WEAR_APP_STATUS = 22;

    public static final int PHONE_APP_CONNECTED = 1;
    public static final int PHONE_APP_DISCONNECTED = 2;
    public static final int PHONE_APP_NOT_INSTALLED = 3;
    /** Data upload kind for .rpk files. */
    public static final int UPLOAD_KIND = 64;

    private WearAppCommands() {
    }

    public static XiaomiProto.Command list() {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_LIST).build();
    }

    public static XiaomiProto.Command install(final String id, final int versionCode, final int size) {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_INSTALL)
                .setRpk(Rpk.newBuilder().setRpkInfo(RpkInfo.newBuilder()
                        .setId(id).setUnknown2(versionCode).setSize(size)))
                .build();
    }

    public static RpkInfoList ref(final String id, final ByteString sha) {
        final RpkInfoList.Builder b = RpkInfoList.newBuilder().setId(id);
        if (sha != null) {
            b.setSha(sha);
        }
        return b.build();
    }

    public static XiaomiProto.Command delete(final String id, final ByteString sha) {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_DELETE)
                .setRpk(Rpk.newBuilder().setRpkDel(ref(id, sha)))
                .build();
    }

    public static XiaomiProto.Command launch(final String id, final ByteString sha) {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_LAUNCH)
                .setRpk(Rpk.newBuilder().setRpkLaunch(RpkLaunch.newBuilder().setApp(ref(id, sha)).setWearPackage(id)))
                .build();
    }

    public static XiaomiProto.Command message(final String id, final ByteString sha, final byte[] payload) {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_MESSAGE)
                .setRpk(Rpk.newBuilder().setRpkMessage(RpkMessage.newBuilder()
                        .setApp(ref(id, sha)).setPayload(ByteString.copyFrom(payload))))
                .build();
    }

    /** 7: status of the phone-side app; {@code fingerprint} is echoed from the band's request (or the list). */
    public static XiaomiProto.Command phoneAppStatus(final String id, final ByteString fingerprint, final int status) {
        return XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_PHONE_APP_STATUS)
                .setRpk(Rpk.newBuilder().setRpkSessionEnd(RpkSessionEnd.newBuilder().setApp(ref(id, fingerprint)).setUnknown2(status)))
                .build();
    }
}
