package me.fiveave.untenshi.sign;

import com.bergerkiller.bukkit.tc.events.SignActionEvent;
import com.bergerkiller.bukkit.tc.events.SignChangeActionEvent;
import com.bergerkiller.bukkit.tc.signactions.SignAction;
import com.bergerkiller.bukkit.tc.signactions.SignActionType;
import com.bergerkiller.bukkit.tc.utils.SignBuildOptions;
import org.bukkit.ChatColor;

import static me.fiveave.untenshi.Main.*;
import static me.fiveave.untenshi.command.UtsCommand.generalMsg;

public class UtsTrainSign extends SignAction {

    @Override
    public boolean match(SignActionEvent info) {
        return info.isType("utstrain");
    }

    @Override
    public void execute(SignActionEvent cartEvent) {
        if (cartEvent.hasRailedMember() && cartEvent.isPowered()) {
            cartEvent.setLevers(vehicle.get(cartEvent.getGroup()) != null);
            if (cartEvent.isAction(SignActionType.GROUP_LEAVE)) {
                cartEvent.setLevers(false);
            }
        } else {
            cartEvent.setLevers(false);
        }
    }

    @Override
    public boolean build(SignChangeActionEvent e) {
        if (noSignPerm(e)) return true;
        try {
            SignBuildOptions opt = SignBuildOptions.create().setName(ChatColor.GOLD + "Untenshi Train Detector");
            opt.setDescription("detect if the train is a Untenshi train");
            return opt.handle(e.getPlayer());
        } catch (Exception exception) {
            generalMsg(e.getPlayer(), ChatColor.RED, getLang("signimproper"));
            e.setCancelled(true);
        }
        return true;
    }
}