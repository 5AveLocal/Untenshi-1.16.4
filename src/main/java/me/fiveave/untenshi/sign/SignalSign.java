package me.fiveave.untenshi.sign;

import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import static java.lang.Integer.parseInt;
import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.SignalCommand.isIlClear;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;
import static me.fiveave.untenshi.motion.MotionController.minSpeedLimit;
import static me.fiveave.untenshi.sign.AtoSign.getLocFromString;
import static me.fiveave.untenshi.sign.SignCache.*;
import static me.fiveave.untenshi.vehicle.UtsVehicle.initVehicle;

public class SignalSign extends SignAction {

    private static final HashMap<String, SignalOrderPtnResult> signalorderptnmap = new HashMap<>();

    public static void clearSignalOrderPtnMap() {
        signalorderptnmap.clear();
    }

    public static void resetSignals(Location[] locs) {
        try {
            // Get resettable signs
            for (Location loc : locs) {
                Sign resettable = getSignFromLoc(loc);
                if (resettable != null) {
                    // Copy signal and speed from line 4 to line 3
                    updateSignalsIfChanged(loc, "set " + resettable.getLine(3).split(" ")[1] + " " + resettable.getLine(3).split(" ")[2]);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static String signalName(String warnsi) {
        String retsi = "";
        switch (warnsi) {
            case "g":
                retsi = ChatColor.GREEN + getLang("signal_" + warnsi);
                break;
            case "yg":
            case "y":
                retsi = ChatColor.YELLOW + getLang("signal_" + warnsi);
                break;
            case "yy":
            case "r":
                retsi = ChatColor.RED + getLang("signal_" + warnsi);
                break;
            case "atc":
                retsi = ChatColor.GOLD + "ATC";
                break;
        }
        return retsi;
    }

    // Simplify
    public static boolean isSignalType(String s) {
        for (String str : SIGNAL_NAME_LIST) {
            if (Objects.equals(s, str)) {
                return true;
            }
        }
        return false;
    }

    public static void iLListandOccupiedRemoveShift(UtsVehicle lv, Location targetloc, boolean clearrs) {
        ilListRemoveShift(lv, targetloc);
        ilOccupiedRemoveShift(lv, targetloc);
        if (clearrs) {
            rsPosListClear(lv);
        }
    }

    public static void ilListRemoveShift(UtsVehicle lv, Location targetloc) {
        if (lv.getIlPosList() != null) {
            Location[] oldpos = lv.getIlPosList();
            // Interlocking list
            for (int i1 = 0; i1 < oldpos.length; i1++) {
                if (targetloc.equals(oldpos[i1])) {
                    Location[] newpos = new Location[oldpos.length - (1 + i1)];
                    System.arraycopy(oldpos, 1 + i1, newpos, 0, newpos.length);
                    lv.setIlPosList(newpos);
                    break;
                }
            }
        }
    }

    public static void ilOccupiedRemoveShift(UtsVehicle lv, Location targetloc) {
        if (lv.getIlPosOccupied() != null) {
            // Occupied list
            Location[] oldoccupied = lv.getIlPosOccupied();
            int resetlen = -1;
            for (int i2 = 0; i2 < oldoccupied.length; i2++) {
                if (targetloc.equals(oldoccupied[i2])) {
                    resetlen = 1 + i2;
                    break;
                }
            }
            if (resetlen != -1) {
                Location[] resetlocs = new Location[resetlen];
                System.arraycopy(oldoccupied, 0, resetlocs, 0, resetlen);
                resetSignals(resetlocs);
                Location[] newoccupied = new Location[oldoccupied.length - resetlen];
                System.arraycopy(oldoccupied, resetlen, newoccupied, 0, newoccupied.length);
                lv.setIlPosOccupied(newoccupied);
            }
        }
    }

    public static void rsPosListClear(UtsVehicle lv) {
        // Resettable sign list
        lv.setRsPosList(null);
    }

    public static void rsPosListRemoveShift(UtsVehicle lv, Location currentloc) {
        Location[] oldloc = lv.getRsPosList();
        Location[] newloc = oldloc;
        for (int i1 = 0; i1 < oldloc.length; i1++) {
            if (oldloc[i1] != null && currentloc.equals(oldloc[i1])) {
                newloc = new Location[i1];
                System.arraycopy(oldloc, 0, newloc, 0, newloc.length);
                break;
            }
        }
        lv.setRsPosList(newloc);
    }

    public static SignalOrderPtnResult getSignalOrderPtnResult(UtsVehicle lv) {
        SignalOrderPtnResult retval = signalorderptnmap.get(lv.getSignalOrderPtn());
        if (retval != null) {
            return retval;
        }
        // Get signal order (ptnlen: length of string, halfptnlen: actual number of signal orders)
        List<String> ptn = signalOrder.dataConfig.getStringList("signal." + lv.getSignalOrderPtn() + ".order");
        // Format updater from old format
        if (ptn.isEmpty()) {
            ptn = signalOrder.dataConfig.getStringList("signal." + lv.getSignalOrderPtn());
            // Delete old entry
            signalOrder.dataConfig.set("signal." + lv.getSignalOrderPtn(), null);
            // New entries
            signalOrder.dataConfig.set("signal." + lv.getSignalOrderPtn() + ".order", ptn);
            signalOrder.dataConfig.set("signal." + lv.getSignalOrderPtn() + ".usesinglepattern", false);
            signalOrder.save();
        }
        // Get signal order pattern
        int ptnlen = ptn.size();
        int halfptnlen = ptnlen / 2;
        // ptnsisi: Signal itself, ptnsisp: Signal speed
        String[] ptnsisi = new String[ptnlen];
        int[] ptnsisp = new int[ptnlen];
        // Differentiate ptnsisi and ptnsisp from ptn
        for (int i = 0; i < ptnlen; i++) {
            if (Math.floorMod(i, 2) == 0) {
                ptnsisi[i / 2] = ptn.get(i);
            } else {
                ptnsisp[(i - 1) / 2] = parseInt(ptn.get(i));
            }
        }
        // Get if signalOrder uses single braking pattern
        boolean usesinglepattern = signalOrder.dataConfig.getBoolean("signal." + lv.getSignalOrderPtn() + ".usesinglepattern");
        retval = new SignalOrderPtnResult(halfptnlen, ptnsisi, ptnsisp, usesinglepattern);
        signalorderptnmap.put(lv.getSignalOrderPtn(), retval);
        return retval;
    }

    public static void deleteOthersRs(UtsVehicle lv, Location currentloc) {
        vehicle.keySet().forEach(mg2 -> {
            initVehicle(mg2);
            UtsVehicle lv2 = vehicle.get(mg2);
            if (lv2.getRsPosList() != null && lv2 != lv) {
                rsPosListRemoveShift(lv2, currentloc);
            }
        });
    }

    private static void readIlBook(UtsVehicle lv, ItemMeta mat, Location refchestloc) {
        if (mat instanceof BookMeta) {
            BookMeta bk = (BookMeta) mat;
            int pgcount = bk.getPageCount();
            // Test for all pages
            for (int pgno = 1; pgno <= pgcount; pgno++) {
                String str = bk.getPage(pgno);
                String[] trysplitstr = str.split(" ", 3);
                Location[] oldilpos = lv.getIlPosList();
                Location[] newilpos;
                // try statement
                if (trysplitstr[0].equals("try")) {
                    Location fullloc2 = getFullLoc(trysplitstr[2], refchestloc);
                    Chest refchest2 = getChestFromLoc(fullloc2);
                    tryIlChest(lv, refchest2, trysplitstr[1]);
                    // No reading other locations after try statement
                    break;
                }
                Location setloc = getRealRefLoc(getFullLoc(str, refchestloc));
                // Anti duplicating causing interlock pattern to be set twice, thus bugging out
                if (lv.getLastIlChest() != null && lv.getLastIlChest().equals(refchestloc)) {
                    break;
                }
                // Null or not? If null just put new
                if (oldilpos == null || oldilpos.length == 0) {
                    newilpos = new Location[1];
                    newilpos[0] = setloc;
                }
                // If not add new ones in if not duplicated
                else if (!setloc.equals(oldilpos[oldilpos.length - 1])) {
                    int oldilposlen = oldilpos.length;
                    newilpos = new Location[oldilposlen + 1];
                    // Array copy and set new positions
                    System.arraycopy(oldilpos, 0, newilpos, 0, oldilposlen);
                    newilpos[oldilposlen] = setloc;
                }
                // If duplicated just copy old to new
                else {
                    newilpos = oldilpos;
                }
                // Set ilPosList
                lv.setIlPosList(newilpos);
            }
        }
    }

    private static void tryIlChest(UtsVehicle lv, Chest refchest, String tagprefix) {
        boolean found = false;
        Location loc;
        try {
            loc = refchest.getLocation();
        } catch (Exception e) {
            errorLog(e);
            return;
        }
        // Test for all items in chest
        for (int itemno = 0; itemno < 27; itemno++) {
            ItemMeta mat;
            try {
                ItemStack is = refchest.getBlockInventory().getItem(itemno);
                if (is != null) {
                    mat = is.getItemMeta();
                    if (mat != null) {
                        found = isIlClear(lv, mat, loc, false);
                        if (found) {
                            String tagname = tagprefix + itemno;
                            // Check for duplicated tags and time (prevent two trains occupying same path)
                            // Warning: If trains need to use "try" more than once then trains that passed the first tag must clear the tag first
                            for (MinecartGroup mg2 : vehicle.keySet()) {
                                if (mg2.getProperties().getTags().contains(tagname)) {
                                    found = false;
                                }
                            }
                            // Tag not used then assign
                            if (found) {
                                readIlBook(lv, mat, loc);
                                // Add tag for point switches
                                lv.getTrain().getProperties().addTags(tagname);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                errorLog(e);
            }
        }
        // Try again 1 tick later if cannot find
        if (!found) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> tryIlChest(lv, refchest, tagprefix), 1);
        }
    }

    public static void signalSignInterlock(UtsVehicle lv, Location loc, String[] l3, String l4) {
        Location fullloc = getFullLoc(l4, loc);
        Chest refchest = getChestFromLoc(fullloc);
        if (l3.length == 3 && l3[2].equals("del")) {
            iLListandOccupiedRemoveShift(lv, fullloc, true);
        } else if ((l3.length == 2 || l3.length == 3) && refchest != null) {
            for (int itemno = 0; itemno < 27; itemno++) {
                try {
                    ItemMeta mat = Objects.requireNonNull(refchest.getBlockInventory().getItem(itemno)).getItemMeta();
                    readIlBook(lv, mat, fullloc);
                } catch (Exception ignored) {
                }
            }
            if (l3.length == 3) {
                lv.setIlPriority(parseInt(l3[2]));
            } else {
                lv.setIlPriority(0);
            }
            // Set ilEnterQueueTime, signalOrder and lastIlChest
            lv.setSignalOrderPtn(l3[1]);
            lv.setIlEnterQueueTime(System.currentTimeMillis());
            lv.setLastIlChest(fullloc);
        }
    }

    public static void signalSignWarn(UtsVehicle lv, Location eventLoc, String l4) {
        String signalmsg;
        if (lv.getAtsForced() != 2 && (lv.getSafetySysType().equals("ats-p") || lv.getSafetySysType().equals("atc"))) {
            Location signLoc = getFullLoc(l4, eventLoc);
            Sign warn = getSignFromLoc(signLoc);
            if (warn != null && warn.getLine(1).equals("signalsign")) {
                // lastSiSign and lastsisp are for detecting signal change
                lv.setLastSiSign(signLoc);
                String warnsi = warn.getLine(2).split(" ")[1];
                int warnsp = parseInt(warn.getLine(2).split(" ")[2]);
                lv.setLastSiSp(warnsp);
                lv.setSafetySysType(warn.getLine(2).split(" ")[1].equals("atc") ? "atc" : "ats-p");
                signalmsg = signalName(warnsi);
                if (signalmsg.isEmpty() && eventLoc != null) {
                    signImproper(eventLoc, lv.getLd());
                    return;
                }
                // ATC signal and speed limit min value
                if (lv.getSafetySysType().equals("atc")) {
                    warnsp = Math.min(Math.min(lv.getLastSiSp(), lv.getLastSpSp()), lv.getSpeedLimit());
                }
                String temp2 = warnsp >= MAX_SPEED ? getLang("speedlimit_del") : warnsp + " km/h";
                // Do not show same signal if using ATC
                if (!lv.getSafetySysType().equals("atc") || warnsp != minSpeedLimit(lv)) {
                    generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_warn") + " " + signalmsg + ChatColor.GRAY + " " + temp2);
                }
            } else if (eventLoc != null) {
                signImproper(eventLoc, lv.getLd());
            }
        }
    }

    public static void shiftRs(UtsVehicle lv, Location loc) {
        // Array copy (move passed signals to the back)
        Location[] oldloc = lv.getRsPosList();
        Location[] newloc;
        // Expand oldloc into newloc by 1 index
        newloc = new Location[oldloc.length + 1];
        // Length > 0 then copy from n to n + 1
        if (oldloc.length != 0) {
            System.arraycopy(oldloc, 0, newloc, 1, oldloc.length);
        }
        newloc[0] = loc;
        // Remove variables
        lv.setLastSiSign(null);
        lv.setLastSiSp(MAX_SPEED);
        lv.setRsPosList(newloc);
        // Make blocked section longer by 1
        lv.setRsOccupiedPos(lv.getRsOccupiedPos() + 1);
    }

    public static void updatePassedSignal(UtsVehicle lv, Location realsignloc) {
        // Update this signal
        String str = (lv.getSafetySysType().equals("atc") ? "atc" : "r") + " " + 0;
        Bukkit.getScheduler().runTaskLater(plugin, () -> updateSignalsIfChanged(realsignloc, "set " + str), 1);
    }

    boolean checkType(SignActionEvent e) {
        String[] l3 = e.getLine(2).toLowerCase().split(" ");
        return l3[0].equals("warn") || l3[0].equals("interlock") || (l3[0].equals("set") && isSignalType(l3[1]));
    }

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("signalsign");
    }

    @Override
    // Format: line 3: mode, signal, speed; line 4: coord (warn, sign)
    public void execute(SignActionEvent cartEvent) {
        try {
            MinecartGroup mg = cartEvent.getGroup();
            UtsVehicle lv = vehicle.get(mg);
            Location eventLoc = cartEvent.getLocation();
            Location realsignloc = getRealSignLoc(eventLoc);
            if (lv != null) {
                String[] l3 = cartEvent.getLine(2).toLowerCase().split(" ");
                int signalspeed = l3[0].equals("set") ? parseInt(l3[2]) : 0;
                // Main content starts here
                if (limitSpeedIncorrect(null, signalspeed)) {
                    signImproper(realsignloc, lv.getLd());
                    return;
                }
                if ((!(l3[0].equals("warn") || l3[0].equals("interlock")) && l3[1].equals("del")) || checkType(cartEvent)) {
                    // Put signal speed limit
                    switch (l3[0]) {
                        // Set signal speed limit
                        case "set":
                            // Train enters, add location into rsPosList
                            if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartEvent.hasRailedMember() && cartEvent.isPowered()) {
                                String signalmsg;
                                if (lv.getRsPosList() == null) {
                                    lv.setRsPosList(new Location[0]);
                                }
                                lv.setSignalOrderPtn(cartEvent.getLine(3).split(" ")[0]);
                                // Prevent stepping on same signal causing ATS run
                                if (lv.getRsPosList().length == 0 || !lv.getRsPosList()[0].equals(cartEvent.getLocation())) {
                                    // Except red light, signal must get reset first
                                    if (signalspeed != 0) {
                                        // FIXME: If in 3 trains middle train disappears, back train will receive ALL green lights ((rs only, il is issue-free) r, 0 (front), g, 360 (back), g, 360 (back), ...)
                                        // Check if that location exists in any other train, then delete that record
                                        deleteOthersRs(lv, realsignloc);
                                    }
                                    int oldsignallimit = lv.getSignalLimit();
                                    // Set values and signal name
                                    lv.setSignalLimit(signalspeed);
                                    lv.setSafetySysType(l3[1].equals("atc") ? "atc" : "ats-p");
                                    signalmsg = signalName(l3[1]);
                                    if (signalmsg.isEmpty()) {
                                        signImproper(realsignloc, lv.getLd());
                                        break;
                                    }
                                    int shownspeed = signalspeed;
                                    // ATC signal and speed limit min value
                                    if (lv.getSafetySysType().equals("atc")) {
                                        shownspeed = Math.min(lv.getSignalLimit(), lv.getSpeedLimit());
                                    }
                                    String temp = shownspeed >= MAX_SPEED ? getLang("speedlimit_del") : shownspeed + " km/h";
                                    if (lv.getLd() != null && (!lv.getSafetySysType().equals("atc") || shownspeed != Math.min(oldsignallimit, lv.getSpeedLimit()))) {
                                        generalMsg(lv.getLd(), ChatColor.YELLOW, getLang("signal_set") + " " + signalmsg + ChatColor.GRAY + " " + temp);
                                    }
                                    // Update resettable sign
                                    shiftRs(lv, realsignloc);
                                    // Prevent non-resettable ATS Run caused by red light but without receiving warning
                                    if (signalspeed == 0 && lv.getLastSiSign() == null) {
                                        // Get real location or else cannot reset sign
                                        lv.setLastSiSign(realsignloc);
                                        lv.setLastSiSp(signalspeed);
                                    } else {
                                        updatePassedSignal(lv, realsignloc);
                                    }
                                }
                            }
                            // Train leaves, but in many ways (group leave, destroyed, etc), delete location from rsPosList and interlock
                            else if ((cartEvent.isAction(SignActionType.GROUP_LEAVE, SignActionType.REDSTONE_OFF) || !cartEvent.hasRailedMember() || !cartEvent.isPowered()) && lv.getRsPosList() != null && lv.getRsPosList().length > 0) {
                                SignalOrderPtnResult result = getSignalOrderPtnResult(lv);
                                // Make blocked section shorter by 1
                                lv.setRsOccupiedPos(Math.max(lv.getRsOccupiedPos() - 1, 0));
                                // Clear the redundant signal (length over halfptnlen)
                                Location[] oldlocreset = lv.getRsPosList();
                                int len = oldlocreset.length;
                                Location lastloc = oldlocreset[len - 1];
                                if (!lastloc.equals(realsignloc) && len > result.halfptnlen) {
                                    rsPosListRemoveShift(lv, lastloc);
                                }
                                // If location is in interlocking list, then remove location and shift list
                                iLListandOccupiedRemoveShift(lv, realsignloc, false);
                                // This signal has been updated when train touches the sign, so update next ones
                                Location[] oldloc = lv.getRsPosList();
                                for (int i1 = 1; i1 < oldloc.length; i1++) {
                                    // settable: Sign to be set
                                    Sign settable;
                                    try {
                                        Location oldloc2 = oldloc[i1];
                                        settable = getSignFromLoc(oldloc2);
                                        if (settable != null) {
                                            String defaultsi = settable.getLine(3).split(" ")[1];
                                            int defaultsp = parseInt(settable.getLine(3).split(" ")[2]);
                                            // Maximum is result.halfptnlen - 1, cannot exceed (else index not exist and value will be null)
                                            int minno = Math.min(result.halfptnlen - 1, Math.max(0, i1 - lv.getRsOccupiedPos()));
                                            // Check if new speed to be set is larger than default, if yes choose default instead
                                            String str = result.ptnsisp[minno] > defaultsp ? defaultsi + " " + defaultsp : result.ptnsisi[minno] + " " + result.ptnsisp[minno];
                                            Bukkit.getScheduler().runTaskLater(plugin, () -> updateSignalsIfChanged(oldloc2, "set " + str), 1);
                                        }
                                    } catch (Exception ignored) {
                                    }
                                }
                            }
                            break;
                        // Signal speed limit warn
                        case "warn":
                            if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartEvent.hasRailedMember() && cartEvent.isPowered()) {
                                String l4 = cartEvent.getLine(3);
                                signalSignWarn(lv, realsignloc, l4);
                            }
                            break;
                        case "interlock":
                            if (cartEvent.isAction(SignActionType.GROUP_ENTER, SignActionType.REDSTONE_ON) && cartEvent.hasRailedMember() && cartEvent.isPowered()) {
                                String l4 = cartEvent.getLine(3);
                                signalSignInterlock(lv, cartEvent.getLocation(), l3, l4);
                            }
                            break;
                        default:
                            signImproper(realsignloc, lv.getLd());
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
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "Signal sign");
            String[] s2 = e.getLine(2).split(" ");
            String[] s3 = e.getLine(3).split(" ");
            // Check signal name
            if (!checkType(e) && !s2[1].equals("del")) {
                generalMsg(p, ChatColor.RED, getLang("signal_typewrong"));
                generalMsg(p, ChatColor.RED, getLang("argwrong"));
                e.setCancelled(true);
            }
            // Check speed conditions
            if (s2[0].equals("set")) {
                int signalspeed = parseInt(s2[2]);
                if (limitSpeedIncorrect(p, signalspeed)) e.setCancelled(true);
            }
            // Check line 4 (coord) is int only
            switch (s2[0]) {
                case "warn":
                    getLocFromString(e.getLine(3), e.getLocation(), new double[3]);
                    opt.setDescription("set signal speed warning for train");
                    break;
                case "interlock":
                    if (s2.length == 3 && s2[2].equals("del")) {
                        opt.setDescription("delete last and previous interlock occupations for train");
                    } else if (s2.length == 3) {
                        parseInt(s2[2]);
                        opt.setDescription("set interlocking path for train with priority");
                    } else if (s2.length == 2) {
                        opt.setDescription("set interlocking path for train");
                    } else {
                        e.setCancelled(true);
                    }
                    getLocFromString(e.getLine(3), e.getLocation(), new double[3]);
                    break;
                case "set":
                    if (!isSignalType(s3[1].toLowerCase())) {
                        generalMsg(p, ChatColor.RED, getLang("signal_typewrong"));
                    }
                    int setSpeed = parseInt(s3[2]);
                    if (limitSpeedIncorrect(p, setSpeed)) e.setCancelled(true);
                    opt.setDescription("set signal speed limit for train");
                    break;
            }
            return opt.handle(p);
        } catch (Exception exception) {
            generalMsg(p, ChatColor.RED, getLang("signimproper"));
            e.setCancelled(true);
        }
        return true;
    }

    public static class SignalOrderPtnResult {
        public final int halfptnlen;
        public final String[] ptnsisi;
        public final int[] ptnsisp;
        public final boolean usesinglepattern;

        public SignalOrderPtnResult(int halfptnlen, String[] ptnsisi, int[] ptnsisp, boolean usesinglepattern) {
            this.halfptnlen = halfptnlen;
            this.ptnsisi = ptnsisi;
            this.ptnsisp = ptnsisp;
            this.usesinglepattern = usesinglepattern;
        }
    }
}