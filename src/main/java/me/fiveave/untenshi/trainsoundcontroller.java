package me.fiveave.untenshi;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartGroupStore;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;

class trainsoundcontroller {

    private final traindataudio audioData;
    private final Set<String> playedKeys = new HashSet<>();
    private boolean motorsPlaying = false;

    trainsoundcontroller(traindataudio audioData) {
        this.audioData = audioData;
    }

    void tick(utsvehicle lv) {
        if (audioData == null || lv.getTrain() == null || lv.getTrain().isEmpty()) return;

        double speed = lv.getSpeed();
        String runKey = audioData.getSoundPrefix() + "run0";

        // 1. Track rolling sound (e.g. untenshi:imr_train_223.train.run0) every 4 ticks when moving
        if (speed > 0.5) {
            int maxspeed = lv.getSpeedsteps()[5];
            float runPitch = (float) Math.max(0.5, 0.5 + (speed / 90));
            float runVolume = (float) ((speed / maxspeed) * 0.2);
            if (runVolume > 0) {
                playSoundForTrain(lv, runKey, runVolume, runPitch);
                playedKeys.add(runKey);
            }
        }

        // 2. Motor / VVVF inverter sounds from Train.dat
        boolean accelerating = lv.getCurrent() > 0 && lv.getDooropen() == 0;
        boolean braking = !accelerating && lv.getBcpressure() > 0 && speed > 0 && lv.getBrake() < 9;

        String[] sections;
        float powerRatio;

        if (accelerating) {
            sections = new String[]{"#MOTOR_P1", "#MOTOR_P2"};
            powerRatio = (float) (lv.getCurrent() / 480);
        } else if (braking) {
            boolean hasBrakeTables = audioData.hasActiveSounds("#MOTOR_B1") || audioData.hasActiveSounds("#MOTOR_B2");
            sections = hasBrakeTables
                    ? new String[]{"#MOTOR_B1", "#MOTOR_B2"}
                    : new String[]{"#MOTOR_P1", "#MOTOR_P2"};
            powerRatio = (float) (lv.getBcpressure() / 480);
        }
        else {
            if (motorsPlaying) {
                stopMotorSounds(lv, runKey);
                motorsPlaying = false;
            }
            if (speed == 0) {
                stopAll(lv);
            }
            return;
        }

        motorsPlaying = true;

        for (String section : sections) {
            traindataudio.MinecraftSound next = audioData.getSound(section, speed, 0.65f);
            if (next == null) continue;

            float scaledVolume = next.volume * powerRatio * 0.5f;
            if (scaledVolume == 0) continue;

            playSoundForTrain(lv, next.soundKey, scaledVolume, next.pitch);
            playedKeys.add(next.soundKey);
        }
    }

    private void playSoundForTrain(utsvehicle lv, String soundKey, float volume, float pitch) {
        MinecartGroup mg = lv.getTrain();
        if (mg == null || mg.isEmpty()) return;
        double maxDistSq = Math.pow(16.0 * Math.max(1.0f, volume), 2);
        for (Player p : lv.getSavedworld().getPlayers()) {
            boolean inThisTrain = p.isInsideVehicle() && mg.equals(MinecartGroupStore.get(p.getVehicle()));
            if (inThisTrain) {
                p.playSound(p.getLocation(), soundKey, SoundCategory.MASTER, volume, pitch);
                continue;
            }
            Location pLoc = p.getLocation();
            Location nearestCarLoc = null;
            double closestDistSq = maxDistSq;
            for (MinecartMember<?> member : mg) {
                Location carLoc = member.getEntity().getLocation();
                double distSq = pLoc.distanceSquared(carLoc);
                if (distSq <= closestDistSq) {
                    closestDistSq = distSq;
                    nearestCarLoc = carLoc;
                }
            }
            if (nearestCarLoc != null) {
                p.playSound(nearestCarLoc, soundKey, SoundCategory.MASTER, volume, pitch);
            }
        }
    }


    private void stopMotorSounds(utsvehicle lv, String runKey) {
        if (lv.getSavedworld() == null) return;
        for (Player p : lv.getSavedworld().getPlayers()) {
            for (String key : playedKeys) {
                if (!key.equals(runKey)) {
                    p.stopSound(key, SoundCategory.MASTER);
                }
            }
        }
    }

    void stopAll(utsvehicle lv) {
        motorsPlaying = false;
        if (!playedKeys.isEmpty() && lv.getSavedworld() != null) {
            for (Player p : lv.getSavedworld().getPlayers()) {
                for (String key : playedKeys) {
                    p.stopSound(key, SoundCategory.MASTER);
                }
            }
            playedKeys.clear();
        }
    }
}
