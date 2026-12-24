package me.fiveave.untenshi.driver;

import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.entity.Player;

import static me.fiveave.untenshi.Main.driver;
import static me.fiveave.untenshi.command.UtsCommand.getPConfig;

public class UtsDriver {

    private final Player p;
    private int points;
    private boolean playing;
    private boolean freemode;
    private boolean frozen;
    private boolean allowAtoUsage;
    private UtsVehicle lv;

    // Often shortened to "ld" (= listed driver)
    public UtsDriver(Player p, Boolean freemode, Boolean allowAtoUsage) {
        this.p = p;
        this.setPlaying(false);
        this.setFrozen(false);
        this.setAllowAtoUsage(allowAtoUsage);
        this.setFreemode(freemode);
        this.setPoints(30);
        this.setLv(null);
    }

    public static UtsDriver initDriver(Player p) {
        UtsDriver ld = driver.get(p);
        if (ld == null) {
            ld = new UtsDriver(p, getPConfig().getBoolean("players." + p.getUniqueId() + ".freemode"), getPConfig().getBoolean("players." + p.getUniqueId() + ".allowatousage"));
            driver.put(p, ld);
        }
        return ld;
    }

    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    public boolean isPlaying() {
        return playing;
    }

    public void setPlaying(boolean playing) {
        this.playing = playing;
    }

    public boolean isFreemode() {
        return freemode;
    }

    public void setFreemode(boolean freemode) {
        this.freemode = freemode;
    }

    public boolean isFrozen() {
        return frozen;
    }

    public void setFrozen(boolean frozen) {
        this.frozen = frozen;
    }

    public boolean isAllowAtoUsage() {
        return allowAtoUsage;
    }

    public void setAllowAtoUsage(boolean allowAtoUsage) {
        this.allowAtoUsage = allowAtoUsage;
    }

    public Player getP() {
        return p;
    }

    public UtsVehicle getLv() {
        return lv;
    }

    public void setLv(UtsVehicle lv) {
        this.lv = lv;
    }
}
