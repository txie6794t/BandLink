// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/XiaomiSppV2SendWindow.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29). Unchanged logic; contains() added.
// Upstream copyright:
//   Copyright (C) 2026 Dany Mestas
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Sequence numbers and unacked frames of the data packets sent over SPP V2. Sequence numbers are
 * 8 bit and wrap. Acks are cumulative: acking a sequence number releases every frame sent up to
 * and including it.
 */
final class SppV2SendWindow {
    /** Half the sequence space, so a sequence number identifies at most one tracked frame. */
    static final int MAX_TRACKED_FRAMES = 128;

    private static final class Frame {
        final int sequenceNumber;
        final byte[] bytes;

        Frame(final int sequenceNumber, final byte[] bytes) {
            this.sequenceNumber = sequenceNumber;
            this.bytes = bytes;
        }
    }

    private final ArrayDeque<Frame> unacked = new ArrayDeque<>();
    private int nextSequenceNumber = 0;

    synchronized int nextSequenceNumber() {
        final int sequenceNumber = nextSequenceNumber;
        nextSequenceNumber = (nextSequenceNumber + 1) & 0xff;
        return sequenceNumber;
    }

    synchronized void onSent(final int sequenceNumber, final byte[] frame) {
        unacked.addLast(new Frame(sequenceNumber, frame));
        while (unacked.size() > MAX_TRACKED_FRAMES) {
            unacked.removeFirst();
        }
    }

    /** @return the number of frames released, 0 if the sequence number matches no unacked frame */
    synchronized int onAck(final int sequenceNumber) {
        boolean found = false;
        for (final Frame frame : unacked) {
            if (frame.sequenceNumber == sequenceNumber) {
                found = true;
                break;
            }
        }
        if (!found) {
            return 0;
        }
        int released = 0;
        Frame frame;
        do {
            frame = unacked.removeFirst();
            released++;
        } while (frame.sequenceNumber != sequenceNumber);
        return released;
    }

    /** @return the sequence number of the oldest unacked frame, or -1 if every frame was acked */
    synchronized int getOldestUnacked() {
        final Frame oldest = unacked.peekFirst();
        return oldest != null ? oldest.sequenceNumber : -1;
    }

    /** @return true if the frame with this sequence number is still waiting for an ack */
    synchronized boolean contains(final int sequenceNumber) {
        for (final Frame frame : unacked) {
            if (frame.sequenceNumber == sequenceNumber) {
                return true;
            }
        }
        return false;
    }

    synchronized boolean isEmpty() {
        return unacked.isEmpty();
    }

    synchronized List<byte[]> getUnackedFrames() {
        final List<byte[]> frames = new ArrayList<>(unacked.size());
        for (final Frame frame : unacked) {
            frames.add(frame.bytes);
        }
        return frames;
    }

    synchronized void clear() {
        unacked.clear();
        nextSequenceNumber = 0;
    }
}
