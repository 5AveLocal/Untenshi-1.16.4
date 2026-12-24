package me.fiveave.untenshi.vehicle;

import com.bergerkiller.bukkit.tc.CollisionMode;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartMember;
import com.bergerkiller.bukkit.tc.properties.TrainProperties;
import me.fiveave.untenshi.audio.TrainDataAudio;
import me.fiveave.untenshi.audio.TrainSoundController;
import me.fiveave.untenshi.driver.UtsDriver;
import me.fiveave.untenshi.motion.MotionController;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.Objects;
import java.util.Set;

import static me.fiveave.untenshi.Main.*;

public class UtsVehicle {
    private final TrainSoundController soundController;
    private double accel; // Acceleration from traindata.yml
    private double decel; // Deceleration from traindata.yml
    private double ebDecel; // EB Deceleration from traindata.yml
    private double speedDrop; // Natural speed drop rate
    private double currentPerTick; // Current change rate
    private double bcpPerTick; // Brake cylinder pressure change rate
    private double ebBcpPerTick; // EB brake cylinder pressure change rate
    private double current; // Electric current
    private double bcPressure; // Brake cylinder pressure
    private double speed; // Train speed
    private double atoSpeed; // ATO target speed
    private double doorOpen; // Door open status
    private double doorOpenSpeed; // Opening door speed (to reach 1 = open)
    private double doorCloseSpeed; // Closing door speed (to reach 0 = close)
    private double stopPosOffset; // Stop position offset (- to back, + to front)
    private double stopMargin; // Stop margin (default 1 m)
    private int[] speedSteps; // Speed steps for acceleration and deceleration
    private UtsDriver ld; // Driver
    private World savedWorld; // World
    private int mascon; // Master controller notch
    private int brake; // Brake handle notch
    private int speedLimit; // Speed limit
    private int signalLimit; // Signal speed limit
    private int atsForced; // ATS (ATC) forced status (-1: TrainCarts forced stop, 0: normal, 1: EB applied, 2: ATS Run)
    private int singlePSp; // Speed limit of single braking pattern for safety systems
    private int lastSiSp; // Speed limit of last recognized signal sign
    private int lastSpSp; // Speed limit of last recognized speed limit sign
    private Location stopOutput; // Redstone output position after stopping at station
    private int atoStopTime; // ATO stopping time at station
    /*  rs = "resettable sign" means signal signs that will be reset after train moves out of signal blocks
        New entries for rs are added after train passes a new signal, and old entries are removed when train at back occupies those positions
        il = "interlock" = interlocking
        New entries for il are first added into ilPosList for queue, then added into ilPosOccupied once path is clear,
        but ilPosList and ilPosOccupied will not be removed, until whole train passes the signal corresponding to them
        Diagram for "resettable sign" and interlocking positions
                   rs    ------>          il
        <--- ... 3 2 1 0 [Train] 0 1 2 3 ... --->
     */
    private int rsOccupiedPos; // Furthest occupied position in rsPosList
    private int ilPriority; // Priority for interlocking
    private Location stopPos; // Stop position at station
    private Location stopActionPos; // Stop action chest reference position at station
    private Location atoDest; // ATO target destination
    private Location singlePSign; // Location of single braking pattern for safety systems
    private Location lastSiSign; // Location of last recognized signal sign
    private Location lastSpSign; // Location of last recognized speed limit sign
    private Location lastIlChest; // Location of last recognized interlocking chest
    private Location[] rsPosList; // List of positions for "resettable sign"
    private Location[] ilPosList; // List of positions (including both in queue and occupied) for interlocking
    private Location[] ilPosOccupied; // Occupied positions for interlocking
    private String safetySysType; // Type of safety system (ATS-P / ATC)
    private String signalOrderPtn; // Signal order pattern
    private boolean reqStopping; // Stopping at station required
    private boolean overrun; // Overrun
    private boolean fixStopPos; // Fixing stop position needed
    private boolean staAccel; // In-station acceleration
    private boolean staEb; // In-station EB applications
    private int atspIng; // ATS-P (ATC) brake run (0: none, 1: B8, 2: EB)
    private boolean atspNear; // ATS-P (ATC) pattern near
    private boolean doorDirOpen; // Door opening
    private boolean doorConfirm; // Door open / close status confirmed
    private boolean atoPIsDirect; // ATO Pattern is Direct Pattern
    private boolean atoForceBrake; // ATO brake is forced
    private boolean atoForceSlopeBrake; // ATO brake on slope is forced
    private boolean atoAutoDep; // ATO auto departure after doors closed
    private boolean beingLogged; // Train being logged
    private boolean twoHandled; // Train is two-handled
    private boolean stopAutoOpen; // Auto door opening at stop
    private MinecartGroup train; // MinecartGroup of this UtsVehicle
    @SuppressWarnings("rawtypes")
    private MinecartMember driverSeat; // Cart belonging to driver seat
    private long ilEnterQueueTime; // Enter queue time for interlocking

    // Often shortened to "lv" (= listed vehicle)
    public UtsVehicle(MinecartGroup mg) {
        try {
            this.setTrain(mg);
            this.setSavedWorld(mg.getWorld());
            this.setDriverSeat(mg.head());
        } catch (Exception ignored) {
        }
        // TrainCarts settings
        TrainProperties tProp = mg.getProperties();
        tProp.setSlowingDown(false);
        tProp.setKeepChunksLoaded(true);
        tProp.setCollision(tProp.getCollision().cloneAndSetMiscMode(CollisionMode.CANCEL));
        tProp.setCollision(tProp.getCollision().cloneAndSetPlayerMode(CollisionMode.CANCEL));
        tProp.setPlayersEnter(false);
        tProp.setPlayersExit(false);
        // Set accel, decel and speedSteps
        // Init train
        // From trainData (if available)
        String seltrainname = "";
        Set<String> allTrains = Objects.requireNonNull(trainData.dataConfig.getConfigurationSection("trains")).getKeys(false);
        // Choose most suitable type
        for (String tname : allTrains) {
            // Override config accels
            if (mg.getProperties().getDisplayName().contains(tname) && tname.length() > seltrainname.length()) {
                seltrainname = tname;
            }
        }
        // Set as default if none
        if (seltrainname.isEmpty()) {
            seltrainname = "default";
        }
        double tempaccel = 0;
        double tempdecel = 0;
        double tempebdecel = 0;
        double tempcurrentpertick = 0;
        double tempbcppertick = 0;
        double tempebbcppertick = 0;
        double tempdooropenspeed = 0;
        double tempdoorclosespeed = 0;
        double tempstopposoffset = 0;
        int[] tempspeedsteps = new int[6];
        boolean twoHandled = false;
        String tDataInfo = "trains." + seltrainname;
        tempaccel = getDoubleIfExists(tDataInfo, ".accel", tempaccel);
        tempdecel = getDoubleIfExists(tDataInfo, ".decel", tempdecel);
        tempebdecel = getDoubleIfExists(tDataInfo, ".ebDecel", tempebdecel);
        tempcurrentpertick = getDoubleIfExists(tDataInfo, ".currentPerTick", tempcurrentpertick);
        tempbcppertick = getDoubleIfExists(tDataInfo, ".bcpPerTick", tempbcppertick);
        tempebbcppertick = getDoubleIfExists(tDataInfo, ".ebBcpPerTick", tempebbcppertick);
        tempdooropenspeed = getDoubleIfExists(tDataInfo, ".doorOpenSpeed", tempdooropenspeed);
        tempdoorclosespeed = getDoubleIfExists(tDataInfo, ".doorCloseSpeed", tempdoorclosespeed);
        tempstopposoffset = getDoubleIfExists(tDataInfo, ".stopPosOffset", tempstopposoffset);
        if (trainData.dataConfig.contains(tDataInfo + ".speeds") && trainData.dataConfig.getIntegerList(tDataInfo + ".speeds").size() == 6) {
            for (int i = 0; i < 6; i++) {
                tempspeedsteps[i] = trainData.dataConfig.getIntegerList(tDataInfo + ".speeds").get(i);
            }
        }
        if (trainData.dataConfig.contains(tDataInfo + ".twoHandled")) {
            twoHandled = trainData.dataConfig.getBoolean(tDataInfo + ".twoHandled");
        } else {
            trainData.dataConfig.set(tDataInfo + ".twoHandled", false);
            trainData.save();
        }
        this.setSpeedDrop(plugin.getConfig().getDouble("speeddroprate"));
        this.setAccel(tempaccel);
        this.setDecel(tempdecel);
        this.setEbDecel(tempebdecel);
        this.setSpeedSteps(tempspeedsteps);
        this.setCurrentPerTick(tempcurrentpertick);
        this.setBcpPerTick(tempbcppertick);
        this.setEbBcpPerTick(tempebbcppertick);
        this.setDoorOpenSpeed(tempdooropenspeed);
        this.setDoorCloseSpeed(tempdoorclosespeed);
        this.setStopPosOffset(tempstopposoffset);
        this.setTwoHandled(twoHandled);
        this.setSpeed(0.0);
        this.setSignalLimit(MAX_SPEED);
        this.setSpeedLimit(MAX_SPEED);
        this.setDoorOpen(0);
        this.setDoorDirOpen(false);
        this.setDoorConfirm(false);
        this.setFixStopPos(false);
        this.setStaEb(false);
        this.setStaAccel(false);
        this.setBrake(9);
        this.setMascon(0);
        this.setCurrent(0);
        this.setBcPressure(480);
        this.setAtspPing(0);
        this.setAtspNear(false);
        this.setOverrun(false);
        this.setSafetySysType("ats-p");
        this.setSignalOrderPtn("default");
        this.setReqStopping(false);
        this.setAtsForced(0);
        this.setAtoPIsDirect(false);
        this.setAtoForceBrake(false);
        this.setAtoForceSlopeBrake(false);
        this.setStopPos(null);
        this.setStopActionPos(null);
        this.setAtoSpeed(-1);
        this.setAtoDest(null);
        this.setAtoStopTime(-1);
        this.setSinglePSign(null);
        this.setLastSiSign(null);
        this.setLastSpSign(null);
        this.setSinglePSp(MAX_SPEED);
        this.setLastSiSp(MAX_SPEED);
        this.setLastSpSp(MAX_SPEED);
        this.setIlPosList(null);
        this.setIlPosOccupied(null);
        this.setIlEnterQueueTime(-1);
        this.setIlPriority(0);
        this.setBeingLogged(false);
        this.setRsOccupiedPos(-1);
        this.setAtoAutoDep(false);
        this.setLastIlChest(null);
        this.setStopAutoOpen(true);
        this.setStopMargin(1);
        this.soundController = new TrainSoundController(
                TrainDataAudio.getProfileByDisplayName(mg.getProperties().getDisplayName())
        );
    }

    private static double getDoubleIfExists(String tDataInfo, String x, double data) {
        if (trainData.dataConfig.contains(tDataInfo + x))
            data = trainData.dataConfig.getDouble(tDataInfo + x);
        return data;
    }

    public static void initVehicle(MinecartGroup mg) {
        // Untenshi section
        UtsVehicle lv = vehicle.get(mg);
        if (lv == null) {
            vehicle.put(mg, new UtsVehicle(mg));
            lv = vehicle.get(mg);
            MotionController.recursiveClockLv(lv);
        }
    }

    public TrainSoundController getSoundController() {
        return soundController;
    }

    public int getMascon() {
        return mascon;
    }

    public void setMascon(int mascon) {
        this.mascon = mascon;
    }

    public int getSpeedLimit() {
        return speedLimit;
    }

    public void setSpeedLimit(int speedLimit) {
        this.speedLimit = speedLimit;
    }

    public int getSignalLimit() {
        return signalLimit;
    }

    public void setSignalLimit(int signalLimit) {
        this.signalLimit = signalLimit;
    }

    // -1: TC intervention; 0: normal; 1: EB (ATO pause); 2: EB (SPAD)
    public int getAtsForced() {
        return atsForced;
    }

    public void setAtsForced(int atsForced) {
        this.atsForced = atsForced;
    }

    public int getLastSiSp() {
        return lastSiSp;
    }

    public void setLastSiSp(int lastSiSp) {
        this.lastSiSp = lastSiSp;
    }

    public int getLastSpSp() {
        return lastSpSp;
    }

    public void setLastSpSp(int lastSpSp) {
        this.lastSpSp = lastSpSp;
    }

    public double getDoorOpen() {
        return doorOpen;
    }

    public void setDoorOpen(double doorOpen) {
        this.doorOpen = doorOpen;
    }

    public Location getStopOutput() {
        return stopOutput;
    }

    public void setStopOutput(Location stopOutput) {
        this.stopOutput = stopOutput;
    }

    public Location getAtoDest() {
        return atoDest;
    }

    public void setAtoDest(Location atoDest) {
        this.atoDest = atoDest;
    }

    public int getAtoStopTime() {
        return atoStopTime;
    }

    public void setAtoStopTime(int atoStopTime) {
        this.atoStopTime = atoStopTime;
    }

    public double getCurrent() {
        return current;
    }

    public void setCurrent(double current) {
        this.current = current;
    }

    public double getSpeed() {
        return speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }

    public double getAtoSpeed() {
        return atoSpeed;
    }

    public void setAtoSpeed(double atoSpeed) {
        this.atoSpeed = atoSpeed;
    }

    public Location getStopPos() {
        return stopPos;
    }

    public void setStopPos(Location stopPos) {
        this.stopPos = stopPos;
    }

    public Location getLastSiSign() {
        return lastSiSign;
    }

    public void setLastSiSign(Location lastSiSign) {
        this.lastSiSign = lastSiSign;
    }

    public Location getLastSpSign() {
        return lastSpSign;
    }

    public void setLastSpSign(Location lastSpSign) {
        this.lastSpSign = lastSpSign;
    }

    public Location[] getRsPosList() {
        return rsPosList;
    }

    public void setRsPosList(Location[] rsPosList) {
        this.rsPosList = rsPosList;
    }

    public String getSafetySysType() {
        return safetySysType;
    }

    public void setSafetySysType(String safetySysType) {
        this.safetySysType = safetySysType;
    }

    public String getSignalOrderPtn() {
        return signalOrderPtn;
    }

    public void setSignalOrderPtn(String signalOrderPtn) {
        this.signalOrderPtn = signalOrderPtn;
    }

    public boolean isReqStopping() {
        return reqStopping;
    }

    public void setReqStopping(boolean reqStopping) {
        this.reqStopping = reqStopping;
    }

    public boolean isOverrun() {
        return overrun;
    }

    public void setOverrun(boolean overrun) {
        this.overrun = overrun;
    }

    public boolean isFixStopPos() {
        return fixStopPos;
    }

    public void setFixStopPos(boolean fixStopPos) {
        this.fixStopPos = fixStopPos;
    }

    public boolean isStaAccel() {
        return staAccel;
    }

    public void setStaAccel(boolean staAccel) {
        this.staAccel = staAccel;
    }

    public boolean isStaEb() {
        return staEb;
    }

    public void setStaEb(boolean staEb) {
        this.staEb = staEb;
    }

    // ATS-P or ATC Pattern run, 0: none, 1: B8, 2: EB
    public int getAtspPing() {
        return atspIng;
    }

    public void setAtspPing(int atspIng) {
        this.atspIng = atspIng;
    }

    // ATS-P or ATC Pattern near
    public boolean isAtspNear() {
        return atspNear;
    }

    public void setAtspNear(boolean atspNear) {
        this.atspNear = atspNear;
    }

    public boolean isDoorDirOpen() {
        return doorDirOpen;
    }

    public void setDoorDirOpen(boolean doorDirOpen) {
        this.doorDirOpen = doorDirOpen;
    }

    public boolean isDoorConfirm() {
        return doorConfirm;
    }

    public void setDoorConfirm(boolean doorConfirm) {
        this.doorConfirm = doorConfirm;
    }

    public boolean isAtoPIsDirect() {
        return atoPIsDirect;
    }

    public void setAtoPIsDirect(boolean atoPIsDirect) {
        this.atoPIsDirect = atoPIsDirect;
    }

    public boolean isAtoForceBrake() {
        return atoForceBrake;
    }

    public void setAtoForceBrake(boolean atoForceBrake) {
        this.atoForceBrake = atoForceBrake;
    }

    public MinecartGroup getTrain() {
        return train;
    }

    public void setTrain(MinecartGroup train) {
        this.train = train;
    }

    public Location[] getIlPosList() {
        return ilPosList;
    }

    public void setIlPosList(Location[] ilPosList) {
        this.ilPosList = ilPosList;
    }

    public long getIlEnterQueueTime() {
        return ilEnterQueueTime;
    }

    public void setIlEnterQueueTime(long ilEnterQueueTime) {
        this.ilEnterQueueTime = ilEnterQueueTime;
    }

    public Location[] getIlPosOccupied() {
        return ilPosOccupied;
    }

    public void setIlPosOccupied(Location[] ilPosOccupied) {
        this.ilPosOccupied = ilPosOccupied;
    }

    public UtsDriver getLd() {
        return ld;
    }

    public void setLd(UtsDriver ld) {
        this.ld = ld;
    }

    public World getSavedWorld() {
        return savedWorld;
    }

    public void setSavedWorld(World savedWorld) {
        this.savedWorld = savedWorld;
    }

    @SuppressWarnings("rawtypes")
    public MinecartMember getDriverSeat() {
        return driverSeat;
    }

    @SuppressWarnings("rawtypes")
    public void setDriverSeat(MinecartMember driverSeat) {
        this.driverSeat = driverSeat;
    }

    public int getIlPriority() {
        return ilPriority;
    }

    public void setIlPriority(int ilPriority) {
        this.ilPriority = ilPriority;
    }

    public boolean isBeingLogged() {
        return beingLogged;
    }

    public void setBeingLogged(boolean beingLogged) {
        this.beingLogged = beingLogged;
    }

    public double getAccel() {
        return accel;
    }

    public void setAccel(double accel) {
        this.accel = accel;
    }

    public double getDecel() {
        return decel;
    }

    public void setDecel(double decel) {
        this.decel = decel;
    }

    public double getEbDecel() {
        return ebDecel;
    }

    public void setEbDecel(double ebDecel) {
        this.ebDecel = ebDecel;
    }

    public int[] getSpeedSteps() {
        return speedSteps;
    }

    public void setSpeedSteps(int[] speedSteps) {
        this.speedSteps = speedSteps;
    }

    public double getSpeedDrop() {
        return speedDrop;
    }

    public void setSpeedDrop(double speedDrop) {
        this.speedDrop = speedDrop;
    }

    public int getRsOccupiedPos() {
        return rsOccupiedPos;
    }

    public void setRsOccupiedPos(int rsOccupiedPos) {
        this.rsOccupiedPos = rsOccupiedPos;
    }

    public boolean isAtoAutoDep() {
        return atoAutoDep;
    }

    public void setAtoAutoDep(boolean atoAutoDep) {
        this.atoAutoDep = atoAutoDep;
    }

    public double getBcPressure() {
        return bcPressure;
    }

    public void setBcPressure(double bcPressure) {
        this.bcPressure = bcPressure;
    }

    public int getBrake() {
        return brake;
    }

    public void setBrake(int brake) {
        this.brake = brake;
    }

    public boolean isTwoHandled() {
        return twoHandled;
    }

    public void setTwoHandled(boolean twoHandled) {
        this.twoHandled = twoHandled;
    }

    public boolean isAtoForceSlopeBrake() {
        return atoForceSlopeBrake;
    }

    public void setAtoForceSlopeBrake(boolean atoForceSlopeBrake) {
        this.atoForceSlopeBrake = atoForceSlopeBrake;
    }

    public Location getStopActionPos() {
        return stopActionPos;
    }

    public void setStopActionPos(Location stopActionPos) {
        this.stopActionPos = stopActionPos;
    }

    public Location getLastIlChest() {
        return lastIlChest;
    }

    public void setLastIlChest(Location lastIlChest) {
        this.lastIlChest = lastIlChest;
    }

    public double getCurrentPerTick() {
        return currentPerTick;
    }

    public void setCurrentPerTick(double currentPerTick) {
        this.currentPerTick = currentPerTick;
    }

    public double getBcpPerTick() {
        return bcpPerTick;
    }

    public void setBcpPerTick(double bcpPerTick) {
        this.bcpPerTick = bcpPerTick;
    }

    public double getEbBcpPerTick() {
        return ebBcpPerTick;
    }

    public void setEbBcpPerTick(double ebBcpPerTick) {
        this.ebBcpPerTick = ebBcpPerTick;
    }

    public double getDoorCloseSpeed() {
        return doorCloseSpeed;
    }

    public void setDoorCloseSpeed(double doorCloseSpeed) {
        this.doorCloseSpeed = doorCloseSpeed;
    }

    public double getDoorOpenSpeed() {
        return doorOpenSpeed;
    }

    public void setDoorOpenSpeed(double doorOpenSpeed) {
        this.doorOpenSpeed = doorOpenSpeed;
    }

    public boolean isStopAutoOpen() {
        return stopAutoOpen;
    }

    public void setStopAutoOpen(boolean stopAutoOpen) {
        this.stopAutoOpen = stopAutoOpen;
    }

    public double getStopPosOffset() {
        return stopPosOffset;
    }

    public void setStopPosOffset(double stopPosOffset) {
        this.stopPosOffset = stopPosOffset;
    }

    public double getStopMargin() {
        return stopMargin;
    }

    public void setStopMargin(double stopMargin) {
        this.stopMargin = stopMargin;
    }

    public int getSinglePSp() {
        return singlePSp;
    }

    public void setSinglePSp(int singlePSp) {
        this.singlePSp = singlePSp;
    }

    public Location getSinglePSign() {
        return singlePSign;
    }

    public void setSinglePSign(Location singlePSign) {
        this.singlePSign = singlePSign;
    }
}
