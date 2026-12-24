package me.fiveave.untenshi.sign;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Rail;

import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.sign.AtoSign.getLocFromString;

public class StopPositionSign extends SignAction {

    public static void curveRailPosFix(UtsVehicle lv, double[] loc) {
        BlockData bs = lv.getSavedWorld().getBlockAt((int) (loc[0] - 0.5), (int) loc[1], (int) (loc[2] - 0.5)).getBlockData();
        if (bs instanceof Rail) {
            switch (((Rail) bs).getShape()) {
                case NORTH_EAST:
                    loc[0] += 0.25;
                    loc[2] -= 0.25;
                    break;
                case NORTH_WEST:
                    loc[0] -= 0.25;
                    loc[2] -= 0.25;
                    break;
                case SOUTH_EAST:
                    loc[0] += 0.25;
                    loc[2] += 0.25;
                    break;
                case SOUTH_WEST:
                    loc[0] -= 0.25;
                    loc[2] += 0.25;
                    break;
            }
        }
    }

    public static void stopPosDefault(UtsVehicle lv, Location signLoc, String l3, String l4) {
        if (lv != null) {
            double[] loc = new double[3];
            getLocFromString(l3, signLoc, loc);
            curveRailPosFix(lv, loc);
            // Minecart always has y-offset
            loc[1] += CART_Y_POS_DIFF;
            lv.setStopPos(new Location(lv.getSavedWorld(), loc[0], loc[1], loc[2]));
            if (!l4.isEmpty()) {
                double[] loc2 = new double[3];
                getLocFromString(l4, signLoc, loc2);
                lv.setStopOutput(new Location(lv.getSavedWorld(), loc2[0], loc2[1], loc2[2]));
            }
            lv.setReqStopping(true);
            generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("stoppos_next"));
        }
    }

    public static void stopPosAutoOpen(UtsVehicle lv, String l4) {
        if (lv != null) {
            boolean autoOpen = Boolean.parseBoolean(l4);
            boolean oldAutoOpen = lv.isStopAutoOpen();
            if (autoOpen != oldAutoOpen) {
                lv.setStopAutoOpen(autoOpen);
                generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("stoppos_autoopen_" + autoOpen));
            }
        }
    }

    public static void stopPosMargin(UtsVehicle lv, String l4) {
        if (lv != null) {
            double margin = Double.parseDouble(l4);
            double oldMargin = lv.getStopMargin();
            if (margin != oldMargin) {
                lv.setStopMargin(margin);
                generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("stoppos_margin") + " " + ChatColor.GRAY + (int) Math.round(margin * 100) + " cm");
            }
        }
    }

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("stoppos");
    }

    @Override
    public void execute(SignActionEvent cartEvent) {
        if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartEvent.hasRailedMember() && cartEvent.isPowered()) {
            MinecartGroup mg = cartEvent.getGroup();
            String l3 = cartEvent.getLine(2);
            String l4 = cartEvent.getLine(3);
            UtsVehicle lv = vehicle.get(mg);
            switch (l3) {
                case "autoopen":
                    stopPosAutoOpen(lv, l4);
                    break;
                case "margin":
                    stopPosMargin(lv, l4);
                    break;
                default:
                    stopPosDefault(lv, cartEvent.getLocation(), l3, l4);
                    break;
            }
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        if (noSignPerm(e)) return true;
        try {
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "Stop positioner");
            switch (e.getLine(2)) {
                case "autoopen":
                    opt.setDescription("set if doors will open automatically after train stop at a stop");
                    break;
                case "margin":
                    opt.setDescription("set stop position margin for train");
                    Double.parseDouble(e.getLine(3));
                    break;
                default:
                    opt.setDescription("set stop position for train");
                    getLocFromString(e.getLine(2), e.getLocation(), new double[3]);
                    if (!e.getLine(3).isEmpty()) {
                        getLocFromString(e.getLine(3), e.getLocation(), new double[3]);
                    }
                    break;
            }
            return opt.handle(e.getPlayer());
        } catch (Exception exception) {
            generalMsg(e.getPlayer(), ChatColor.RED, getLang("signimproper"));
            e.setCancelled(true);
        }
        return true;
    }
}