// Install, list, delete and messaging flow ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiRpkService.java
//   service/devices/xiaomi/services/XiaomiDataUploadService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: explicit install state machine with timeouts (like WatchfaceFeature); interconnect follows
// the official app's behaviour (answer 20/6 with 20/7 status "connected", band messages arrive as
// 20/9, see WearAppCommands) instead of GB's launch/session flow; every type-20 command is logged.
// The UI asks the user to confirm every install and delete.
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.features;

import android.os.Handler;
import android.os.Looper;

import com.google.protobuf.ByteString;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;

import tw.bandlink.BandManager;
import tw.bandlink.proto.xiaomi.DataUploadAck;
import tw.bandlink.proto.xiaomi.RpkInfoList;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.xiaomi.DataUpload;
import tw.bandlink.xiaomi.Hex;
import tw.bandlink.xiaomi.RpkFile;
import tw.bandlink.xiaomi.WearAppCommands;

/** Band apps (.rpk): list, install, delete, and messages between band apps and BandLink. */
public final class WearAppFeature implements BandManager.Feature {
    public static final class App {
        public final String id;
        public final String name;
        final ByteString sha;

        App(final RpkInfoList info) {
            id = info.getId();
            name = info.getName().isEmpty() ? info.getId() : info.getName();
            sha = info.getSha();
        }
    }

    public enum InstallState { IDLE, ANNOUNCING, REQUESTING_UPLOAD, UPLOADING, DONE, FAILED }

    private static final long STEP_TIMEOUT_MS = 15_000;
    /** After a launch, wait this long for the band's 20/6; if none comes the app was already open. */
    private static final long LAUNCH_WAIT_MS = 1_500;
    private static final int LOG_LINES = 40;

    private final BandManager band;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<App> apps = new ArrayList<>();
    private final Map<String, Queue<byte[]>> pending = new HashMap<>();
    private final List<String> awaitingList = new ArrayList<>();
    private final ArrayDeque<String> messages = new ArrayDeque<>();
    private final Runnable stepTimeout = () -> fail("手環沒有回應（逾時）");

    private boolean listLoaded = false;
    private boolean announced = false;
    private InstallState installState = InstallState.IDLE;
    private String installMessage = "";
    private int progress = 0;
    private byte[] pendingBytes;
    private RpkFile pendingInfo;

    public WearAppFeature(final BandManager band) {
        this.band = band;
    }

    // ------------------------------------------------------------------ public API

    public List<App> apps() {
        return Collections.unmodifiableList(apps);
    }

    public boolean listLoaded() {
        return listLoaded;
    }

    public boolean isInstalled(final String id) {
        return find(id) != null;
    }

    public InstallState installState() {
        return installState;
    }

    public String installMessage() {
        return installMessage;
    }

    public int progress() {
        return progress;
    }

    /** Recent messages between band apps and BandLink, newest last. */
    public List<String> messageLog() {
        return new ArrayList<>(messages);
    }

    public void refreshList() {
        if (band.isConnected()) {
            band.send(WearAppCommands.list());
        }
    }

    /** Install a band app. Call only after the user confirmed. Returns null if started, else why not. */
    public String install(final byte[] bytes, final RpkFile info) {
        if (!band.isConnected()) {
            return "手環沒有連線";
        }
        if (installState == InstallState.ANNOUNCING || installState == InstallState.REQUESTING_UPLOAD
                || installState == InstallState.UPLOADING) {
            return "已經在安裝中";
        }
        if (!info.valid) {
            return info.error;
        }
        pendingBytes = bytes;
        pendingInfo = info;
        progress = 0;
        setState(InstallState.ANNOUNCING, "通知手環準備安裝…");
        band.log("安裝手環 App：" + info.name + " " + info.id + " v" + info.versionCode + " " + bytes.length + " bytes");
        band.send(WearAppCommands.install(info.id, info.versionCode, bytes.length));
        armTimeout();
        return null;
    }

    public void clearInstallResult() {
        if (installState == InstallState.DONE || installState == InstallState.FAILED) {
            setState(InstallState.IDLE, "");
        }
    }

    /** Delete an app from the band. Call only after the user confirmed. */
    public void delete(final App app) {
        band.log("刪除手環 App：" + app.id);
        band.send(WearAppCommands.delete(app.id, app.sha));
        // GB: the band does not answer a delete, so ask for the list again
        main.postDelayed(this::refreshList, 800);
    }

    /**
     * Send a JSON message to a band app. The app is launched first; when the band asks for our status
     * (20/6) the queue goes out. If the app was already open the band does not ask again, so the queue
     * is sent anyway after a short wait.
     */
    public void sendJson(final String appId, final JSONObject json) {
        final byte[] payload = json.toString().getBytes(StandardCharsets.UTF_8);
        note("→ " + shortId(appId) + " " + json);
        pending.computeIfAbsent(appId, k -> new ArrayDeque<>()).add(payload);
        if (find(appId) == null) {
            if (!awaitingList.contains(appId)) {
                awaitingList.add(appId);
            }
            refreshList();
            return;
        }
        launch(appId);
    }

    /** Tell the band again that BandLink (the phone side of every BandLink band app) is there. */
    public void announceAll() {
        for (final App a : apps) {
            if (isOurs(a.id)) {
                band.send(WearAppCommands.phoneAppStatus(a.id, a.sha, WearAppCommands.PHONE_APP_CONNECTED));
            }
        }
        note("→ 告訴手環：BandLink 在線（20/7 狀態 1）");
    }

    // ------------------------------------------------------------------ Feature

    @Override
    public boolean handles(final int commandType) {
        return commandType == WearAppCommands.TYPE || commandType == DataUpload.TYPE;
    }

    @Override
    public void onConnected() {
        refreshList();
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (cmd.getType() == DataUpload.TYPE) {
            onUploadCommand(cmd);
            return;
        }
        if (cmd.getSubtype() != WearAppCommands.CMD_LIST) {
            // Raw rpk body, unknown fields included.
            band.log("20/" + cmd.getSubtype() + " rpk=" + Hex.toHex(cmd.getRpk().toByteArray())
                    + (cmd.hasStatus() ? " status=" + cmd.getStatus() : ""));
        }
        switch (cmd.getSubtype()) {
            case WearAppCommands.CMD_LIST:
                apps.clear();
                for (final RpkInfoList info : cmd.getRpk().getRpkList().getRpkInfoList()) {
                    apps.add(new App(info));
                    band.log("  App " + info.getId() + " v" + info.getUnknown3());
                }
                listLoaded = true;
                band.log("手環上有 " + apps.size() + " 個第三方 App");
                if (!announced) {
                    // like the official app when its phone-side service binds: say we are connected
                    announced = true;
                    for (final App a : apps) {
                        if (isOurs(a.id)) {
                            band.send(WearAppCommands.phoneAppStatus(a.id, a.sha, WearAppCommands.PHONE_APP_CONNECTED));
                        }
                    }
                }
                launchAwaiting();
                break;
            case WearAppCommands.CMD_INSTALL:
                onInstallReply(cmd.getRpk().hasRpkInstallStart() ? cmd.getRpk().getRpkInstallStart().getCmd() : -1);
                break;
            case WearAppCommands.CMD_INSTALLED:
                band.log("手環回報 App 安裝完成");
                if (installState == InstallState.UPLOADING || installState == InstallState.DONE) {
                    main.removeCallbacks(stepTimeout);
                    setState(InstallState.DONE, "安裝完成：" + (pendingInfo != null ? pendingInfo.name : ""));
                }
                refreshList();
                break;
            case WearAppCommands.CMD_DELETE:
                band.log("刪除 App 回應");
                refreshList();
                break;
            case WearAppCommands.CMD_STATUS_REQUEST:
                onStatusRequest(cmd.getRpk().getRpkDel());
                break;
            case WearAppCommands.CMD_BAND_MESSAGE:
            case WearAppCommands.CMD_MESSAGE:
                onBandMessage(cmd);
                break;
            case WearAppCommands.CMD_WEAR_APP_STATUS:
                band.log("手環 App 狀態回報");
                break;
            default:
                band.log("手環 App 指令 20/" + cmd.getSubtype() + "：" + Hex.toHex(cmd.toByteArray()));
                break;
        }
    }

    @Override
    public void onDataProgress(final int acked, final int total) {
        if (installState != InstallState.UPLOADING || total == 0) {
            return;
        }
        armTimeout();
        progress = Math.round(100f * acked / total);
        installMessage = "上傳中 " + progress + "%";
        if (acked >= total) {
            // wait for 20/2 from the band; if it never comes, the timeout reports it
            installMessage = "上傳完成，等手環安裝…";
            band.log(installMessage);
            pendingBytes = null;
        }
    }

    @Override
    public void onDisconnected() {
        main.removeCallbacks(stepTimeout);
        pending.clear();
        awaitingList.clear();
        announced = false;
        if (installState == InstallState.ANNOUNCING || installState == InstallState.REQUESTING_UPLOAD
                || installState == InstallState.UPLOADING) {
            setState(InstallState.FAILED, "連線中斷，安裝沒有完成");
        }
        pendingBytes = null;
    }

    // ------------------------------------------------------------------ install steps

    private void onInstallReply(final int status) {
        band.log("安裝 App 回應 status=" + status);
        if (installState != InstallState.ANNOUNCING) {
            return;
        }
        if (status != 0) {
            fail("手環拒絕安裝（status=" + status + "）");
            return;
        }
        setState(InstallState.REQUESTING_UPLOAD, "要求上傳…");
        band.send(DataUpload.request(WearAppCommands.UPLOAD_KIND, pendingBytes));
        armTimeout();
    }

    private void onUploadCommand(final XiaomiProto.Command cmd) {
        if (installState != InstallState.REQUESTING_UPLOAD || cmd.getSubtype() != DataUpload.CMD_UPLOAD_START) {
            return;
        }
        final DataUploadAck ack = cmd.getDataUpload().getDataUploadAck();
        if (ack.getErrno() != 0) {
            fail("手環拒絕上傳（errno=" + ack.getErrno() + "）");
            return;
        }
        final int chunkSize = ack.hasChunkSize() && ack.getChunkSize() > 8 ? ack.getChunkSize() : DataUpload.DEFAULT_CHUNK_SIZE;
        final int resume = Math.max(0, Math.min(ack.getResumePosition(), pendingBytes.length));
        final List<byte[]> chunks = DataUpload.chunks(WearAppCommands.UPLOAD_KIND, pendingBytes, resume, chunkSize);
        band.log("開始上傳 App：" + chunks.size() + " 塊，每塊 " + chunkSize + " bytes");
        setState(InstallState.UPLOADING, "上傳中 0%");
        band.sendDataChunks(chunks);
        armTimeout();
    }

    private void fail(final String why) {
        main.removeCallbacks(stepTimeout);
        pendingBytes = null;
        setState(InstallState.FAILED, why);
        band.log("手環 App 安裝失敗：" + why);
    }

    private void armTimeout() {
        main.removeCallbacks(stepTimeout);
        main.postDelayed(stepTimeout, STEP_TIMEOUT_MS);
    }

    private void setState(final InstallState s, final String message) {
        installState = s;
        installMessage = message;
        band.notifyObservers();
    }

    // ------------------------------------------------------------------ messaging

    private App find(final String id) {
        for (final App a : apps) {
            if (a.id.equals(id)) {
                return a;
            }
        }
        return null;
    }

    private static boolean isOurs(final String id) {
        return id.startsWith("tw.bandlink.");
    }

    private void launch(final String appId) {
        final App a = find(appId);
        band.send(WearAppCommands.launch(appId, a != null ? a.sha : null));
        main.postDelayed(() -> flush(appId), LAUNCH_WAIT_MS);
    }

    /** Send whatever is queued for an app (it is open on the band). */
    private void flush(final String appId) {
        final Queue<byte[]> q = pending.remove(appId);
        final App a = find(appId);
        if (q == null || a == null) {
            return;
        }
        for (final byte[] payload : q) {
            band.send(WearAppCommands.message(a.id, a.sha, payload));
        }
    }

    private void launchAwaiting() {
        for (final String id : new ArrayList<>(awaitingList)) {
            if (find(id) != null) {
                launch(id);
            } else {
                note("× " + shortId(id) + " 沒有裝在手環上");
                pending.remove(id);
            }
        }
        awaitingList.clear();
    }

    /**
     * 20/6: a band app opened interconnect (or was launched) and asks whether its phone side is there.
     * BandLink is the phone side of its own apps; anything else is reported as not installed.
     */
    private void onStatusRequest(final RpkInfoList app) {
        final String id = app.getId();
        final int status = isOurs(id) ? WearAppCommands.PHONE_APP_CONNECTED : WearAppCommands.PHONE_APP_NOT_INSTALLED;
        band.send(WearAppCommands.phoneAppStatus(id, app.getSha(), status));
        note("← " + shortId(id) + " 問手機在不在 → " + (status == WearAppCommands.PHONE_APP_CONNECTED ? "在線" : "沒有安裝"));
        flush(id);
    }

    /** A band app sent something (interconnect send, 20/9). Payload is expected to be JSON. */
    private void onBandMessage(final XiaomiProto.Command cmd) {
        if (!cmd.hasRpk() || !cmd.getRpk().hasRpkMessage()) {
            band.log("手環 App 訊息（格式不明）：" + Hex.toHex(cmd.toByteArray()));
            return;
        }
        final String appId = cmd.getRpk().getRpkMessage().getApp().getId();
        final String text = cmd.getRpk().getRpkMessage().getPayload().toStringUtf8();
        note("← " + shortId(appId) + " " + text);
        final JSONObject m;
        try {
            m = new JSONObject(text);
        } catch (final JSONException e) {
            return;
        }
        try {
            handle(appId, m);
        } catch (final JSONException ignored) {
            // replies use plain values only
        }
    }

    private void handle(final String appId, final JSONObject m) throws JSONException {
        // No BandLink band app needs answers right now; messages are only logged.
        band.notifyObservers();
    }

    private void note(final String line) {
        final String t = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        messages.addLast(t + " " + line);
        while (messages.size() > LOG_LINES) {
            messages.removeFirst();
        }
        band.log("手環 App 訊息 " + line);
        band.notifyObservers();
    }

    private static String shortId(final String id) {
        return id.startsWith("tw.bandlink.") ? id.substring("tw.bandlink.".length()) : id;
    }
}
