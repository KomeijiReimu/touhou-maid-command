package dev.komeiji.maidcommand.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.komeiji.maidcommand.combat.CombatSupport;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityDanmaku.class, remap = false)
abstract class EntityDanmakuMixin {
    @Unique private Player maidCommand$aim;

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("RETURN"))
    private void maidCommand$captureAim(Level level, LivingEntity thrower, CallbackInfo ci) {
        if (thrower instanceof EntityMaid maid && CombatSupport.currentTarget(maid) instanceof Player player) maidCommand$aim = player;
    }

    @Definition(id = "Player", type = Player.class)
    @Expression("? instanceof Player")
    @ModifyExpressionValue(method = "onHitEntity", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean maidCommand$allowOrderedImpact(boolean blockPlayerHit, EntityHitResult hit) {
        return blockPlayerHit && hit.getEntity() != maidCommand$aim;
    }
}
