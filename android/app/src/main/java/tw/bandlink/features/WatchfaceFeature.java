// Install flow ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiWatchfaceService.java
//   service/devices/xiaomi/services/XiaomiDataUploadService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: explicit state machine with timeouts; refuses to delete built-in or active faces and
// refuses v3 files (no id to announce). The UI asks the user to confirm before every install
// and delete.
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.features;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import tw.bandlink.BandManager;
import tw.bandlink.proto.xiaomi.DataUploadAck;
import tw.bandlink.proto.xiaomi.WatchfaceInfo;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.xiaomi.DataUpload;
import tw.bandlink.xiaomi.WatchfaceCommands;
import tw.bandlink.xiaomi.WatchfaceFile;

/** Watchfaces on the band: list, switch, delete, install from a file. */
public final class WatchfaceFeature implements BandManager.Feature {
    public static final class Face {
        public final String id;
        public final String name;
        public final boolean active;
        public final boolean canDelete;

        Face(final WatchfaceInfo info) {
            id = info.getId();
            name = info.getName().isEmpty() ? info.getId() : info.getName();
            active = info.getActive();
            canDelete = info.getCanDelete();
        }
    }

    public enum InstallState { IDLE, ANNOUNCING, REQUESTING_UPLOAD, UPLOADING, DONE, FAILED }

    private static final long STEP_TIMEOUT_MS = 15_000;

    private final BandManager band;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Face> faces = new ArrayList<>();
    private final Runnable stepTimeout = () -> fail("手環沒有回應（逾時）");

    private boolean listLoaded = false;
    private InstallState installState = InstallState.IDLE;
    private String installMessage = "";
    private int progress = 0;
    private byte[] pendingBytes;
    private WatchfaceFile pendingInfo;

    public WatchfaceFeature(final BandManager band) {
        this.band = band;
    }

    // ------------------------------------------------------------------ public API

    public List<Face> faces() {
        return Collections.unmodifiableList(faces);
    }

    public boolean listLoaded() {
        return listLoaded;
    }

    public Face activeFace() {
        for (final Face f : faces) {
            if (f.active) {
                return f;
            }
        }
        return null;
    }

    public InstallState installState() {
        return installState;
    }

    public String installMessage() {
        return installMessage;
    }

    /** Upload progress, 0..100. */
    public int progress() {
        return progress;
    }

    public void refreshList() {
        band.send(WatchfaceCommands.list());
    }

    public void setActive(final Face face) {
        band.log("切換錶盤：" + face.name + "（" + face.id + "）");
        band.send(WatchfaceCommands.set(face.id));
        // Show the switch right away; the list request confirms it.
        main.postDelayed(this::refreshList, 800);
    }

    /** BandLink's own faces use ids 917000001..917000999. */
    public static boolean isOurs(final Face f) {
        return f.id.startsWith("917000");
    }

    /** Faces that came from Xiaomi (not BandLink) and that the band allows deleting, excluding the active one. */
    public List<Face> deletableFactoryFaces() {
        final List<Face> out = new java.util.ArrayList<>();
        for (final Face f : faces) {
            if (!isOurs(f) && f.canDelete && !f.active) {
                out.add(f);
            }
        }
        return out;
    }

    private final java.util.ArrayDeque<Face> deleteQueue = new java.util.ArrayDeque<>();

    /** Delete several faces one after another (each waits for the band's reply). Call only after the user confirmed. */
    public void deleteAll(final List<Face> list) {
        deleteQueue.clear();
        for (final Face f : list) {
            if (f.canDelete && !f.active) {
                deleteQueue.add(f);
            }
        }
        band.log("批次刪除 " + deleteQueue.size() + " 個錶盤");
        deleteNext();
    }

    public int deletesPending() {
        return deleteQueue.size();
    }

    private void deleteNext() {
        final Face f = deleteQueue.poll();
        if (f == null) {
            refreshList();
            return;
        }
        band.log("刪除錶盤：" + f.name + "（" + f.id + "）");
        band.send(WatchfaceCommands.delete(f.id));
        main.postDelayed(deleteTimeout, 5_000);
    }

    private final Runnable deleteTimeout = new Runnable() {
        @Override
        public void run() {
            band.log("刪除錶盤沒有回應，停止批次刪除");
            deleteQueue.clear();
            refreshList();
        }
    };

    /** @return null if sent, otherwise why it was refused */
    public String delete(final Face face) {
        if (!face.canDelete) {
            return "內建錶盤不能刪除";
        }
        if (face.active) {
            return "使用中的錶盤不能刪除，請先切換到別的錶盤";
        }
        band.log("刪除錶盤：" + face.name + "（" + face.id + "）");
        band.send(WatchfaceCommands.delete(face.id));
        return null;
    }

    /**
     * Install a checked watchface file. Call only after the user confirmed.
     *
     * @return null if started, otherwise why it was refused
     */
    public String install(final byte[] bytes, final WatchfaceFile info) {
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
        if (info.id == null) {
            return "這個錶盤檔（" + info.format + "）沒有 id，目前不支援安裝";
        }
        pendingBytes = bytes;
        pendingInfo = info;
        progress = 0;
        setState(InstallState.ANNOUNCING, "通知手環準備安裝…");
        band.log("安裝錶盤：" + info.name + " id=" + info.id + " " + bytes.length + " bytes");
        band.send(WatchfaceCommands.installStart(info.id, bytes.length));
        armTimeout();
        return null;
    }

    public void clearInstallResult() {
        if (installState == InstallState.DONE || installState == InstallState.FAILED) {
            setState(InstallState.IDLE, "");
        }
    }

    // ------------------------------------------------------------------ Feature

    @Override
    public boolean handles(final int commandType) {
        return commandType == WatchfaceCommands.TYPE || commandType == DataUpload.TYPE;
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
        switch (cmd.getSubtype()) {
            case WatchfaceCommands.CMD_LIST:
                faces.clear();
                if (cmd.hasWatchface()) {
                    for (final WatchfaceInfo info : cmd.getWatchface().getWatchfaceList().getWatchfaceList()) {
                        faces.add(new Face(info));
                    }
                }
                listLoaded = true;
                band.log("手環上有 " + faces.size() + " 個錶盤");
                break;
            case WatchfaceCommands.CMD_SET:
                band.log("切換錶盤回應 ack=" + cmd.getWatchface().getAck());
                break;
            case WatchfaceCommands.CMD_DELETE:
                band.log("刪除錶盤回應 ack=" + cmd.getWatchface().getAck());
                main.removeCallbacks(deleteTimeout);
                if (deleteQueue.isEmpty()) {
                    refreshList();
                } else {
                    main.postDelayed(this::deleteNext, 300);
                }
                break;
            case WatchfaceCommands.CMD_INSTALL:
                onInstallReply(cmd.hasWatchface() ? cmd.getWatchface().getInstallStatus() : -1);
                break;
            default:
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
            main.removeCallbacks(stepTimeout);
            final String id = pendingInfo.id;
            setState(InstallState.DONE, "安裝完成：" + pendingInfo.name);
            band.log(installMessage);
            pendingBytes = null;
            band.send(WatchfaceCommands.set(id));
            main.postDelayed(this::refreshList, 1500);
        }
    }

    @Override
    public void onDisconnected() {
        main.removeCallbacks(stepTimeout);
        main.removeCallbacks(deleteTimeout);
        deleteQueue.clear();
        if (installState == InstallState.ANNOUNCING || installState == InstallState.REQUESTING_UPLOAD
                || installState == InstallState.UPLOADING) {
            setState(InstallState.FAILED, "連線中斷，安裝沒有完成");
        }
        pendingBytes = null;
    }

    // ------------------------------------------------------------------ install steps

    private void onInstallReply(final int status) {
        if (installState != InstallState.ANNOUNCING) {
            return;
        }
        if (status == 2) {
            main.removeCallbacks(stepTimeout);
            setState(InstallState.DONE, "手環上已經有這個錶盤，直接切換過去");
            band.send(WatchfaceCommands.set(pendingInfo.id));
            main.postDelayed(this::refreshList, 1000);
            return;
        }
        if (status != 0) {
            fail("手環拒絕安裝（installStatus=" + status + "）");
            return;
        }
        setState(InstallState.REQUESTING_UPLOAD, "要求上傳…");
        band.send(DataUpload.request(DataUpload.KIND_WATCHFACE, pendingBytes));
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
        final List<byte[]> chunks = DataUpload.chunks(DataUpload.KIND_WATCHFACE, pendingBytes, resume, chunkSize);
        band.log("開始上傳：" + chunks.size() + " 塊，每塊 " + chunkSize + " bytes，從 " + resume + " 續傳");
        setState(InstallState.UPLOADING, "上傳中 0%");
        band.sendDataChunks(chunks);
        armTimeout();
    }

    private void fail(final String why) {
        main.removeCallbacks(stepTimeout);
        pendingBytes = null;
        setState(InstallState.FAILED, why);
        band.log("錶盤安裝失敗：" + why);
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
}
