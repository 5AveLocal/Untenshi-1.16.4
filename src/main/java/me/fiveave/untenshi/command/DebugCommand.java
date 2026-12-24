package me.fiveave.untenshi.command;

import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.checkPerm;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;

public class DebugCommand implements CommandExecutor, TabCompleter {

    private static void debugSet(CommandSender sender, String[] args, UtsVehicle lv) {
        switch (args[2].toLowerCase()) {
            case "speed":
                lv.setSpeed(Double.parseDouble(args[3]));
                break;
            case "mascon":
                lv.setMascon(Integer.parseInt(args[3]));
                break;
            case "brake":
                lv.setBrake(Integer.parseInt(args[3]));
                break;
            case "speedlimit":
                lv.setSpeedLimit(Integer.parseInt(args[3]));
                break;
            case "signallimit":
                lv.setSignalLimit(Integer.parseInt(args[3]));
                break;
            case "atoSpeed":
                lv.setAtoSpeed(Double.parseDouble(args[3]));
                break;
            case "atoDest":
                Location loc1 = new Location(lv.getSavedWorld(), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
                lv.setAtoDest(loc1);
                break;
            case "stoppos":
                Location loc5 = new Location(lv.getSavedWorld(), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
                lv.setStopPos(loc5);
                break;
            case "stopoutput":
                Location loc4 = new Location(lv.getSavedWorld(), Integer.parseInt(args[3]), Integer.parseInt(args[4]), Integer.parseInt(args[5]));
                lv.setStopOutput(loc4);
                break;
            case "lastspsp":
                lv.setLastSpSp(Integer.parseInt(args[3]));
                break;
            case "lastspsign":
                Location loc2 = new Location(lv.getSavedWorld(), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
                lv.setLastSpSign(loc2);
                break;
            case "lastsisp":
                lv.setLastSiSp(Integer.parseInt(args[3]));
                break;
            case "lastSiSign":
                Location loc3 = new Location(lv.getSavedWorld(), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
                lv.setLastSiSign(loc3);
                break;
            case "singlePSp":
                lv.setSinglePSp(Integer.parseInt(args[3]));
                break;
            case "singlePSign":
                Location loc6 = new Location(lv.getSavedWorld(), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
                lv.setSinglePSign(loc6);
                break;
            case "ilPriority":
                lv.setIlPriority(Integer.parseInt(args[3]));
                break;
            case "rsPosList":
            case "ilPosList":
            case "ilPosOccupied":
            case "ilEnterQueueTime":
            case "ld":
                generalMsg(sender, ChatColor.YELLOW, "Option is not available yet.");
                break;
            case "atsForced":
                lv.setAtsForced(Integer.parseInt(args[3]));
                break;
            case "atspPing":
                lv.setAtspPing(Integer.parseInt(args[3]));
                break;
            case "atspNear":
                lv.setAtspNear(Boolean.parseBoolean(args[3]));
                break;
            case "accel":
                lv.setAccel(Double.parseDouble(args[3]));
                break;
            case "decel":
                lv.setDecel(Double.parseDouble(args[3]));
                break;
            case "ebDecel":
                lv.setEbDecel(Double.parseDouble(args[3]));
                break;
            case "speedDrop":
                lv.setSpeedDrop(Double.parseDouble(args[3]));
                break;
            case "current":
                lv.setCurrent(Double.parseDouble(args[3]));
                break;
            case "bcpressure":
                lv.setBcPressure(Double.parseDouble(args[3]));
                break;
            case "currentPerTick":
                lv.setCurrentPerTick(Double.parseDouble(args[3]));
                break;
            case "bcpPerTick":
                lv.setBcpPerTick(Double.parseDouble(args[3]));
                break;
            case "ebBcpPerTick":
                lv.setEbBcpPerTick(Double.parseDouble(args[3]));
                break;
            case "doorOpenSpeed":
                lv.setDoorOpenSpeed(Double.parseDouble(args[3]));
                break;
            case "doorCloseSpeed":
                lv.setDoorCloseSpeed(Double.parseDouble(args[3]));
                break;
            case "reqstopping":
                lv.setReqStopping(Boolean.parseBoolean(args[3]));
                break;
            case "overrun":
                lv.setOverrun(Boolean.parseBoolean(args[3]));
                break;
            case "fixStopPos":
                lv.setFixStopPos(Boolean.parseBoolean(args[3]));
                break;
            case "dooropen":
                lv.setDoorOpen(Integer.parseInt(args[3]));
                break;
            case "doorDirOpen":
                lv.setDoorDirOpen(Boolean.parseBoolean(args[3]));
                break;
            case "doorConfirm":
                lv.setDoorConfirm(Boolean.parseBoolean(args[3]));
                break;
            case "atoPIsDirect":
                lv.setAtoPIsDirect(Boolean.parseBoolean(args[3]));
                break;
            case "atoForceBrake":
                lv.setAtoForceBrake(Boolean.parseBoolean(args[3]));
                break;
            case "atoAutoDep":
                lv.setAtoAutoDep(Boolean.parseBoolean(args[3]));
                break;
            case "stopautoopen":
                lv.setStopAutoOpen(Boolean.parseBoolean(args[3]));
                break;
            case "stopmargin":
                lv.setStopMargin(Double.parseDouble(args[3]));
                break;
            default:
                generalMsg(sender, ChatColor.RED, getLang("argwrong"));
                break;
        }
    }

    private static void debugGet(CommandSender sender, String[] args, UtsVehicle lv) {
        String retstr = "";
        switch (args[2].toLowerCase()) {
            case "speed":
                retstr = String.valueOf(lv.getSpeed());
                break;
            case "mascon":
                retstr = String.valueOf(lv.getMascon());
                break;
            case "brake":
                retstr = String.valueOf(lv.getBrake());
                break;
            case "speedlimit":
                retstr = String.valueOf(lv.getSpeedLimit());
                break;
            case "signallimit":
                retstr = String.valueOf(lv.getSignalLimit());
                break;
            case "atoSpeed":
                retstr = String.valueOf(lv.getAtoSpeed());
                break;
            case "atoDest":
                retstr = locToString(lv.getAtoDest());
                break;
            case "stoppos":
                retstr = locToString(lv.getStopPos());
                break;
            case "stopoutput":
                retstr = locToString(lv.getStopOutput());
                break;
            case "lastspsp":
                retstr = String.valueOf(lv.getLastSpSp());
                break;
            case "lastspsign":
                retstr = locToString(lv.getLastSpSign());
                break;
            case "lastsisp":
                retstr = String.valueOf(lv.getLastSiSp());
                break;
            case "lastSiSign":
                retstr = locToString(lv.getLastSiSign());
                break;
            case "singlePSp":
                retstr = String.valueOf(lv.getSinglePSp());
                break;
            case "singlePSign":
                retstr = locToString(lv.getSinglePSign());
                break;
            case "rsPosList":
                retstr = locListToString(lv.getRsPosList());
                break;
            case "ilPosList":
                retstr = locListToString(lv.getIlPosList());
                break;
            case "ilPosOccupied":
                retstr = locListToString(lv.getIlPosOccupied());
                break;
            case "ilPriority":
                retstr = String.valueOf(lv.getIlPriority());
                break;
            case "ilEnterQueueTime":
                retstr = String.valueOf(lv.getIlEnterQueueTime());
                break;
            case "atsForced":
                retstr = String.valueOf(lv.getAtsForced());
                break;
            case "atspPing":
                retstr = String.valueOf(lv.getAtspPing());
                break;
            case "atspNear":
                retstr = String.valueOf(lv.isAtspNear());
                break;
            case "ld":
                retstr = lv.getLd().getP().getName();
                break;
            case "accel":
                retstr = String.valueOf(lv.getAccel());
                break;
            case "decel":
                retstr = String.valueOf(lv.getDecel());
                break;
            case "ebDecel":
                retstr = String.valueOf(lv.getEbDecel());
                break;
            case "speedDrop":
                retstr = String.valueOf(lv.getSpeedDrop());
                break;
            case "current":
                retstr = String.valueOf(lv.getCurrent());
                break;
            case "bcpressure":
                retstr = String.valueOf(lv.getBcPressure());
                break;
            case "currentPerTick":
                retstr = String.valueOf(lv.getCurrentPerTick());
                break;
            case "bcpPerTick":
                retstr = String.valueOf(lv.getBcpPerTick());
                break;
            case "ebBcpPerTick":
                retstr = String.valueOf(lv.getEbBcpPerTick());
                break;
            case "doorOpenSpeed":
                retstr = String.valueOf(lv.getDoorOpenSpeed());
                break;
            case "doorCloseSpeed":
                retstr = String.valueOf(lv.getDoorCloseSpeed());
                break;
            case "reqstopping":
                retstr = String.valueOf(lv.isReqStopping());
                break;
            case "overrun":
                retstr = String.valueOf(lv.isOverrun());
                break;
            case "fixStopPos":
                retstr = String.valueOf(lv.isFixStopPos());
                break;
            case "dooropen":
                retstr = String.valueOf(lv.getDoorOpen());
                break;
            case "doorDirOpen":
                retstr = String.valueOf(lv.isDoorDirOpen());
                break;
            case "doorConfirm":
                retstr = String.valueOf(lv.isDoorConfirm());
                break;
            case "atoPIsDirect":
                retstr = String.valueOf(lv.isAtoPIsDirect());
                break;
            case "atoForceBrake":
                retstr = String.valueOf(lv.isAtoForceBrake());
                break;
            case "atoAutoDep":
                retstr = String.valueOf(lv.isAtoAutoDep());
                break;
            case "stopautoopen":
                retstr = String.valueOf(lv.isStopAutoOpen());
                break;
            case "stopmargin":
                retstr = String.valueOf(lv.getStopMargin());
                break;
            default:
                generalMsg(sender, ChatColor.RED, getLang("argwrong"));
                break;
        }
        generalMsg(sender, ChatColor.GRAY, args[0] + ": " + ChatColor.YELLOW + args[2].toLowerCase() + ChatColor.WHITE + " = " + ChatColor.GREEN + retstr);
    }

    public static String locToString(Location loc) {
        String retstr = "null";
        try {
            retstr = loc.getX() + " " + loc.getY() + " " + loc.getZ();
        } catch (Exception ignored) {

        }
        return retstr;
    }

    public static String locListToString(Location[] locs) {
        StringBuilder retstr = new StringBuilder();
        int i = 0;
        try {
            while (i < locs.length) {
                retstr.append(String.format("\n%s%d%s:%s %s", ChatColor.AQUA, i, ChatColor.WHITE, ChatColor.GREEN, locs[i].getX() + " " + locs[i].getY() + " " + locs[i].getZ()));
                i++;
            }
        } catch (Exception e) {
            retstr.append("null");
        }
        return retstr.toString();
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (args.length >= 3) {
                if (sender instanceof Player && checkPerm((Player) sender, "uts.debug")) {
                    return true;
                }
                UtsVehicle lv = null;
                try {
                    lv = vehicle.get(TrainProperties.get(args[0]).getHolder());
                } catch (Exception ignored) {
                }
                if (lv != null) {
                    switch (args[1].toLowerCase()) {
                        case "get":
                            debugGet(sender, args, lv);
                            break;
                        case "set":
                            if (args.length >= 4) {
                                try {
                                    debugSet(sender, args, lv);
                                } catch (Exception e) {
                                    generalMsg(sender, ChatColor.RED, getLang("argwrong"));
                                }
                            } else {
                                generalMsg(sender, ChatColor.RED, getLang("argwrong"));
                            }
                    }
                }
            } else {
                generalMsg(sender, ChatColor.RED, getLang("argwrong"));
            }
        } catch (Exception e) {
            errorLog(e);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> ta = new ArrayList<>();
        List<String> result = new ArrayList<>();
        List<String> vehicleList = new ArrayList<>();
        vehicle.keySet().forEach(mg -> {
            if (!mg.isUnloaded()) {
                vehicleList.add(mg.getProperties().getTrainName());
            }
        });
        switch (args.length) {
            case 1:
                ta.addAll(vehicleList);
                break;
            case 2:
                ta.addAll(Arrays.asList("get", "set"));
                break;
            case 3:
                ta.addAll(Arrays.asList("speed", "mascon", "brake", "speedlimit", "signallimit", "atoSpeed", "atoDest", "stoppos", "stopoutput", "lastspsp", "lastspsign", "lastsisp", "lastSiSign", "singlePSp", "singlePSign", "rsPosList", "ilPosList", "ilPosOccupied", "ilPriority", "ilEnterQueueTime", "atsForced", "atspPing", "atspNear", "ld", "accel", "decel", "ebDecel", "speedDrop", "current", "bcpressure", "currentPerTick", "bcpPerTick", "ebBcpPerTick", "doorOpenSpeed", "doorCloseSpeed", "reqstopping", "overrun", "fixStopPos", "dooropen", "doorDirOpen", "doorConfirm", "atoPIsDirect", "atoForceBrake", "atoAutoDep", "stopautoopen", "stopmargin"));
                break;
        }
        ta.forEach(a -> {
            if (a.toLowerCase().startsWith(args[args.length - 1].toLowerCase())) {
                result.add(a);
            }
        });
        return result;
    }
}