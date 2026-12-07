package dev.komeiji.maidcommand.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.komeiji.maidcommand.combat.SlashBladeCombat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import java.util.List;

@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.util.TargetSelector", remap = false)
abstract class SlashBladeTargetsMixin {
    @WrapMethod(method = "getTargettableEntitiesWithinAABB(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/AABB;D)Ljava/util/List;")
    private static List<Entity> maidCommand$meleeTargets(Level level, LivingEntity attacker, AABB box, double reach,
                                                         Operation<List<Entity>> original) {
        return SlashBladeCombat.nativeQuery(attacker, original, level, attacker, box, reach);
    }

    @WrapMethod(method = "getTargettableEntitiesWithinAABB(Lnet/minecraft/world/level/Level;DLnet/minecraft/world/entity/Entity;)Ljava/util/List;")
    private static List<Entity> maidCommand$effectTargets(Level level, double reach, Entity effect,
                                                          Operation<List<Entity>> original) {
        return SlashBladeCombat.nativeQuery(effect, original, level, reach, effect);
    }
}
