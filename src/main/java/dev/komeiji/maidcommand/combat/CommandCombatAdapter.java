package dev.komeiji.maidcommand.combat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.world.entity.LivingEntity;

/** Bridges a task to the maid's ATTACK_TARGET memory. All methods run on the server thread. */
public interface CommandCombatAdapter {
    /** Check task-specific readiness and reach without changing the maid's state. */
    boolean canParticipate(EntityMaid maid, LivingEntity target);

    /** Return false if this task does not accept player targets. */
    default boolean allowsPlayerTargets(EntityMaid maid) {
        return true;
    }

    /** Dispatch external target state after the service has set ATTACK_TARGET. */
    default void onAssigned(EntityMaid maid, LivingEntity target) {}

    /** Release only the external state created for the specified target. */
    default void onReleased(EntityMaid maid, LivingEntity target) {}
}
