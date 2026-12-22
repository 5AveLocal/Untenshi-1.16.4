package me.fiveave.untenshi;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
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

import static me.fiveave.untenshi.cmds.generalMsg;
import static me.fiveave.untenshi.events.doorControls;
import static me.fiveave.untenshi.events.toB8;
import static me.fiveave.untenshi.motion.noFreemodeOrATO;
import static me.fiveave.untenshi.signalsign.resetSignals;

public final class main extends JavaPlugin implements Listener {

    // ALL_CAPS for never changing final variables
    static final int TICKS_IN_1_S = 20;
    static final double ONE_TICK_IN_S = 0.05;
    static final int TICK_DELAY = 1;
    static final int MAX_SPEED = 360;
    static final double CART_Y_POS_DIFF = 0.0625;
    static final HashMap<MinecartGroup, utsvehicle> vehicle = new HashMap<>();
    static final HashMap<Player, utsdriver> driver = new HashMap<>();
    static final HashMap<Player, utscmduser> cmduser = new HashMap<>();
    static final String PURE_UTS_TITLE = ChatColor.YELLOW + "[========== " + ChatColor.GREEN + "Untenshi " + ChatColor.YELLOW + "==========]\n";
    static final String UTS_HEAD = "[" + ChatColor.GREEN + "Untenshi" + ChatColor.WHITE + "] ";
    static final List<String> signalnamelist = Arrays.asList("r", "yy", "y", "yg", "g", "atc");
    final static Plugin tcc = Bukkit.getPluginManager().getPlugin("TCCoasters");
    public static main plugin;
    static absyaml config;
    static absyaml langdata;
    static absyaml traindata;
    static absyaml playerdata;
    static absyaml signalorder;
    static boolean cfgStationSignStop;
    static boolean cfgAllowEbStop;
    static boolean cfgAllowReaccel;
    static double cfgSpeedDropRate;
    static absyaml invdata;
    final stoppos sign1 = new stoppos();
    final speedsign sign2 = new speedsign();
    final signalsign sign3 = new signalsign();
    final atosign sign4 = new atosign();
    final utstrain sign5 = new utstrain();
    final drivermsg sign6 = new drivermsg();
    final SignAction[] signs = new SignAction[]{sign1, sign2, sign3, sign4, sign5, sign6};

    static void cacheConfigValues() {
        cfgStationSignStop = plugin.getConfig().getBoolean("stationsignstop");
        cfgAllowEbStop = plugin.getConfig().getBoolean("allowebstop");
        cfgAllowReaccel = plugin.getConfig().getBoolean("allowreaccel");
        cfgSpeedDropRate = plugin.getConfig().getDouble("speeddroprate");
    }

    static String getLang(String path) {
        String result;
        try {
            result = langdata.dataconfig.getString(path);
        } catch (Exception e) {
            result = " (lang not set for " + path + ") ";
        }
        if (result == null || result.equals("null")) {
            result = " (lang not set for " + path + ") ";
        }
        return result;
    }

    static boolean noSignPerm(SignChangeActionEvent e) {
        if (!e.getPlayer().hasPermission("uts.sign")) {
            generalMsg(e.getPlayer(), ChatColor.RED, getLang("noperm"));
            e.setCancelled(true);
            return true;
        }
        return false;
    }

    static void pointCounter(utsdriver ld, ChatColor color, String s, int pts, String str) {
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

    static void restoreInitLd(utsdriver ld) {
        // Get train group, stop train and open doors
        if (ld.isPlaying()) {
            utsvehicle lv = ld.getLv();
            if (lv.getAtodest() == null || lv.getAtospeed() == -1) {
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
                driver.put(ld.getP(), new utsdriver(ld.getP(), ld.isFreemode(), ld.isAllowatousage()));
            } catch (Exception ignored) {
            }
            ld.setPlaying(false);
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang("activate") + " " + ChatColor.RED + getLang("activate_off"));
        }
    }

    static void retrieveInv(utsdriver ld) {
        String uuid = ld.getP().getUniqueId().toString();
        ConfigurationSection cs = invdata.dataconfig.getConfigurationSection(uuid); // Getting the correct node
        ArrayList<ItemStack> items = new ArrayList<>();
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                ItemMeta meta = (ItemMeta) invdata.dataconfig.get(uuid + "." + key + ".meta");
                Material mat = Objects.requireNonNull(Material.getMaterial(invdata.dataconfig.getString(uuid + "." + key + ".material")));
                int amount = invdata.dataconfig.getInt(uuid + "." + key + ".amount");
                ItemStack item = new ItemStack(mat, amount);
                item.setItemMeta(meta);
                items.add(item);
            }
        }
        ItemStack[] inv = items.toArray(new ItemStack[0]);
        // Clear inventory.yml for player
        invdata.dataconfig.set(uuid, null);
        invdata.save();
        // Reset inventory
        ld.getP().getInventory().setContents(inv);
        ld.getP().updateInventory();
    }

    static void waitStopOpenDoor(utsvehicle lv) {
        if (!lv.isDoordiropen() && lv.getTrain().isValid()) {
            if (lv.getSpeed() > 0) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> waitStopOpenDoor(lv), 1);
                return;
            }
            doorControls(lv, true);
        }
    }

    static void restoreInitLv(utsvehicle lv) {
        // Get train group and stop train and open doors
        try {
            if (lv.getSoundController() != null) {
                lv.getSoundController().stopAll(lv);
            }
            MinecartGroup mg = lv.getTrain();
            TrainProperties tprop = mg.getProperties();
            tprop.setSpeedLimit(0);
            mg.setForwardForce(0);
            tprop.setPlayersEnter(true);
            tprop.setPlayersExit(true);
            // Delete owners
            tprop.clearOwners();
        } catch (Exception ignored) {
        }
        // Reset signals (resettablesign)
        final Location[] locs = lv.getRsposlist();
        resetSignals(locs);
        // Reset signals (ilposoccupied)
        final Location[] locs2 = lv.getIlposoccupied();
        resetSignals(locs2);
        vehicle.put(lv.getTrain(), new utsvehicle(lv.getTrain()));
    }

    static void errorLog(Exception e) {
        Bukkit.getLogger().log(Level.SEVERE, ChatColor.stripColor(UTS_HEAD) + "An error occurred!", e);
    }

    @Override
    public void onEnable() {
        // Plugin startup logic
        for (SignAction sa : signs) {
            SignAction.register(sa);
        }
        plugin = this;
        // If langdata not init twice will cause UTF-8 characters not formatted properly
        config = new absyaml(this, "config.yml");
        Arrays.asList("en_US", "zh_TW", "JP", plugin.getConfig().getString("lang")).forEach(s -> langdata = new absyaml(this, "lang_" + s + ".yml"));
        traindata = new absyaml(this, "traindata.yml");
        playerdata = new absyaml(this, "playerdata.yml");
        signalorder = new absyaml(this, "signalorder.yml");
        invdata = new absyaml(this, "inventories.yml");
        this.saveDefaultConfig();
        cacheConfigValues();
        PluginManager pm = this.getServer().getPluginManager();
        Objects.requireNonNull(this.getCommand("uts")).setExecutor(new cmds());
        Objects.requireNonNull(this.getCommand("uts")).setTabCompleter(new cmds());
        Objects.requireNonNull(this.getCommand("utssignal")).setExecutor(new signalcmd());
        Objects.requireNonNull(this.getCommand("utssignal")).setTabCompleter(new signalcmd());
        Objects.requireNonNull(this.getCommand("utslogger")).setExecutor(new driverlog());
        Objects.requireNonNull(this.getCommand("utslogger")).setTabCompleter(new driverlog());
        Objects.requireNonNull(this.getCommand("utsdebug")).setExecutor(new debugcmd());
        Objects.requireNonNull(this.getCommand("utsdebug")).setTabCompleter(new debugcmd());
        Objects.requireNonNull(this.getCommand("utssetuputils")).setExecutor(new setuputils());
        Objects.requireNonNull(this.getCommand("utssetuputils")).setTabCompleter(new setuputils());
        try {
            pm.registerEvents(new events(), this);
            pm.registerEvents(new setuputils(), this);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        traindataudio.loadAllProfiles();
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
