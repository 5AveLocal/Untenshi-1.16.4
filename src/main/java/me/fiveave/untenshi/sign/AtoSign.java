package me.fiveave.untenshi.sign;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import java.util.Arrays;

import static java.lang.Double.parseDouble;
import static java.lang.Integer.parseInt;
import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.listener.EventListener.toB8;
import static me.fiveave.untenshi.sign.StopPositionSign.curveRailPosFix;
import static me.fiveave.untenshi.vehicle.UtsVehicle.initVehicle;

public class AtoSign extends SignAction {

    public static void atoSignStopTime(UtsVehicle lv, int val) {
        lv.setAtoAutoDep(val >= 0 && (lv.getLd() == null || lv.getLd().isAllowAtoUsage()));
        lv.setAtoStopTime(Math.abs(val * TICKS_IN_1_S));
        generalMsg(lv.getLd(), ChatColor.GOLD, getLang("ato_detectstoptime"));
    }

    public static void atoSignDefault(UtsVehicle lv, double val, double[] loc) {
        if (lv.getLd() == null || lv.getLd().isAllowAtoUsage()) {
            lv.setOverrun(false);
            // Direct or indirect pattern?
            lv.setAtoPIsDirect(val < 0);
            lv.setAtoSpeed(Math.abs(val));
            curveRailPosFix(lv, loc);
            lv.setAtoDest(new Location(lv.getSavedWorld(), loc[0], loc[1], loc[2]));
            generalMsg(lv.getLd(), ChatColor.GOLD, getLang("ato_detectpattern"));
        }
    }

    public static void atoSignDir(UtsVehicle lv, MinecartGroup mg, MinecartMember<?> mm, String dir, SignActionEvent cartEvent) {
        BlockFace bf = BlockFace.valueOf(dir.toUpperCase());
        if (mm.getDirection().getOppositeFace().equals(bf)) {
            mg.reverse();
            lv.setDriverSeat(mg.head());
            generalMsg(lv.getLd(), ChatColor.GOLD, getLang("dir_info") + " " + getLang("dir_" + mg.head().getDirection().toString().toLowerCase()));
            if (cartEvent != null) {
                cartEvent.setLevers(true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> cartEvent.setLevers(false), 4);
            }
        }
    }

    public static void getLocFromString(String s, Location signLoc, double[] loc) {
        String[] sloc = s.split(" ");
        for (int a = 0; a <= 2; a++) {
            String strloc = sloc[a];
            boolean useactualcoord = s.contains(".");
            if (strloc.startsWith("~")) {
                String rstr = strloc.replaceFirst("~", "");
                double offset = rstr.isEmpty() ? 0 : parseDouble(rstr);
                double coord;
                switch (a) {
                    case 0:
                        coord = useactualcoord ? signLoc.getX() : signLoc.getBlockX() + 0.5;
                        break;
                    case 1:
                        coord = useactualcoord ? signLoc.getY() : signLoc.getBlockY();
                        break;
                    default: // 2
                        coord = useactualcoord ? signLoc.getZ() : signLoc.getBlockZ() + 0.5;
                        break;
                }
                loc[a] = coord + offset;
            } else {
                // If have decimal point then use actual coordinates, else block coordinates
                loc[a] = parseDouble(sloc[a]) + (useactualcoord || a == 1 ? 0 : 0.5);
            }
        }
    }

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("atosign");
    }

    @Override
    public void execute(SignActionEvent cartEvent) {
        try {
            if (cartEvent.hasRailedMember() && cartEvent.isPowered()) {
                // For each passenger on cart
                MinecartGroup mg = cartEvent.getGroup();
                MinecartMember<?> mm = cartEvent.getMember();
                UtsVehicle lv = vehicle.get(mg);
                // Register train if not yet
                if (lv == null && cartEvent.getLine(2).equals("reg")) {
                    initVehicle(mg);
                    UtsVehicle lv2 = vehicle.get(mg);
                    toB8(lv2);
                } else if (lv != null && lv.getTrain() != null) {
                    switch (cartEvent.getLine(2)) {
                        case "reg":
                            // Do nothing, train is already registered
                            break;
                        case "stoptime":
                            if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON)) {
                                int val = parseInt(cartEvent.getLine(3));
                                atoSignStopTime(lv, val);
                            }
                            break;
                        case "dir":
                            // Only activate if train is stopped
                            if (lv.getSpeed() == 0 && (lv.getLd() == null || lv.getLd().isAllowAtoUsage())) {
                                atoSignDir(lv, mg, mm, cartEvent.getLine(3), cartEvent);
                            }
                            break;
                        case "stopaction":
                            if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON)) {
                                double[] loc = new double[3];
                                getLocFromString(cartEvent.getLine(3), cartEvent.getLocation(), loc);
                                lv.setStopActionPos(new Location(cartEvent.getWorld(), loc[0], loc[1], loc[2]));
                                generalMsg(lv.getLd(), ChatColor.GOLD, getLang("ato_detectstopaction"));
                            }
                            break;
                        default:
                            // Only activate if train is not overrun
                            if (!lv.isOverrun() && cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && (lv.getLd() == null || lv.getLd().isAllowAtoUsage())) {
                                double val = parseDouble(cartEvent.getLine(2));
                                double[] loc = new double[3];
                                getLocFromString(cartEvent.getLine(3), cartEvent.getLocation(), loc);
                                atoSignDefault(lv, val, loc);
                            }
                            break;
                    }
                }
            }
        } catch (Exception e) {
            errorLog(e);
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        if (noSignPerm(e)) return true;
        Player p = e.getPlayer();
        try {
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "ATO sign");
            switch (e.getLine(2)) {
                case "stoptime":
                    int stoptimeval = parseInt(e.getLine(3));
                    if (stoptimeval >= 1) {
                        opt.setDescription("set ATO station stopping time for train, train departs automatically after doors close");
                    } else if (stoptimeval <= -1) {
                        opt.setDescription("set ATO station stopping time for train, train does not depart automatically after doors close");
                    } else {
                        generalMsg(p, ChatColor.RED, getLang("argwrong"));
                        e.setCancelled(true);
                    }
                    break;
                case "dir":
                    opt.setDescription("set direction for train");
                    boolean match = Arrays.asList("north", "south", "east", "west", "north_east", "north_west", "south_east", "south_west").contains(e.getLine(3).toLowerCase());
                    if (!match) {
                        generalMsg(p, ChatColor.RED, getLang("dir_notexist"));
                        e.setCancelled(true);
                    }
                    break;
                case "reg":
                    opt.setDescription("register vehicle as Untenshi vehicle");
                    break;
                case "stopaction":
                    opt.setDescription("register stop action for train");
                    break;
                default:
                    double val = parseInt(e.getLine(2));
                    opt.setDescription(val >= 0 ? "set ATO indirect pattern for train" : "set ATO direct pattern for train");
                    if (val > MAX_SPEED) {
                        generalMsg(p, ChatColor.RED, getLang("argwrong"));
                        e.setCancelled(true);
                    }
                    getLocFromString(e.getLine(3), e.getLocation(), new double[3]);
                    break;
            }
            return opt.handle(p);
        } catch (Exception exception) {
            generalMsg(p, ChatColor.RED, getLang("signimproper"));
            e.setCancelled(true);
        }
        return true;
    }
}