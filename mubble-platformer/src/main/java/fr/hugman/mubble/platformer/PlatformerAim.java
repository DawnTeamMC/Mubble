package fr.hugman.mubble.platformer;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The geometry of the orbit camera, in common code so that tests can hold it against real blocks.
 */
public final class PlatformerAim {
    /** As vanilla's third person camera. */
    private static final double CAMERA_RADIUS = 0.1D;
    private static final double CLEAR_STEP = 0.25D;
    private static final double AHEAD_LENIENCY = 0.5D;

    private PlatformerAim() {
    }

    /**
     * Vanilla's third person camera casts the same rays but measures to where a corner hit, which
     * lets it end a hair inside the block: this measures how far each corner travelled, so the
     * whole box stays out.
     */
    public static double cameraDistance(Level level, Entity entity, Vec3 focus, Vec3 forward, double distance) {
        var back = forward.normalize().scale(-1.0D);
        for (int i = 0; i < 8; i++) {
            double ox = ((i & 1) * 2 - 1) * CAMERA_RADIUS;
            double oy = ((i >> 1 & 1) * 2 - 1) * CAMERA_RADIUS;
            double oz = ((i >> 2 & 1) * 2 - 1) * CAMERA_RADIUS;
            var from = focus.add(ox, oy, oz);
            var to = from.add(back.scale(distance));
            var hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                distance = Math.max(0.0D, Math.min(distance, hit.getLocation().subtract(from).dot(back)));
            }
        }
        return distance;
    }

    /**
     * All of {@code distance} as long as the spot is clear, whatever stands between it and the
     * focus: only the camera backing into a block moves it in.
     */
    public static double clearDistance(Level level, Entity entity, Vec3 focus, Vec3 forward, double distance, double margin) {
        var back = forward.normalize().scale(-1.0D);
        double radius = CAMERA_RADIUS + margin;
        for (double d = distance; d > 0.0D; d -= CLEAR_STEP) {
            if (cameraFits(level, entity, focus.add(back.scale(d)), radius)) {
                if (d == distance) {
                    return d;
                }
                // closer in by steps, then back out to the edge of the room it found
                double inside = d + CLEAR_STEP;
                for (int i = 0; i < 6; i++) {
                    double mid = (d + inside) / 2.0D;
                    if (cameraFits(level, entity, focus.add(back.scale(mid)), radius)) {
                        d = mid;
                    } else {
                        inside = mid;
                    }
                }
                return d;
            }
        }
        return 0.0D;
    }

    public static boolean cameraFits(Level level, Entity entity, Vec3 position, double radius) {
        return level.noBlockCollision(entity, new AABB(position, position).inflate(radius));
    }

    /**
     * The focus is pulled in only as far as the blocks require, so that a step down or a corner
     * hiding it for a tick does not make the camera jump.
     */
    public static Vec3 trail(Level level, Entity entity, Vec3 target, Vec3 focus, double height) {
        var from = target.add(0.0D, height, 0.0D);
        var to = focus.add(0.0D, height, 0.0D);
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        if (hit.getType() == HitResult.Type.MISS) {
            return focus;
        }
        double length = from.distanceTo(to);
        double free = Math.max(0.0D, from.distanceTo(hit.getLocation()) - CAMERA_RADIUS);
        return length < 1.0E-6D ? target : target.add(focus.subtract(target).scale(Math.min(1.0D, free / length)));
    }

    /**
     * The nearest entity in front of the player, level with the horizon, within reach and with no
     * block in the way, with some leniency to the sides. Never a block.
     */
    public static HitResult pickAhead(Player player, Vec3 eye, float yaw) {
        var level = player.level();
        var forward = Vec3.directionFromRotation(0.0F, yaw);
        double reach = player.entityInteractionRange();
        var end = eye.add(forward.scale(reach));
        var band = player.getBoundingBox();
        Entity best = null;
        Vec3 bestAt = null;
        double bestDistance = Double.MAX_VALUE;
        for (var entity : level.getEntities(player, new AABB(eye, end).inflate(AHEAD_LENIENCY + 1.0D), EntitySelector.CAN_BE_PICKED)) {
            var box = entity.getBoundingBox().inflate(entity.getPickRadius() + AHEAD_LENIENCY);
            if (box.maxY < band.minY || box.minY > band.maxY) {
                continue;
            }
            // level with the eyes when the target spans them, at the nearest height of it otherwise
            double y = Mth.clamp(eye.y, box.minY, box.maxY);
            var from = new Vec3(eye.x, y, eye.z);
            var at = box.contains(from) ? Optional.of(from) : box.clip(from, new Vec3(end.x, y, end.z));
            if (at.isEmpty()) {
                continue;
            }
            double distance = from.distanceToSqr(at.get());
            if (distance >= bestDistance) {
                continue;
            }
            var lineOfSight = level.clip(new ClipContext(eye, entity.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (lineOfSight.getType() != HitResult.Type.MISS && lineOfSight.getLocation().distanceToSqr(eye) < distance - 1.0E-6D) {
                continue;
            }
            best = entity;
            bestAt = at.get();
            bestDistance = distance;
        }
        return best != null ? new EntityHitResult(best, bestAt) : miss(end, forward);
    }

    /**
     * The ray starts level with the eyes rather than at the camera, so that nothing between the
     * camera and the player is aimed at.
     */
    public static Vec3 shoulderTarget(Level level, Entity entity, Vec3 camera, Vec3 forward, Vec3 eye, double range) {
        forward = forward.normalize();
        var from = camera.add(forward.scale(Math.max(0.0D, eye.subtract(camera).dot(forward))));
        var to = from.add(forward.scale(range));
        var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (block.getType() != HitResult.Type.MISS) {
            to = block.getLocation();
        }
        var hit = ProjectileUtil.getEntityHitResult(entity, from, to, new AABB(from, to).inflate(1.0D), target -> !target.isSpectator() && target.isPickable(), from.distanceToSqr(to));
        return hit != null ? hit.getLocation() : to;
    }

    private static BlockHitResult miss(Vec3 location, Vec3 forward) {
        return BlockHitResult.miss(location, Direction.getApproximateNearest(forward), BlockPos.containing(location));
    }
}
