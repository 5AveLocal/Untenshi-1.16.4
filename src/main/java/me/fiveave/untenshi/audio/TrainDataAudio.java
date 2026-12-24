package me.fiveave.untenshi.audio;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

import static me.fiveave.untenshi.Main.errorLog;
import static me.fiveave.untenshi.Main.plugin;

public class TrainDataAudio {

    private static final Map<String, TrainDataAudio> loadedProfiles = new HashMap<>();
    private final String soundPrefix;
    private final Map<String, List<MotorEntry>> tables = new HashMap<>();

    public TrainDataAudio(String folderName, File trainDatFile) throws IOException {
        String lowerFolder = folderName.toLowerCase(Locale.ROOT);
        this.soundPrefix = lowerFolder.equals("default")
                ? "untenshi:train."
                : "untenshi:" + lowerFolder + ".train.";

        List<String> lines;
        try {
            lines = Files.readAllLines(trainDatFile.toPath(), StandardCharsets.UTF_8);
        } catch (MalformedInputException e) {
            lines = Files.readAllLines(trainDatFile.toPath(), Charset.forName("MS932"));
        }

        String currentSection = null;

        for (String rawLine : lines) {
            int commentIdx = rawLine.indexOf(';');
            String line = (commentIdx >= 0 ? rawLine.substring(0, commentIdx) : rawLine).trim();
            if (line.isEmpty()) continue;

            if (line.startsWith("#")) {
                currentSection = line.toUpperCase(Locale.ROOT);
                if (currentSection.startsWith("#MOTOR_")) {
                    tables.put(currentSection, new ArrayList<>());
                }
                continue;
            }

            if (currentSection != null && tables.containsKey(currentSection)) {
                String[] parts = line.split(",");
                if (parts.length >= 3) {
                    int id = Integer.parseInt(parts[0].trim());
                    double pitch = Double.parseDouble(parts[1].trim());
                    double volume = Double.parseDouble(parts[2].trim());
                    tables.get(currentSection).add(new MotorEntry(id, pitch, volume));
                }
            }
        }
    }

    public static void loadAllProfiles() {
        loadedProfiles.clear();
        File soundDatDir = new File(plugin.getDataFolder(), "sounddat");
        if (!soundDatDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            soundDatDir.mkdirs();
            return;
        }

        // Optional root fallback: plugins/Untenshi/sounddat/Train.dat -> "untenshi:train.xxx"
        File rootDat = findTrainDatFile(soundDatDir);
        if (rootDat != null) {
            try {
                loadedProfiles.put("default", new TrainDataAudio("default", rootDat));
            } catch (IOException e) {
                errorLog(e);
            }
        }

        // Subfolders: plugins/Untenshi/sounddat/IMR_Train_223/Train.dat -> "untenshi:imr_train_223.train.xxx"
        File[] subDirs = soundDatDir.listFiles(File::isDirectory);
        if (subDirs != null) {
            for (File dir : subDirs) {
                File datFile = findTrainDatFile(dir);
                if (datFile != null) {
                    try {
                        loadedProfiles.put(dir.getName(), new TrainDataAudio(dir.getName(), datFile));
                    } catch (IOException e) {
                        errorLog(e);
                    }
                }
            }
        }
    }

    private static File findTrainDatFile(File dir) {
        File upper = new File(dir, "Train.dat");
        if (upper.isFile()) return upper;
        File lower = new File(dir, "train.dat");
        if (lower.isFile()) return lower;
        return null;
    }

    public static TrainDataAudio getProfileByDisplayName(String displayName) {
        String selSoundFolder = "";
        if (displayName != null) {
            for (String folderName : loadedProfiles.keySet()) {
                if (!folderName.equals("default")
                        && displayName.contains(folderName)
                        && folderName.length() > selSoundFolder.length()) {
                    selSoundFolder = folderName;
                }
            }
        }
        if (selSoundFolder.isEmpty()) {
            selSoundFolder = "default";
        }
        return loadedProfiles.get(selSoundFolder);
    }

    public String getSoundPrefix() {
        return soundPrefix;
    }

    public boolean hasActiveSounds(String section) {
        List<MotorEntry> list = tables.get(section);
        if (list == null) return false;
        for (MotorEntry entry : list) {
            if (entry.soundId >= 0 && entry.rawVolume > 0) return true;
        }
        return false;
    }

    public MinecraftSound getSound(String section, double speedKmh, float maxRange) {
        List<MotorEntry> list = tables.get(section);
        if (list == null || list.isEmpty()) return null;

        int index = (int) Math.floor(Math.max(0, speedKmh) / 0.2);
        index = Math.min(index, list.size() - 1);

        MotorEntry entry = list.get(index);
        if (entry.soundId < 0 || entry.rawVolume <= 0) return null;

        float mcVolume = (float) ((entry.rawVolume / 128.0) * maxRange);

        String soundKey;
        float mcPitch;
        if (entry.rawPitch < 50.0) {
            soundKey = soundPrefix + "motor" + entry.soundId + "_low";
            mcPitch = (float) Math.max(0.5, (entry.rawPitch / 100.0) * 2.0);
        } else {
            soundKey = soundPrefix + "motor" + entry.soundId;
            mcPitch = (float) Math.min(2.0, entry.rawPitch / 100.0);
        }

        return new MinecraftSound(soundKey, mcPitch, mcVolume);
    }

    public static class MotorEntry {
        public final int soundId;
        public final double rawPitch;
        public final double rawVolume;

        public MotorEntry(int soundId, double rawPitch, double rawVolume) {
            this.soundId = soundId;
            this.rawPitch = rawPitch;
            this.rawVolume = rawVolume;
        }
    }

    public static class MinecraftSound {
        public final String soundKey;
        public final float pitch;
        public final float volume;

        public MinecraftSound(String soundKey, float pitch, float volume) {
            this.soundKey = soundKey;
            this.pitch = pitch;
            this.volume = volume;
        }
    }
}

