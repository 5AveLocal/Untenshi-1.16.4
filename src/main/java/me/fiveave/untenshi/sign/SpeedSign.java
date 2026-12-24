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
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;

import static java.lang.Integer.parseInt;
import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.motion.MotionController.minSpeedLimit;
import static me.fiveave.untenshi.sign.AtoSign.getLocFromString;
import static me.fiveave.untenshi.sign.SignCache.*;

public class SpeedSign extends SignAction {

    public static void speedSignWarn(UtsVehicle lv, Location eventLoc, String signLocStr) {
        Location signLoc = getFullLoc(signLocStr, eventLoc);
        Sign warn = getSignFromLoc(signLoc);
        if (warn != null) {
            lv.setLastSpSign(signLoc);
            int warnSp = parseInt(warn.getLine(2));
            lv.setLastSpSp(warnSp);
            if (warnSp < MAX_SPEED) {
                // ATC signal and speed limit min value
                if (lv.getSafetySysType().equals("atc") && warnSp != minSpeedLimit(lv)) {
                    warnSp = Math.min(Math.min(lv.getLastSiSp(), lv.getLastSpSp()), lv.getSignalLimit());
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_warn") + " " + ChatColor.GOLD + "ATC" + ChatColor.GRAY + " " + warnSp + " km/h");
                } else {
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("speedlimit_warn") + " " + warnSp + " km/h");
                }
            } else if (eventLoc != null) {
                signImproper(eventLoc, lv.getLd());
            }
        } else if (eventLoc != null) {
            signImproper(eventLoc, lv.getLd());
        }
    }

    public static void speedSignSet(UtsVehicle lv, Location eventLoc, int speed) {
        if (limitSpeedIncorrect(null, speed)) {
            signImproper(eventLoc, lv.getLd());
            return;
        }
        int oldSpeedLimit = lv.getSpeedLimit();
        lv.setSpeedLimit(speed);
        // ATC signal and speed limit min value
        if (lv.getSafetySysType().equals("atc")) {
            speed = Math.min(lv.getSignalLimit(), lv.getSpeedLimit());
            if (speed != Math.min(oldSpeedLimit, lv.getSignalLimit())) {
                String temp = speed >= MAX_SPEED ? getLang("speedlimit_del") : speed + " km/h";
                generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_set") + " " + ChatColor.GOLD + "ATC" + ChatColor.GRAY + " " + temp);
            }
        } else {
            generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("speedlimit_set") + " " + (speed == MAX_SPEED ? ChatColor.GREEN + getLang("speedlimit_del") : speed + " km/h"));
        }
        if (speed != 0) {
            lv.setLastSpSign(null);
            lv.setLastSpSp(MAX_SPEED);
        }
    }

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("speedSign");
    }

    @Override
    public void execute(SignActionEvent cartEvent) {
        if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartEvent.hasRailedMember() && cartEvent.isPowered()) {
            MinecartGroup mg = cartEvent.getGroup();
            String speedSign = cartEvent.getLine(2);
            Location eventLoc = cartEvent.getLocation();
            UtsVehicle lv = vehicle.get(mg);
            // Speed limit set
            if (lv != null) {
                if (!cartEvent.getLine(2).equals("warn")) {
                    try {
                        speedSignSet(lv, eventLoc, parseInt(speedSign));
                    } catch (NumberFormatException e) {
                        signImproper(eventLoc, lv.getLd());
                    }
                }
                // Speed limit warn
                else {
                    try {
                        String signLoc = cartEvent.getLine(3);
                        speedSignWarn(lv, eventLoc, signLoc);
                    } catch (NumberFormatException | IndexOutOfBoundsException e) {
                        signImproper(eventLoc, lv.getLd());
                    }
                }
            }
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        if (noSignPerm(e)) return true;
        Player p = e.getPlayer();
        try {
            int intSpeed;
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "Speed limit sign");
            if (!e.getLine(2).equals("warn")) {
                intSpeed = parseInt(e.getLine(2));
                if (limitSpeedIncorrect(p, intSpeed)) e.setCancelled(true);
                opt.setDescription("set speed limit for train");
            } else {
                getLocFromString(e.getLine(3), e.getLocation(), new double[3]);
                opt.setDescription("set speed limit warning for train");
            }
            return opt.handle(e.getPlayer());
        } catch (Exception exception) {
            generalMsg(p, ChatColor.RED, getLang("signimproper"));
            e.setCancelled(true);
        }
        return true;
    }
}