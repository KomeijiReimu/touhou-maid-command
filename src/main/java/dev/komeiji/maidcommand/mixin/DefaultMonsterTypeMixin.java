package dev.komeiji.maidcommand.mixin;

import com.github.tartaricacid.touhoulittlemaid.entity.misc.DefaultMonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.misc.MonsterType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.komeiji.maidcommand.combat.CombatSupport;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DefaultMonsterType.class, remap = false)
abstract class DefaultMonsterTypeMixin {
    @ModifyReturnValue(method = "canAttack", at = @At("RETURN"))
    private static boolean maidCommand$allowOrderedTarget(boolean allowed, EntityMaid maid, LivingEntity target, MonsterType type) {
        return allowed || (type == MonsterType.FRIENDLY || type == MonsterType.NEUTRAL)
                && CombatSupport.isOrderedTarget(maid, target);
    }
}
