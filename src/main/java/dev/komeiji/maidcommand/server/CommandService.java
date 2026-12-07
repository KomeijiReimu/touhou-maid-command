package dev.komeiji.maidcommand.server;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import dev.komeiji.maidcommand.CommandConfig;
import dev.komeiji.maidcommand.combat.CombatSupport;
import dev.komeiji.maidcommand.combat.CombatSupport.Participation;
import dev.komeiji.maidcommand.network.CommandNetwork;
import dev.komeiji.maidcommand.network.CommandStatus;
import dev.komeiji.maidcommand.network.CommandStatus.Notice;
import dev.komeiji.maidcommand.network.CommandStatus.Phase;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CommandService {
    private static final int PENDING_TICKS = 100, FAR_TICKS = 100, REVIEW_TICKS = 20;
    private static final int RECALL_WINDOW_TICKS = 200;
    private static final double LOCK_DISTANCE = 96;
    // Logical server thread. A pending selection never owns a maid or a combat grant.
    private static final Map<ServerPlayer, Pending> PENDING = new HashMap<>();
    private static final Map<ServerPlayer, Active> ACTIVE = new HashMap<>();
    private static final Map<EntityMaid, Member> MEMBERS = new HashMap<>();
    private static int lastTicket;

    private CommandService() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener(CommandService::onMaidTick);
        gameBus.addListener(CommandService::onPlayerTick);
        gameBus.addListener(CommandService::onEntityLeave);
        gameBus.addListener(CommandService::onLogout);
        gameBus.addListener(CommandService::onServerStopping);
    }

    public static void select(ServerPlayer owner) {
        Pending current = PENDING.get(owner);
        if (current != null) {
            if (checkPending(current)) snapshot(owner, Notice.NONE, 0);
            return;
        }
        if (!owner.isAlive() || owner.isSpectator()) return;
        var pick = TargetPicker.pick(owner, CommandConfig.selectionRange());
        if (pick == null) {
            snapshot(owner, Notice.NO_TARGET, 0);
            return;
        }
        LivingEntity target = pick.target();
        if (target instanceof EntityMaid) {
            snapshot(owner, Notice.MAID_DENIED, 0);
            return;
        }
        if (!CombatSupport.isAllowedPlayerTarget(owner, target)) {
            snapshot(owner, Notice.TARGET_DENIED, 0);
            return;
        }
        Active old = ACTIVE.get(owner);
        if (old != null && old.lock.target == target) {
            snapshot(owner, Notice.ALREADY_ACTIVE, 0);
            return;
        }
        lastTicket = lastTicket == Integer.MAX_VALUE ? 1 : lastTicket + 1;
        var lock = new Lock(owner, owner.serverLevel(), target, lastTicket);
        PENDING.put(owner, new Pending(lock, pick, lock.level.getGameTime() + PENDING_TICKS));
        snapshot(owner, Notice.SELECTED, 0);
    }

    public static void confirm(ServerPlayer owner, int ticket) {
        Pending pending = PENDING.get(owner);
        if (pending == null || pending.lock.ticket != ticket || !canConfirm(pending)) return;
        Lock lock = pending.lock;
        Active old = ACTIVE.get(owner);
        var candidates = lock.level.getEntities(EntityMaid.TYPE,
                maid -> owner.getUUID().equals(maid.getOwnerUUID()) && CombatSupport.isCombatTask(maid));
        var approvals = new ArrayList<Candidate>();
        boolean tooFar = false, targetDenied = false;
        for (EntityMaid maid : candidates) {
            IMaidTask task = maid.getTask();
            var brain = maid.getBrain();
            LivingEntity before = attack(maid);
            var member = MEMBERS.get(maid);
            // Explicit confirmation may replace the observed native target, but never another order.
            if (member != null && member.order != old) continue;
            var participation = participation(lock, maid);
            if (participation == Participation.UNAVAILABLE) continue;
            if (!CombatSupport.authorize(maid, owner, lock.target)) {
                if (participation == Participation.READY) targetDenied = true;
                continue;
            }
            if (participation == Participation.TOO_FAR) {
                tooFar = true;
                continue;
            }
            boolean owns = before != lock.target || lock.target instanceof Player || !maid.canAttack(lock.target);
            if (acceptsChange(maid, lock.target)) approvals.add(new Candidate(maid, task, brain, before, owns));
            else targetDenied = true;
            if (PENDING.get(owner) != pending || ACTIVE.get(owner) != old) return;
        }

        // External supply can move a maid, consume another candidate's ammo, or change its task.
        boolean hadApproval = !approvals.isEmpty();
        approvals.removeIf(c -> !c.unchanged() || !isMemberEligible(lock, c.maid) || !CombatSupport.canSupplyAmmunition(c.maid));
        if (PENDING.get(owner) != pending || ACTIVE.get(owner) != old) return;
        approvals.removeIf(c -> !ready(lock, c.maid) || !CombatSupport.hasLocalAmmunition(c.maid) || !c.unchanged()
                || MEMBERS.get(c.maid) != null && MEMBERS.get(c.maid).order != old);
        if (PENDING.get(owner) != pending || ACTIVE.get(owner) != old || !canConfirm(pending)) return;
        if (approvals.isEmpty()) {
            Notice reason = Notice.NO_MAIDS;
            if (!hadApproval) reason = targetDenied ? Notice.TARGET_DENIED : tooFar ? Notice.NONE : Notice.NO_MAIDS;
            endPending(pending, reason, candidates.size());
            if (reason == Notice.NONE && old == null) owner.displayClientMessage(Component.translatableWithFallback(
                    "notice.maid_command.too_far", "Your maids are too far from the target."), true);
            return;
        }

        var next = new Active(lock, approvals.stream().map(c -> c.maid.getUUID()).toList());
        PENDING.remove(owner);
        ACTIVE.put(owner, next);
        List<Detached> released = old == null ? List.of() : detachAll(old);
        for (var candidate : approvals) {
            var member = new Member(next, candidate.maid);
            next.roster.put(candidate.maid.getUUID(), member);
            MEMBERS.put(candidate.maid, member);
            attach(member, candidate.maid, candidate.owns);
        }
        // Publish complete indices and revoke every old grant before any adapter gets control back.
        released.forEach(Detached::notifyAdapter);
        for (var candidate : approvals) {
            var member = MEMBERS.get(candidate.maid);
            if (member != null && member.order == next) notifyAssigned(member, candidate.maid);
        }
        if (ACTIVE.get(owner) == next && checkActive(next))
            snapshot(owner, Notice.ORDERED, candidates.size() - approvals.size());
    }

    public static void cancel(ServerPlayer owner, int ticket) {
        Pending pending = PENDING.get(owner);
        if (pending != null) {
            if (pending.lock.ticket == ticket) endPending(pending, Notice.CANCELED, 0);
            return;
        }
        Active active = ACTIVE.get(owner);
        if (active != null && active.lock.ticket == ticket) finish(active, Notice.CANCELED);
    }

    private static boolean checkPending(Pending pending) {
        Lock lock = pending.lock;
        if (!lock.hasOwner()) endPending(pending, Notice.CANCELED, 0);
        else if (lock.level.getGameTime() >= pending.expiresAt) endPending(pending, Notice.EXPIRED, 0);
        else if (!lock.hasTarget()) endPending(pending, Notice.TARGET_LOST, 0);
        else if (!CombatSupport.isAllowedPlayerTarget(lock.owner, lock.target)) endPending(pending, Notice.TARGET_DENIED, 0);
        else return true;
        return false;
    }

    private static boolean canConfirm(Pending pending) {
        if (!checkPending(pending)) return false;
        if (TargetPicker.canConfirm(pending.lock.owner, pending.pick, CommandConfig.selectionRange())) return true;
        endPending(pending, Notice.TARGET_LOST, 0);
        return false;
    }

    private static void endPending(Pending pending, Notice notice, int skipped) {
        ServerPlayer owner = pending.lock.owner;
        if (!PENDING.remove(owner, pending)) return;
        if (ACTIVE.containsKey(owner)) notice = notice == Notice.CANCELED || notice == Notice.EXPIRED
                ? Notice.SWITCH_ABORTED : Notice.SWITCH_FAILED;
        snapshot(owner, notice, skipped);
    }

    private static boolean checkActive(Active active) {
        Lock lock = active.lock;
        if (!lock.hasOwner()) finish(active, Notice.CANCELED);
        else if (lock.target.isDeadOrDying()) finish(active, Notice.COMPLETE);
        else if (!lock.hasTarget()) finish(active, Notice.TARGET_LOST);
        else if (!CombatSupport.isAllowedPlayerTarget(lock.owner, lock.target)) finish(active, Notice.TARGET_DENIED);
        else return true;
        return false;
    }

    private static boolean isMemberEligible(Lock lock, EntityMaid maid) {
        return isOriginalMember(lock, maid) && lock.level.isPositionEntityTicking(maid.blockPosition());
    }

    private static boolean isOriginalMember(Lock lock, EntityMaid maid) {
        return maid.isAlive() && maid.level() == lock.level && lock.owner.getUUID().equals(maid.getOwnerUUID());
    }

    private static Participation participation(Lock lock, EntityMaid maid) {
        return isMemberEligible(lock, maid) ? CombatSupport.participation(maid, lock.target) : Participation.UNAVAILABLE;
    }

    private static boolean ready(Lock lock, EntityMaid maid) {
        return participation(lock, maid) == Participation.READY && CombatSupport.authorize(maid, lock.owner, lock.target);
    }

    private static boolean acceptsChange(EntityMaid maid, LivingEntity target) {
        var event = CommonHooks.onLivingChangeTarget(maid, target, LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET);
        return !event.isCanceled() && event.getNewAboutToBeSetTarget() == target;
    }

    private static LivingEntity attack(EntityMaid maid) {
        return maid.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
    }

    private static void attach(Member member, EntityMaid maid, boolean owns) {
        Lock lock = member.order.lock;
        member.binding = CombatSupport.bind(maid, lock.owner, lock.target);
        member.assignedOrPausedAt = lock.level.getGameTime();
        member.task = maid.getTask();
        member.brain = maid.getBrain();
        member.owns = owns;
        member.order.working++;
        if (attack(maid) != lock.target) {
            maid.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, lock.target);
            maid.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        }
    }

    private static void notifyAssigned(Member member, EntityMaid maid) {
        if (member.binding == null) return;
        if (!member.stillAssigned(maid)) {
            pause(member);
            return;
        }
        member.notified = true;
        CombatSupport.onAssigned(maid, member.order.lock.target);
    }

    private static void onMaidTick(MaidTickEvent event) {
        EntityMaid maid = event.getMaid();
        if (!(maid.level() instanceof ServerLevel)) return;
        Member member = MEMBERS.get(maid);
        if (member == null) return;
        Lock lock = member.order.lock;
        if (!isOriginalMember(lock, maid)) {
            removeMember(member, maid);
            return;
        }
        if (member.binding != null && !member.stillAssigned(maid)) pause(member);
    }

    /** Notification after the native teleport succeeded and already cleared its combat memories. */
    public static void onReturnedToOwner(EntityMaid maid, LivingEntity owner) {
        if (!(maid.level() instanceof ServerLevel) || maid.isHomeModeEnable()) return;
        Member member = MEMBERS.get(maid);
        if (member == null || member.order.lock.owner != owner) return;
        member.returnCount++; // Invalidate a review interrupted by any native teleport.
        boolean rescue = maid.getSwimManager().isGoingToBreath();
        if (!rescue && member.binding == null) return; // No pursuit failed; keep any existing backoff.
        boolean failedRetry = !rescue && member.retrying &&
                member.order.lock.level.getGameTime() - member.assignedOrPausedAt < RECALL_WINDOW_TICKS;
        member.returned = new Recall(rescue, failedRetry ? member.task : null,
                failedRetry ? owner.distanceTo(member.order.lock.target) : 0);
        pause(member);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer owner)) return;
        Pending pending = PENDING.get(owner);
        if (pending != null) checkPending(pending);
        Active active = ACTIVE.get(owner);
        if (active == null || !checkActive(active)) return;
        if (owner.distanceToSqr(active.lock.target) > LOCK_DISTANCE * LOCK_DISTANCE) {
            if (++active.farTicks >= FAR_TICKS) {
                finish(active, Notice.LOCK_TOO_FAR);
                return;
            }
        } else active.farTicks = 0;
        long now = active.lock.level.getGameTime();
        reviewRoster(active, now);
        // At most one unsolicited count packet per owner tick, and none for net-zero churn.
        // An immediate command/notice snapshot also publishes the latest count.
        if (ACTIVE.get(owner) == active && active.working != active.publishedWorking) snapshot(owner, Notice.NONE, 0);
    }

    private static void reviewRoster(Active active, long now) {
        int slice = Math.floorMod(now + active.reviewPhase, REVIEW_TICKS);
        long size = active.reviewOrder.size();
        int start = (int) (slice * size / REVIEW_TICKS);
        int end = (int) ((slice + 1) * size / REVIEW_TICKS);
        for (int i = start; i < end; i++) {
            if (ACTIVE.get(active.lock.owner) != active) return;
            UUID id = active.reviewOrder.get(i);
            Member member = active.roster.get(id);
            if (member == null) continue; // A permanent withdrawal doesn't shift other members' slots.
            EntityMaid maid = member.maid;
            if (maid == null) {
                // getEntity looks only in the level's loaded entity index; never ticket a chunk.
                if (!(active.lock.level.getEntity(id) instanceof EntityMaid loaded)) continue;
                if (!isOriginalMember(active.lock, loaded)) {
                    removeMember(member, loaded);
                    continue;
                }
                if (MEMBERS.containsKey(loaded) || !active.lock.level.isPositionEntityTicking(loaded.blockPosition())) continue;
                member.maid = maid = loaded;
                MEMBERS.put(maid, member);
            }
            review(member, maid, now);
        }
    }

    private static void review(Member member, EntityMaid maid, long now) {
        Lock lock = member.order.lock;
        if (member.binding != null) {
            if (!member.stillAssigned(maid) || !ready(lock, maid)) pause(member);
            return;
        }
        long pausedFor = now - member.assignedOrPausedAt;
        if (member.vetoed || pausedFor < REVIEW_TICKS || !isMemberEligible(lock, maid)) return;
        LivingEntity before = attack(maid);
        if (before != null && before != lock.target) return;
        Recall returned = member.returned;
        int returnCount = member.returnCount;
        if (returned != null) {
            // Native rescue clears goingToBreath just after teleportToOwner returns.
            if (maid.getSwimManager().isGoingToBreath() || returned.breathRescue && maid.getAirSupply() < 100) return;
            if (!returned.canRetry(lock, maid, pausedFor)) return;
        }
        IMaidTask task = maid.getTask();
        var brain = maid.getBrain();
        if (!ready(lock, maid) || !CombatSupport.hasLocalAmmunition(maid)) return;
        boolean owns = before != lock.target || lock.target instanceof Player || !maid.canAttack(lock.target);
        if (!acceptsChange(maid, lock.target)) {
            member.vetoed = true; // Do not repeatedly contest another mod's target-change decision.
            return;
        }
        if (!ready(lock, maid) || !CombatSupport.hasLocalAmmunition(maid) || MEMBERS.get(maid) != member
                || member.binding != null || task != maid.getTask()
                || brain != maid.getBrain() || before != attack(maid) || member.returnCount != returnCount
                || now - member.assignedOrPausedAt < REVIEW_TICKS
                || !checkActive(member.order)) return;
        member.retrying = returned != null && !returned.breathRescue;
        member.returned = null;
        attach(member, maid, owns);
        notifyAssigned(member, maid);
    }

    private static void pause(Member member) {
        member.assignedOrPausedAt = member.order.lock.level.getGameTime();
        if (member.binding == null) return;
        Detached released = detach(member);
        if (released != null) released.notifyAdapter();
    }

    private static void removeMember(Member member, EntityMaid maid) {
        Active active = member.order;
        active.roster.remove(maid.getUUID(), member);
        MEMBERS.remove(maid, member);
        Detached released = detach(member);
        if (released != null) released.notifyAdapter();
        if (ACTIVE.get(active.lock.owner) != active) return;
        if (active.roster.isEmpty()) finish(active, Notice.MAIDS_LOST);
    }

    private static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        // Each owner's next tick validates both exact target instances in their original level.
        // An unrelated entity leaving needs neither a lookup nor a walk over outstanding orders.
        if (event.getEntity() instanceof ServerPlayer owner) {
            Pending pending = PENDING.get(owner);
            if (pending != null && pending.lock.owner == owner && pending.lock.level == level)
                endPending(pending, Notice.CANCELED, 0);
            Active active = ACTIVE.get(owner);
            if (active != null && active.lock.owner == owner && active.lock.level == level) finish(active, Notice.CANCELED);
        } else if (event.getEntity() instanceof EntityMaid maid) {
            Member member = MEMBERS.get(maid);
            if (member == null || member.maid != maid || member.order.lock.level != level) return;
            if (maid.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
                MEMBERS.remove(maid, member);
                pause(member);
                member.maid = null;
            } else removeMember(member, maid);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            PENDING.remove(owner);
            Active active = ACTIVE.get(owner);
            if (active != null) finish(active, null);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
        for (Active active : List.copyOf(ACTIVE.values())) finish(active, null);
    }

    private static void finish(Active active, @Nullable Notice notice) {
        if (!ACTIVE.remove(active.lock.owner, active)) return;
        detachAll(active).forEach(Detached::notifyAdapter);
        if (notice != null) snapshot(active.lock.owner, notice, 0);
    }

    private static List<Detached> detachAll(Active active) {
        var released = new ArrayList<Detached>();
        for (Member member : active.roster.values()) {
            if (member.maid != null) MEMBERS.remove(member.maid, member);
            Detached callback = detach(member);
            if (callback != null) released.add(callback);
        }
        active.roster.clear();
        return released;
    }

    private static @Nullable Detached detach(Member member) {
        if (member.binding == null) return null;
        EntityMaid maid = member.maid;
        LivingEntity target = member.order.lock.target;
        member.binding.release();
        member.binding = null;
        member.order.working--;
        if (member.owns && member.brain == maid.getBrain()) {
            var brain = maid.getBrain();
            LivingEntity current = attack(maid);
            if (current == target) brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            if (brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) instanceof EntityTracker look
                    && look.getEntity() == target) brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
            if (brain.getMemory(MemoryModuleType.WALK_TARGET).map(WalkTarget::getTarget).orElse(null)
                    instanceof EntityTracker walk && walk.getEntity() == target) {
                brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                if (current == null || current == target) maid.getNavigation().stop();
            }
        }
        member.brain = null;
        if (!member.notified) return null;
        member.notified = false;
        return new Detached(maid, target, member.task);
    }

    private static void snapshot(ServerPlayer owner, Notice notice, int skipped) {
        Active active = ACTIVE.get(owner);
        Pending pending = PENDING.get(owner);
        if (pending == null && active == null) {
            CommandNetwork.send(owner, new CommandStatus(Phase.IDLE, notice, 0, 0,
                    CommandStatus.NO_TARGET_UUID, Component.empty(), 0, skipped));
            return;
        }
        Lock main = pending != null ? pending.lock : active.lock;
        if (active != null) active.publishedWorking = active.working;
        var previous = pending != null && active != null ? new CommandStatus.Previous(active.lock.target.getId(),
                active.lock.target.getUUID(), active.lock.target.getDisplayName(), active.working) : null;
        CommandNetwork.send(owner, new CommandStatus(pending != null ? Phase.PENDING : Phase.ACTIVE, notice,
                main.ticket, main.target.getId(), main.target.getUUID(), main.target.getDisplayName(),
                pending != null ? 0 : active.working, skipped, previous));
    }

    private record Lock(ServerPlayer owner, ServerLevel level, LivingEntity target, int ticket) {
        boolean hasOwner() { return owner.isAlive() && !owner.isSpectator() && owner.level() == level; }
        boolean hasTarget() { return TargetPicker.isTargetable(owner, target) && level.getEntity(target.getUUID()) == target; }
    }

    private record Pending(Lock lock, TargetPicker.Pick pick, long expiresAt) {}
    private record Candidate(EntityMaid maid, IMaidTask task, Brain<EntityMaid> brain, LivingEntity before, boolean owns) {
        boolean unchanged() { return maid.getTask() == task && maid.getBrain() == brain && attack(maid) == before; }
    }
    private record Recall(boolean breathRescue, @Nullable IMaidTask failedTask, double failedGap) {
        boolean canRetry(Lock lock, EntityMaid maid, long pausedFor) {
            if (failedTask == null || maid.getTask() != failedTask || maid.isHomeModeEnable() || !maid.canBrainMoving()) return true;
            // Only after a second actual recall. Never use follow distance as weapon range.
            int startDistance = (int) maid.getRestrictRadius() - 2; // MaidFollowOwnerTask
            double currentGap = lock.owner.distanceTo(lock.target);
            // Compare to the actual failed pursuit, not the position where it was assigned.
            if (currentGap < startDistance) return failedGap >= startDistance || pausedFor >= RECALL_WINDOW_TICKS;
            return failedGap - currentGap >= 4;
        }
    }
    private record Detached(EntityMaid maid, LivingEntity target, IMaidTask task) {
        void notifyAdapter() { CombatSupport.onReleased(maid, target, task); }
    }

    private static final class Active {
        final Lock lock;
        final int reviewPhase;
        final List<UUID> reviewOrder;
        final Map<UUID, Member> roster = new HashMap<>();
        int working, farTicks, publishedWorking = -1;
        Active(Lock lock, List<UUID> reviewOrder) {
            this.lock = lock;
            this.reviewOrder = reviewOrder;
            this.reviewPhase = Math.floorMod(lock.owner.getUUID().hashCode(), REVIEW_TICKS);
        }
    }

    private static final class Member {
        final Active order;
        EntityMaid maid; // null only while the original UUID is unloaded
        CombatSupport.Binding binding;
        IMaidTask task;
        Brain<EntityMaid> brain;
        boolean owns, notified, vetoed;
        long assignedOrPausedAt;
        Recall returned;
        boolean retrying;
        int returnCount;
        Member(Active order, EntityMaid maid) {
            this.order = order;
            this.maid = maid;
        }
        boolean stillAssigned(EntityMaid maid) {
            return brain == maid.getBrain() && task == maid.getTask() && attack(maid) == order.lock.target;
        }
    }
}
