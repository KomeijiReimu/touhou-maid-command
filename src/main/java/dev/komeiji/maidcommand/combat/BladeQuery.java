package dev.komeiji.maidcommand.combat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** The single candidate seen by SlashBlade's native selector and its nested maid.canAttack call. */
public record BladeQuery(Entity shooter, LivingEntity target) {
    private static final ThreadLocal<BladeQuery> CURRENT = new ThreadLocal<>();

    public static BladeQuery current() { return CURRENT.get(); }

    static <T> T run(BladeQuery aim, Operation<T> original, Object... args) {
        var previous = CURRENT.get();
        if (aim == previous) return original.call(args);
        CURRENT.set(aim);
        try {
            return original.call(args);
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
}
