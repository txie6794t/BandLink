// Connection flow ported from Gadgetbridge (AGPL-3.0), commit e5507037086e5dd7388a47f731f8ed80f03a1823:
//   service/devices/xiaomi/XiaomiSppSupport.java      (buffering, version negotiation, dispatch)
//   service/devices/xiaomi/XiaomiSppProtocolV1.java   (V1 framing)
//   service/devices/xiaomi/XiaomiSppProtocolV2.java   (V2 session, ack/nack, resend)
//   service/devices/xiaomi/XiaomiSppSupport.java      (sendDataChunk: raw data channel uploads)
//   service/btbr/BtBRQueue.java                        (RFCOMM socket handling)
// Rewritten as one self-contained class without Gadgetbridge's device/queue framework.
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo, Yoran Vulker
//   Copyright (C) 2024 Yoran Vulker
//   Copyright (C) 2022-2024 Damien Gaignon, José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import tw.bandlink.proto.xiaomi.XiaomiProto;

/**
 * One connection to a Xiaomi protobuf band over Bluetooth Classic SPP.
 *
 * <p>Flow: RFCOMM connect, V1 version request, (V2: session config), auth handshake, then
 * protobuf commands. All protocol state lives on a single executor thread; listener callbacks
 * are delivered on the main thread.
 *
 * <p>This class only does transport and authentication. Everything above that (battery, clock,
 * weather, watchfaces, activity files) is decoded by the caller from {@link Listener#onCommand}.
 */
public final class BandConnection {
    public interface Listener {
        void onStatus(String status);

        void onLog(String line);

        void onAuthenticated();

        /** Any protobuf command from the band other than the auth handshake. */
        void onCommand(XiaomiProto.Command cmd);

        /** One chunk on the activity channel (activity file download). */
        void onActivityData(byte[] chunk);

        /** Progress of {@link #sendDataChunks}: {@code acked} of {@code total} chunks done. */
        void onDataProgress(int acked, int total);

        void onDisconnected(String reason);
    }

    public static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private static final long VERSION_TIMEOUT_MS = 5_000;
    private static final long AUTH_TIMEOUT_MS = 15_000;
    private static final long RESEND_TIMEOUT_MS = 10_000;
    private static final int MAX_TIMEOUTS_WITHOUT_ACK = 3;
    /** Data chunks (uploads) in flight before waiting for acks; the band offers a TX window of 32. */
    private static final int DATA_WINDOW = 8;

    private final Listener listener;
    private final XiaomiAuth auth;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor();

    // Everything below is only touched on the executor thread.
    private BluetoothSocket socket;
    private OutputStream out;
    private Thread reader;
    private byte[] rx = new byte[4096];
    private int rxLen = 0;
    private int protocolVersion = 1;
    private boolean versionHandled = false;
    private boolean authenticated = false;
    private boolean closed = false;
    private ScheduledFuture<?> versionTimeout;
    private ScheduledFuture<?> authTimeout;
    // V1
    private int v1FrameSerial = 0;
    private int v1EncryptCounter = 0;
    // V2
    private final SppV2SendWindow sendWindow = new SppV2SendWindow();
    private ScheduledFuture<?> resendTimeout;
    private int timeoutsWithoutAck = 0;
    // Raw data uploads (watchfaces): chunks waiting for window space, and progress bookkeeping.
    private final ArrayDeque<byte[]> pendingData = new ArrayDeque<>();
    private final ArrayDeque<Integer> dataSeqsInFlight = new ArrayDeque<>();
    private int dataTotal = 0;
    private int dataAcked = 0;

    public BandConnection(final byte[] authKey, final Listener listener) {
        this.auth = new XiaomiAuth(authKey);
        this.listener = listener;
    }

    // ------------------------------------------------------------------ public API

    /** Caller must hold BLUETOOTH_CONNECT. */
    public void connect(final BluetoothAdapter adapter, final BluetoothDevice device) {
        run(() -> {
            try {
                status("連線中（RFCOMM）…");
                try {
                    adapter.cancelDiscovery();
                } catch (final SecurityException ignored) {
                    // BLUETOOTH_SCAN not granted: discovery cannot be running anyway
                }
                logDeviceDiagnostics(device);
                socket = openSocket(device);
                if (socket == null) {
                    fail("連線失敗：所有 RFCOMM 連線方式都被拒絕"
                            + "\n（手環是否正被 Gadgetbridge、平板或其他 App 連著？）");
                    return;
                }
                out = socket.getOutputStream();
                startReader(socket.getInputStream());
                status("已連上，詢問協定版本…");
                write("version request", SppPacketV1.versionRequest());
                versionTimeout = exec.schedule(() -> onVersion(new byte[0]), VERSION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (final IOException | SecurityException e) {
                fail("連線失敗：" + e.getMessage());
            }
        });
    }

    private void logDeviceDiagnostics(final BluetoothDevice device) {
        final int bond = device.getBondState();
        log("藍牙配對狀態：" + (bond == BluetoothDevice.BOND_BONDED ? "已配對"
                : bond == BluetoothDevice.BOND_BONDING ? "配對中" : "未配對")
                + "，裝置類型 " + device.getType() + "（1=傳統 2=BLE 3=雙模）");
        final android.os.ParcelUuid[] uuids = device.getUuids();
        if (uuids == null || uuids.length == 0) {
            log("手環服務 UUID：（手機沒有快取）");
        } else {
            final StringBuilder sb = new StringBuilder("手環服務 UUID：");
            for (final android.os.ParcelUuid u : uuids) {
                sb.append("\n  ").append(u.getUuid());
                if (SPP_UUID.equals(u.getUuid())) {
                    sb.append("  ← SPP");
                }
            }
            log(sb.toString());
        }
    }

    /**
     * Tries the usual ways to open the SPP channel. Some phone/band combinations reject the
     * first attempt right after bonding, or only accept one of secure/insecure.
     *
     * @return a connected socket, or null if every attempt failed
     */
    private BluetoothSocket openSocket(final BluetoothDevice device) {
        final String[] names = {"secure SDP", "insecure SDP", "secure SDP（重新查詢服務後）", "直接 RFCOMM channel 1"};
        for (int attempt = 0; attempt < names.length && !closed; attempt++) {
            BluetoothSocket s = null;
            try {
                switch (attempt) {
                    case 0:
                        s = device.createRfcommSocketToServiceRecord(SPP_UUID);
                        break;
                    case 1:
                        s = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID);
                        break;
                    case 2:
                        device.fetchUuidsWithSdp();
                        Thread.sleep(2000);
                        s = device.createRfcommSocketToServiceRecord(SPP_UUID);
                        break;
                    default:
                        // Hidden API, same fallback Gadgetbridge uses for explicit channels.
                        s = (BluetoothSocket) BluetoothDevice.class
                                .getMethod("createRfcommSocket", int.class)
                                .invoke(device, 1);
                        break;
                }
                log("嘗試 " + (attempt + 1) + "/" + names.length + "：" + names[attempt]);
                s.connect();
                log("RFCOMM 連上（" + names[attempt] + "）");
                return s;
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (final Exception e) {
                final Throwable cause = e.getCause() != null && !(e instanceof IOException) ? e.getCause() : e;
                log("  失敗：" + cause.getMessage());
                if (s != null) {
                    try {
                        s.close();
                    } catch (final IOException ignored) {
                        // nothing to do
                    }
                }
                try {
                    Thread.sleep(600);
                } catch (final InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        return null;
    }

    /** Send a protobuf command (only after {@link Listener#onAuthenticated()}). */
    public void send(final XiaomiProto.Command cmd) {
        run(() -> {
            if (!authenticated) {
                log("尚未認證，不送 cmd " + cmd.getType() + "/" + cmd.getSubtype());
                return;
            }
            sendCommand(Channel.ProtobufCommand, cmd);
        });
    }

    /**
     * Queue raw chunks on the data channel (file uploads). Chunks are sent a few at a time and
     * progress is reported as the band acks them.
     */
    public void sendDataChunks(final List<byte[]> chunks) {
        run(() -> {
            if (!authenticated) {
                log("尚未認證，不送資料");
                return;
            }
            pendingData.addAll(chunks);
            dataTotal += chunks.size();
            log("資料上傳：" + chunks.size() + " 塊排入佇列");
            pumpData();
        });
    }

    public void disconnect() {
        run(() -> close("使用者中斷"));
    }

    // ------------------------------------------------------------------ socket I/O

    private void startReader(final InputStream in) {
        reader = new Thread(() -> {
            final byte[] chunk = new byte[2048];
            try {
                while (true) {
                    final int n = in.read(chunk);
                    if (n < 0) {
                        break;
                    }
                    final byte[] copy = new byte[n];
                    System.arraycopy(chunk, 0, copy, 0, n);
                    run(() -> onBytes(copy));
                }
                run(() -> close("手環關閉了連線"));
            } catch (final IOException e) {
                run(() -> close("連線中斷：" + e.getMessage()));
            }
        }, "band-reader");
        reader.start();
    }

    private void write(final String what, final byte[] frame) {
        if (out == null || closed) {
            return;
        }
        try {
            log("→ " + what + " " + shortHex(frame));
            out.write(frame);
            out.flush();
        } catch (final IOException e) {
            close("寫入失敗：" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ receive path

    private void onBytes(final byte[] data) {
        if (closed) {
            return;
        }
        if (rxLen + data.length > rx.length) {
            final byte[] bigger = new byte[Math.max(rx.length * 2, rxLen + data.length)];
            System.arraycopy(rx, 0, bigger, 0, rxLen);
            rx = bigger;
        }
        System.arraycopy(data, 0, rx, rxLen, data.length);
        rxLen += data.length;

        while (rxLen > 0 && !closed) {
            final int first = rx[0] & 0xff;
            final int len;
            if (first == (SppPacketV1.PREAMBLE[0] & 0xff)) {
                len = SppPacketV1.frameLength(rx, rxLen);
            } else if (first == (SppPacketV2.PREAMBLE[0] & 0xff)) {
                len = SppPacketV2.frameLength(rx, rxLen);
            } else {
                len = -1;
            }
            if (len == 0) {
                return; // incomplete, wait for more bytes
            }
            if (len < 0) {
                skip(1); // garbage, resync on the next preamble byte
                continue;
            }
            final byte[] frame = new byte[len];
            System.arraycopy(rx, 0, frame, 0, len);
            skip(len);
            log("← " + shortHex(frame));
            try {
                if (first == (SppPacketV1.PREAMBLE[0] & 0xff)) {
                    onV1Frame(frame);
                } else {
                    onV2Frame(frame);
                }
            } catch (final RuntimeException e) {
                log("處理封包時發生錯誤：" + e);
            }
        }
    }

    private void skip(final int n) {
        System.arraycopy(rx, n, rx, 0, rxLen - n);
        rxLen -= n;
    }

    private void onV1Frame(final byte[] frame) {
        final SppPacketV1 packet = SppPacketV1.decode(frame);
        if (packet == null) {
            log("V1 封包格式錯誤，略過");
            return;
        }
        switch (packet.channel) {
            case Version:
                onVersion(packet.payload);
                break;
            case ProtobufCommand:
                onCommandBytes(packet.decryptedPayload(auth));
                break;
            case Activity: {
                final byte[] body = packet.decryptedPayload(auth);
                post(() -> listener.onActivityData(body));
                break;
            }
            default:
                log("V1 channel " + packet.channel + " 未處理");
        }
    }

    private void onV2Frame(final byte[] frame) {
        final SppPacketV2 packet = SppPacketV2.decode(frame);
        if (packet == null) {
            log("V2 封包格式或校驗碼錯誤，略過");
            return;
        }
        switch (packet.type) {
            case SppPacketV2.TYPE_SESSION_CONFIG:
                log("收到 session config（opcode " + packet.sessionOpCode() + "）");
                startAuth();
                break;
            case SppPacketV2.TYPE_DATA: {
                final Channel channel = packet.dataChannel();
                final byte[] body = packet.dataBody(auth);
                write("ack " + packet.sequenceNumber, SppPacketV2.ack(packet.sequenceNumber));
                if (channel == Channel.ProtobufCommand) {
                    onCommandBytes(body);
                } else if (channel == Channel.Activity) {
                    post(() -> listener.onActivityData(body));
                } else {
                    log("V2 channel " + channel + " 未處理（" + body.length + " bytes）");
                }
                break;
            }
            case SppPacketV2.TYPE_ACK:
                onAck(packet.sequenceNumber);
                break;
            case SppPacketV2.TYPE_NACK:
                onNack(packet.sequenceNumber);
                break;
            default:
                log("V2 封包類型 " + packet.type + " 未處理");
        }
    }

    private void onVersion(final byte[] payload) {
        if (versionHandled || closed) {
            return;
        }
        versionHandled = true;
        cancel(versionTimeout);
        if (payload.length == 0) {
            log("沒收到協定版本回應，當作 V1");
        } else {
            log("協定版本回應：" + Hex.toHex(payload));
        }
        if (payload.length > 0 && payload[0] >= 2) {
            protocolVersion = 2;
            status("協定 V2，建立 session…");
            write("session config", SppPacketV2.sessionStartRequest());
            // auth starts when the band answers with its own session config
        } else {
            protocolVersion = 1;
            startAuth();
        }
    }

    // ------------------------------------------------------------------ auth + commands

    private void startAuth() {
        if (authenticated || authTimeout != null) {
            return;
        }
        status("認證中…");
        sendCommand(Channel.Authentication, auth.startHandshake());
        authTimeout = exec.schedule(() -> fail("認證逾時：手環沒有回應握手"), AUTH_TIMEOUT_MS, TimeUnit.MILLISECONDS);
    }

    private void onCommandBytes(final byte[] bytes) {
        final XiaomiProto.Command cmd;
        try {
            cmd = XiaomiProto.Command.parseFrom(bytes);
        } catch (final Exception e) {
            log("無法解析 protobuf 指令：" + e.getMessage());
            return;
        }
        log("指令 type=" + cmd.getType() + typeName(cmd.getType()) + " subtype=" + cmd.getSubtype()
                + (cmd.hasStatus() && cmd.getStatus() != 0 ? " status=" + cmd.getStatus() : ""));

        if (cmd.getType() == XiaomiAuth.COMMAND_TYPE) {
            onAuthCommand(cmd);
        } else {
            post(() -> listener.onCommand(cmd));
        }
    }

    /** Human-readable names for command types seen so far (from Gadgetbridge's services). */
    private static String typeName(final int type) {
        switch (type) {
            case 1: return "(認證)";
            case 2: return "(系統)";
            case 4: return "(錶盤)";
            case 7: return "(通知)";
            case 8: return "(健康)";
            case 10: return "(天氣)";
            case 17: return "(行程/鬧鐘)";
            case 22: return "(上傳)";
            default: return "";
        }
    }

    private void onAuthCommand(final XiaomiProto.Command cmd) {
        switch (cmd.getSubtype()) {
            case XiaomiAuth.CMD_NONCE: {
                if (!cmd.hasAuth() || !cmd.getAuth().hasDeviceVerify()) {
                    fail("認證失敗：手環沒有回傳 nonce（status=" + cmd.getStatus() + "）");
                    return;
                }
                final String lang = Locale.getDefault().getLanguage();
                final String region = (lang.length() >= 2 ? lang.substring(0, 2) : "EN").toUpperCase(Locale.ROOT);
                final XiaomiProto.Command reply = auth.handleWatchNonce(
                        cmd.getAuth().getDeviceVerify(), Build.VERSION.SDK_INT, Build.MODEL, region);
                if (reply == null) {
                    fail("認證失敗：手環的 HMAC 對不上，auth key 可能錯了");
                    return;
                }
                sendCommand(Channel.Authentication, reply);
                break;
            }
            case XiaomiAuth.CMD_AUTH: {
                cancel(authTimeout);
                auth.onAuthSuccess();
                authenticated = true;
                status("✅ 已認證");
                post(listener::onAuthenticated);
                break;
            }
            default:
                log("未知的認證子指令 " + cmd.getSubtype());
        }
    }

    private void sendCommand(final Channel channel, final XiaomiProto.Command cmd) {
        sendRaw(channel, cmd.toByteArray(), "cmd " + cmd.getType() + "/" + cmd.getSubtype());
    }

    /** @return the V2 sequence number used, or -1 on V1 */
    private int sendRaw(final Channel channel, final byte[] bytes, final String what) {
        if (protocolVersion == 2) {
            final byte[] payload = SppPacketV2.dataPayload(channel, bytes, auth);
            final int seq = sendWindow.nextSequenceNumber();
            final byte[] frame = SppPacketV2.encodeFrame(SppPacketV2.TYPE_DATA, seq, payload);
            sendWindow.onSent(seq, frame);
            write(what + " seq " + seq, frame);
            armResendTimeout();
            return seq;
        }
        final int dataType = SppPacketV1.dataTypeForChannel(channel);
        final int counter = (dataType == SppPacketV1.DATA_TYPE_ENCRYPTED) ? ++v1EncryptCounter : 0;
        final SppPacketV1 packet = new SppPacketV1(channel, false, SppPacketV1.OPCODE_SEND,
                (v1FrameSerial++) & 0xff, dataType, bytes);
        write(what, packet.encode(auth, counter));
        return -1;
    }

    /** Send queued data chunks while there is room in the window. */
    private void pumpData() {
        while (!pendingData.isEmpty() && !closed
                && (protocolVersion != 2 || dataSeqsInFlight.size() < DATA_WINDOW)) {
            final byte[] chunk = pendingData.removeFirst();
            final int seq = sendRaw(Channel.Data, chunk, "data");
            if (seq >= 0) {
                dataSeqsInFlight.addLast(seq);
            } else {
                dataAcked++; // V1 has no acks; count as done when written
                reportDataProgress();
            }
        }
    }

    private void reportDataProgress() {
        final int acked = dataAcked;
        final int total = dataTotal;
        post(() -> listener.onDataProgress(acked, total));
        if (acked >= total && pendingData.isEmpty()) {
            log("資料上傳完成（" + total + " 塊）");
            dataAcked = 0;
            dataTotal = 0;
        }
    }

    /** Releases in-flight data chunks that are no longer in the send window (acked). */
    private void onDataAcked() {
        int released = 0;
        while (!dataSeqsInFlight.isEmpty() && !sendWindow.contains(dataSeqsInFlight.peekFirst())) {
            dataSeqsInFlight.removeFirst();
            released++;
        }
        if (released > 0) {
            dataAcked += released;
            reportDataProgress();
            pumpData();
        }
    }

    // ------------------------------------------------------------------ V2 reliability

    private void onAck(final int seq) {
        if (sendWindow.onAck(seq) > 0) {
            timeoutsWithoutAck = 0;
            cancel(resendTimeout);
            resendTimeout = null;
            if (!sendWindow.isEmpty()) {
                armResendTimeout();
            }
            onDataAcked();
        }
    }

    private void onNack(final int expectedSeq) {
        onAck((expectedSeq - 1) & 0xff);
        if (sendWindow.getOldestUnacked() == expectedSeq) {
            log("手環要求重送 " + expectedSeq);
            resendUnacked();
        }
    }

    private void armResendTimeout() {
        if (resendTimeout == null || resendTimeout.isDone()) {
            resendTimeout = exec.schedule(this::onResendTimeout, RESEND_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        }
    }

    private void onResendTimeout() {
        resendTimeout = null;
        if (sendWindow.isEmpty() || closed) {
            timeoutsWithoutAck = 0;
            return;
        }
        if (++timeoutsWithoutAck >= MAX_TIMEOUTS_WITHOUT_ACK) {
            close("手環連續 " + timeoutsWithoutAck + " 次沒回 ACK");
            return;
        }
        log("等不到 ACK，重送");
        resendUnacked();
    }

    private void resendUnacked() {
        for (final byte[] frame : sendWindow.getUnackedFrames()) {
            write("resend", frame);
        }
        armResendTimeout();
    }

    // ------------------------------------------------------------------ teardown / helpers

    private void fail(final String reason) {
        close(reason);
    }

    private void close(final String reason) {
        if (closed) {
            return;
        }
        closed = true;
        cancel(versionTimeout);
        cancel(authTimeout);
        cancel(resendTimeout);
        sendWindow.clear();
        pendingData.clear();
        dataSeqsInFlight.clear();
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (final IOException ignored) {
            // already closed
        }
        post(() -> listener.onDisconnected(reason));
        exec.shutdown();
    }

    /** Runs on the protocol thread; silently dropped once the connection is closed. */
    private void run(final Runnable r) {
        try {
            exec.execute(r);
        } catch (final RejectedExecutionException ignored) {
            // connection already closed
        }
    }

    /** Log-friendly hex: long frames (data chunks) are cut to keep the log readable. */
    private static String shortHex(final byte[] frame) {
        if (frame.length <= 96) {
            return Hex.toHex(frame);
        }
        final byte[] head = new byte[48];
        System.arraycopy(frame, 0, head, 0, head.length);
        return Hex.toHex(head) + "…（共 " + frame.length + " bytes）";
    }

    private static void cancel(final ScheduledFuture<?> f) {
        if (f != null) {
            f.cancel(false);
        }
    }

    private void status(final String s) {
        post(() -> listener.onStatus(s));
    }

    private void log(final String s) {
        post(() -> listener.onLog(s));
    }

    private void post(final Runnable r) {
        main.post(r);
    }
}
