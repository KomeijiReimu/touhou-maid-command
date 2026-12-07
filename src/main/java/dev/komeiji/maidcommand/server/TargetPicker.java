package dev.komeiji.maidcommand.server;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;

final class TargetPicker {
    private static final double BOX_EPSILON = 1.0E-7;
    private static final double AIM_MARGIN = 0.1;

    private TargetPicker() {
    }

    // The order targets the living parent; confirmation follows the body that was actually hit.
    record Pick(LivingEntity target, Entity body, Vec3 hitOffset) {
    }

    static @Nullable Pick pick(ServerPlayer owner, double reach) {
        ServerLevel level = owner.serverLevel();
        Vec3 eyes = owner.getEyePosition();
        Vec3 look = owner.getLookAngle();
        Vec3 end = eyes.add(look.scale(reach));
        var search = new AABB(eyes, end).inflate(AIM_MARGIN + BOX_EPSILON);
        // NeoForge includes registered parts intersecting search, even when the parent is outside it.
        var candidates = level.getEntities(owner, search, body -> isPickCandidate(owner, body));
        Entity nearest = null;
        Vec3 nearestHit = null;
        double nearestDistance = reach * reach;

        for (Entity candidate : candidates) {
            AABB box = candidate.getBoundingBox();
            Vec3 hit = box.contains(eyes) ? eyes : box.clip(eyes, end).orElse(null);
            if (hit == null) {
                continue;
            }
            double distance = eyes.distanceToSqr(hit);
            if (distance <= nearestDistance && (nearest == null || distance < nearestDistance || blocksSelection(candidate))) {
                nearest = candidate;
                nearestHit = hit;
                nearestDistance = distance;
            }
        }

        if (nearest != null && hasClearSegment(owner, eyes, nearestHit)) {
            return pickBody(nearest, nearestHit);
        }

        // The margin only helps near misses. Store and check a point on the real body, not the padded box.
        nearest = null;
        nearestHit = null;
        nearestDistance = reach * reach;
        for (Entity candidate : candidates) {
            // Only direct hits on blocking bodies intercept selection, not their aim margins.
            if (blocksSelection(candidate)) {
                continue;
            }
            AABB box = candidate.getBoundingBox();
            AABB paddedBox = box.inflate(AIM_MARGIN);
            Vec3 hit = paddedBox.clip(eyes, end).orElse(null);
            if (hit == null) {
                continue;
            }
            Vec3 bodyHit = new Vec3(
                    Math.clamp(hit.x, box.minX, box.maxX),
                    Math.clamp(hit.y, box.minY, box.maxY),
                    Math.clamp(hit.z, box.minZ, box.maxZ));
            double distance = eyes.distanceToSqr(bodyHit);
            if (bodyHit.subtract(eyes).dot(look) > 0 && distance <= nearestDistance
                    && (nearest == null || distance < nearestDistance)
                    && hasClearSegment(owner, eyes, bodyHit)) {
                nearest = candidate;
                nearestHit = bodyHit;
                nearestDistance = distance;
            }
        }
        return nearest == null ? null : pickBody(nearest, nearestHit);
    }

    private static @Nullable LivingEntity targetOf(Entity body) {
        Entity entity = body instanceof PartEntity<?> part ? part.getParent() : body;
        return entity instanceof LivingEntity living ? living : null;
    }

    private static boolean visibleTo(ServerPlayer owner, Entity entity) {
        return entity != owner && entity.level() == owner.level() && entity.isAlive()
                && !entity.isSpectator() && !entity.isInvisibleTo(owner);
    }

    private static boolean isPickCandidate(ServerPlayer owner, Entity body) {
        LivingEntity target = targetOf(body);
        return target != null && body.isPickable() && visibleTo(owner, body)
                && (target == body || visibleTo(owner, target))
                && (target instanceof EntityMaid || target.isAttackable());
    }

    private static boolean blocksSelection(Entity body) {
        LivingEntity target = targetOf(body);
        return target instanceof EntityMaid || (target != null && !target.attackable());
    }

    private static @Nullable Pick pickBody(Entity body, Vec3 hit) {
        LivingEntity target = targetOf(body);
        // Keep the existing maid-specific denial; an unattackable stand also stops a direct pick.
        if (target == null || (!(target instanceof EntityMaid) && !target.attackable())) return null;
        return new Pick(target, body, hit.subtract(body.position()));
    }

    static boolean isTargetable(ServerPlayer owner, LivingEntity target) {
        return !(target instanceof EntityMaid) && visibleTo(owner, target) && target.isAttackable()
                && target.attackable() && (target.isPickable() || target.isMultipartEntity());
    }

    static boolean canConfirm(ServerPlayer owner, Pick pick, double reach) {
        Vec3 eyes = owner.getEyePosition();
        double reachSquared = reach * reach;
        Entity body = pick.body();
        if (!isPickCandidate(owner, body) || (body instanceof PartEntity<?>
                && owner.serverLevel().getEntityOrPart(body.getId()) != body)) return false;
        AABB box = body.getBoundingBox();
        if (box.distanceToSqr(eyes) > reachSquared) {
            return false;
        }

        // The original visible point is especially useful when the entity is partly behind cover.
        Vec3 previousHit = body.position().add(pick.hitOffset());
        if (box.inflate(BOX_EPSILON).contains(previousHit) && eyes.distanceToSqr(previousHit) <= reachSquared
                && hasClearSegment(owner, eyes, previousHit)) {
            return true;
        }
        Vec3 targetEyes = body.getEyePosition();
        Vec3 center = box.getCenter();
        return (eyes.distanceToSqr(targetEyes) <= reachSquared && hasClearSegment(owner, eyes, targetEyes))
                || (eyes.distanceToSqr(center) <= reachSquared && hasClearSegment(owner, eyes, center));
    }

    private static boolean hasClearSegment(LivingEntity observer, Vec3 start, Vec3 end) {
        var level = observer.level();
        // Vanilla clip reads block states; reject unloaded parts of the ray before it does so.
        boolean loaded = BlockGetter.traverseBlocks(start, end, level,
                (world, pos) -> world.hasChunkAt(pos) ? null : Boolean.FALSE, world -> Boolean.TRUE);
        return loaded && level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, observer)).getType() == HitResult.Type.MISS;
    }
}
