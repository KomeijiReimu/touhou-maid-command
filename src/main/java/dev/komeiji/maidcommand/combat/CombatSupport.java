package dev.komeiji.maidcommand.combat;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.compat.gun.common.GunCommonUtil;
import com.github.tartaricacid.touhoulittlemaid.compat.gun.common.task.TaskGunAttack;
import com.github.tartaricacid.touhoulittlemaid.compat.kubejs.register.task.MeleeTaskJS;
import com.github.tartaricacid.touhoulittlemaid.compat.kubejs.register.task.RangedAttackTaskJS;
import com.github.tartaricacid.touhoulittlemaid.config.subconfig.MaidConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskBowAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskCrossBowAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskDanmakuAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskFeedAnimal;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskTridentAttack;
import com.github.tartaricacid.touhoulittlemaid.init.InitEntities;
import com.github.tartaricacid.touhoulittlemaid.util.ItemsUtil;
import dev.komeiji.maidcommand.CommandConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import net.mrqx.slashblade.maidpower.task.TaskSlashBlade;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class CombatSupport {
    private static final String TRUE_POWER_ID = "true_power_of_maid";
    private static final ResourceLocation SLASH_BLADE_TASK = ResourceLocation.fromNamespaceAndPath(TRUE_POWER_ID, "slashblade_attack");
    private static final Map<ResourceLocation, CommandCombatAdapter> ADAPTERS = new ConcurrentHashMap<>();
    private static final Map<EntityMaid, Grant> ACTIVE = new HashMap<>();
    private static final Map<ItemStack, Grant> BLADE_LOCKS = new IdentityHashMap<>();
    private static final ThreadLocal<Grant> PROBE = new ThreadLocal<>();

    private CombatSupport() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerStoppedEvent event) -> {
            ACTIVE.clear();
            BLADE_LOCKS.clear();
        });
    }

    /** Call during mod setup for a custom attack task that needs an explicit bridge. */
    public static void registerAdapter(ResourceLocation taskId, CommandCombatAdapter adapter) {
        if (ADAPTERS.putIfAbsent(taskId, Objects.requireNonNull(adapter)) != null) {
            throw new IllegalArgumentException("Duplicate command combat adapter: " + taskId);
        }
    }

    public static boolean isCombatTask(EntityMaid maid) {
        var task = maid.getTask();
        return ADAPTERS.containsKey(task.getUid()) || task instanceof IAttackTask && !(task instanceof TaskFeedAnimal);
    }

    public enum Participation { READY, TOO_FAR, UNAVAILABLE }

    public static Participation participation(EntityMaid maid, LivingEntity target) {
        var task = maid.getTask();
        var brain = maid.getBrain();
        boolean ridingWork = brain.isActive(InitEntities.RIDE_WORK.get());
        if (maid.isNoAi() || maid.guiOpening || maid.isSleeping() || maid.isMaidInSittingPose()
                || maid.isLeashed() || maid.getScheduleDetail() != Activity.WORK || !task.isEnable(maid)
                || !ridingWork && !brain.isActive(Activity.WORK)) {
            return Participation.UNAVAILABLE;
        }
        var adapter = ADAPTERS.get(task.getUid());
        if (adapter != null) return adapter.canParticipate(maid, target) ? Participation.READY : Participation.UNAVAILABLE;
        if (task instanceof TaskGunAttack gun) {
            if (!(ridingWork ? GunCommonUtil.canStartAttacking(maid) : gun.isWeapon(maid, maid.getMainHandItem()))) {
                return Participation.UNAVAILABLE;
            }
            return maid.distanceTo(target) <= task.searchRadius(maid) ? Participation.READY : Participation.TOO_FAR;
        }
        if (task instanceof TaskAttack) {
            if (!taskWeapon(maid)) return Participation.UNAVAILABLE;
            var center = !maid.hasRestriction() && maid.getOwner() != null ? maid.getOwner() : maid;
            return maid.isWithinRestriction(target.blockPosition()) && center.distanceTo(target) <= maid.getRestrictRadius()
                    ? Participation.READY : Participation.TOO_FAR;
        }
        if (task.getUid().equals(SLASH_BLADE_TASK) && ModList.get().isLoaded(TRUE_POWER_ID)) {
            return TruePowerOfMaid.participation(maid, target);
        }
        if (!(task instanceof IAttackTask) || task instanceof TaskFeedAnimal) return Participation.UNAVAILABLE;
        if (task instanceof MeleeTaskJS melee) {
            if (!melee.isWeapon(maid, maid.getMainHandItem())) return Participation.UNAVAILABLE;
            var center = ridingWork && !maid.isHomeModeEnable() && maid.getOwner() != null ? maid.getOwner() : maid;
            return center.distanceTo(target) <= maid.getRestrictRadius() ? Participation.READY : Participation.TOO_FAR;
        }
        if ((task instanceof TaskBowAttack || task instanceof TaskCrossBowAttack || task instanceof TaskDanmakuAttack
                || task instanceof TaskTridentAttack || task instanceof RangedAttackTaskJS) && !taskWeapon(maid)) return Participation.UNAVAILABLE;
        return (task instanceof IRangedAttackTask || maid.isWithinRestriction(target.blockPosition()))
                && maid.distanceTo(target) <= task.searchRadius(maid) ? Participation.READY : Participation.TOO_FAR;
    }

    public static boolean canSupplyAmmunition(EntityMaid maid) { return hasAmmunition(maid, true); }
    public static boolean hasLocalAmmunition(EntityMaid maid) { return hasAmmunition(maid, false); }

    private static boolean hasAmmunition(EntityMaid maid, boolean requestExternal) {
        var task = maid.getTask();
        if (task.getClass() != TaskBowAttack.class && task.getClass() != TaskCrossBowAttack.class) return true;
        if (task instanceof TaskCrossBowAttack && maid.getOffhandItem().getItem() instanceof FireworkRocketItem) return true;
        if (!(maid.getMainHandItem().getItem() instanceof ProjectileWeaponItem weapon)) return false;
        var inventory = maid.getAvailableInv(true);
        var accepts = weapon.getAllSupportedProjectiles();
        if (requestExternal) return ItemsUtil.findStackSlot(inventory, accepts) >= 0;
        // Native StartAttacking already requests arrows. Don't request another supply on resume.
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            if (accepts.test(inventory.getStackInSlot(slot))) return true;
        }
        return false;
    }

    private static boolean taskWeapon(EntityMaid maid) {
        return ((IAttackTask) maid.getTask()).isWeapon(maid, maid.getMainHandItem());
    }

    private static final class TruePowerOfMaid {
        private static Participation participation(EntityMaid maid, LivingEntity target) {
            if (!(maid.getTask() instanceof TaskSlashBlade task) || !task.isWeapon(maid, maid.getMainHandItem())) {
                return Participation.UNAVAILABLE;
            }
            return !TaskSlashBlade.farAway(target, maid) ? Participation.READY : Participation.TOO_FAR;
        }
    }

    public static boolean isAllowedPlayerTarget(ServerPlayer owner, LivingEntity target) {
        if (!(target instanceof Player player)) return true;
        // ServerPlayer.canHarmPlayer consults this server's actual PvP setting before its team rule.
        return CommandConfig.allowPlayerTargets() && player != owner && player.level() == owner.level()
                && player.isAlive() && !player.isCreative() && !player.isSpectator() && !player.isInvulnerable()
                && owner.canHarmPlayer(player);
    }

    public static boolean authorize(EntityMaid maid, ServerPlayer owner, LivingEntity target) {
        if (target instanceof EntityMaid || target == owner || !maid.canAttackType(target.getType())
                || !isAllowedPlayerTarget(owner, target)) return false;
        var task = maid.getTask();
        var entityType = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        if (MaidConfig.MAID_ATTACK_IGNORE.get().contains(entityType)
                || task instanceof IRangedAttackTask && MaidConfig.MAID_RANGED_ATTACK_IGNORE.get().contains(entityType)
                || target instanceof Player && !taskAllowsPlayers(maid, task)) return false;
        var active = activeGrant(maid, target);
        if (active != null && active.owner() == owner) return maid.canAttack(target);
        var previous = PROBE.get();
        PROBE.set(new Grant(maid, owner, target, task, null));
        try {
            return maid.canAttack(target);
        } finally {
            if (previous == null) PROBE.remove(); else PROBE.set(previous);
        }
    }

    private static boolean taskAllowsPlayers(EntityMaid maid, IMaidTask task) {
        var adapter = ADAPTERS.get(task.getUid());
        if (adapter != null && !adapter.allowsPlayerTargets(maid)) return false;
        return !ModList.get().isLoaded("slashblade") || !(task.getUid().equals(SLASH_BLADE_TASK) || task instanceof TaskAttack)
                || !SlashBladeCombat.isBlade(maid) || SlashBladeCombat.pvpEnabled();
    }

    public static Binding bind(EntityMaid maid, ServerPlayer owner, LivingEntity target) {
        var task = maid.getTask();
        var grant = new Grant(maid, owner, target, task, task.getUid().equals(SLASH_BLADE_TASK) ? new BladeLock() : null);
        ACTIVE.put(maid, grant);
        return new Binding(grant);
    }

    public static final class Binding {
        private final Grant grant;
        private Binding(Grant grant) { this.grant = grant; }

        public void release() {
            if (grant.lock() != null && BLADE_LOCKS.get(grant.lock().blade) == grant) BLADE_LOCKS.remove(grant.lock().blade);
            if (ACTIVE.get(grant.maid()) == grant) ACTIVE.remove(grant.maid());
        }
    }

    public static boolean useTemporaryBladeLock(EntityMaid maid, LivingEntity target, int underlyingId) {
        var grant = activeGrant(maid, target);
        if (grant == null || grant.lock() == null) return false;
        var lock = grant.lock();
        var blade = maid.getMainHandItem();
        if (lock.blade != blade && BLADE_LOCKS.get(lock.blade) == grant) BLADE_LOCKS.remove(lock.blade);
        lock.blade = blade;
        lock.underlyingId = underlyingId;
        BLADE_LOCKS.put(blade, grant);
        return true;
    }

    public static Entity resolveBladeTarget(ItemStack stack, Level level, Entity nativeTarget) {
        if (!(level instanceof ServerLevel) || BLADE_LOCKS.isEmpty()) return nativeTarget;
        var grant = BLADE_LOCKS.get(stack);
        if (grant == null || grant.maid().getMainHandItem() != stack || level != grant.maid().level()
                || activeGrant(grant.maid(), grant.target()) != grant) return nativeTarget;
        return SlashBladeCombat.rawLockId(stack) == grant.lock().underlyingId ? grant.target() : nativeTarget;
    }

    private static final class BladeLock { private ItemStack blade; private int underlyingId; }

    public static void onAssigned(EntityMaid maid, LivingEntity target) {
        if (maid.getTask().getUid().equals(SLASH_BLADE_TASK) && ModList.get().isLoaded(TRUE_POWER_ID)
                && ModList.get().isLoaded("slashblade") && SlashBladeCombat.isBlade(maid)) {
            useTemporaryBladeLock(maid, target, SlashBladeCombat.rawLockId(maid.getMainHandItem()));
        }
        var adapter = ADAPTERS.get(maid.getTask().getUid());
        if (adapter != null) adapter.onAssigned(maid, target);
    }

    public static void onReleased(EntityMaid maid, LivingEntity target, IMaidTask originalTask) {
        var adapter = ADAPTERS.get(originalTask.getUid());
        if (adapter != null) adapter.onReleased(maid, target);
    }

    public static boolean isOrderedTarget(EntityMaid maid, LivingEntity target) {
        if (!(maid.level() instanceof ServerLevel)) return false;
        var probe = PROBE.get();
        if (probe != null && probe.appliesTo(maid, target)) return true;
        // A blade's native TargetingConditions also calls maid.canAttack. In that query only,
        // use the blade's original aim, not a new order received while it was airborne.
        var aim = BladeQuery.current();
        if (aim != null && aim.shooter() == maid) return aim.target() == target;
        return activeGrant(maid, target) != null;
    }

    static boolean hasOrders() { return !ACTIVE.isEmpty(); }

    /** Read the real brain target and binding, never a candidate being probed for admission. */
    public static LivingEntity currentTarget(EntityMaid maid) {
        if (!(maid.level() instanceof ServerLevel)) return null;
        var grant = ACTIVE.get(maid);
        return grant != null && grant.isCurrent() ? grant.target() : null;
    }

    private static Grant activeGrant(EntityMaid maid, LivingEntity target) {
        var grant = ACTIVE.get(maid);
        return grant != null && grant.target() == target && grant.isCurrent() ? grant : null;
    }

    private record Grant(EntityMaid maid, ServerPlayer owner, LivingEntity target, IMaidTask task, BladeLock lock) {
        private boolean isCurrent() {
            return maid.getTarget() == target && appliesTo(maid, target) && (!(target instanceof Player)
                    || isAllowedPlayerTarget(owner, target) && taskAllowsPlayers(maid, task));
        }

        private boolean appliesTo(EntityMaid source, LivingEntity candidate) {
            return maid == source && target == candidate && maid.getTask() == task && maid.isAlive() && owner.isAlive()
                    && target.isAlive() && !target.isInvisibleTo(owner) && !owner.isSpectator()
                    && maid.level() == owner.level() && maid.level() == target.level() && owner.getUUID().equals(maid.getOwnerUUID());
        }
    }
}
