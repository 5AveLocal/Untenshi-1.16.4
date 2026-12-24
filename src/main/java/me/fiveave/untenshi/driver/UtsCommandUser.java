package me.fiveave.untenshi.driver;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import static me.fiveave.untenshi.Main.cmdUser;

public class UtsCommandUser {

    private final Player p;
    private Location signLoc;
    private String signType;
    private String signDir;
    private boolean signPlacing;

    public UtsCommandUser(Player p) {
        this.p = p;
    }

    public static void initCmdUser(Player p) {
        UtsCommandUser cu = new UtsCommandUser(p);
        cmdUser.putIfAbsent(p, cu);
    }

    public Player getP() {
        return p;
    }

    public Location getSignLoc() {
        return signLoc;
    }

    public void setSignLoc(Location signLoc) {
        this.signLoc = signLoc;
    }

    public String getSignType() {
        return signType;
    }

    public void setSignType(String signType) {
        this.signType = signType;
    }

    public String getSignDir() {
        return signDir;
    }

    public void setSignDir(String signDir) {
        this.signDir = signDir;
    }

    public boolean isSignPlacing() {
        return signPlacing;
    }

    public void setSignPlacing(boolean signPlacing) {
        this.signPlacing = signPlacing;
    }
}
