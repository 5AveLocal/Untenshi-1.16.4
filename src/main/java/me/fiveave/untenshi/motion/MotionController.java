package me.fiveave.untenshi.motion;

import com.bergerkiller.bukkit.coasters.TCCoasters;
import com.bergerkiller.bukkit.coasters.tracks.TrackNode;
import com.bergerkiller.bukkit.coasters.tracks.TrackWorld;
import com.bergerkiller.bukkit.coasters.world.CoasterWorld;
import com.bergerkiller.bukkit.common.math.Quaternion;
import com.bergerkiller.bukkit.tc.attachments.config.AttachmentModel;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import me.fiveave.untenshi.Main;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.*;

import static java.lang.Integer.parseInt;
import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.audio.Sounds.trainSound;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.listener.EventListener.toB8;
import static me.fiveave.untenshi.motion.AtoController.*;
import static me.fiveave.untenshi.sign.SignCache.*;
import static me.fiveave.untenshi.sign.SignalSign.*;

public class MotionController {

    private static final DecimalFormat df3 = new DecimalFormat("#.###");

    private static final DecimalFormat df0 = new DecimalFormat("#");

    static {
        df3.setRoundingMode(RoundingMode.CEILING);
        df0.setRoundingMode(RoundingMode.HALF_EVEN);
    }

    public static void recursiveClockLv(UtsVehicle lv) {
        if (lv.getTrain() != null && !lv.getTrain().isEmpty()) {
            try {
                motionSystem(lv);
                Bukkit.getScheduler().runTaskLater(plugin, () -> recursiveClockLv(lv), TICK_DELAY);
            } catch (Exception e) {
                errorLog(e);
                restoreInitLv(lv);
            }
        } else {
            restoreInitLv(lv);
        }
    }

    public static void recursiveClockLd(UtsDriver ld) {
        if (ld.isPlaying() && ld.getP().isInsideVehicle() && MinecartGroup.get(ld.getP().getVehicle()).equals(ld.getLv().getTrain())) {
            try {
                driverSystem(ld);
                Bukkit.getScheduler().runTaskLater(plugin, () -> recursiveClockLd(ld), TICK_DELAY);
            } catch (Exception e) {
                errorLog(e);
                restoreInitLd(ld);
            }
        } else if (ld.isFrozen()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> recursiveClockLd(ld), TICK_DELAY);
        } else if (!ld.getP().isInsideVehicle() || !MinecartGroup.get(ld.getP().getVehicle()).equals(ld.getLv().getTrain())) { // Not in (same) vehicle
            restoreInitLd(ld);
        }
    }

    public static TrackNode getNearestTrackNode(World world, double x, double y, double z) {
        TCCoasters tcc = TCCoasters.getPlugin(TCCoasters.class);
        CoasterWorld cw = tcc.getCoasterWorld(world);
        TrackWorld tw = cw.getTracks();
        // Find all nodes near this coordinate
        List<TrackNode> tnlist = tw.findNodesNear(new ArrayList<>(), new Vector(x, y, z), 1);
        if (tnlist != null) {
            Vector v = new Vector(x, y, z);
            TrackNode rettn = null;
            double mindistance = Integer.MAX_VALUE;
            // Find nearest node
            for (TrackNode tn : tnlist) {
                double dist = tn.getPosition().distance(v);
                if (dist < mindistance) {
                    mindistance = dist;
                    rettn = tn;
                }
            }
            return rettn;
        }
        return null;
    }

    public static void motionSystem(UtsVehicle lv) {
        // From Config
        int oldBrake = lv.getBrake();
        int oldMascon = lv.getMascon();
        double oldSpeed = lv.getSpeed();
        double setSpeed;
        boolean stationStop = Main.cfgStationSignStop;
        // Init train
        MinecartGroup mg = lv.getTrain();
        TrainProperties tProp = mg.getProperties();
        // Electric current
        double ecOld = lv.getCurrent();
        // Set current for current mascon
        double ectarget = getCurrentFromNotch(oldMascon);
        double currentPerTick = lv.getCurrentPerTick();
        // Set real current
        if (ectarget < ecOld) {
            double ecnew = (ecOld - ectarget) > currentPerTick ? ecOld - currentPerTick : ectarget;
            lv.setCurrent(ecnew);
            if ((int) getNotchFromCurrent(ecOld) != (int) getNotchFromCurrent(ecnew)) {
                trainSound(lv, "accel_off");
            }
        } else if (ectarget > ecOld) {
            double ecnew = (ectarget - ecOld) > currentPerTick ? ecOld + currentPerTick : ectarget;
            lv.setCurrent(ecnew);
            if ((int) getNotchFromCurrent(ecOld) != (int) getNotchFromCurrent(ecnew)) {
                trainSound(lv, "accel_on");
            }
        }
        // Brake cylinder pressure
        double bcpnow = lv.getBcPressure();
        // Set pressure for current brake
        double bcptarget = getPressureFromBrake(oldBrake);
        double bcpPerTick = lv.getBcpPerTick();
        double ebBcpPerTick = lv.getEbBcpPerTick();
        // Set real pressure
        if (bcptarget < bcpnow) {
            lv.setBcPressure((bcpnow - bcptarget) > bcpPerTick ? bcpnow - bcpPerTick : bcptarget);
            trainSound(lv, "brake_release");
        } else if (bcptarget > bcpnow) {
            double selbcppertick = (lv.getBrake() == 9 ? ebBcpPerTick : bcpPerTick);
            lv.setBcPressure((bcptarget - bcpnow) > selbcppertick ? bcpnow + selbcppertick : bcptarget);
            trainSound(lv, "brake_apply");
        }
        // Slope speed adjust
        HeadAndTailResult result = getHeadAndTailResult(mg);
        double slopeaccel = getSlopeAccel(result.headLoc, result.tailLoc);
        // Accel and decel
        double accelnow = accelSwitch(lv, oldSpeed, (int) (getNotchFromCurrent(ecOld)));
        double decelnow = decelSwitch(lv, oldSpeed, slopeaccel);
        if (lv.getDoorOpen() == 0) {
            // If door is closed
            setSpeed = oldSpeed //
                    + accelnow * ONE_TICK_IN_S // Acceleration
                    - decelnow * ONE_TICK_IN_S; // Deceleration (speed drop included)
            // Prevent negative speed
            if (setSpeed < 0) {
                setSpeed = 0;
            }
            // Prevent speed over 360 km/h (TC Limit)
            if (setSpeed > 360) {
                setSpeed = 360;
            }
        } else {
            // If door is open
            setSpeed = 0;
            if (oldMascon > 0) {
                lv.setMascon(0);
            }
        }
        // Set final speed
        lv.setSpeed(setSpeed);
        if (lv.getSoundController() != null) {
            lv.getSoundController().tick(lv);
        }
        // Cancel TC motion-related sign actions
        if (!stationStop) mg.getActions().clear();
        // Shock when stopping
        String shock = setSpeed == 0 && setSpeed < oldSpeed ? " " + ChatColor.GRAY + String.format("%.2f km/h/s", decelnow) : "";
        // Combine properties and action bar
        double blockpertick = 0;
        try {
            blockpertick = Double.parseDouble(df3.format(setSpeed / 72));
        } catch (NumberFormatException ignored) {
        }
        tProp.setSpeedLimit(blockpertick);
        mg.setForwardForce(blockpertick);
        mg.setProperties(tProp);
        // Combine properties and action bar
        doorLogic(lv, tProp);
        // Get signal update when warn (if signal speed isn't same)
        catchSignalUpdate(lv);
        // Interlocking stuff
        interlocking(lv);
        // ATS-P or ATC
        safetySys(lv, mg);
        // ATO (Must be placed after actions)
        atoSys(lv, mg);
        // Stop action
        if (lv.getStopActionPos() != null) {
            Chest refchest = getChestFromLoc(lv.getStopActionPos());
            // Train stopping at station
            if (refchest != null) {
                // Test for all items in chest
                for (int itemno = 0; itemno < 27; itemno++) {
                    ItemStack item = refchest.getBlockInventory().getItem(itemno);
                    if (item != null) {
                        ItemMeta mat = item.getItemMeta();
                        if (mat != null) {
                            stopActionClock(lv, refchest, mat, 0, 0, lv.isDoorDirOpen(), lv.isDoorConfirm(), true);
                        }
                    }
                }
                lv.setStopActionPos(null);
            }
        }
        // Stop position
        stopPos(lv, shock);
    }

    public static void driverSystem(UtsDriver ld) {
        UtsVehicle lv = ld.getLv();
        // Combine properties and action bar
        String doortxt = doorText(lv);
        // Display speed
        String speedcolor = "";
        if (lv.getAtspPing() > 0 || lv.getAtsForced() == 2) {
            speedcolor += ChatColor.RED;
        } else if (lv.isAtspNear()) {
            speedcolor += ChatColor.GOLD;
        } else {
            speedcolor += ChatColor.WHITE;
        }
        String formattedSpeed = speedcolor + df0.format(lv.getSpeed());
        String displaySpeed = add3ZeroPadding(formattedSpeed);
        boolean showstoppos = false;
        int stopdistcm = 0;
        if (lv.getStopPos() != null) {
            StopPosResult spresult = getStopPosResult(lv);
            stopdistcm = spresult.stopdistcm;
            if (spresult.stopdist <= 5 && lv.getSpeed() != 0) showstoppos = true;
        }
        // Action bar
        String actionbarmsg = getCtrlText(lv) + ChatColor.WHITE + " | " + displaySpeed + ChatColor.GRAY + " km/h" // speed
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(Math.round(lv.getCurrent()))) + ChatColor.GRAY + " A" // current
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(Math.round(lv.getBcPressure()))) + ChatColor.GRAY + " kPa" // brake cylinder pressure
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(ld.getPoints())) + ChatColor.GRAY + " pts" // points
                + ChatColor.WHITE + " | " + (showstoppos ? add3ZeroPadding(ChatColor.WHITE + String.valueOf(stopdistcm)) + ChatColor.GRAY + " cm" : doortxt); // stop position or door status
        ld.getP().spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(actionbarmsg));
        // Catch point <= 0 and end game
        if (noFreemodeOrATO(ld) && ld.getPoints() <= 0) {
            ebUntilRestoreInit(ld, getLang("nopoints"));
        }
    }

    private static void interlocking(UtsVehicle lv) {
        Location[] oldposlist = lv.getIlPosList();
        if (oldposlist == null || oldposlist.length == 0) {
            return;
        }
        // Condition checking part
        // Check conditions to change signal
        int furthestoccupied = oldposlist.length - 1;
        /* Prevent front train being blocked due to train at back due to lack of iloccupied
           Ignore blocked status until first signal is found,
           no worries for direct collision as if rs exists, train will be blocked;
           if rs does not exist (by interlock del), there must be another location */
        int searchstart = 0;
        searchstart = getSearchstart(oldposlist, searchstart);
        // mg2: other trains
        for (MinecartGroup mg2 : vehicle.keySet()) {
            if (!mg2.equals(lv.getTrain())) {
                UtsVehicle lv2 = vehicle.get(mg2);
                if (lv2 != null) {
                    furthestoccupied = getRsOccupied(lv2, oldposlist, furthestoccupied);
                    furthestoccupied = getIlPosOccupied(lv2, oldposlist, furthestoccupied);
                    if (isNotPriority(lv, lv2, searchstart, oldposlist)) return;
                }
            }
        }
        // Signal setting part
        // Occupy and set signals when ok
        int furthestsignoccupied = interlockUpdateSignals(lv, furthestoccupied, oldposlist);
        // Set as occupied
        Location[] newiloccupied = new Location[furthestsignoccupied];
        // Put in ilPosOccupied
        System.arraycopy(oldposlist, 0, newiloccupied, 0, furthestsignoccupied);
        lv.setIlPosOccupied(newiloccupied);
        // Delete other's resettable sign (check all locations to prevent bug)
        Arrays.stream(newiloccupied).forEach(eachloc -> deleteOthersRs(lv, eachloc));
    }

    private static int interlockUpdateSignals(UtsVehicle lv, int furthestoccupied, Location[] oldposlist) {
        int furthestsignoccupied = 0;
        SignalOrderPtnResult result = getSignalOrderPtnResult(lv);
        int orderno = 0;
        // Set signs with new signal and speed
        // Prevent repeated updating
        Location[] rslist = lv.getRsPosList();
        if (lv.getIlPosOccupied() == null || lv.getIlPosOccupied().length < furthestoccupied + 1) {
            boolean usesinglepattern = result.usesinglepattern;
            // Not use single pattern then delete
            if (!usesinglepattern) {
                lv.setSinglePSp(MAX_SPEED);
                lv.setSinglePSign(null);
            }
            // For first sign detection
            boolean firstsign = false;
            for (int signno = furthestoccupied; signno >= 0; signno--) {
                // settable: Sign to be set
                Location oldsignloc = oldposlist[signno];
                // Not update signal if in rsPosList already
                boolean tonext = false;
                if (rslist != null) {
                    for (Location rs : rslist) {
                        if (rs.equals(oldsignloc)) {
                            tonext = true;
                            break;
                        }
                    }
                }
                if (tonext) continue;
                Sign settable = getSignFromLoc(oldsignloc);
                if (settable != null) {
                    try {
                        // Get settable sign data
                        String[] settablesplit = settable.getLine(2).split(" ");
                        String currentsi = settablesplit[1];
                        int currentsp = parseInt(settablesplit[2]);
                        // Check if new speed to be set is lower than current, if yes choose current instead
                        String sistr = result.ptnsisp[orderno] < currentsp ? currentsi : result.ptnsisi[orderno];
                        int sp = Math.max(result.ptnsisp[orderno], currentsp);
                        // Single pattern settings
                        if (usesinglepattern) {
                            if (!firstsign) {
                                firstsign = true;
                                // First run: set target
                                lv.setSinglePSp(sp);
                                lv.setSinglePSign(getRealSignLoc(settable.getLocation()));
                            } else if (lv.getSinglePSign() != null) {
                                // Other runs: set signals to match single braking pattern
                                Location actualTargetRefPos = getActualRefPos(lv.getSinglePSign());
                                Location actualSignRefPos = getActualRefPos(getRealSignLoc(settable.getLocation()));
                                double actualdist = distFormula(actualTargetRefPos, actualSignRefPos);
                                double slopeaccel = getSlopeAccel(actualTargetRefPos, actualSignRefPos);
                                int index = result.halfptnlen - 1;
                                for (int i = index; i >= orderno; i--) {
                                    int testsp = result.ptnsisp[i];
                                    double testdist = getSingleReqdist(lv, testsp, lv.getSinglePSp(), 8, slopeaccel, 0);
                                    // Try until braking distance is shorter
                                    if (testdist < actualdist || testsp < sp) {
                                        break;
                                    }
                                    index = i;
                                }
                                // Set final speed
                                sp = result.ptnsisp[index];
                                sistr = result.ptnsisi[index];
                            }
                        }
                        // Update only if changed
                        if (sp != currentsp) {
                            updateSignalsIfChanged(oldsignloc, "set " + sistr + " " + sp);
                        }
                        // Orderno must not exceed halfptnlen
                        if (orderno + 1 < result.halfptnlen) {
                            orderno++;
                        }
                        // If next signal is lower or equal to this
                        if (result.ptnsisp[orderno] <= sp) {
                            // For next orderno, must be higher than this
                            for (int i = orderno; i < result.halfptnlen; i++) {
                                if (result.ptnsisp[i] > sp || i == result.halfptnlen - 1) {
                                    orderno = i;
                                    break;
                                }
                            }
                        }
                        // Set as furthest sign occupied
                        if (furthestsignoccupied == 0) {
                            furthestsignoccupied = signno;
                        }
                    } catch (IndexOutOfBoundsException | NumberFormatException e) {
                        signImproper(settable.getLocation(), lv.getLd());
                        throw new RuntimeException(e);
                    }
                }
            }
        }
        return furthestsignoccupied;
    }

    private static boolean isNotPriority(UtsVehicle lv, UtsVehicle lv2, int searchstart, Location[] oldposlist) {
        // Check for priority
        // Fighting with other's unoccupied interlocking route
        Location[] il2poslist = lv2.getIlPosList();
        if (il2poslist != null) {
            int[] blocked = getIlBlocked(searchstart, oldposlist, il2poslist);
            int thisblocked = blocked[0];
            int otherblocked = blocked[1];
            if (thisblocked != -1) {
                // Sign closer to this train
                int firstsign = 0;
                for (int i = 0; i <= thisblocked; i++) {
                    if (isLocOfSign(oldposlist[i])) {
                        firstsign = i;
                        break;
                    }
                }
                // Sign closer to part being blocked
                int lastsign = thisblocked;
                for (int i = thisblocked; i >= 0; i--) {
                    lastsign = i;
                    // If sign is found
                    if (isLocOfSign(oldposlist[i])) {
                        break;
                    }
                }
                // firstsign == lastsign means the front sign of train is last before blocked section
                // Check priority
                // Is first priority? If yes then continue, if no then wait
                boolean further = thisblocked > otherblocked;
                boolean samesign = firstsign == lastsign;
                boolean queuetimelate = lv.getIlEnterQueueTime() > lv2.getIlEnterQueueTime();
                boolean prioritylow = lv.getIlPriority() < lv2.getIlPriority();
                boolean priorityequal = lv.getIlPriority() == lv2.getIlPriority();
                return further && samesign && (prioritylow || priorityequal && queuetimelate);

            }
        }
        return false;
    }

    private static int getIlPosOccupied(UtsVehicle lv2, Location[] oldposlist, int furthestoccupied) {
        // Check occupied interlocking path of other trains
        Location[] il2posoccupied = lv2.getIlPosOccupied();
        if (il2posoccupied != null) {
            // Create a list for O(n) lookups
            List<Location> loclist = Arrays.asList(il2posoccupied);
            for (int i = 0; i < oldposlist.length; i++) {
                if (loclist.contains(oldposlist[i]) && i < furthestoccupied) {
                    /* Note: If signal at furthestoccupied is not 0 km/h, train at back may collide with front,
                    but if this is to be prevented, train at back can never proceed (because ilPosOccupied cannot be cleared) */
                    furthestoccupied = i;
                    break;
                }
            }
        }
        return furthestoccupied;
    }

    private static int getRsOccupied(UtsVehicle lv2, Location[] oldposlist, int furthestoccupied) {
        // Check resettable sign of other trains
        Location[] rssign2locs = lv2.getRsPosList();
        if (rssign2locs != null) {
            SignalOrderPtnResult result2 = getSignalOrderPtnResult(lv2);
            // Create a map for O(n) lookups with index
            Map<Location, Integer> locmap = new HashMap<>();
            for (int j = 0; j < rssign2locs.length; j++) {
                locmap.put(rssign2locs[j], j);
            }
            for (int i = 0; i < oldposlist.length; i++) {
                Location key = oldposlist[i];
                if (locmap.containsKey(key)) {
                    int j = locmap.get(key);
                    int minno = Math.min(result2.halfptnlen - 1, Math.max(0, j - lv2.getRsOccupiedPos()));
                    if (i < furthestoccupied && result2.ptnsisp[minno] == 0) {
                        furthestoccupied = i;
                        break;
                    }
                }
            }
        }
        return furthestoccupied;
    }

    private static int getSearchstart(Location[] oldposlist, int searchstart) {
        for (int i = 0; i < oldposlist.length; i++) {
            if (isLocOfSign(oldposlist[i])) {
                searchstart = i;
                break;
            }
        }
        return searchstart;
    }

    private static int[] getIlBlocked(int searchstart, Location[] oldposlist, Location[] il2poslist) {
        // Find location for start of blocked section, -1 means none
        int[] blocked = {-1, -1};
        // Find blocked signal
        for (int i = searchstart; i < oldposlist.length && blocked[0] == -1; i++) {
            // Check for each location
            for (int j = 0; j < il2poslist.length - 1; j++) {
                // Occupied by interlocking list
                if (oldposlist[i].equals(il2poslist[j])) {
                    blocked[0] = i;
                    blocked[1] = j;
                    break;
                }
            }
        }
        return blocked;
    }

    private static String getCtrlText(UtsVehicle lv) {
        String ctrltext, braketext;
        int mascon = lv.getMascon();
        int brake = lv.getBrake();
        if (brake == 9) {
            braketext = ChatColor.DARK_RED + "EB";
        } else if (brake >= 1) {
            braketext = ChatColor.RED + "B" + brake;
        } else {
            braketext = ChatColor.WHITE + "N";
        }
        if (mascon == 0) {
            ctrltext = ChatColor.WHITE + "N";
        } else {
            ctrltext = ChatColor.GREEN + "P" + mascon;
        }
        ctrltext = !lv.isTwoHandled() ? (brake == 0 ? ctrltext : braketext) : ctrltext + ChatColor.WHITE + " | " + braketext;
        return ctrltext;
    }

    private static void stopPos(UtsVehicle lv, String shock) {
        if (lv.isReqStopping()) {
            // Get stop location
            StopPosResult spresult = getStopPosResult(lv);
            // Start Overrun (prevent escaping overrun over 144 km/h)
            if (!lv.isOverrun() && spresult.stopdist - ONE_TICK_IN_S * div3p6(lv.getSpeed()) < 0) {
                lv.setOverrun(true);
            }
            // Rewards and penalties
            // In station EB
            if (lv.getMascon() == -9 && !lv.isStaEb() && !Main.cfgAllowEbStop) {
                lv.setStaEb(true);
            }
            // In station accel
            if (!(lv.getMascon() < 1 || lv.isStaAccel() || lv.isFixStopPos() || Main.cfgAllowReaccel)) {
                lv.setStaAccel(true);
            }
            // Stop positions
            // <= 1 m by default (Within stop margin)
            if (spresult.stopdist <= lv.getStopMargin() && lv.getSpeed() == 0) {
                // 25 cm
                if (spresult.stopdist <= 0.25) {
                    showStopPos(lv, "stoppos_perfect", spresult.stopdistcm, shock, 10);
                }
                // 50 cm
                else if (spresult.stopdist <= 0.50) {
                    showStopPos(lv, "stoppos_great", spresult.stopdistcm, shock, 5);
                }
                // 1 m
                else {
                    showStopPos(lv, "stoppos_good", spresult.stopdistcm, shock, 3);
                }
                stopProcedure(lv);
            }
            // < 50 m
            else if (spresult.stopdist < 50 && lv.getSpeed() == 0 && lv.isOverrun() && !lv.isFixStopPos()) {
                lv.setFixStopPos(true);
                lv.setStaAccel(false);
                if (noFreemodeOrATO(lv.getLd())) {
                    pointCounter(lv.getLd(), ChatColor.YELLOW, getLang("stoppos_over") + " ", Math.toIntExact(-Math.round(spresult.stopdist)), shock);
                } else {
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("stoppos_over") + " " + ChatColor.RED + Math.round(spresult.stopdist) + " m" + shock);
                }
            }
            // Cho-heta-dane!
            else if (spresult.stopdist >= 50 && lv.isOverrun()) {
                if (noFreemodeOrATO(lv.getLd())) {
                    ebUntilRestoreInit(lv.getLd(), getLang("stoppos_seriousover"));
                } else {
                    lv.setReqStopping(false);
                    lv.setOverrun(false);
                    lv.setStopActionPos(null);
                }
            }
        }
    }

    public static StopPosResult getStopPosResult(UtsVehicle lv) {
        Location stoppos = lv.getStopPos();
        Location cartactualpos = getDriverSeatActualPos(lv);
        // Add vector for stop position offset
        Vector cartoffsetvector = getCartOffsetVector(lv, cartactualpos);
        double stopdist = distFormula(stoppos, cartactualpos.add(cartoffsetvector));
        int stopdistcm = (int) Math.round(stopdist * 100);
        return new StopPosResult(stopdist, stopdistcm);
    }

    public static Vector getCartOffsetVector(UtsVehicle lv, Location cartactualpos) {
        Vector cartoffsetvector = cartactualpos.toVector().subtract(lv.getDriverSeat().getEntity().getLocation().toVector());
        if (cartoffsetvector.length() != 0) {
            cartoffsetvector = cartoffsetvector.normalize().multiply(lv.getStopPosOffset());
        }
        return cartoffsetvector;
    }

    private static void ebUntilRestoreInit(UtsDriver ld, String s) {
        if (ld != null) {
            if (ld.getLv().getAtsForced() != 2) {
                generalMsg(ld.getP(), ChatColor.RED, s);
            }
            ld.getLv().setAtsForced(2);
            ld.getLv().setBrake(9);
            ld.getLv().setMascon(0);
            if (ld.getLv().getSpeed() == 0) {
                restoreInitLd(ld);
            }
        }
    }

    private static void doorLogic(UtsVehicle lv, TrainProperties tProp) {
        // Door (enter and exit train, open = 1, close = 0)
        if (lv.isDoorDirOpen() && lv.getDoorOpen() < 1) {
            double openvalue = lv.getDoorOpen() + lv.getDoorOpenSpeed() / TICKS_IN_1_S;
            lv.setDoorOpen(openvalue > 1 ? 1 : openvalue);
        } else if (!lv.isDoorDirOpen() && lv.getDoorOpen() > 0) {
            double closevalue = lv.getDoorOpen() - lv.getDoorCloseSpeed() / TICKS_IN_1_S;
            lv.setDoorOpen(closevalue < 0 ? 0 : closevalue);
        }
        if (!lv.isDoorConfirm() && (lv.getDoorOpen() == 0 || lv.getDoorOpen() == 1)) {
            lv.setDoorConfirm(true);
        }
        // Open / close at half
        if (!lv.isDoorConfirm()) {
            boolean canenter = tProp.getPlayersEnter();
            boolean canexit = tProp.getPlayersExit();
            boolean opencondition = lv.getDoorOpen() > 0.5;
            if (opencondition != canenter || opencondition != canexit) {
                tProp.setPlayersEnter(opencondition);
                tProp.setPlayersExit(opencondition);
            }
        }
    }

    private static String doorText(UtsVehicle lv) {
        // Door text
        String door = lv.isDoorDirOpen() ? ChatColor.GREEN + "<|>" : ChatColor.RED + ">|<";
        int openpercent = (int) Math.round(lv.getDoorOpen() * 100);
        return lv.getAtoStopTime() != -1 && lv.isDoorDirOpen() ? ChatColor.GOLD + "..." + lv.getAtoStopTime() / 20 : door + " " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(openpercent)) + "%";
    }

    private static void catchSignalUpdate(UtsVehicle lv) {
        Location signalloc = lv.getLastSiSign();
        if (signalloc != null && lv.getLastSiSp() != MAX_SPEED) {
            Sign warnsign = getSignFromLoc(signalloc);
            if (warnsign == null) return;
            String[] warnstr = warnsign.getLine(2).split(" ");
            String warnsi = warnstr[1];
            int warnsp = parseInt(warnstr[2]);
            // Detect difference (sign speed now != saved sign speed)
            if (warnsp != lv.getLastSiSp()) {
                int oldsignallimit = lv.getLastSiSp();
                lv.setLastSiSp(warnsp);
                String signalmsg = signalName(warnsi);
                // If red light
                if (lv.getAtsForced() == 2 && lv.getSignalLimit() == 0) {
                    // Update signal limit and resettable sign
                    lv.setSignalLimit(warnsp);
                    Location realloc = getRealRefLoc(signalloc);
                    shiftRs(lv, realloc);
                    updatePassedSignal(lv, realloc);
                }
                if (lv.getSafetySysType().equals("atc")) {
                    warnsp = Math.min(warnsp, lv.getSpeedLimit());
                }
                String speedlimittxt = warnsp >= MAX_SPEED ? getLang("speedlimit_del") : warnsp + " km/h";
                if (!lv.getSafetySysType().equals("atc") || warnsp != Math.min(oldsignallimit, lv.getSpeedLimit())) {
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_change") + " " + signalmsg + ChatColor.GRAY + " " + speedlimittxt);
                }
            }
        }
    }

    private static void safetySys(UtsVehicle lv, MinecartGroup mg) {
        double speed = lv.getSpeed();
        double minspeedlimit = minSpeedLimit(lv);
        boolean isoverspeed0 = speed > minspeedlimit;
        boolean isoverspeed3 = speed > minspeedlimit + 3 || lv.getSignalLimit() == 0;
        double lowerSpeed = minspeedlimit;
        // 0.0625 from result of getting mg.head() y-location
        HeadAndTailResult result = getHeadAndTailResult(mg);
        double slopeaccel = 0;
        double slopeaccelsinglep = 0;
        double slopeaccelsi = 0;
        double slopeaccelsp = 0;
        double singlepdist = Double.MAX_VALUE;
        double singlepdistdiff = Double.MAX_VALUE;
        double signaldist = Double.MAX_VALUE;
        double signaldistdiff = Double.MAX_VALUE;
        double speeddist = Double.MAX_VALUE;
        double speeddistdiff = Double.MAX_VALUE;
        double reqsinglepdist;
        double reqsidist;
        double reqspdist;
        double distnow = Double.MAX_VALUE;
        // TC forced stop (e.g. wait distance)
        if (lv.getAtspPing() == 0 && lv.getAtsForced() != -1 && (mg.isObstacleAhead(Math.max(mg.getProperties().getWaitDistance(), 0), true, false) || mg.isObstacleAhead(0.001, false, true))) {
            lv.setAtspPing(2);
            lv.setAtsForced(-1);
            lv.setBrake(9);
            lv.setMascon(0);
            generalMsg(lv.getLd(), ChatColor.RED, getLang("tcblocking"));
        }
        if (lv.getAtsForced() == -1 && lv.getAtspPing() > 0 && lv.getMascon() == -9) {
            lv.setSpeed(Math.max(speed - lv.getEbDecel() * ONE_TICK_IN_S * 45 / 7, 0));
        }
        // If no obstacle need braking in 2s then release
        if (lv.getAtsForced() == -1 && !mg.isObstacleAhead(mg.getProperties().getWaitDistance() + getThinkingDistance(lv, speed, lowerSpeed, 8, slopeaccel, 0) * 2, true, true)) {
            lv.setAtsForced(0);
        }
        // Find either single braking pattern, signal or speed limit distance, figure out which has the greatest priority (distnow - reqdist is the smallest value)
        boolean considersinglep = true;
        if (lv.getSinglePSign() != null && lv.getSinglePSp() != MAX_SPEED) {
            Location actualSinglepRefPos = getActualRefPos(lv.getSinglePSign());
            slopeaccelsinglep = getSlopeAccel(actualSinglepRefPos, result.tailLoc);
            reqsinglepdist = getSingleReqdist(lv, speed, lv.getSinglePSp(), 6, slopeaccelsinglep, 0);
            singlepdist = distFormula(actualSinglepRefPos, result.headLoc);
            singlepdistdiff = singlepdist - reqsinglepdist;
            // Prevent brake cannot be released due to singlePSp being lowerSpeed despite being far away
            if (singlepdistdiff > div3p6(speed) * 5) considersinglep = false;
        }
        if (lv.getLastSiSign() != null && lv.getLastSiSp() != MAX_SPEED) {
            Location actualSiRefPos = getActualRefPos(lv.getLastSiSign());
            slopeaccelsi = getSlopeAccel(actualSiRefPos, result.tailLoc);
            reqsidist = getSingleReqdist(lv, speed, lv.getLastSiSp(), 6, slopeaccelsi, 0);
            signaldist = distFormula(actualSiRefPos, result.headLoc);
            signaldistdiff = signaldist - reqsidist;
        }
        if (lv.getLastSpSign() != null && lv.getLastSpSp() != MAX_SPEED) {
            Location actualSpRefPos = getActualRefPos(lv.getLastSpSign());
            slopeaccelsp = getSlopeAccel(actualSpRefPos, result.tailLoc);
            reqspdist = getSingleReqdist(lv, speed, lv.getLastSpSp(), 6, slopeaccelsp, 0);
            speeddist = distFormula(actualSpRefPos, result.headLoc);
            speeddistdiff = speeddist - reqspdist;
        }
        // Check priority
        double priority = Math.min(singlepdistdiff, Math.min(signaldistdiff, speeddistdiff));
        if (lv.getSinglePSign() != null && lv.getSinglePSp() != MAX_SPEED && priority == singlepdistdiff && considersinglep) {
            lowerSpeed = lv.getSinglePSp();
            distnow = singlepdist;
            slopeaccel = slopeaccelsinglep;
        }
        if (lv.getLastSiSign() != null && lv.getLastSiSp() != MAX_SPEED && priority == signaldistdiff) {
            lowerSpeed = lv.getLastSiSp();
            distnow = signaldist;
            slopeaccel = slopeaccelsi;
        }
        if (lv.getLastSpSign() != null && lv.getLastSpSp() != MAX_SPEED && priority == speeddistdiff) {
            lowerSpeed = lv.getLastSpSp();
            distnow = speeddist;
            slopeaccel = slopeaccelsp;
        }
        // Get brake distance (reqdist)
        double reqdist7 = getSingleReqdist(lv, speed, lowerSpeed, 7, slopeaccel, 0);
        double reqdist8 = getSingleReqdist(lv, speed, lowerSpeed, 8, slopeaccel, 0);
        // Actual controlling part
        // Check if next is red light
        boolean nextredlight = lv.getLastSiSp() == 0 && (priority == signaldistdiff || priority == singlepdistdiff);
        // tempdist is for anti-ATS-run, stop at 1 m before 0 km/h signal
        double tempdist = nextredlight ? Math.max(distnow - 1, 0) : distnow;
        // Pattern run
        if (tempdist < reqdist7 && speed > lowerSpeed + 3 || isoverspeed3) {
            // Or SPAD (0 km/h signal) EB
            if ((tempdist < reqdist8 || lv.getSignalLimit() == 0) && lv.getAtspPing() != 2) {
                lv.setBrake(9);
                lv.setMascon(0);
                lv.setAtspPing(2);
                pointCounter(lv.getLd(), ChatColor.RED, lv.getSafetySysType().toUpperCase() + " " + getLang("p_eb") + " ", -5, "");
            } else if (lv.getAtspPing() == 0) {
                toB8(lv);
                lv.setAtspPing(1);
                pointCounter(lv.getLd(), ChatColor.RED, lv.getSafetySysType().toUpperCase() + " " + getLang("p_b8") + " ", -5, "");
            }
        } else if (speed <= lowerSpeed + 3 && !isoverspeed0 && lv.getAtsForced() != 2 && lv.getAtsForced() != -1) {
            lv.setAtspPing(0);
        }
        // Pattern near
        boolean pnear = (tempdist < reqdist8 + div3p6(speed) * 5 && lv.getSpeed() > lowerSpeed) || isoverspeed0;
        if (!lv.isAtspNear() && pnear) {
            generalMsg(lv.getLd(), ChatColor.GOLD, lv.getSafetySysType().toUpperCase() + " " + getLang("p_near"));
        }
        lv.setAtspNear(pnear);
    }

    public static void getAllReqdist(UtsVehicle lv, double upperSpeed, double lowerSpeed, double[] reqdist, double slopeaccel, @SuppressWarnings("SameParameterValue") double extra) {
        for (int a = 0; a <= 9; a++) {
            reqdist[a] = getSingleReqdist(lv, upperSpeed, lowerSpeed, a, slopeaccel, extra);
        }
    }

    public static double getSingleReqdist(UtsVehicle lv, double upperSpeed, double lowerSpeed, int a, double slopeaccel, double extra) {
        double decel = lv.getDecel();
        double ebDecel = lv.getEbDecel();
        double speedDrop = lv.getSpeedDrop();
        int[] speedsteps = lv.getSpeedSteps();
        switch (a) {
            case 9:
                double afterBrakeInitSpeed9 = getSpeedAfterBrakeInit(lv, upperSpeed, lowerSpeed, 9, slopeaccel);
                double brakeInitDistance9 = getThinkingDistance(lv, upperSpeed, lowerSpeed, 9, slopeaccel, extra);
                // rate = 7 because no multiplier for avgRangeDecel
                double afterInitDistance9 = getReqdist(afterBrakeInitSpeed9, lowerSpeed, avgRangeDecel(ebDecel, afterBrakeInitSpeed9, lowerSpeed, 7, speedsteps), slopeaccel, speedDrop);
                return brakeInitDistance9 + afterInitDistance9;
            case 0:
                // Get speed drop distance
                return getReqdist(upperSpeed, lowerSpeed, speedDrop, slopeaccel, speedDrop);
            default:
                double afterBrakeInitSpeed = getSpeedAfterBrakeInit(lv, upperSpeed, lowerSpeed, a, slopeaccel);
                double brakeInitDistance = getThinkingDistance(lv, upperSpeed, lowerSpeed, a, slopeaccel, extra);
                double afterInitDistance = getReqdist(afterBrakeInitSpeed, lowerSpeed, avgRangeDecel(decel, afterBrakeInitSpeed, lowerSpeed, a + 1, speedsteps), slopeaccel, speedDrop);
                return brakeInitDistance + afterInitDistance;
        }
    }

    public static double getReqdist(double upperSpeed, double lowerSpeed, double decel, double slopeaccel, double speedDrop) {
        // Does not consider additional decel upslope, does not consider net deceleration smaller than speedDrop
        return Math.max((Math.pow(upperSpeed, 2) - Math.pow(lowerSpeed, 2)) / (7.2 * Math.max(decel - slopeaccel, speedDrop)), 0);
    }

    public static double getSpeedAfterBrakeInit(UtsVehicle lv, double upperSpeed, double lowerSpeed, int targetBrake, double slopeaccel) {
        // Prediction tested to be
        // down, flat: too LOW, up: too HIGH
        double speed = upperSpeed;
        double bcp = lv.getBcPressure();
        double bcptarget = getPressureFromBrake(targetBrake);
        if (upperSpeed > lowerSpeed && bcp < bcptarget) {
            AfterBrakeInitResult result = getAfterBrakeInitResult(lv, upperSpeed, slopeaccel, bcp, bcptarget);
            speed -= result.avgdecel * result.realt; // result
        }
        return speed;
    }

    public static double getThinkingDistance(UtsVehicle lv, double upperSpeed, double lowerSpeed, int targetBrake, double slopeaccel, double extra) {
        // Prediction tested to be
        // down, flat: too LONG, up: too SHORT
        // Prevent unable to accel just because near next target, but no need to brake or to neutral
        if (upperSpeed > lowerSpeed) {
            double bcp = lv.getBcPressure();
            double bcptarget = getPressureFromBrake(targetBrake);
            double sumdist = 0;
            if (bcp < bcptarget) {
                AfterBrakeInitResult result = getAfterBrakeInitResult(lv, upperSpeed, slopeaccel, bcp, bcptarget);
                sumdist = div3p6(upperSpeed * result.realt - result.avgdecel * Math.pow(result.realt, 2) / 2); // get distance from basic decel distance formula, v = u*t+1/2*a*t^2, and speed to SI units
            }
            // Extra tick for action delay + slope acceleration considered, prevent negative distance
            return Math.max(0, Math.max(0, sumdist) + div3p6(upperSpeed + slopeaccel) * extra);
        } else {
            // Thinking distance not required
            return 0;
        }
    }

    public static double getCurrentFromNotch(int a) {
        return a * 480.0 / 9;
    }

    public static double getNotchFromCurrent(double current) {
        return current * 9 / 480;
    }

    public static double getPressureFromBrake(int b) {
        return b * 480.0 / 9;
    }

    public static double getBrakeFromPressure(double bcp) {
        return bcp * 9 / 480;
    }

    public static double div3p6(double d) {
        // km/h to m/s conversion
        return d / 3.6;
    }

    public static double getSlopeAccel(Location endpt, Location beginpt) {
        double height = beginpt.getY() - endpt.getY();
        double length = distFormula(endpt.getX(), beginpt.getX(), endpt.getZ(), beginpt.getZ());
        return 35.30394 * height / (Math.hypot(height, length)); // 3.6 * gravity
    }

    public static double distFormula(double x1, double x2, double z1, double z2) {
        return Math.hypot(x1 - x2, z1 - z2);
    }

    public static double distFormula(Location loc1, Location loc2) {
        return Math.hypot(Math.hypot(loc1.getX() - loc2.getX(), loc1.getY() - loc2.getY()), loc1.getZ() - loc2.getZ());
    }

    public static void showStopPos(UtsVehicle lv, String stopposeval, int stopdistcm, String shock, int pts) {
        UtsDriver ld = lv.getLd();
        // Need to fix stop pos? If no then add points
        if (!lv.isFixStopPos() && ld != null) {
            String s = " ";
            if (noFreemodeOrATO(ld)) {
                s = " " + ChatColor.GREEN + "+" + pts + " ";
                ld.setPoints(lv.getLd().getPoints() + pts);
            }
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang(stopposeval) + s + ChatColor.GRAY + stopdistcm + " cm" + shock);
        }
    }

    public static boolean noFreemodeOrATO(UtsDriver ld) {
        return ld == null || !ld.isFreemode() && ld.getLv().getAtoDest() == null;
    }

    public static double accelSwitch(UtsVehicle lv, double speed, int dcurrent) {
        double accel = lv.getAccel();
        int[] speedsteps = lv.getSpeedSteps();
        double retaccel = 0;
        if (dcurrent - 1 >= 0) {
            retaccel = accel * speedsteps[dcurrent] / speedsteps[5] * (1 - 0.5 * speed / speedsteps[5]);
            if (speed > speedsteps[dcurrent - 1]) {
                retaccel *= 1 - (speed - speedsteps[dcurrent - 1]) / (speedsteps[dcurrent] - speedsteps[dcurrent - 1]);
            }
        }
        if (retaccel < 0) {
            retaccel = 0;
        }
        return retaccel;
    }

    public static double decelSwitch(UtsVehicle lv, double speed, double slopeaccel) {
        double decel = lv.getDecel();
        double ebDecel = lv.getEbDecel();
        double speedDrop = lv.getSpeedDrop();
        double bcp = lv.getBcPressure();
        int[] speedsteps = lv.getSpeedSteps();
        double retdecel = 0;
        if (bcp == 0) {
            retdecel = speedDrop;
        } else if (bcp > 0 && bcp < 480) {
            retdecel = globalDecel(decel, speed, getBrakeFromPressure(bcp) + 1, speedsteps);
        } else if (bcp == 480) {
            if (lv.getAtsForced() != 2 && lv.getSignalLimit() != 0) {
                retdecel = globalDecel(ebDecel, speed, 7, speedsteps);
            } else {
                // SPAD EB on 0 km/h signal
                lv.setAtsForced(2);
                retdecel = ebDecel * 45 / 7;
            }
        }
        return retdecel - slopeaccel;
    }

    public static double globalDecel(double decel, double speed, double rate, int[] speedsteps) {
        // (1 / 98) = (1 / 7 / 14)
        return (speed >= speedsteps[0]) ? (decel * rate * (15 - 4 * (speed - speedsteps[0]) / (speedsteps[5] - speedsteps[0])) / 98) : (decel * rate * 15 / 98);
    }

    public static double avgRangeDecel(double decel, double upperspd, double lowerspd, double rate, int[] speedsteps) {
        double alpha = globalDecel(decel, upperspd, rate, speedsteps); // first term of geometric decel sequence, or current decel
        if (upperspd > lowerspd && upperspd > speedsteps[0]) {
            double k = decel * rate / (490 * (speedsteps[5] - speedsteps[0])) + 1; // result of da/dx / 20 + 1, or result of dividing decel of this tick to last tick
            double varlower = Math.max(lowerspd, speedsteps[0]); // lower end speed in variable range in decel graph
            double x = Math.max(0, Math.log(20 * (k - 1) * (upperspd - varlower) / alpha + 1) / Math.log(k)); // no. of ticks to lowerspeed / speedsteps[0]
            double sumdistvar = ((upperspd * x) - (alpha * (Math.pow(k, x) - 1 - x * (k - 1))) / (20 * Math.pow(k - 1, 2))) / 72; // braking distance in variable range
            double beta = globalDecel(decel, speedsteps[0], rate, speedsteps); // decel in static range
            double staticupper = Math.min(upperspd, speedsteps[0]); // upper end speed in static range in decel graph
            double sumdiststatic = Math.max(0, (Math.pow(staticupper, 2) - Math.pow(lowerspd, 2)) / (7.2 * beta)); // braking distance in static range
            // Prevent negative value
            return Math.max(0, (Math.pow(upperspd, 2) - Math.pow(lowerspd, 2)) / (7.2 * (sumdistvar + sumdiststatic)));
        } else {
            return alpha;
        }
    }

    public static int minSpeedLimit(UtsVehicle lv) {
        return Math.min(lv.getSpeedLimit(), lv.getSignalLimit());
    }

    public static AfterBrakeInitResult getAfterBrakeInitResult(UtsVehicle lv, double upperSpeed, double slopeaccel, double bcp, double bcptarget) {
        boolean iseb = getBrakeFromPressure(bcptarget) == 9;
        double decel = iseb ? lv.getEbDecel() : lv.getDecel();
        double bcpPerTick = iseb ? lv.getEbBcpPerTick() : lv.getBcpPerTick();
        double timeleft = (bcptarget - bcp) / bcpPerTick * ONE_TICK_IN_S;
        double avgrate = bcp > 0 ? (bcptarget + bcp) * 9 / 960 + 1 : ((bcptarget + bcpPerTick) * 9 / 960 + 1) * (timeleft - 0.05) / timeleft; // average rate, separate cases for bcp < 0 or not
        double estlowerspeed = Math.max(0, upperSpeed - (decel * avgrate / 7 - slopeaccel) * timeleft); // estimated lower speed, rough result only for avgRangeDecel, prevent negative
        double avgdecel = avgRangeDecel(decel, Math.max(0, upperSpeed + slopeaccel), estlowerspeed, avgrate, lv.getSpeedSteps()) - slopeaccel; // gives better estimation than globalDecel, inaccuracy is negligible?
        // Time in s instead of tick to brake init end, but to prevent over-estimation and negative deceleration values
        double realt = avgdecel > 0 ? Math.min(timeleft, upperSpeed / avgdecel) : timeleft;
        return new AfterBrakeInitResult(avgdecel, realt);
    }

    public static Location getCartActualRefPos(MinecartMember<?> mm, boolean flipdir) {
        double newx, newy, newz;
        AttachmentModel am = mm.getProperties().getModel();
        Location loc = mm.getEntity().getLocation();
        double cartLen = am.getCartLength();
        // Assuming carts with length within 1 m are minecarts
        if (cartLen <= 1) {
            return loc;
        } else {
            // 0.5 * cart length * direction flip multiplier
            double resultmul = 0.5 * cartLen * (flipdir ? -1 : 1);
            Quaternion ori = mm.getOrientation();
            // Roll is ignored as a cart is considered as a line, not a surface
            double yaw = ori.getYaw();
            double pitch = ori.getPitch();
            // -90 is west, 0 is south, 90 is east, 180 is north (degrees)
            newx = loc.getX() + resultmul * Math.cos(Math.toRadians(yaw - 90)) * Math.cos(Math.toRadians(pitch));
            newy = loc.getY() + resultmul * Math.sin(Math.toRadians(pitch));
            newz = loc.getZ() - resultmul * Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
            // Note that wrong value is returned if not all carts are in the same orientation
            return new Location(mm.getWorld(), newx, newy, newz);
        }
    }

    public static HeadAndTailResult getHeadAndTailResult(MinecartGroup mg) {
        // Might be any combination, so all scenarios have to be tested
        // Get longest length to get actual head and tail
        Location retHeadLoc = null;
        Location retTailLoc = null;
        double length = 0;
        for (boolean h : new boolean[]{false, true}) {
            for (boolean t : new boolean[]{false, true}) {
                Location testHeadLoc = getCartActualRefPos(mg.head(), h);
                Location testTailLoc = getCartActualRefPos(mg.tail(), t);
                double testlength = distFormula(testHeadLoc, testTailLoc);
                if (testlength > length) {
                    length = testlength;
                    retHeadLoc = testHeadLoc;
                    retTailLoc = testTailLoc;
                }
            }
        }
        return new HeadAndTailResult(retHeadLoc, retTailLoc);
    }

    public static Location getDriverSeatActualPos(UtsVehicle lv) {
        // Driver seat may be flipped, therefore must test
        // Get longest length to get actual head and driver seat
        HeadAndTailResult result = getHeadAndTailResult(lv.getTrain());
        // Different reference positions for front and back train directions
        Location refloc = lv.getTrain().head().equals(lv.getDriverSeat()) ? result.tailLoc : result.headLoc;
        Location retDriverseat = getCartActualRefPos(lv.getDriverSeat(), false);
        double length = distFormula(retDriverseat, refloc);
        // Test for flipped case
        Location testDriverseat = getCartActualRefPos(lv.getDriverSeat(), true);
        double testlength = distFormula(testDriverseat, refloc);
        if (testlength > length) {
            retDriverseat = testDriverseat;
        }
        return retDriverseat;
    }

    public static String add3ZeroPadding(String str) {
        int len = str.length();
        String zero = ChatColor.DARK_GRAY + "0";
        StringBuilder newstr = new StringBuilder();
        // 2 * ChatColor also counts in string length
        for (int i = 0; i < 5 - len; i++) {
            newstr.append(zero);
        }
        newstr.append(str);
        return newstr.toString();
    }

    public static class StopPosResult {
        public final double stopdist;
        public final int stopdistcm;

        public StopPosResult(double stopdist, int stopdistcm) {
            this.stopdist = stopdist;
            this.stopdistcm = stopdistcm;
        }
    }

    public static class AfterBrakeInitResult {
        public final double avgdecel;
        public final double realt;

        public AfterBrakeInitResult(double avgdecel, double realt) {
            this.avgdecel = avgdecel;
            this.realt = realt;
        }
    }

    public static class HeadAndTailResult {
        public final Location headLoc;
        public final Location tailLoc;

        public HeadAndTailResult(Location headLoc, Location tailLoc) {
            this.headLoc = headLoc;
            this.tailLoc = tailLoc;
        }
    }
}
