package dev.komeiji.maidcommand.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.komeiji.maidcommand.combat.SlashBladeCombat;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {"mods.flammpfeil.slashblade.entity.EntitySlashEffect", "mods.flammpfeil.slashblade.entity.EntityJudgementCut",
        "net.mrqx.sbr_core.entity.EntityAdvanceSlashEffect"}, remap = false)
abstract class SlashBladeEffectMixin {
    @WrapMethod(method = "tick")
    private void maidCommand$trackEffect(Operation<Void> original) {
        SlashBladeCombat.duringEffect((Projectile) (Object) this, original);
    }
}
