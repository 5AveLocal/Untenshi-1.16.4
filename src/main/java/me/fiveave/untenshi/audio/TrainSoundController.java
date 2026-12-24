package me.fiveave.untenshi.audio;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartGroupStore;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;

public class TrainSoundController {

    private final TrainDataAudio audioData;
    private final Set<String> playedKeys = new HashSet<>();
    private boolean motorsPlaying = false;

    public TrainSoundController(TrainDataAudio audioData) {
        this.audioData = audioData;
    }

    public void tick(UtsVehicle lv) {
        if (audioData == null || lv.getTrain() == null || lv.getTrain().isEmpty()) return;

        double speed = lv.getSpeed();
        String runKey = audioData.getSoundPrefix() + "run0";

        // 1. Track rolling sound (e.g. untenshi:imr_train_223.train.run0) when moving
        if (speed > 0.5) {
            int maxSpeed = lv.getSpeedSteps()[5];
            float runPitch = (float) Math.max(0.5, 0.5 + (speed / 90));
            float runVolume = (float) ((speed / maxSpeed) * 0.2);
            if (runVolume > 0) {
                playSoundForTrain(lv, runKey, runVolume, runPitch);
                playedKeys.add(runKey);
            }
        }

        // 2. Motor / VVVF inverter sounds from Train.dat
        boolean accelerating = lv.getCurrent() > 0 && lv.getDoorOpen() == 0;
        boolean braking = !accelerating && lv.getBcPressure() > 0 && speed > 0 && lv.getBrake() < 9;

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
            powerRatio = (float) (lv.getBcPressure() / 480);
        } else {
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
            TrainDataAudio.MinecraftSound next = audioData.getSound(section, speed, 0.65f);
            if (next == null) continue;

            float scaledVolume = next.volume * powerRatio * 0.5f;
            if (scaledVolume == 0) continue;

            playSoundForTrain(lv, next.soundKey, scaledVolume, next.pitch);
            playedKeys.add(next.soundKey);
        }
    }

    private void playSoundForTrain(UtsVehicle lv, String soundKey, float volume, float pitch) {
        MinecartGroup mg = lv.getTrain();
        if (mg == null || mg.isEmpty()) return;
        double maxDistSq = Math.pow(16.0 * Math.max(1.0f, volume), 2);
        for (Player p : lv.getSavedWorld().getPlayers()) {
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


    private void stopMotorSounds(UtsVehicle lv, String runKey) {
        if (lv.getSavedWorld() == null) return;
        for (Player p : lv.getSavedWorld().getPlayers()) {
            for (String key : playedKeys) {
                if (!key.equals(runKey)) {
                    p.stopSound(key, SoundCategory.MASTER);
                }
            }
        }
    }

    public void stopAll(UtsVehicle lv) {
        motorsPlaying = false;
        if (!playedKeys.isEmpty() && lv.getSavedWorld() != null) {
            for (Player p : lv.getSavedWorld().getPlayers()) {
                for (String key : playedKeys) {
                    p.stopSound(key, SoundCategory.MASTER);
                }
            }
            playedKeys.clear();
        }
    }
}
