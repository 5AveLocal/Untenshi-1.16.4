package me.fiveave.untenshi;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.*;

import static me.fiveave.untenshi.main.errorLog;
import static me.fiveave.untenshi.main.plugin;

public class traindataudio {

    private static final Map<String, traindataudio> loadedProfiles = new HashMap<>();
    private final String soundPrefix;
    private final Map<String, List<MotorEntry>> tables = new HashMap<>();

    public traindataudio(String folderName, File trainDatFile) throws IOException {
        String lowerFolder = folderName.toLowerCase(Locale.ROOT);
        this.soundPrefix = lowerFolder.equals("default")
                ? "untenshi:train."
                : "untenshi:" + lowerFolder + ".train.";

        List<String> lines = Files.readAllLines(trainDatFile.toPath(), Charset.forName("MS932"));
        String currentSection = null;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith(";")) continue;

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
                    int pitch = Integer.parseInt(parts[1].trim());
                    int volume = Integer.parseInt(parts[2].trim());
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
                loadedProfiles.put("default", new traindataudio("default", rootDat));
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
                        loadedProfiles.put(dir.getName(), new traindataudio(dir.getName(), datFile));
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

    public static traindataudio getProfileByDisplayName(String displayName) {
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

    public MinecraftSound getSound(String section, double speedKmh, float maxRange) {
        List<MotorEntry> list = tables.get(section);
        if (list == null || list.isEmpty()) return null;

        int index = (int) Math.floor(Math.max(0, speedKmh) / 0.2);
        index = Math.min(index, list.size() - 1);

        MotorEntry entry = list.get(index);
        if (entry.soundId < 0 || entry.rawVolume <= 0) return null;

        float mcVolume = (entry.rawVolume / 128.0f) * maxRange;

        String soundKey;
        float mcPitch;
        if (entry.rawPitch < 50) {
            soundKey = soundPrefix + "motor" + entry.soundId + "_low";
            mcPitch = Math.max(0.5f, (entry.rawPitch / 100.0f) * 2.0f);
        } else {
            soundKey = soundPrefix + "motor" + entry.soundId;
            mcPitch = Math.min(2.0f, entry.rawPitch / 100.0f);
        }

        return new MinecraftSound(soundKey, mcPitch, mcVolume);
    }

    public static class MotorEntry {
        public final int soundId;
        public final int rawPitch;
        public final int rawVolume;

        public MotorEntry(int soundId, int rawPitch, int rawVolume) {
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
