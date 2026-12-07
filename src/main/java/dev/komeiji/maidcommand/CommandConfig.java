package dev.komeiji.maidcommand;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModLoadingException;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.slf4j.Logger;

public final class CommandConfig {
    public static final double MIN_SELECTION_RANGE = 3.0;
    public static final double MAX_SELECTION_RANGE = 64.0;

    static final ModConfigSpec SPEC;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ModConfigSpec.BooleanValue PLAYER_TARGETS;
    private static final ModConfigSpec.DoubleValue SELECTION_RANGE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        PLAYER_TARGETS = builder.define("allowPlayerTargets", false);
        SELECTION_RANGE = builder.defineInRange("selectionRange", 24.0, MIN_SELECTION_RANGE, MAX_SELECTION_RANGE);
        SPEC = builder.build();
    }

    private CommandConfig() {}

    public static boolean allowPlayerTargets() {
        return PLAYER_TARGETS.get();
    }

    public static double selectionRange() {
        return SELECTION_RANGE.get();
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static boolean saveSettings(boolean allowPlayerTargets, double selectionRange) {
        boolean previousPlayerTargets = PLAYER_TARGETS.getRaw();
        double previousSelectionRange = SELECTION_RANGE.getRaw();
        if (previousPlayerTargets == allowPlayerTargets && previousSelectionRange == selectionRange) {
            return true;
        }

        PLAYER_TARGETS.set(allowPlayerTargets);
        SELECTION_RANGE.set(selectionRange);
        try {
            SPEC.save();
            return true;
        } catch (ModLoadingException exception) {
            // FML writes the file before notifying reload listeners. Keep memory consistent with disk.
            LOGGER.error("Maid Command settings were written but the config reload event failed", exception);
            return true;
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to save Maid Command settings", exception);
            PLAYER_TARGETS.set(previousPlayerTargets);
            SELECTION_RANGE.set(previousSelectionRange);
        }
        return false;
    }
}
