package dev.komeiji.maidcommand.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.komeiji.maidcommand.combat.CombatSupport;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.mrqx.slashblade.maidpower.entity.ai.MaidSlashBladeAttack", remap = false)
abstract class MaidBladeLockMixin {
    // The compiler numbers the lambdas; only the attack's single blade-lock write belongs here.
    @WrapOperation(method = "name=/^lambda\\$handleAttack\\$[0-9]+$/",
            at = @At(value = "INVOKE", target = "Lmods/flammpfeil/slashblade/capability/slashblade/ISlashBladeState;setTargetEntityId(Lnet/minecraft/world/entity/Entity;)V"),
            require = 1, allow = 1)
    private static void maidCommand$recordWrittenLock(ISlashBladeState state, Entity target, Operation<Void> original,
                                                       @Local(argsOnly = true, index = 0) EntityMaid maid) {
        if (!(target instanceof LivingEntity living && CombatSupport.useTemporaryBladeLock(maid, living, state.getTargetEntityId()))) {
            original.call(state, target);
        }
    }
}
