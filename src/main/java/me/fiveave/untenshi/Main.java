package me.fiveave.untenshi;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import me.fiveave.untenshi.audio.TrainDataAudio;
import me.fiveave.untenshi.command.DebugCommand;
import me.fiveave.untenshi.command.SetupUtilsCommand;
import me.fiveave.untenshi.command.SignalCommand;
import me.fiveave.untenshi.command.UtsCommand;
import me.fiveave.untenshi.config.AbstractYaml;
import me.fiveave.untenshi.driver.DriverLog;
import me.fiveave.untenshi.driver.UtsCommandUser;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.listener.EventListener;
import me.fiveave.untenshi.sign.*;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.logging.Level;

import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.listener.EventListener.doorControls;
import static me.fiveave.untenshi.listener.EventListener.toB8;
import static me.fiveave.untenshi.motion.MotionController.noFreemodeOrATO;
import static me.fiveave.untenshi.sign.SignalSign.resetSignals;

public final class Main extends JavaPlugin implements Listener {

    // ALL_CAPS for never changing final variables
    public static final int TICKS_IN_1_S = 20;
    public static final double ONE_TICK_IN_S = 0.05;
    public static final int TICK_DELAY = 1;
    public static final int MAX_SPEED = 360;
    public static final double CART_Y_POS_DIFF = 0.0625;
    public static final HashMap<MinecartGroup, UtsVehicle> vehicle = new HashMap<>();
    public static final HashMap<Player, UtsDriver> driver = new HashMap<>();
    public static final HashMap<Player, UtsCommandUser> cmdUser = new HashMap<>();
    public static final String PURE_UTS_TITLE = ChatColor.YELLOW + "[========== " + ChatColor.GREEN + "Untenshi " + ChatColor.YELLOW + "==========]\n";
    public static final String UTS_HEAD = "[" + ChatColor.GREEN + "Untenshi" + ChatColor.WHITE + "] ";
    public static final List<String> SIGNAL_NAME_LIST = Arrays.asList("r", "yy", "y", "yg", "g", "atc");
    public final static Plugin tcc = Bukkit.getPluginManager().getPlugin("TCCoasters");
    public static Main plugin;
    public static AbstractYaml langData;
    public static AbstractYaml trainData;
    public static AbstractYaml playerData;
    public static AbstractYaml signalOrder;
    public static boolean cfgStationSignStop;
    public static boolean cfgAllowEbStop;
    public static boolean cfgAllowReaccel;
    public static AbstractYaml invData;
    final StopPositionSign sign1 = new StopPositionSign();
    final SpeedSign sign2 = new SpeedSign();
    final SignalSign sign3 = new SignalSign();
    final AtoSign sign4 = new AtoSign();
    final UtsTrainSign sign5 = new UtsTrainSign();
    final DriverMessageSign sign6 = new DriverMessageSign();
    final SignAction[] signs = new SignAction[]{sign1, sign2, sign3, sign4, sign5, sign6};

    public static final HashMap<String, String> langCache = new HashMap<>();

    public static void clearLangCache() {
        langCache.clear();
    }

    public static void cacheConfigValues() {
        cfgStationSignStop = plugin.getConfig().getBoolean("stationsignstop");
        cfgAllowEbStop = plugin.getConfig().getBoolean("allowebstop");
        cfgAllowReaccel = plugin.getConfig().getBoolean("allowreaccel");
    }

    public static String getLang(String path) {
        // Return cached lang string if present
        String cached = langCache.get(path);
        if (cached != null) {
            return cached;
        }
        String result;
        try {
            result = langData.dataConfig.getString(path);
        } catch (Exception e) {
            result = " (lang not set for " + path + ") ";
        }
        if (result == null || result.equals("null")) {
            result = " (lang not set for " + path + ") ";
        }
        langCache.put(path, result);
        return result;
    }

    public static boolean noSignPerm(SignChangeActionEvent e) {
        if (!e.getPlayer().hasPermission("uts.sign")) {
            generalMsg(e.getPlayer(), ChatColor.RED, getLang("noperm"));
            e.setCancelled(true);
            return true;
        }
        return false;
    }

    public static void pointCounter(UtsDriver ld, ChatColor color, String s, int pts, String str) {
        if (ld != null) {
            // 0-point modifying should not exist, only exists for stop position (< 50 cm)
            if (pts == 0) pts = -1;
            ChatColor color2 = pts > 0 ? ChatColor.GREEN : ChatColor.RED;
            String ptsstr = !noFreemodeOrATO(ld) ? "" : String.valueOf(pts);
            generalMsg(ld.getP(), color, s + color2 + ptsstr + str);
            if (noFreemodeOrATO(ld)) {
                ld.setPoints(ld.getPoints() + pts);
            }
        }
    }

    public static void restoreInitLd(UtsDriver ld) {
        // Get train group, stop train and open doors
        if (ld.isPlaying()) {
            UtsVehicle lv = ld.getLv();
            if (lv.getAtoDest() == null || lv.getAtoSpeed() == -1) {
                if (lv.getTrain().isValid()) {
                    // Delete owners
                    lv.getTrain().getProperties().clearOwners();
                }
                // Stop train (Untenshi side)
                if (lv.getBrake() != 9) {
                    toB8(lv);
                }
                // Open doors (to prevent driver and passengers from being trapped)
                try {
                    waitStopOpenDoor(lv);
                } catch (Exception ignored) {
                }
            }
            // Reset inventory
            retrieveInv(ld);
            lv.setLd(null);
            try {
                driver.put(ld.getP(), new UtsDriver(ld.getP(), ld.isFreemode(), ld.isAllowAtoUsage()));
            } catch (Exception ignored) {
            }
            ld.setPlaying(false);
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang("activate") + " " + ChatColor.RED + getLang("activate_off"));
        }
    }

    public static void retrieveInv(UtsDriver ld) {
        String uuid = ld.getP().getUniqueId().toString();
        ConfigurationSection cs = invData.dataConfig.getConfigurationSection(uuid); // Getting the correct node
        ArrayList<ItemStack> items = new ArrayList<>();
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                ItemMeta meta = (ItemMeta) invData.dataConfig.get(uuid + "." + key + ".meta");
                Material mat = Objects.requireNonNull(Material.getMaterial(invData.dataConfig.getString(uuid + "." + key + ".material")));
                int amount = invData.dataConfig.getInt(uuid + "." + key + ".amount");
                ItemStack item = new ItemStack(mat, amount);
                item.setItemMeta(meta);
                items.add(item);
            }
        }
        ItemStack[] inv = items.toArray(new ItemStack[0]);
        // Clear inventory.yml for player
        invData.dataConfig.set(uuid, null);
        invData.save();
        // Reset inventory
        ld.getP().getInventory().setContents(inv);
        ld.getP().updateInventory();
    }

    public static void waitStopOpenDoor(UtsVehicle lv) {
        if (!lv.isDoorDirOpen() && lv.getTrain().isValid()) {
            if (lv.getSpeed() > 0) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> waitStopOpenDoor(lv), 1);
                return;
            }
            doorControls(lv, true);
        }
    }

    public static void restoreInitLv(UtsVehicle lv) {
        // Get train group and stop train and open doors
        try {
            if (lv.getSoundController() != null) {
                lv.getSoundController().stopAll(lv);
            }
            MinecartGroup mg = lv.getTrain();
            TrainProperties tProp = mg.getProperties();
            tProp.setSpeedLimit(0);
            mg.setForwardForce(0);
            tProp.setPlayersEnter(true);
            tProp.setPlayersExit(true);
            // Delete owners
            tProp.clearOwners();
        } catch (Exception ignored) {
        }
        // Reset signals (resettablesign)
        final Location[] locs = lv.getRsPosList();
        resetSignals(locs);
        // Reset signals (ilPosOccupied)
        final Location[] locs2 = lv.getIlPosOccupied();
        resetSignals(locs2);
        vehicle.put(lv.getTrain(), new UtsVehicle(lv.getTrain()));
    }

    public static void errorLog(Exception e) {
        Bukkit.getLogger().log(Level.SEVERE, ChatColor.stripColor(UTS_HEAD) + "An error occurred!", e);
    }

    @Override
    public void onEnable() {
        // Plugin startup logic
        for (SignAction sa : signs) {
            SignAction.register(sa);
        }
        plugin = this;
        // If langData not init twice will cause UTF-8 characters not formatted properly
        Arrays.asList("en_US", "zh_TW", "JP", plugin.getConfig().getString("lang")).forEach(s -> langData = new AbstractYaml(this, "lang_" + s + ".yml"));
        trainData = new AbstractYaml(this, "trainData.yml");
        playerData = new AbstractYaml(this, "playerData.yml");
        signalOrder = new AbstractYaml(this, "signalOrder.yml");
        invData = new AbstractYaml(this, "inventories.yml");
        this.saveDefaultConfig();
        cacheConfigValues();
        PluginManager pm = this.getServer().getPluginManager();
        Objects.requireNonNull(this.getCommand("uts")).setExecutor(new UtsCommand());
        Objects.requireNonNull(this.getCommand("uts")).setTabCompleter(new UtsCommand());
        Objects.requireNonNull(this.getCommand("utssignal")).setExecutor(new SignalCommand());
        Objects.requireNonNull(this.getCommand("utssignal")).setTabCompleter(new SignalCommand());
        Objects.requireNonNull(this.getCommand("utslogger")).setExecutor(new DriverLog());
        Objects.requireNonNull(this.getCommand("utslogger")).setTabCompleter(new DriverLog());
        Objects.requireNonNull(this.getCommand("utsdebug")).setExecutor(new DebugCommand());
        Objects.requireNonNull(this.getCommand("utsdebug")).setTabCompleter(new DebugCommand());
        Objects.requireNonNull(this.getCommand("utssetuputils")).setExecutor(new SetupUtilsCommand());
        Objects.requireNonNull(this.getCommand("utssetuputils")).setTabCompleter(new SetupUtilsCommand());
        try {
            pm.registerEvents(new EventListener(), this);
            pm.registerEvents(new SetupUtilsCommand(), this);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        TrainDataAudio.loadAllProfiles();
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        driver.keySet().forEach(p -> restoreInitLd(driver.get(p)));
        vehicle.keySet().forEach(mg -> restoreInitLv(vehicle.get(mg)));
        for (SignAction sa : signs) {
            SignAction.unregister(sa);
        }
    }
}
