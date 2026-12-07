package dev.komeiji.maidcommand.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import dev.komeiji.maidcommand.server.CommandService;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityMaid.class, remap = false)
abstract class EntityMaidMixin {
    @Inject(method = "teleportToOwner(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"))
    private void maidCommand$observeReturn(LivingEntity owner, CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValue()) CommandService.onReturnedToOwner((EntityMaid) (Object) this, owner);
    }
}
