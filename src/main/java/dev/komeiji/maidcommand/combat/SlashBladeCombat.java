package dev.komeiji.maidcommand.combat;

import com.github.tartaricacid.touhoulittlemaid.compat.slashblade.SlashBladeCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mods.flammpfeil.slashblade.SlashBladeConfig;
import mods.flammpfeil.slashblade.capability.slashblade.BladeRuntimeStateData;
import mods.flammpfeil.slashblade.capability.slashblade.SlashBladeDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

/** Reached only with SlashBlade installed. No attack, range, damage or victim list is replaced. */
public final class SlashBladeCombat {
    private static final ResourceLocation UBW = ResourceLocation.fromNamespaceAndPath("sbr_core", "unlimited_blade_works");
    private static final ThreadLocal<Projectile> ACTING_EFFECT = new ThreadLocal<>();

    private SlashBladeCombat() {}

    public interface LaunchedBlade { BladeQuery maidCommand$aim(); }

    static boolean pvpEnabled() { return SlashBladeConfig.PVP_ENABLE.get(); }
    static boolean isBlade(EntityMaid maid) { return SlashBladeCompat.isSlashBladeItem(maid.getMainHandItem()); }
    static int rawLockId(ItemStack blade) {
        return blade.getOrDefault(SlashBladeDataComponents.BLADE_RUNTIME_STATE.get(), BladeRuntimeStateData.DEFAULT).targetEntityId();
    }

    public static boolean isHostileCandidate(LivingEntity candidate) {
        var query = BladeQuery.current();
        return query != null && candidate == query.target();
    }

    public static BladeQuery capture(Entity shooter) {
        if (shooter == null || !(shooter.level() instanceof ServerLevel level)) return null;
        // JudgementCut creates child slashes with just the original shooter. Keep its launch aim.
        var effect = ACTING_EFFECT.get();
        if (effect != null && effect.getOwner() == shooter) return ((LaunchedBlade) effect).maidCommand$aim();
        if (!CombatSupport.hasOrders()) return null;
        LivingEntity target;
        if (shooter instanceof EntityMaid maid) target = CombatSupport.currentTarget(maid);
        else if (shooter instanceof OwnableEntity proxy && BuiltInRegistries.ENTITY_TYPE.getKey(shooter.getType()).equals(UBW)
                && proxy.getOwnerUUID() != null && level.getEntity(proxy.getOwnerUUID()) instanceof EntityMaid maid) {
            target = CombatSupport.currentTarget(maid);
        } else return null;
        return target == null ? null : new BladeQuery(shooter, target);
    }

    public static void duringEffect(Projectile effect, Operation<Void> tick) {
        // SlashEffect's melee branch supplies only the shooter to TargetSelector.
        if (((LaunchedBlade) effect).maidCommand$aim() == null && (!(effect.level() instanceof ServerLevel)
                || !CombatSupport.hasOrders() || !(effect.getOwner() instanceof OwnableEntity))) {
            tick.call();
            return;
        }
        var previous = ACTING_EFFECT.get();
        ACTING_EFFECT.set(effect);
        try { tick.call(); }
        finally { if (previous == null) ACTING_EFFECT.remove(); else ACTING_EFFECT.set(previous); }
    }

    public static <T> T nativeQuery(Entity source, Operation<T> query, Object... args) {
        var effect = ACTING_EFFECT.get();
        if (effect != null && effect.getOwner() == source) source = effect;
        BladeQuery aim;
        if (source instanceof LaunchedBlade blade && source instanceof Projectile shot) {
            aim = blade.maidCommand$aim();
            // A loaded or reassigned shot gets native selection only, not the current maid order.
            if (aim != null || source.level() instanceof ServerLevel && CombatSupport.hasOrders()) {
                var owner = shot.getOwner();
                if (aim == null || aim.shooter() != owner) {
                    aim = owner instanceof EntityMaid maid && CombatSupport.currentTarget(maid) != null ? new BladeQuery(maid, null) : null;
                }
            }
        } else aim = capture(source);
        return BladeQuery.run(aim, query, args);
    }
}
