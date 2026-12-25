package me.fiveave.untenshi.motion;

import com.bergerkiller.bukkit.common.math.Quaternion;
import com.bergerkiller.bukkit.tc.attachments.config.AttachmentModel;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.ChatColor;
import org.bukkit.Location;

import static me.fiveave.untenshi.Main.ONE_TICK_IN_S;
import static me.fiveave.untenshi.Main.getLang;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;

public class MotionPhysics {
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
