package me.fiveave.untenshi.audio;

import me.fiveave.untenshi.vehicle.UtsVehicle;
import org.bukkit.Sound;

public class Sounds {
    public static void trainSound(UtsVehicle lv, String type) {
        if (lv.getTrain() != null) {
            // Divide by at least 32
            double cartLen = lv.getTrain().head().getProperties().getModel().getCartLength();
            switch (type) {
                case "brake_apply":
                    lv.getTrain().forEach(mm -> lv.getSavedWorld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_REDSTONE_TORCH_BURNOUT, (float) cartLen / 80, 0.75f));
                    break;
                case "brake_release":
                    lv.getTrain().forEach(mm -> lv.getSavedWorld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_REDSTONE_TORCH_BURNOUT, (float) cartLen / 80, 1.5f));
                    break;
                case "accel_on":
                    lv.getTrain().forEach(mm -> lv.getSavedWorld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_PISTON_EXTEND, (float) cartLen / 160, 2f));
                    break;
                case "accel_off":
                    lv.getTrain().forEach(mm -> lv.getSavedWorld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_PISTON_CONTRACT, (float) cartLen / 160, 2f));
                    break;
                case "mascon":
                    if (lv.getLd() != null) {
                        lv.getLd().getP().playSound(lv.getLd().getP().getLocation(), Sound.BLOCK_WOOD_PLACE, 0.5f, 1.5f);
                    }
                    break;
                case "ebbutton":
                    if (lv.getLd() != null) {
                        lv.getLd().getP().playSound(lv.getLd().getP().getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE, 0.5f, 0.75f);
                    }
                    break;
                case "sblever":
                    if (lv.getLd() != null) {
                        lv.getLd().getP().playSound(lv.getLd().getP().getLocation(), Sound.BLOCK_FENCE_GATE_CLOSE, 0.5f, 1.25f);
                    }
                    break;
                case "doorbutton":
                    if (lv.getLd() != null) {
                        lv.getLd().getP().playSound(lv.getLd().getP().getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE, 0.5f, 1.5f);
                    }
                    break;
                case "hornpedal":
                    if (lv.getLd() != null) {
                        lv.getSavedWorld().playSound(lv.getDriverSeat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 2f);
                        lv.getSavedWorld().playSound(lv.getDriverSeat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 1.925f);
                        lv.getSavedWorld().playSound(lv.getDriverSeat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 1.875f);
                    }
                    break;
            }
        }
    }
}
