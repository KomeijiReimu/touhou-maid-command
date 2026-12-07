package dev.komeiji.maidcommand.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.komeiji.maidcommand.combat.CombatSupport;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = IAttackTask.class, remap = false)
interface AttackTaskMixin {
    @Definition(id = "Player", type = Player.class)
    @Expression("? instanceof Player")
    @ModifyExpressionValue(method = "canAttack", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean maidCommand$orderedPlayer(boolean isPlayer, EntityMaid maid, LivingEntity candidate) {
        return isPlayer && !CombatSupport.isOrderedTarget(maid, candidate);
    }
}
