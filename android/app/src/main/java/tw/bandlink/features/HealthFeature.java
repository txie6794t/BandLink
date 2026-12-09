// Realtime stats ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiHealthService.java (CMD_REALTIME_STATS_*)
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Workout sync was removed in 5.3 (user's choice); only today's live numbers remain.
// Upstream copyright:
//   Copyright (C) 2023-2024 José Rebelo, Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.features;

import java.io.File;

import tw.bandlink.BandManager;
import tw.bandlink.proto.xiaomi.RealTimeStats;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.xiaomi.HealthCommands;

/** Today's live numbers (realtime stats): steps, calories, heart rate, standing hours. */
public final class HealthFeature implements BandManager.Feature {
    private final BandManager band;

    private boolean realtimeWanted = false;
    private int steps = -1;
    private int calories = -1;
    private int heartRate = -1;
    private int standingHours = -1;
    private int lastHeartRate = -1;
    private long lastHeartAt = 0;

    public HealthFeature(final BandManager band) {
        this.band = band;
        deleteOldWorkoutFiles(new File(band.context().getFilesDir(), "activity"));
    }

    public int steps() {
        return steps;
    }

    public int calories() {
        return calories;
    }

    public int heartRate() {
        return heartRate;
    }

    /** Last heart rate the band reported, kept across disconnects; -1 if none in the last hour. */
    public int lastHeartRate() {
        return System.currentTimeMillis() - lastHeartAt < 3_600_000L ? lastHeartRate : -1;
    }

    public int standingHours() {
        return standingHours;
    }

    /** Live stats while a screen shows them (keeps the band's sensors busy, so stop when hidden). */
    public void setRealtime(final boolean on) {
        realtimeWanted = on;
        if (band.isConnected()) {
            band.send(HealthCommands.realtime(on));
        }
    }

    @Override
    public boolean handles(final int commandType) {
        return commandType == HealthCommands.TYPE;
    }

    @Override
    public void onConnected() {
        if (realtimeWanted) {
            band.send(HealthCommands.realtime(true));
        }
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (cmd.getSubtype() == HealthCommands.CMD_REALTIME_EVENT && cmd.hasHealth() && cmd.getHealth().hasRealTimeStats()) {
            final RealTimeStats s = cmd.getHealth().getRealTimeStats();
            steps = s.getSteps();
            calories = s.getCalories();
            if (s.getHeartRate() > 10) {
                heartRate = s.getHeartRate();
                lastHeartRate = heartRate;
                lastHeartAt = System.currentTimeMillis();
            }
            standingHours = s.getStandingHours();
        }
    }

    @Override
    public void onDisconnected() {
        heartRate = -1;
    }

    /** Raw workout files kept by 5.0-5.2. */
    private static void deleteOldWorkoutFiles(final File dir) {
        final File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (final File f : files) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}
