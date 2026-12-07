package dev.komeiji.maidcommand.mixin;

import dev.komeiji.maidcommand.combat.CombatSupport;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess$ComponentBackedState", remap = false)
abstract class SlashBladeRuntimeLockMixin implements ISlashBladeState {
    @Shadow @Final private ItemStack stack;

    // The upstream interface uses the raw ID to serialize the blade. Override only
    // the gameplay lookup, so copies, saves and transfers always retain the native lock.
    @Override
    public Entity getTargetEntity(Level level) {
        return CombatSupport.resolveBladeTarget(stack, level, ISlashBladeState.super.getTargetEntity(level));
    }
}
