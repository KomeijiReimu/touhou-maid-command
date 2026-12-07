package dev.komeiji.maidcommand.mixin;

import dev.komeiji.maidcommand.combat.BladeQuery;
import dev.komeiji.maidcommand.combat.SlashBladeCombat;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.entity.Projectile", remap = false)
abstract class SlashBladeProjectileMixin implements SlashBladeCombat.LaunchedBlade {
    @Unique private BladeQuery maidCommand$launchAim;
    @Unique private boolean maidCommand$launched;

    @Inject(method = "setOwner", at = @At("RETURN"))
    private void maidCommand$captureFirstShooter(Entity owner, CallbackInfo ci) {
        if (!maidCommand$launched && owner != null) {
            maidCommand$launched = true;
            maidCommand$launchAim = SlashBladeCombat.capture(owner);
        }
    }

    @Override public BladeQuery maidCommand$aim() { return maidCommand$launchAim; }
}
