package me.fiveave.untenshi.listener;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartGroupStore;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleBlockCollisionEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.audio.Sounds.trainSound;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.driver.UtsDriver.initDriver;
import static me.fiveave.untenshi.motion.MotionController.noFreemodeOrATO;

public class EventListener implements Listener {

    public static void toEB(UtsVehicle lv) {
        if (lv.getLd() != null && noFreemodeOrATO(lv.getLd()) && lv.getBrake() != 9 && lv.getSpeed() > 20 && lv.getAtsForced() != 2 && lv.getAtspPing() == 0) {
            // Misuse EB
            pointCounter(lv.getLd(), ChatColor.YELLOW, getLang("eb_misuse") + " ", -5, "");
        }
        lv.setMascon(0);
        lv.setBrake(9);
        lv.setAtsForced(1);
        trainSound(lv, "ebbutton");
    }

    public static void toB8(UtsVehicle lv) {
        lv.setMascon(0);
        lv.setBrake(8);
    }

    public static void hornPedalAction(UtsVehicle lv) {
        hornLoop(lv, 0);
    }

    public static void hornLoop(UtsVehicle lv, int i) {
        if (i < 3) {
            trainSound(lv, "hornpedal");
            Bukkit.getScheduler().runTaskLater(plugin, () -> hornLoop(lv, i + 1), 2);
        }
    }

    public static void switchBack(UtsVehicle lv) {
        UtsDriver ld = lv.getLd();
        if (lv.getSpeed() == 0) {
            MinecartGroup mg = lv.getTrain();
            mg.reverse();
            if (lv.getAtoDest() != null && lv.getAtoSpeed() != -1) {
                lv.setAtoDest(null);
                lv.setAtoSpeed(-1);
                generalMsg(ld.getP(), ChatColor.GOLD, getLang("ato_patterncancel"));
            }
            String dirtext = lv.getTrain().head().equals(lv.getDriverSeat()) ? getLang("dir_front") : getLang("dir_back");
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang("sb_success") + ChatColor.GRAY + " (" + dirtext + " / " + getLang("dir_" + mg.head().getDirection().toString().toLowerCase()) + ")");
            trainSound(lv, "sblever");
        } else {
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang("sb_inmotion"));
        }
    }

    public static void doorControls(UtsVehicle lv, Boolean open) {
        UtsDriver ld = lv.getLd();
        if (open) {
            if (lv.getSpeed() > 0.0) {
                generalMsg(ld, ChatColor.YELLOW, getLang("door_openinmotion"));
                return;
            }
            if (lv.isFixStopPos() || lv.isReqStopping()) {
                generalMsg(ld, ChatColor.YELLOW, getLang("stoppos_reqfix"));
                return;
            }
            lv.setDoorDirOpen(true);
            lv.setDoorConfirm(false);
        } else {
            lv.setDoorDirOpen(false);
            lv.setDoorConfirm(false);
        }
        trainSound(lv, "doorbutton");
    }

    // Simplify
    public static ItemStack getItem(Material m, ChatColor color, String name) {
        ItemStack wand = new ItemStack(m, 1);
        ItemMeta wanditm = wand.getItemMeta();
        if (wanditm != null) {
            wanditm.setDisplayName(color + name);
            wanditm.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            wand.setItemMeta(wanditm);
            // Enchantment.DURABILITY was removed in MC 1.20.5; the field that
            // replaced it (UNBREAKING) doesn't exist in 1.16.4 spigot-api which
            // this plugin compiles against. Resolve by namespaced key at runtime  E
            // works on every Bukkit version since 1.13.
            Enchantment unbreaking = Enchantment.getByKey(org.bukkit.NamespacedKey.minecraft("unbreaking"));
            if (unbreaking == null) {
                // Fallback for pre-1.20.5 servers where the key is still "durability".
                unbreaking = Enchantment.getByKey(org.bukkit.NamespacedKey.minecraft("durability"));
            }
            if (unbreaking != null) {
                wand.addUnsafeEnchantment(unbreaking, 10);
            }
        }
        return wand;
    }

    public static ItemStack upWand() {
        return getItem(Material.STONE_AXE, ChatColor.RED, getLang("item_upwand"));
    }

    public static ItemStack nWand() {
        return getItem(Material.IRON_AXE, ChatColor.YELLOW, getLang("item_nwand"));
    }

    public static ItemStack downWand() {
        return getItem(Material.DIAMOND_AXE, ChatColor.GREEN, getLang("item_downwand"));
    }

    public static ItemStack leftWand() {
        return getItem(Material.DIAMOND_SHOVEL, ChatColor.GREEN, getLang("item_leftwand"));
    }

    public static ItemStack rightWand() {
        return getItem(Material.STONE_SHOVEL, ChatColor.RED, getLang("item_rightwand"));
    }

    public static ItemStack doorButton() {
        return getItem(Material.IRON_TRAPDOOR, ChatColor.GOLD, getLang("item_doorbutton"));
    }

    public static ItemStack sbLever() {
        return getItem(Material.LEVER, ChatColor.YELLOW, getLang("item_sblever"));
    }

    public static ItemStack ebButton() {
        return getItem(Material.STONE_BUTTON, ChatColor.DARK_RED, getLang("item_ebbutton"));
    }

    public static ItemStack hornPedal() {
        return getItem(Material.HEAVY_WEIGHTED_PRESSURE_PLATE, ChatColor.YELLOW, getLang("item_hornpedal"));
    }

    private static void downWandAction(UtsVehicle lv) {
        // No ATS-P run or ATS-P Service brake run but in EB
        if ((lv.getAtspPing() == 0 || (lv.getAtspPing() == 1 && lv.getBrake() == 9)) && (lv.getDoorOpen() == 0 || lv.getDoorOpen() > 0 && lv.getBrake() > 0)) {
            if (lv.getMascon() < 5 && (lv.isTwoHandled() || lv.getBrake() == 0)) {
                lv.setMascon(lv.getMascon() + 1);
            } else if (!lv.isTwoHandled() && lv.getBrake() > 0) {
                lv.setBrake(lv.getBrake() - 1);
            }
            lv.setAtsForced(0);
            trainSound(lv, "mascon");
        }
    }

    private static void nWandAction(UtsVehicle lv) {
        if (lv.getAtspPing() == 0) {
            lv.setBrake(0);
            lv.setMascon(0);
            lv.setAtsForced(0);
            trainSound(lv, "mascon");
        }
    }

    private static void upWandAction(UtsVehicle lv) {
        if (lv.getMascon() > 0) {
            lv.setMascon(lv.getMascon() - 1);
        } else if (!lv.isTwoHandled()) {
            if (lv.getBrake() < 8) {
                lv.setBrake(lv.getBrake() + 1);
            } else {
                toEB(lv);
                trainSound(lv, "ebbutton");
            }
        }
        trainSound(lv, "mascon");
    }

    private static void leftWandAction(UtsVehicle lv) {
        // No ATS-P run or ATS-P Service brake run but in EB
        if ((lv.getAtspPing() == 0 || (lv.getAtspPing() == 1 && lv.getBrake() == 9)) && lv.getBrake() > 0) {
            lv.setBrake(lv.getBrake() - 1);
            lv.setAtsForced(0);
            trainSound(lv, "mascon");
        }
    }

    private static void rightWandAction(UtsVehicle lv) {
        if (lv.getBrake() < 8) {
            lv.setBrake(lv.getBrake() + 1);
            trainSound(lv, "mascon");
        } else if (lv.getBrake() == 8) {
            toEB(lv);
            trainSound(lv, "ebbutton");
        }
    }

    @EventHandler
    void onPlayerClicks(PlayerInteractEvent event) {
        // Init
        Player p = event.getPlayer();
        Action ac = event.getAction();
        ItemStack item = event.getItem();
        UtsDriver ld = initDriver(p);
        UtsVehicle lv = ld.getLv();
        // Main Part
        if ((ac.equals(Action.LEFT_CLICK_AIR) || ac.equals(Action.LEFT_CLICK_BLOCK) || ac.equals(Action.RIGHT_CLICK_AIR) || ac.equals(Action.RIGHT_CLICK_BLOCK)) && item != null && ld.isPlaying() && !ld.isFrozen()) {
            // Either not in ATO mode, or ATO mode with EB
            if ((lv.getAtoDest() == null || lv.getAtsForced() == 1) && lv.getAtsForced() != 2) {
                if (upWand().equals(item)) {
                    upWandAction(lv);
                    event.setCancelled(true);
                }
                if (nWand().equals(item)) {
                    nWandAction(lv);
                    event.setCancelled(true);
                }
                if (downWand().equals(item)) {
                    downWandAction(lv);
                    event.setCancelled(true);
                }
                if (leftWand().equals(item)) {
                    leftWandAction(lv);
                    event.setCancelled(true);
                }
                if (rightWand().equals(item)) {
                    rightWandAction(lv);
                    event.setCancelled(true);
                }
            }
            if (hornPedal().equals(item)) {
                hornPedalAction(lv);
                event.setCancelled(true);
            }
            if (doorButton().equals(item)) {
                event.setCancelled(true);
                boolean rev = lv.isDoorDirOpen();
                doorControls(lv, !rev);
            }
            if (sbLever().equals(item)) {
                switchBack(lv);
                event.setCancelled(true);
            }
            if (ebButton().equals(item) && lv.getAtsForced() != 2) {
                toEB(lv);
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    void collision(VehicleBlockCollisionEvent event) {
        try {
            MinecartGroup mg = MinecartGroupStore.get(event.getVehicle());
            mg.getProperties().getOwners().forEach(s -> {
                Player p = Bukkit.getPlayer(s);
                UtsDriver ld = driver.get(p);
                UtsVehicle lv = ld.getLv();
                if (lv != null && ld.isPlaying() && lv.getSpeed() != 0) {
                    double spd = lv.getSpeed();
                    toEB(lv);
                    lv.setCurrent(0);
                    lv.setBcPressure(480);
                    lv.setSpeed(0);
                    pointCounter(ld, ChatColor.YELLOW, getLang("collidebuffer") + " ", -10, " " + String.format("%.0f km/h", spd));
                }
            });
        } catch (Exception ignored) {
        }
    }

    @EventHandler
    void onDropItem(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (isItems(item)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    void onClickItem(InventoryClickEvent event) {
        Player p = (Player) event.getWhoClicked();
        UtsDriver ld = initDriver(p);
        if (ld.isPlaying()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    void onMoveItem(InventoryMoveItemEvent event) {
        ItemStack item = event.getItem();
        if (isItems(item)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    void onCreativeMoveItem(InventoryCreativeEvent event) {
        ItemStack item = event.getCursor();
        if (isItems(item)) {
            event.setCancelled(true);
        }
    }

    private boolean isItems(ItemStack item) {
        ItemStack[] is = new ItemStack[]{upWand(), nWand(), downWand(), leftWand(), rightWand(), hornPedal(), doorButton(), sbLever(), ebButton()};
        return Arrays.asList(is).contains(item);
    }

    @EventHandler
    void onRotateItemFrame(PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        Entity e = event.getRightClicked();
        UtsDriver ld = driver.get(p);
        if (ld != null && ld.isPlaying() && e.getType().equals(EntityType.ITEM_FRAME)) {
            UtsVehicle lv = ld.getLv();
            if (lv != null) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    void onDamageItemFrame(EntityDamageByEntityEvent event) {
        Entity e1 = event.getDamager();
        Entity e2 = event.getEntity();
        if (e1.getType().equals(EntityType.PLAYER)) {
            Player p = (Player) e1;
            UtsDriver ld = driver.get(p);
            if (ld != null && ld.isPlaying() && e2.getType().equals(EntityType.ITEM_FRAME)) {
                UtsVehicle lv = ld.getLv();
                if (lv != null) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler
        // Prevent player leaving affecting playing status
    void onLeave(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UtsDriver ld = initDriver(p);
        if (ld.isPlaying()) {
            restoreInitLd(ld);
        }
        driver.remove(p);
    }

    @EventHandler
        // Inventory retrieval after crash
    void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        String uuid = p.getUniqueId().toString();
        // If have inventory data on joining (due to crash occurred before)
        if (invData.dataConfig.contains(uuid)) {
            UtsDriver ld = initDriver(p);
            retrieveInv(ld);
        }
    }
}