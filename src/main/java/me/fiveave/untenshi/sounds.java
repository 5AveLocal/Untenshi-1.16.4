package me.fiveave.untenshi;

import org.bukkit.Sound;

public class sounds {
    static void trainSound(utsvehicle lv, String type) {
        if (lv.getTrain() != null) {
            // Divide by at least 32
            double cartlen = lv.getTrain().head().getProperties().getModel().getCartLength();
            switch (type) {
                case "brake_apply":
                    lv.getTrain().forEach(mm -> lv.getSavedworld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_REDSTONE_TORCH_BURNOUT, (float) cartlen / 80, 0.75f));
                    break;
                case "brake_release":
                    lv.getTrain().forEach(mm -> lv.getSavedworld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_REDSTONE_TORCH_BURNOUT, (float) cartlen / 80, 1.5f));
                    break;
                case "accel_on":
                    lv.getTrain().forEach(mm -> lv.getSavedworld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_PISTON_EXTEND, (float) cartlen / 160, 2f));
                    break;
                case "accel_off":
                    lv.getTrain().forEach(mm -> lv.getSavedworld().playSound(mm.getEntity().getLocation(), Sound.BLOCK_PISTON_CONTRACT, (float) cartlen / 160, 2f));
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
                        lv.getSavedworld().playSound(lv.getDriverseat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 2f);
                        lv.getSavedworld().playSound(lv.getDriverseat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 1.925f);
                        lv.getSavedworld().playSound(lv.getDriverseat().getEntity().getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 10f, 1.875f);
                    }
                    break;
            }
        }

    }
}
