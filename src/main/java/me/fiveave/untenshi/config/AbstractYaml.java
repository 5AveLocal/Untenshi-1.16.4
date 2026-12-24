package me.fiveave.untenshi.config;

import me.fiveave.untenshi.Main;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Set;

import static me.fiveave.untenshi.Main.errorLog;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;

public class AbstractYaml {
    public final FileConfiguration oldConfig;
    protected final Main plugin;
    private final String fileName;
    public FileConfiguration dataConfig;
    private File file;

    public AbstractYaml(Main plugin, String fileName) {
        this.plugin = plugin;
        this.fileName = fileName;
        file = new File(plugin.getDataFolder(), fileName);
        saveDefaultConfig();
        // Load the current config first
        dataConfig = YamlConfiguration.loadConfiguration(file);
        // Then load a copy for comparison
        oldConfig = YamlConfiguration.loadConfiguration(file);
        reloadConfig();
    }

    public void reloadConfig() {
        InputStream stream = plugin.getResource(fileName);
        if (stream != null) {
            YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(new InputStreamReader(stream));
            // Check if config requires updates
            boolean updateReq = false;
            for (String key : defaultConfig.getKeys(true)) {
                if (!dataConfig.contains(key)) {
                    updateReq = true;
                    break;
                }
            }

            if (updateReq) {
                // Backup current values
                Set<String> currentKeys = oldConfig.getKeys(true);
                // Reload default config (including all new keys)
                plugin.saveResource(fileName, true);
                dataConfig = YamlConfiguration.loadConfiguration(file);
                // Restore old values
                for (String key : currentKeys) {
                    Object oldObj = oldConfig.get(key);
                    if (oldObj != null) {
                        dataConfig.set(key, oldObj);
                    }
                }
                // Add new default values
                for (String key : defaultConfig.getKeys(true)) {
                    Object newObj = defaultConfig.get(key);
                    if (!currentKeys.contains(key) && newObj != null) {
                        dataConfig.set(key, newObj);
                    }
                }
                try {
                    dataConfig.save(file);
                    generalMsg(Bukkit.getConsoleSender(), ChatColor.YELLOW, fileName + " has been updated with new config options");
                } catch (IOException e) {
                    errorLog(e);
                }
            }
        }
    }

    public void save() {
        if (dataConfig == null || file == null) {
            return;
        }
        try {
            dataConfig.save(file);
        } catch (IOException e) {
            errorLog(e);
        }
    }

    public void saveDefaultConfig() {
        if (file == null) {
            file = new File(plugin.getDataFolder(), fileName);
        }
        if (!file.exists()) {
            plugin.saveResource(fileName, false);
        }
    }
}