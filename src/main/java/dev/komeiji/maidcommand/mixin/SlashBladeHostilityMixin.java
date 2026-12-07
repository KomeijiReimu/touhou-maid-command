package dev.komeiji.maidcommand.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.komeiji.maidcommand.combat.SlashBladeCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.util.TargetSelector$AttackablePredicate", remap = false)
abstract class SlashBladeHostilityMixin {
    @Definition(id = "Enemy", type = Enemy.class)
    @Expression("? instanceof Enemy")
    @ModifyExpressionValue(method = "test(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean maidCommand$hostility(boolean hostile, LivingEntity candidate) {
        return hostile || SlashBladeCombat.isHostileCandidate(candidate);
    }
}
