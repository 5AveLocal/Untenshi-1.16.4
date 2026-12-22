package me.fiveave.untenshi;

import com.bergerkiller.bukkit.coasters.TCCoasters;
import com.bergerkiller.bukkit.coasters.tracks.TrackNode;
import com.bergerkiller.bukkit.coasters.tracks.TrackWorld;
import com.bergerkiller.bukkit.coasters.world.CoasterWorld;
import com.bergerkiller.bukkit.common.math.Quaternion;
import com.bergerkiller.bukkit.tc.attachments.config.AttachmentModel;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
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
import static me.fiveave.untenshi.ato.*;
import static me.fiveave.untenshi.cmds.generalMsg;
import static me.fiveave.untenshi.events.toB8;
import static me.fiveave.untenshi.main.*;
import static me.fiveave.untenshi.signalsign.*;
import static me.fiveave.untenshi.signcache.*;
import static me.fiveave.untenshi.sounds.trainSound;

class motion {

    private static final DecimalFormat df3 = new DecimalFormat("#.###");

    private static final DecimalFormat df0 = new DecimalFormat("#");

    static {
        df3.setRoundingMode(RoundingMode.CEILING);
        df0.setRoundingMode(RoundingMode.HALF_EVEN);
    }

    static void recursiveClockLv(utsvehicle lv) {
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

    static void recursiveClockLd(utsdriver ld) {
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

    static TrackNode getNearestTrackNode(World world, double x, double y, double z) {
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

    static void motionSystem(utsvehicle lv) {
        // From Config
        int oldbrake = lv.getBrake();
        int oldmascon = lv.getMascon();
        double oldspeed = lv.getSpeed();
        double setspeed;
        boolean stationstop = main.cfgStationSignStop;
        // Init train
        MinecartGroup mg = lv.getTrain();
        TrainProperties tprop = mg.getProperties();
        // Electric current
        double ecold = lv.getCurrent();
        // Set current for current mascon
        double ectarget = getCurrentFromNotch(oldmascon);
        double currentpertick = lv.getCurrentpertick();
        // Set real current
        if (ectarget < ecold) {
            double ecnew = (ecold - ectarget) > currentpertick ? ecold - currentpertick : ectarget;
            lv.setCurrent(ecnew);
            if ((int) getNotchFromCurrent(ecold) != (int) getNotchFromCurrent(ecnew)) {
                trainSound(lv, "accel_off");
            }
        } else if (ectarget > ecold) {
            double ecnew = (ectarget - ecold) > currentpertick ? ecold + currentpertick : ectarget;
            lv.setCurrent(ecnew);
            if ((int) getNotchFromCurrent(ecold) != (int) getNotchFromCurrent(ecnew)) {
                trainSound(lv, "accel_on");
            }
        }
        // Brake cylinder pressure
        double bcpnow = lv.getBcpressure();
        // Set pressure for current brake
        double bcptarget = getPressureFromBrake(oldbrake);
        double bcppertick = lv.getBcppertick();
        double ebbcppertick = lv.getEbbcppertick();
        // Set real pressure
        if (bcptarget < bcpnow) {
            lv.setBcpressure((bcpnow - bcptarget) > bcppertick ? bcpnow - bcppertick : bcptarget);
            trainSound(lv, "brake_release");
        } else if (bcptarget > bcpnow) {
            double selbcppertick = (lv.getBrake() == 9 ? ebbcppertick : bcppertick);
            lv.setBcpressure((bcptarget - bcpnow) > selbcppertick ? bcpnow + selbcppertick : bcptarget);
            trainSound(lv, "brake_apply");
        }
        // Slope speed adjust
        HeadAndTailResult result = getHeadAndTailResult(mg);
        double slopeaccel = getSlopeAccel(result.headLoc, result.tailLoc);
        // Accel and decel
        double accelnow = accelSwitch(lv, oldspeed, (int) (getNotchFromCurrent(ecold)));
        double decelnow = decelSwitch(lv, oldspeed, slopeaccel);
        if (lv.getDooropen() == 0) {
            // If door is closed
            setspeed = oldspeed //
                    + accelnow * ONE_TICK_IN_S // Acceleration
                    - decelnow * ONE_TICK_IN_S; // Deceleration (speed drop included)
            // Prevent negative speed
            if (setspeed < 0) {
                setspeed = 0;
            }
            // Prevent speed over 360 km/h (TC Limit)
            if (setspeed > 360) {
                setspeed = 360;
            }
        } else {
            // If door is open
            setspeed = 0;
            if (oldmascon > 0) {
                lv.setMascon(0);
            }
        }
        // Set final speed
        lv.setSpeed(setspeed);
        if (lv.getSoundController() != null) {
            lv.getSoundController().tick(lv);
        }
        // Cancel TC motion-related sign actions
        if (!stationstop) mg.getActions().clear();
        // Shock when stopping
        String shock = setspeed == 0 && setspeed < oldspeed ? " " + ChatColor.GRAY + String.format("%.2f km/h/s", decelnow) : "";
        // Combine properties and action bar
        double blockpertick = 0;
        try {
            blockpertick = Double.parseDouble(df3.format(setspeed / 72));
        } catch (NumberFormatException ignored) {
        }
        tprop.setSpeedLimit(blockpertick);
        mg.setForwardForce(blockpertick);
        mg.setProperties(tprop);
        // Combine properties and action bar
        doorLogic(lv, tprop);
        // Get signal update when warn (if signal speed isn't same)
        catchSignalUpdate(lv);
        // Interlocking stuff
        interlocking(lv);
        // ATS-P or ATC
        safetySys(lv, mg);
        // ATO (Must be placed after actions)
        atoSys(lv, mg);
        // Stop action
        if (lv.getStopactionpos() != null) {
            Chest refchest = getChestFromLoc(lv.getStopactionpos());
            // Train stopping at station
            if (refchest != null) {
                // Test for all items in chest
                for (int itemno = 0; itemno < 27; itemno++) {
                    ItemStack item = refchest.getBlockInventory().getItem(itemno);
                    if (item != null) {
                        ItemMeta mat = item.getItemMeta();
                        if (mat != null) {
                            stopActionClock(lv, refchest, mat, 0, 0, lv.isDoordiropen(), lv.isDoorconfirm(), true);
                        }
                    }
                }
                lv.setStopactionpos(null);
            }
        }
        // Stop position
        stopPos(lv, shock);
    }

    static void driverSystem(utsdriver ld) {
        utsvehicle lv = ld.getLv();
        // Combine properties and action bar
        String doortxt = doorText(lv);
        // Display speed
        String speedcolor = "";
        if (lv.getAtsping() > 0 || lv.getAtsforced() == 2) {
            speedcolor += ChatColor.RED;
        } else if (lv.isAtspnear()) {
            speedcolor += ChatColor.GOLD;
        } else {
            speedcolor += ChatColor.WHITE;
        }
        String formattedSpeed = speedcolor + df0.format(lv.getSpeed());
        String displaySpeed = add3ZeroPadding(formattedSpeed);
        boolean showstoppos = false;
        int stopdistcm = 0;
        if (lv.getStoppos() != null) {
            StopPosResult spresult = getStopPosResult(lv);
            stopdistcm = spresult.stopdistcm;
            if (spresult.stopdist <= 5 && lv.getSpeed() != 0) showstoppos = true;
        }
        // Action bar
        String actionbarmsg = getCtrlText(lv) + ChatColor.WHITE + " | " + displaySpeed + ChatColor.GRAY + " km/h" // speed
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(Math.round(lv.getCurrent()))) + ChatColor.GRAY + " A" // current
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(Math.round(lv.getBcpressure()))) + ChatColor.GRAY + " kPa" // brake cylinder pressure
                + ChatColor.WHITE + " | " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(ld.getPoints())) + ChatColor.GRAY + " pts" // points
                + ChatColor.WHITE + " | " + (showstoppos ? add3ZeroPadding(ChatColor.WHITE + String.valueOf(stopdistcm)) + ChatColor.GRAY + " cm" : doortxt); // stop position or door status
        ld.getP().spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(actionbarmsg));
        // Catch point <= 0 and end game
        if (noFreemodeOrATO(ld) && ld.getPoints() <= 0) {
            ebUntilRestoreInit(ld, getLang("nopoints"));
        }
    }

    private static void interlocking(utsvehicle lv) {
        Location[] oldposlist = lv.getIlposlist();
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
                utsvehicle lv2 = vehicle.get(mg2);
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
        // Put in ilposoccupied
        System.arraycopy(oldposlist, 0, newiloccupied, 0, furthestsignoccupied);
        lv.setIlposoccupied(newiloccupied);
        // Delete other's resettable sign (check all locations to prevent bug)
        Arrays.stream(newiloccupied).forEach(eachloc -> deleteOthersRs(lv, eachloc));
    }

    private static int interlockUpdateSignals(utsvehicle lv, int furthestoccupied, Location[] oldposlist) {
        int furthestsignoccupied = 0;
        SignalOrderPtnResult result = getSignalOrderPtnResult(lv);
        int orderno = 0;
        // Set signs with new signal and speed
        // Prevent repeated updating
        Location[] rslist = lv.getRsposlist();
        if (lv.getIlposoccupied() == null || lv.getIlposoccupied().length < furthestoccupied + 1) {
            boolean usesinglepattern = result.usesinglepattern;
            // Not use single pattern then delete
            if (!usesinglepattern) {
                lv.setSinglepsp(MAX_SPEED);
                lv.setSinglepsign(null);
            }
            // For first sign detection
            boolean firstsign = false;
            for (int signno = furthestoccupied; signno >= 0; signno--) {
                // settable: Sign to be set
                Location oldsignloc = oldposlist[signno];
                // Not update signal if in rsposlist already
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
                                lv.setSinglepsp(sp);
                                lv.setSinglepsign(getRealSignLoc(settable.getLocation()));
                            } else if (lv.getSinglepsign() != null) {
                                // Other runs: set signals to match single braking pattern
                                Location actualTargetRefPos = getActualRefPos(lv.getSinglepsign());
                                Location actualSignRefPos = getActualRefPos(getRealSignLoc(settable.getLocation()));
                                double actualdist = distFormula(actualTargetRefPos, actualSignRefPos);
                                double slopeaccel = getSlopeAccel(actualTargetRefPos, actualSignRefPos);
                                int index = result.halfptnlen - 1;
                                for (int i = index; i >= orderno; i--) {
                                    int testsp = result.ptnsisp[i];
                                    double testdist = getSingleReqdist(lv, testsp, lv.getSinglepsp(), 8, slopeaccel, 0);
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

    private static boolean isNotPriority(utsvehicle lv, utsvehicle lv2, int searchstart, Location[] oldposlist) {
        // Check for priority
        // Fighting with other's unoccupied interlocking route
        Location[] il2poslist = lv2.getIlposlist();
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
                boolean queuetimelate = lv.getIlenterqueuetime() > lv2.getIlenterqueuetime();
                boolean prioritylow = lv.getIlpriority() < lv2.getIlpriority();
                boolean priorityequal = lv.getIlpriority() == lv2.getIlpriority();
                return further && samesign && (prioritylow || priorityequal && queuetimelate);

            }
        }
        return false;
    }

    private static int getIlPosOccupied(utsvehicle lv2, Location[] oldposlist, int furthestoccupied) {
        // Check occupied interlocking path of other trains
        Location[] il2posoccupied = lv2.getIlposoccupied();
        if (il2posoccupied != null) {
            // Create a list for O(n) lookups
            List<Location> loclist = Arrays.asList(il2posoccupied);
            for (int i = 0; i < oldposlist.length; i++) {
                if (loclist.contains(oldposlist[i]) && i < furthestoccupied) {
                    /* Note: If signal at furthestoccupied is not 0 km/h, train at back may collide with front,
                    but if this is to be prevented, train at back can never proceed (because ilposoccupied cannot be cleared) */
                    furthestoccupied = i;
                    break;
                }
            }
        }
        return furthestoccupied;
    }

    private static int getRsOccupied(utsvehicle lv2, Location[] oldposlist, int furthestoccupied) {
        // Check resettable sign of other trains
        Location[] rssign2locs = lv2.getRsposlist();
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
                    int minno = Math.min(result2.halfptnlen - 1, Math.max(0, j - lv2.getRsoccupiedpos()));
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

    private static String getCtrlText(utsvehicle lv) {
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
        ctrltext = !lv.isTwohandled() ? (brake == 0 ? ctrltext : braketext) : ctrltext + ChatColor.WHITE + " | " + braketext;
        return ctrltext;
    }

    private static void stopPos(utsvehicle lv, String shock) {
        if (lv.isReqstopping()) {
            // Get stop location
            StopPosResult spresult = getStopPosResult(lv);
            // Start Overrun (prevent escaping overrun over 144 km/h)
            if (!lv.isOverrun() && spresult.stopdist - ONE_TICK_IN_S * div3p6(lv.getSpeed()) < 0) {
                lv.setOverrun(true);
            }
            // Rewards and penalties
            // In station EB
            if (lv.getMascon() == -9 && !lv.isStaeb() && !main.cfgAllowEbStop) {
                lv.setStaeb(true);
            }
            // In station accel
            if (!(lv.getMascon() < 1 || lv.isStaaccel() || lv.isFixstoppos() || main.cfgAllowReaccel)) {
                lv.setStaaccel(true);
            }
            // Stop positions
            // <= 1 m by default (Within stop margin)
            if (spresult.stopdist <= lv.getStopmargin() && lv.getSpeed() == 0) {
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
            else if (spresult.stopdist < 50 && lv.getSpeed() == 0 && lv.isOverrun() && !lv.isFixstoppos()) {
                lv.setFixstoppos(true);
                lv.setStaaccel(false);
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
                    lv.setReqstopping(false);
                    lv.setOverrun(false);
                    lv.setStopactionpos(null);
                }
            }
        }
    }

    static StopPosResult getStopPosResult(utsvehicle lv) {
        Location stoppos = lv.getStoppos();
        Location cartactualpos = getDriverseatActualPos(lv);
        // Add vector for stop position offset
        Vector cartoffsetvector = getCartOffsetVector(lv, cartactualpos);
        double stopdist = distFormula(stoppos, cartactualpos.add(cartoffsetvector));
        int stopdistcm = (int) Math.round(stopdist * 100);
        return new StopPosResult(stopdist, stopdistcm);
    }

    static Vector getCartOffsetVector(utsvehicle lv, Location cartactualpos) {
        Vector cartoffsetvector = cartactualpos.toVector().subtract(lv.getDriverseat().getEntity().getLocation().toVector());
        if (cartoffsetvector.length() != 0) {
            cartoffsetvector = cartoffsetvector.normalize().multiply(lv.getStopposoffset());
        }
        return cartoffsetvector;
    }

    private static void ebUntilRestoreInit(utsdriver ld, String s) {
        if (ld != null) {
            if (ld.getLv().getAtsforced() != 2) {
                generalMsg(ld.getP(), ChatColor.RED, s);
            }
            ld.getLv().setAtsforced(2);
            ld.getLv().setBrake(9);
            ld.getLv().setMascon(0);
            if (ld.getLv().getSpeed() == 0) {
                restoreInitLd(ld);
            }
        }
    }

    private static void doorLogic(utsvehicle lv, TrainProperties tprop) {
        // Door (enter and exit train, open = 1, close = 0)
        if (lv.isDoordiropen() && lv.getDooropen() < 1) {
            double openvalue = lv.getDooropen() + lv.getDooropenspeed() / TICKS_IN_1_S;
            lv.setDooropen(openvalue > 1 ? 1 : openvalue);
        } else if (!lv.isDoordiropen() && lv.getDooropen() > 0) {
            double closevalue = lv.getDooropen() - lv.getDoorclosespeed() / TICKS_IN_1_S;
            lv.setDooropen(closevalue < 0 ? 0 : closevalue);
        }
        if (!lv.isDoorconfirm() && (lv.getDooropen() == 0 || lv.getDooropen() == 1)) {
            lv.setDoorconfirm(true);
        }
        // Open / close at half
        if (!lv.isDoorconfirm()) {
            boolean canenter = tprop.getPlayersEnter();
            boolean canexit = tprop.getPlayersExit();
            boolean opencondition = lv.getDooropen() > 0.5;
            if (opencondition != canenter || opencondition != canexit) {
                tprop.setPlayersEnter(opencondition);
                tprop.setPlayersExit(opencondition);
            }
        }
    }

    private static String doorText(utsvehicle lv) {
        // Door text
        String door = lv.isDoordiropen() ? ChatColor.GREEN + "<|>" : ChatColor.RED + ">|<";
        int openpercent = (int) Math.round(lv.getDooropen() * 100);
        return lv.getAtostoptime() != -1 && lv.isDoordiropen() ? ChatColor.GOLD + "..." + lv.getAtostoptime() / 20 : door + " " + add3ZeroPadding(ChatColor.WHITE + String.valueOf(openpercent)) + "%";
    }

    private static void catchSignalUpdate(utsvehicle lv) {
        Location signalloc = lv.getLastsisign();
        if (signalloc != null && lv.getLastsisp() != MAX_SPEED) {
            Sign warnsign = getSignFromLoc(signalloc);
            if (warnsign == null) return;
            String[] warnstr = warnsign.getLine(2).split(" ");
            String warnsi = warnstr[1];
            int warnsp = parseInt(warnstr[2]);
            // Detect difference (sign speed now != saved sign speed)
            if (warnsp != lv.getLastsisp()) {
                int oldsignallimit = lv.getLastsisp();
                lv.setLastsisp(warnsp);
                String signalmsg = signalName(warnsi);
                // If red light
                if (lv.getAtsforced() == 2 && lv.getSignallimit() == 0) {
                    // Update signal limit and resettable sign
                    lv.setSignallimit(warnsp);
                    Location realloc = getRealRefLoc(signalloc);
                    shiftRs(lv, realloc);
                    updatePassedSignal(lv, realloc);
                }
                if (lv.getSafetysystype().equals("atc")) {
                    warnsp = Math.min(warnsp, lv.getSpeedlimit());
                }
                String speedlimittxt = warnsp >= MAX_SPEED ? getLang("speedlimit_del") : warnsp + " km/h";
                if (!lv.getSafetysystype().equals("atc") || warnsp != Math.min(oldsignallimit, lv.getSpeedlimit())) {
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_change") + " " + signalmsg + ChatColor.GRAY + " " + speedlimittxt);
                }
            }
        }
    }

    private static void safetySys(utsvehicle lv, MinecartGroup mg) {
        double speed = lv.getSpeed();
        double minspeedlimit = minSpeedLimit(lv);
        boolean isoverspeed0 = speed > minspeedlimit;
        boolean isoverspeed3 = speed > minspeedlimit + 3 || lv.getSignallimit() == 0;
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
        if (lv.getAtsping() == 0 && lv.getAtsforced() != -1 && (mg.isObstacleAhead(Math.max(mg.getProperties().getWaitDistance(), 0), true, false) || mg.isObstacleAhead(0.001, false, true))) {
            lv.setAtsping(2);
            lv.setAtsforced(-1);
            lv.setBrake(9);
            lv.setMascon(0);
            generalMsg(lv.getLd(), ChatColor.RED, getLang("tcblocking"));
        }
        if (lv.getAtsforced() == -1 && lv.getAtsping() > 0 && lv.getMascon() == -9) {
            lv.setSpeed(Math.max(speed - lv.getEbdecel() * ONE_TICK_IN_S * 45 / 7, 0));
        }
        // If no obstacle need braking in 2s then release
        if (lv.getAtsforced() == -1 && !mg.isObstacleAhead(mg.getProperties().getWaitDistance() + getThinkingDistance(lv, speed, lowerSpeed, 8, slopeaccel, 0) * 2, true, true)) {
            lv.setAtsforced(0);
        }
        // Find either single braking pattern, signal or speed limit distance, figure out which has the greatest priority (distnow - reqdist is the smallest value)
        boolean considersinglep = true;
        if (lv.getSinglepsign() != null && lv.getSinglepsp() != MAX_SPEED) {
            Location actualSinglepRefPos = getActualRefPos(lv.getSinglepsign());
            slopeaccelsinglep = getSlopeAccel(actualSinglepRefPos, result.tailLoc);
            reqsinglepdist = getSingleReqdist(lv, speed, lv.getSinglepsp(), 6, slopeaccelsinglep, 0);
            singlepdist = distFormula(actualSinglepRefPos, result.headLoc);
            singlepdistdiff = singlepdist - reqsinglepdist;
            // Prevent brake cannot be released due to singlepsp being lowerSpeed despite being far away
            if (singlepdistdiff > div3p6(speed) * 5) considersinglep = false;
        }
        if (lv.getLastsisign() != null && lv.getLastsisp() != MAX_SPEED) {
            Location actualSiRefPos = getActualRefPos(lv.getLastsisign());
            slopeaccelsi = getSlopeAccel(actualSiRefPos, result.tailLoc);
            reqsidist = getSingleReqdist(lv, speed, lv.getLastsisp(), 6, slopeaccelsi, 0);
            signaldist = distFormula(actualSiRefPos, result.headLoc);
            signaldistdiff = signaldist - reqsidist;
        }
        if (lv.getLastspsign() != null && lv.getLastspsp() != MAX_SPEED) {
            Location actualSpRefPos = getActualRefPos(lv.getLastspsign());
            slopeaccelsp = getSlopeAccel(actualSpRefPos, result.tailLoc);
            reqspdist = getSingleReqdist(lv, speed, lv.getLastspsp(), 6, slopeaccelsp, 0);
            speeddist = distFormula(actualSpRefPos, result.headLoc);
            speeddistdiff = speeddist - reqspdist;
        }
        // Check priority
        double priority = Math.min(singlepdistdiff, Math.min(signaldistdiff, speeddistdiff));
        if (lv.getSinglepsign() != null && lv.getSinglepsp() != MAX_SPEED && priority == singlepdistdiff && considersinglep) {
            lowerSpeed = lv.getSinglepsp();
            distnow = singlepdist;
            slopeaccel = slopeaccelsinglep;
        }
        if (lv.getLastsisign() != null && lv.getLastsisp() != MAX_SPEED && priority == signaldistdiff) {
            lowerSpeed = lv.getLastsisp();
            distnow = signaldist;
            slopeaccel = slopeaccelsi;
        }
        if (lv.getLastspsign() != null && lv.getLastspsp() != MAX_SPEED && priority == speeddistdiff) {
            lowerSpeed = lv.getLastspsp();
            distnow = speeddist;
            slopeaccel = slopeaccelsp;
        }
        // Get brake distance (reqdist)
        double reqdist7 = getSingleReqdist(lv, speed, lowerSpeed, 7, slopeaccel, 0);
        double reqdist8 = getSingleReqdist(lv, speed, lowerSpeed, 8, slopeaccel, 0);
        // Actual controlling part
        // Check if next is red light
        boolean nextredlight = lv.getLastsisp() == 0 && (priority == signaldistdiff || priority == singlepdistdiff);
        // tempdist is for anti-ATS-run, stop at 1 m before 0 km/h signal
        double tempdist = nextredlight ? Math.max(distnow - 1, 0) : distnow;
        // Pattern run
        if (tempdist < reqdist7 && speed > lowerSpeed + 3 || isoverspeed3) {
            // Or SPAD (0 km/h signal) EB
            if ((tempdist < reqdist8 || lv.getSignallimit() == 0) && lv.getAtsping() != 2) {
                lv.setBrake(9);
                lv.setMascon(0);
                lv.setAtsping(2);
                pointCounter(lv.getLd(), ChatColor.RED, lv.getSafetysystype().toUpperCase() + " " + getLang("p_eb") + " ", -5, "");
            } else if (lv.getAtsping() == 0) {
                toB8(lv);
                lv.setAtsping(1);
                pointCounter(lv.getLd(), ChatColor.RED, lv.getSafetysystype().toUpperCase() + " " + getLang("p_b8") + " ", -5, "");
            }
        } else if (speed <= lowerSpeed + 3 && !isoverspeed0 && lv.getAtsforced() != 2 && lv.getAtsforced() != -1) {
            lv.setAtsping(0);
        }
        // Pattern near
        boolean pnear = (tempdist < reqdist8 + div3p6(speed) * 5 && lv.getSpeed() > lowerSpeed) || isoverspeed0;
        if (!lv.isAtspnear() && pnear) {
            generalMsg(lv.getLd(), ChatColor.GOLD, lv.getSafetysystype().toUpperCase() + " " + getLang("p_near"));
        }
        lv.setAtspnear(pnear);
    }

    static void getAllReqdist(utsvehicle lv, double upperSpeed, double lowerSpeed, double[] reqdist, double slopeaccel, @SuppressWarnings("SameParameterValue") double extra) {
        for (int a = 0; a <= 9; a++) {
            reqdist[a] = getSingleReqdist(lv, upperSpeed, lowerSpeed, a, slopeaccel, extra);
        }
    }

    static double getSingleReqdist(utsvehicle lv, double upperSpeed, double lowerSpeed, int a, double slopeaccel, double extra) {
        double decel = lv.getDecel();
        double ebdecel = lv.getEbdecel();
        double speeddrop = lv.getSpeeddrop();
        int[] speedsteps = lv.getSpeedsteps();
        switch (a) {
            case 9:
                double afterBrakeInitSpeed9 = getSpeedAfterBrakeInit(lv, upperSpeed, lowerSpeed, 9, slopeaccel);
                double brakeInitDistance9 = getThinkingDistance(lv, upperSpeed, lowerSpeed, 9, slopeaccel, extra);
                // rate = 7 because no multiplier for avgRangeDecel
                double afterInitDistance9 = getReqdist(afterBrakeInitSpeed9, lowerSpeed, avgRangeDecel(ebdecel, afterBrakeInitSpeed9, lowerSpeed, 7, speedsteps), slopeaccel, speeddrop);
                return brakeInitDistance9 + afterInitDistance9;
            case 0:
                // Get speed drop distance
                return getReqdist(upperSpeed, lowerSpeed, speeddrop, slopeaccel, speeddrop);
            default:
                double afterBrakeInitSpeed = getSpeedAfterBrakeInit(lv, upperSpeed, lowerSpeed, a, slopeaccel);
                double brakeInitDistance = getThinkingDistance(lv, upperSpeed, lowerSpeed, a, slopeaccel, extra);
                double afterInitDistance = getReqdist(afterBrakeInitSpeed, lowerSpeed, avgRangeDecel(decel, afterBrakeInitSpeed, lowerSpeed, a + 1, speedsteps), slopeaccel, speeddrop);
                return brakeInitDistance + afterInitDistance;
        }
    }

    static double getReqdist(double upperSpeed, double lowerSpeed, double decel, double slopeaccel, double speeddrop) {
        // Does not consider additional decel upslope, does not consider net deceleration smaller than speeddrop
        return Math.max((Math.pow(upperSpeed, 2) - Math.pow(lowerSpeed, 2)) / (7.2 * Math.max(decel - slopeaccel, speeddrop)), 0);
    }

    static double getSpeedAfterBrakeInit(utsvehicle lv, double upperSpeed, double lowerSpeed, int targetBrake, double slopeaccel) {
        // Prediction tested to be
        // down, flat: too LOW, up: too HIGH
        double speed = upperSpeed;
        double bcp = lv.getBcpressure();
        double bcptarget = getPressureFromBrake(targetBrake);
        if (upperSpeed > lowerSpeed && bcp < bcptarget) {
            AfterBrakeInitResult result = getAfterBrakeInitResult(lv, upperSpeed, slopeaccel, bcp, bcptarget);
            speed -= result.avgdecel * result.realt; // result
        }
        return speed;
    }

    static double getThinkingDistance(utsvehicle lv, double upperSpeed, double lowerSpeed, int targetBrake, double slopeaccel, double extra) {
        // Prediction tested to be
        // down, flat: too LONG, up: too SHORT
        // Prevent unable to accel just because near next target, but no need to brake or to neutral
        if (upperSpeed > lowerSpeed) {
            double bcp = lv.getBcpressure();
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

    static double getCurrentFromNotch(int a) {
        return a * 480.0 / 9;
    }

    static double getNotchFromCurrent(double current) {
        return current * 9 / 480;
    }

    static double getPressureFromBrake(int b) {
        return b * 480.0 / 9;
    }

    static double getBrakeFromPressure(double bcp) {
        return bcp * 9 / 480;
    }

    static double div3p6(double d) {
        // km/h to m/s conversion
        return d / 3.6;
    }

    static double getSlopeAccel(Location endpt, Location beginpt) {
        double height = beginpt.getY() - endpt.getY();
        double length = distFormula(endpt.getX(), beginpt.getX(), endpt.getZ(), beginpt.getZ());
        return 35.30394 * height / (Math.hypot(height, length)); // 3.6 * gravity
    }

    static double distFormula(double x1, double x2, double z1, double z2) {
        return Math.hypot(x1 - x2, z1 - z2);
    }

    static double distFormula(Location loc1, Location loc2) {
        return Math.hypot(Math.hypot(loc1.getX() - loc2.getX(), loc1.getY() - loc2.getY()), loc1.getZ() - loc2.getZ());
    }

    static void showStopPos(utsvehicle lv, String stopposeval, int stopdistcm, String shock, int pts) {
        utsdriver ld = lv.getLd();
        // Need to fix stop pos? If no then add points
        if (!lv.isFixstoppos() && ld != null) {
            String s = " ";
            if (noFreemodeOrATO(ld)) {
                s = " " + ChatColor.GREEN + "+" + pts + " ";
                ld.setPoints(lv.getLd().getPoints() + pts);
            }
            generalMsg(ld.getP(), ChatColor.YELLOW, getLang(stopposeval) + s + ChatColor.GRAY + stopdistcm + " cm" + shock);
        }
    }

    static boolean noFreemodeOrATO(utsdriver ld) {
        return ld == null || !ld.isFreemode() && ld.getLv().getAtodest() == null;
    }

    static double accelSwitch(utsvehicle lv, double speed, int dcurrent) {
        double accel = lv.getAccel();
        int[] speedsteps = lv.getSpeedsteps();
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

    static double decelSwitch(utsvehicle lv, double speed, double slopeaccel) {
        double decel = lv.getDecel();
        double ebdecel = lv.getEbdecel();
        double speeddrop = lv.getSpeeddrop();
        double bcp = lv.getBcpressure();
        int[] speedsteps = lv.getSpeedsteps();
        double retdecel = 0;
        if (bcp == 0) {
            retdecel = speeddrop;
        } else if (bcp > 0 && bcp < 480) {
            retdecel = globalDecel(decel, speed, getBrakeFromPressure(bcp) + 1, speedsteps);
        } else if (bcp == 480) {
            if (lv.getAtsforced() != 2 && lv.getSignallimit() != 0) {
                retdecel = globalDecel(ebdecel, speed, 7, speedsteps);
            } else {
                // SPAD EB on 0 km/h signal
                lv.setAtsforced(2);
                retdecel = ebdecel * 45 / 7;
            }
        }
        return retdecel - slopeaccel;
    }

    static double globalDecel(double decel, double speed, double rate, int[] speedsteps) {
        // (1 / 98) = (1 / 7 / 14)
        return (speed >= speedsteps[0]) ? (decel * rate * (15 - 4 * (speed - speedsteps[0]) / (speedsteps[5] - speedsteps[0])) / 98) : (decel * rate * 15 / 98);
    }

    static double avgRangeDecel(double decel, double upperspd, double lowerspd, double rate, int[] speedsteps) {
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

    static int minSpeedLimit(utsvehicle lv) {
        return Math.min(lv.getSpeedlimit(), lv.getSignallimit());
    }

    static AfterBrakeInitResult getAfterBrakeInitResult(utsvehicle lv, double upperSpeed, double slopeaccel, double bcp, double bcptarget) {
        boolean iseb = getBrakeFromPressure(bcptarget) == 9;
        double decel = iseb ? lv.getEbdecel() : lv.getDecel();
        double bcppertick = iseb ? lv.getEbbcppertick() : lv.getBcppertick();
        double timeleft = (bcptarget - bcp) / bcppertick * ONE_TICK_IN_S;
        double avgrate = bcp > 0 ? (bcptarget + bcp) * 9 / 960 + 1 : ((bcptarget + bcppertick) * 9 / 960 + 1) * (timeleft - 0.05) / timeleft; // average rate, separate cases for bcp < 0 or not
        double estlowerspeed = Math.max(0, upperSpeed - (decel * avgrate / 7 - slopeaccel) * timeleft); // estimated lower speed, rough result only for avgRangeDecel, prevent negative
        double avgdecel = avgRangeDecel(decel, Math.max(0, upperSpeed + slopeaccel), estlowerspeed, avgrate, lv.getSpeedsteps()) - slopeaccel; // gives better estimation than globalDecel, inaccuracy is negligible?
        // Time in s instead of tick to brake init end, but to prevent over-estimation and negative deceleration values
        double realt = avgdecel > 0 ? Math.min(timeleft, upperSpeed / avgdecel) : timeleft;
        return new AfterBrakeInitResult(avgdecel, realt);
    }

    static Location getCartActualRefPos(MinecartMember<?> mm, boolean flipdir) {
        double newx, newy, newz;
        AttachmentModel am = mm.getProperties().getModel();
        Location loc = mm.getEntity().getLocation();
        double cartlen = am.getCartLength();
        // Assuming carts with length within 1 m are minecarts
        if (cartlen <= 1) {
            return loc;
        } else {
            // 0.5 * cart length * direction flip multiplier
            double resultmul = 0.5 * cartlen * (flipdir ? -1 : 1);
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

    static HeadAndTailResult getHeadAndTailResult(MinecartGroup mg) {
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

    static Location getDriverseatActualPos(utsvehicle lv) {
        // Driver seat may be flipped, therefore must test
        // Get longest length to get actual head and driver seat
        HeadAndTailResult result = getHeadAndTailResult(lv.getTrain());
        // Different reference positions for front and back train directions
        Location refloc = lv.getTrain().head().equals(lv.getDriverseat()) ? result.tailLoc : result.headLoc;
        Location retDriverseat = getCartActualRefPos(lv.getDriverseat(), false);
        double length = distFormula(retDriverseat, refloc);
        // Test for flipped case
        Location testDriverseat = getCartActualRefPos(lv.getDriverseat(), true);
        double testlength = distFormula(testDriverseat, refloc);
        if (testlength > length) {
            retDriverseat = testDriverseat;
        }
        return retDriverseat;
    }

    static String add3ZeroPadding(String str) {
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

    static class StopPosResult {
        public final double stopdist;
        public final int stopdistcm;

        public StopPosResult(double stopdist, int stopdistcm) {
            this.stopdist = stopdist;
            this.stopdistcm = stopdistcm;
        }
    }

    static class AfterBrakeInitResult {
        public final double avgdecel;
        public final double realt;

        public AfterBrakeInitResult(double avgdecel, double realt) {
            this.avgdecel = avgdecel;
            this.realt = realt;
        }
    }

    static class HeadAndTailResult {
        public final Location headLoc;
        public final Location tailLoc;

        public HeadAndTailResult(Location headLoc, Location tailLoc) {
            this.headLoc = headLoc;
            this.tailLoc = tailLoc;
        }
    }
}
