package me.fiveave.untenshi.motion;

import com.bergerkiller.bukkit.tc.attachments.animation.AnimationOptions;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;

import static java.lang.Integer.parseInt;
import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.listener.EventListener.*;
import static me.fiveave.untenshi.motion.MotionController.getCartOffsetVector;
import static me.fiveave.untenshi.motion.MotionPhysics.*;
import static me.fiveave.untenshi.sign.AtoSign.*;
import static me.fiveave.untenshi.sign.SignCache.getActualRefPos;
import static me.fiveave.untenshi.sign.SignalSign.signalSignInterlock;
import static me.fiveave.untenshi.sign.SignalSign.signalSignWarn;
import static me.fiveave.untenshi.sign.SpeedSign.speedSignSet;
import static me.fiveave.untenshi.sign.SpeedSign.speedSignWarn;
import static me.fiveave.untenshi.sign.StopPositionSign.*;

public class AtoController {

    public static void atoSys(UtsVehicle lv, MinecartGroup mg) {
        double atoSpeed = lv.getAtoSpeed();
        if (lv.getAtoDest() != null && atoSpeed != -1 && lv.getAtspPing() == 0 && lv.getAtsForced() == 0 && (lv.getLd() == null || lv.getLd().isAllowAtoUsage())) {
            /*
             Get distances, test which (atoDest, singlep, speedSign, signalsign) has greater priority
             (distnow: smaller value of atodist and signaldist)
             reqatodist rate must be higher than others to prevent ATS-P or ATC run
            */
            double lowerSpeed = atoSpeed;
            double decel = lv.getDecel();
            HeadAndTailResult result = getHeadAndTailResult(mg);
            Location actualAtoRefPos = getActualRefPos(lv.getAtoDest());
            double slopeaccelnow = getSlopeAccel(result.headLoc, result.tailLoc);
            // Prevent upslope then downslope causing braking delay
            Location tailorheadsel = actualAtoRefPos.getY() < result.tailLoc.getY() && slopeaccelnow < 0 ? result.headLoc : result.tailLoc;
            double slopeaccelsel = getSlopeAccel(actualAtoRefPos, tailorheadsel);
            double slopeaccelsinglep = 0;
            double slopeaccelsi = 0;
            double slopeaccelsp = 0;
            double speed = lv.getSpeed();
            double reqatodist = getSingleReqdist(lv, speed, atoSpeed, 6, slopeaccelsel, 0)
                    + getThinkingDistance(lv, speed, atoSpeed, 6, slopeaccelsel, 0);
            double singlepdist = Double.MAX_VALUE;
            double singlepdistdiff = Double.MAX_VALUE;
            double signaldist = Double.MAX_VALUE;
            double signaldistdiff = Double.MAX_VALUE;
            double speeddist = Double.MAX_VALUE;
            double speeddistdiff = Double.MAX_VALUE;
            Location cartactualpos = getDriverSeatActualPos(lv);
            // Add vector for stop position offset
            Vector cartoffsetvector = getCartOffsetVector(lv, cartactualpos);
            double atodist = distFormula(actualAtoRefPos, result.headLoc.clone().add(cartoffsetvector));
            double atodistdiff = atodist - reqatodist;
            double reqsinglepdist;
            double reqsidist;
            double reqspdist;
            double distnow = atodist;
            int currentlimit = minSpeedLimit(lv);
            int finalmascon = 0;
            int finalbrake = 0;
            // Find either ATO, single brake pattern, signal or speed limit distance, figure out which has the greatest priority (distnow - reqdist is the smallest value)
            int singlePSp = lv.getSinglePSp();
            if (lv.getSinglePSign() != null && speed >= singlePSp) {
                Location actualSinglepRefPos = getActualRefPos(lv.getSinglePSign());
                // Prevent upslope then downslope causing braking delay
                Location tailorheadsinglep = actualSinglepRefPos.getY() < result.tailLoc.getY() && slopeaccelnow < 0 ? result.headLoc : result.tailLoc;
                slopeaccelsinglep = getSlopeAccel(actualSinglepRefPos, tailorheadsinglep);
                reqsinglepdist = getSingleReqdist(lv, speed, singlePSp, 6, slopeaccelsinglep, 0)
                        + getThinkingDistance(lv, speed, singlePSp, 6, slopeaccelsinglep, 0);
                singlepdist = distFormula(actualSinglepRefPos, result.headLoc);
                singlepdistdiff = singlepdist - reqsinglepdist;
            }
            int lastsisp = lv.getLastSiSp();
            if (lv.getLastSiSign() != null && speed >= lastsisp) {
                Location actualSiRefPos = getActualRefPos(lv.getLastSiSign());
                // Prevent upslope then downslope causing braking delay
                Location tailorheadsi = actualSiRefPos.getY() < result.tailLoc.getY() && slopeaccelnow < 0 ? result.headLoc : result.tailLoc;
                slopeaccelsi = getSlopeAccel(actualSiRefPos, tailorheadsi);
                reqsidist = getSingleReqdist(lv, speed, lastsisp, 6, slopeaccelsi, 0)
                        + getThinkingDistance(lv, speed, lastsisp, 6, slopeaccelsi, 0);
                signaldist = distFormula(actualSiRefPos, result.headLoc);
                signaldistdiff = signaldist - reqsidist;
            }
            int lastspsp = lv.getLastSpSp();
            if (lv.getLastSpSign() != null && speed >= lastspsp) {
                Location actualSpRefPos = getActualRefPos(lv.getLastSpSign());
                // Prevent upslope then downslope causing braking delay
                Location tailorheadsp = actualSpRefPos.getY() < result.tailLoc.getY() && slopeaccelnow < 0 ? result.headLoc : result.tailLoc;
                slopeaccelsp = getSlopeAccel(actualSpRefPos, tailorheadsp);
                reqspdist = getSingleReqdist(lv, speed, lastspsp, 6, slopeaccelsp, 0)
                        + getThinkingDistance(lv, speed, lastspsp, 6, slopeaccelsp, 0);
                speeddist = distFormula(actualSpRefPos, result.headLoc);
                speeddistdiff = speeddist - reqspdist;
            }
            // Get priority
            double priority = Math.min(atodistdiff, Math.min(singlepdistdiff, Math.min(speeddistdiff, signaldistdiff)));
            if (singlepdistdiff != Double.MAX_VALUE && priority == singlepdistdiff) {
                lowerSpeed = singlePSp;
                distnow = singlepdist;
                slopeaccelsel = slopeaccelsinglep;
            } else if (signaldistdiff != Double.MAX_VALUE && priority == signaldistdiff) {
                lowerSpeed = lastsisp;
                distnow = signaldist;
                slopeaccelsel = slopeaccelsi;
            } else if (speeddistdiff != Double.MAX_VALUE && priority == speeddistdiff) {
                lowerSpeed = lastspsp;
                distnow = speeddist;
                slopeaccelsel = slopeaccelsp;
            }
            // Get brake distance (reqdist)
            double[] reqdist = new double[10];
            // To prevent redundant setting of mascon to N when approaching any signal
            boolean nextredlight = lastsisp == 0 && (priority == signaldistdiff || priority == singlepdistdiff);
            // tempdist is for anti-ATS-run, stop at 1 m before 0 km/h signal
            double tempdist = nextredlight ? (distnow - 1 < 0 ? 0 : distnow - 1) : distnow;
            // Speed with slope acceleration considered
            double safeslopeaccelsel = Math.max(slopeaccelsel, 0); // Non-negative slope acceleration
            double saspeed = speed + safeslopeaccelsel; // Speed with slope acceleration
            // Actual controlling part, extra tick to prevent huge shock on stopping
            getAllReqdist(lv, speed, lowerSpeed, reqdist, slopeaccelsel, ONE_TICK_IN_S);
            // Require accel? (no need to prepare for braking for next object and ATO target destination + additional thinking distance)
            int targetBrake = 6;
            boolean notnearreqdist = tempdist > reqdist[targetBrake] + getThinkingDistance(lv, saspeed, lowerSpeed, targetBrake, slopeaccelsel, 3);
            boolean allowaccel = (lv.getMascon() > 0 || currentlimit - speed > 5 && (lowerSpeed - speed > 5 || tempdist > div3p6(speed))) && lv.getBrake() == 0 // 5 km/h under speed limit / target speed or already accelerating
                    && lv.getDoorOpen() == 0 && lv.isDoorConfirm() // Doors closed
                    && notnearreqdist; // Not near braking distance
            // Basic accel requirements met
            if (allowaccel) {
                // Allow P1 - P4 for climbing slope only, other cases use P5
                int minmascon = slopeaccelnow < 0 ? 1 : 5;
                for (int i = 5; i >= minmascon; i--) {
                    // 1 tick delay for compensation for action delay
                    double potentialspeed = getPotentialSpeed(lv, i, slopeaccelnow, currentlimit, lowerSpeed, tempdist);
                    // If will not over speed limit / target speed then select
                    if (potentialspeed <= currentlimit && (potentialspeed <= lowerSpeed || div3p6(potentialspeed) < tempdist)) {
                        finalmascon = i;
                        break;
                    }
                }
            }
            // Require braking? (with additional thinking time, if thinking distance is less than 1 m then consider as 1 m (prevent hard braking at low speeds))
            if (!lv.isAtoForceBrake() && tempdist < reqdist[targetBrake] + Math.max(1, 2 * ONE_TICK_IN_S * getThinkingDistance(lv, saspeed, lowerSpeed, targetBrake, slopeaccelsel, ONE_TICK_IN_S))) {
                lv.setAtoForceBrake(true);
            }
            // Direct pattern or forced?
            if (lv.isAtoForceBrake() || lv.isAtoPIsDirect()) {
                // If even emergency brake cannot brake in time
                finalbrake = 9;
                double minreqdist = reqdist[9];
                // For more accurate result (prevent EB misuse especially at low speeds when smaller brakes can do)
                for (int b = 8; b >= 0; b--) {
                    if (tempdist >= reqdist[b] || reqdist[b] < minreqdist) {
                        finalbrake = b;
                        minreqdist = reqdist[b];
                    }
                }
            }
            // Cancel braking? (with additional thinking time)
            if (lv.isAtoForceBrake() && tempdist > reqdist[targetBrake] + getThinkingDistance(lv, saspeed + safeslopeaccelsel, lowerSpeed, targetBrake, slopeaccelsel, 3)) {
                lv.setAtoForceBrake(false);
            }
            // 0 km/h signal waiting procedure (if no need accel)
            if (nextredlight && speed == 0 && finalmascon == 0 && finalbrake < 8) {
                finalbrake = 8;
            }
            // Potentially over speed limit / next speed limit in 1 s
            double aspeed = speed + slopeaccelnow * ONE_TICK_IN_S;
            double slopeselspeed = tempdist < div3p6(aspeed) ? lowerSpeed : currentlimit;
            if (aspeed > slopeselspeed) {
                lv.setAtoForceSlopeBrake(true);
            }
            // Slope braking (not related to ATS-P or ATC)
            if (lv.isAtoForceSlopeBrake()) {
                int thisfinalbrake = 8;
                for (int a = 7; a >= 1; a--) {
                    double ssavgdecel = avgRangeDecel(decel, aspeed, slopeselspeed, a + 1, lv.getSpeedSteps());
                    // If braking decel is greater or equal than slope accel, use the brake
                    if (ssavgdecel >= slopeaccelnow) {
                        thisfinalbrake = a;
                    }
                }
                if (finalbrake < thisfinalbrake) {
                    finalbrake = thisfinalbrake;
                }
            }
            // 2 s needed for release
            if (speed + 2 * slopeaccelnow < slopeselspeed) {
                lv.setAtoForceSlopeBrake(false);
            }
            // Final value
            lv.setMascon(finalmascon);
            lv.setBrake(finalbrake);
            // EB when overrun
            if (lv.isOverrun() && atodist > 1) {
                toEB(lv);
            }
        } else if (lv.getAtoDest() != null && atoSpeed != -1 && lv.getLd() != null && !lv.getLd().isAllowAtoUsage()) {
            lv.setAtoDest(null);
            lv.setAtoSpeed(-1);
            generalMsg(lv.getLd().getP(), ChatColor.GOLD, getLang("ato_patterncancel"));
        }
    }

    private static double getPotentialSpeed(UtsVehicle lv, int i, double slopeaccelnow, int currentlimit, double lowerSpeed, double tempdist) {
        double thisspeed = lv.getSpeed();
        double thiscurrent = getCurrentFromNotch(i);
        double potentialspeed = thisspeed + getPotentialAccelSwitch(lv, slopeaccelnow, thisspeed, thiscurrent);
        // Anti out-of-range causing GIGO
        // Use while loop as using formula is tedious
        while (thiscurrent > 0) {
            // If at any time this notch will cause speeding
            if (potentialspeed > currentlimit || potentialspeed > lowerSpeed && div3p6(potentialspeed) > tempdist) {
                return Double.MAX_VALUE;
            }
            potentialspeed += getPotentialAccelSwitch(lv, slopeaccelnow, potentialspeed, thiscurrent);
            thiscurrent -= lv.getCurrentPerTick();
        }
        return potentialspeed;
    }

    private static double getPotentialAccelSwitch(UtsVehicle lv, double slopeaccelnow, double thisspeed, double thiscurrent) {
        return (accelSwitch(lv, thisspeed, (int) (getNotchFromCurrent(thiscurrent))) + slopeaccelnow) * ONE_TICK_IN_S;
    }

    // Reset values, open doors, reset ATO
    public static void stopProcedure(UtsVehicle lv) {
        lv.setReqStopping(false);
        lv.setFixStopPos(false);
        lv.setOverrun(false);
        // Stop penalties (If have)
        UtsDriver ld = lv.getLd();
        if (noFreemodeOrATO(ld)) {
            // In station EB
            if (lv.isStaEb()) {
                pointCounter(ld, ChatColor.YELLOW, getLang("eb_stop") + " ", -5, "");
            }
            // In station accel
            if (lv.isStaAccel()) {
                pointCounter(ld, ChatColor.YELLOW, getLang("reaccel") + " ", -5, "");
            }
        }
        lv.setStaEb(false);
        lv.setStaAccel(false);
        if (lv.isStopAutoOpen()) {
            doorControls(lv, true);
        }
        // Provide output
        if (lv.getStopOutput() != null) {
            Block b = lv.getSavedWorld().getBlockAt(lv.getStopOutput());
            b.getChunk().load();
            b.setType(Material.REDSTONE_BLOCK);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                b.setType(Material.AIR);
                lv.setStopOutput(null);
            }, 4);
        }
        // ATO Stop Time Countdown
        atoDepartCountdown(lv);
        if (lv.getAtoSpeed() != -1) {
            toB8(lv);
        }
        lv.setAtoDest(null);
        lv.setAtoSpeed(-1);
    }

    // ATO Stop Time Countdown
    public static void atoDepartCountdown(UtsVehicle lv) {
        int stoptime = lv.getAtoStopTime();
        if (lv.getTrain().isValid() && stoptime != -1) {
            if (stoptime > 0 && (lv.isDoorDirOpen() || !lv.isStopAutoOpen())) {
                lv.setAtoStopTime(stoptime - 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> atoDepartCountdown(lv), 1);
            }
            // If next is red light do not close doors
            else if (lv.getLastSiSp() != 0) {
                doorControls(lv, false);
                // Reset values in order to depart
                lv.setAtoStopTime(-1);
                lv.setAtoDest(null);
                lv.setAtoSpeed(-1);
                waitDepart(lv);
            }
            // Continue waiting if red light
            else {
                Bukkit.getScheduler().runTaskLater(plugin, () -> atoDepartCountdown(lv), 20);
            }
        }
    }

    public static void waitDepart(UtsVehicle lv) {
        if (lv != null && lv.getTrain().isValid()) {
            // For ATO enabled only
            if (lv.isAtoAutoDep()) {
                // Wait doors fully closed then depart
                if (lv.getDoorOpen() == 0 && lv.isDoorConfirm() && lv.getBrake() != 9 && lv.getAtsForced() == 0) {
                    lv.setBrake(0);
                    lv.setMascon(5);
                    lv.setAtoAutoDep(false);
                } else {
                    // Wait
                    Bukkit.getScheduler().runTaskLater(plugin, () -> waitDepart(lv), TICK_DELAY);
                }
            }
        }
    }

    public static void stopActionClock(UtsVehicle lv, Chest refchest, ItemMeta mat, int timecount, int stattimecount, boolean lastdoordiropen, boolean lastdoorconfirm, boolean lastreqstopping) {
        if (lv.getTrain().isValid()) {
            boolean stopped = lv.getSpeed() == 0;
            boolean reqstopping = lv.isReqStopping();
            if (mat instanceof BookMeta) {
                BookMeta bk = (BookMeta) mat;
                int pgcount = bk.getPageCount();
                boolean doorDirOpen = lv.isDoorDirOpen();
                boolean doorConfirm = lv.isDoorConfirm();
                // Test for all pages
                for (int pgno = 1; pgno <= pgcount; pgno++) {
                    String str = bk.getPage(pgno);
                    if (!str.isEmpty()) {
                        String[] timesplit = str.split(":", 2);
                        String[] trysplitstr = timesplit[1].split(";");
                        // Counter reset if status change
                        if (lastdoordiropen != doorDirOpen || lastdoorconfirm != doorConfirm) {
                            stattimecount = 0;
                        }

                        String status = (doorDirOpen ? "open" : "clos") + (doorConfirm ? "ed" : "ing") + stattimecount;
                        // Run book (format: open/clos + ed/ing + timecount)
                        if (stopped && timesplit[0].equals(status) || timesplit[0].equals("init") && timecount == 0) {
                            for (String onesplitstr : trysplitstr) {
                                // Run action string
                                stopActionCmdRunner(lv, refchest, onesplitstr);
                            }
                        }
                    }
                }
                // Continue unless departed
                if (reqstopping || lastreqstopping || stopped) {
                    // Add to counter, run next tick
                    int finalStatTimeCount = stattimecount;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> stopActionClock(lv, refchest, mat, timecount + 1, finalStatTimeCount + 1, doorDirOpen, doorConfirm, reqstopping), 1);
                }
            }
        }
    }

    public static void stopActionCmdRunner(UtsVehicle lv, Chest refchest, String runstr) {
        String[] splitstr = runstr.split(" ", 2);
        String actionstr = splitstr[1];
        String[] actionstrsplit = actionstr.split(" ");
        Location eventLoc = refchest.getLocation();
        switch (splitstr[0]) {
            case "stoppos":
                switch (actionstrsplit[0]) {
                    case "autoopen":
                        stopPosAutoOpen(lv, actionstrsplit[1]);
                        break;
                    case "margin":
                        stopPosMargin(lv, actionstrsplit[1]);
                        break;
                    default:
                        // stoppos <x> <y> <z> (stop position) <x> <y> <z> (redstone output)
                        String sl3 = actionstrsplit[0] + " " + actionstrsplit[1] + " " + actionstrsplit[2];
                        String sl4 = "";
                        if (actionstrsplit.length == 6) {
                            sl4 = actionstrsplit[3] + " " + actionstrsplit[4] + " " + actionstrsplit[5];
                        }
                        stopPosDefault(lv, eventLoc, sl3, sl4);
                        break;
                }
                break;
            case "atosign":
                switch (actionstrsplit[0]) {
                    case "stoptime":
                        // atosign stoptime <time>
                        atoSignStopTime(lv, parseInt(actionstrsplit[1]));
                        break;
                    case "dir":
                        // atosign dir <direction>
                        atoSignDir(lv, lv.getTrain(), lv.getTrain().head(), actionstrsplit[1], null);
                        break;
                    default:
                        // atosign <target_speed> <x> <y> <z> (target location)
                        double[] loc = new double[3];
                        String sloc = actionstrsplit[1] + " " + actionstrsplit[2] + " " + actionstrsplit[3];
                        getLocFromString(sloc, eventLoc, loc);
                        atoSignDefault(lv, parseInt(actionstrsplit[0]), loc);
                        break;
                }
                break;
            case "speedSign":
                if (!actionstrsplit[0].equals("warn")) {
                    // speedSign <speed>
                    speedSignSet(lv, eventLoc, parseInt(actionstrsplit[0]));
                } else {
                    // speedSign warn <x> <y> <z> (target location)
                    String warnloc = actionstrsplit[1] + " " + actionstrsplit[2] + " " + actionstrsplit[3];
                    speedSignWarn(lv, eventLoc, warnloc);
                }
                break;
            case "signalsign":
                switch (actionstrsplit[0]) {
                    case "warn":
                        // signalsign warn <x> <y> <z> (target location)
                        String warnloc2 = actionstrsplit[1] + " " + actionstrsplit[2] + " " + actionstrsplit[3];
                        signalSignWarn(lv, eventLoc, warnloc2);
                        break;
                    case "interlock":
                        // signalsign interlock <signalOrder> <priority/del> <x> <y> <z>
                        String[] ill3 = {actionstrsplit[0], actionstrsplit[1], actionstrsplit[2]};
                        String illoc = actionstrsplit[3] + " " + actionstrsplit[4] + " " + actionstrsplit[5];
                        signalSignInterlock(lv, eventLoc, ill3, illoc);
                        break;
                }
                break;
            case "run":
                // run <cmd...>
                if (actionstrsplit[0].contains("train") && actionstrsplit[1].equals("animate")) {
                    AnimationOptions ao = getAnimationOptions(actionstrsplit);
                    lv.getTrain().playNamedAnimation(ao);
                } else {
                    String newexecutestr = getActionCmdExecuteStr(lv, actionstrsplit, actionstr);
                    runCommandAtLoc(lv.getTrain().head().getEntity().getEntity().getLocation(), newexecutestr);
                }
                break;
            case "set":
                // set <x> <y> <z> <material>
                Block b = lv.getSavedWorld().getBlockAt(parseInt(actionstrsplit[0]), parseInt(actionstrsplit[1]), parseInt(actionstrsplit[2]));
                b.getChunk().load();
                b.setType(Material.valueOf(actionstrsplit[3].toUpperCase()));
                break;
        }
    }

    public static void runCommandAtLoc(Location loc, String command) {
        World world = loc.getWorld();
        if (world != null) {
            // Spawns temporary command block minecart for 0 tick
            Entity entity = world.spawnEntity(loc, EntityType.MINECART_COMMAND);
            boolean gameRule = Boolean.TRUE.equals(world.getGameRuleValue(GameRule.SEND_COMMAND_FEEDBACK));
            world.setGameRule(GameRule.SEND_COMMAND_FEEDBACK, false);
            plugin.getServer().dispatchCommand(entity, command);
            world.setGameRule(GameRule.SEND_COMMAND_FEEDBACK, gameRule);
            entity.remove();
        }
    }

    private static AnimationOptions getAnimationOptions(String[] actionstrsplit) {
        AnimationOptions ao = new AnimationOptions();
        ao.setName(actionstrsplit[2]); // Animation name
        int alen = actionstrsplit.length;
        if (alen > 3) {
            for (int i = 3; i < alen; i++) {
                switch (actionstrsplit[i].toLowerCase()) {
                    case "--delay":
                        ao.setDelay(Double.parseDouble(actionstrsplit[i + 1]));
                        break;
                    case "--loop":
                        ao.setLooped(true);
                        break;
                    case "--noloop":
                        ao.setLooped(false);
                        break;
                    case "--reset":
                        ao.setReset(true);
                        break;
                    case "--scene":
                        ao.setScene(actionstrsplit[i + 1]);
                        break;
                    case "--speed":
                        ao.setSpeed(Double.parseDouble(actionstrsplit[i + 1]));
                        break;
                }
            }
        }
        return ao;
    }

    private static String getActionCmdExecuteStr(UtsVehicle lv, String[] actionstrsplit, String actionstr) {
        String newexecutestr;
        // If is TrainCarts command (support MinecartGroup only)
        if (actionstrsplit[0].contains("train")) {
            // Run for train, add select train parameter at end of command
            newexecutestr = actionstr + " --train " + lv.getTrain().getProperties().getTrainName();
        } else if (actionstrsplit[0].contains("utsdebug")) {
            newexecutestr = "utsdebug " + lv.getTrain().getProperties().getTrainName() + actionstr.replaceFirst("utsdebug", "");
        } else {
            newexecutestr = actionstr;
        }
        return newexecutestr;
    }
}
