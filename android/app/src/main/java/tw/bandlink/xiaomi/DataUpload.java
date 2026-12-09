// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiDataUploadService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: pure functions (request command, chunk list) so the framing can be unit-tested.
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import com.google.protobuf.ByteString;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import tw.bandlink.proto.xiaomi.DataUploadRequest;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/**
 * Bulk upload (type 22): ask the band for an upload slot, then stream the file on the data
 * channel as numbered chunks.
 */
public final class DataUpload {
    public static final int TYPE = 22;
    public static final int CMD_UPLOAD_START = 0;
    public static final int KIND_WATCHFACE = 16;
    public static final int DEFAULT_CHUNK_SIZE = 2048;

    private DataUpload() {
    }

    public static XiaomiProto.Command request(final int kind, final byte[] bytes) {
        return XiaomiProto.Command.newBuilder()
                .setType(TYPE)
                .setSubtype(CMD_UPLOAD_START)
                .setDataUpload(tw.bandlink.proto.xiaomi.DataUpload.newBuilder().setDataUploadRequest(
                        DataUploadRequest.newBuilder()
                                .setType(kind)
                                .setMd5Sum(ByteString.copyFrom(md5(bytes)))
                                .setSize(bytes.length)))
                .build();
    }

    /**
     * Payload = 0, kind, md5(16), size(u32 LE), bytes[resume..], then CRC32 (LE) over all of
     * that. Split into chunks of {@code chunkSize}: each starts with u16 total and u16 part
     * number (1-based), both little-endian.
     */
    public static List<byte[]> chunks(final int kind, final byte[] bytes, final int resumePosition, final int chunkSize) {
        final int body = bytes.length - resumePosition;
        final ByteBuffer b1 = ByteBuffer.allocate(2 + 16 + 4 + body).order(ByteOrder.LITTLE_ENDIAN);
        b1.put((byte) 0);
        b1.put((byte) kind);
        b1.put(md5(bytes));
        b1.putInt(bytes.length);
        b1.put(bytes, resumePosition, body);

        final CRC32 crc = new CRC32();
        crc.update(b1.array());
        final ByteBuffer b2 = ByteBuffer.allocate(b1.capacity() + 4).order(ByteOrder.LITTLE_ENDIAN);
        b2.put(b1.array());
        b2.putInt((int) crc.getValue());
        final byte[] payload = b2.array();

        final int partSize = chunkSize - 4;
        final int totalParts = (payload.length + partSize - 1) / partSize;
        final List<byte[]> out = new ArrayList<>(totalParts);
        for (int i = 0; i < totalParts; i++) {
            final int start = i * partSize;
            final int end = Math.min(start + partSize, payload.length);
            final byte[] chunk = new byte[4 + end - start];
            chunk[0] = (byte) totalParts;
            chunk[1] = (byte) (totalParts >> 8);
            chunk[2] = (byte) (i + 1);
            chunk[3] = (byte) ((i + 1) >> 8);
            System.arraycopy(payload, start, chunk, 4, end - start);
            out.add(chunk);
        }
        return out;
    }

    static byte[] md5(final byte[] bytes) {
        try {
            return MessageDigest.getInstance("MD5").digest(bytes);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }
}
