package fr.hugman.mubble.platformer.server;

import fr.hugman.mubble.platformer.mixin.ServerGamePacketListenerImplAccessor;
import fr.hugman.mubble.platformer.network.PlatformerCorrectionPayload;
import fr.hugman.mubble.platformer.network.PlatformerInputPayload;
import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.PlatformerValidation;
import fr.hugman.mubble.platformer.sim.PlatformerSimulation;
import fr.hugman.mubble.platformer.sim.PlatformerTuning;
import fr.hugman.mubble.platformer.sim.MoveContext;
import fr.hugman.mubble.platformer.sim.MoveResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

/**
 * Replays every step a client reports and only lets through what the simulation could have
 * produced. For a player the layer drives, it takes over two vanilla checks, "moved too quickly"
 * and the floating kick, which would trip on any launch or ledge hang.
 */
public final class PlatformerValidator {
    private static final Logger LOGGER = LogManager.getLogger("mubble");
    private static final double IMPULSE_EPSILON = 1.0E-6D;

    private PlatformerValidator() {
    }

    public static void handleInput(ServerPlayer player, PlatformerInputPayload payload) {
        var controller = PlatformerController.of(player);
        if (!controller.isDriving() || controller.profile() == null) {
            // the client is ahead of the server about its own sources, which the next sync settles
            return;
        }
        if (((ServerGamePacketListenerImplAccessor) player.connection).mubble$getAwaitingPositionFromClient() != null) {
            // steps taken before the client heard of the last teleport are void
            return;
        }
        var validation = controller.validation();
        if (payload.frame().tick() <= validation.lastTick || !validation.takesStep(player.level().getServer().getTickCount())) {
            // a step sent twice, or a flood of them: the simulation only ever goes forward, a few steps a tick
            return;
        }
        validation.lastTick = payload.frame().tick();
        var settings = controller.profile().validation();
        var frame = payload.frame().sanitized().slowedFor(player);
        var result = payload.result();
        var from = payload.from();
        if (!result.isFinite() || !Double.isFinite(from.x) || !Double.isFinite(from.y) || !Double.isFinite(from.z)) {
            reject(player, controller, frame.tick(), "non-finite numbers");
            return;
        }
        if (controller.needsReset()) {
            controller.resetFromEntity();
        }
        if (from.distanceTo(player.position()) > settings.positionTolerance()) {
            reject(player, controller, frame.tick(), "started at " + from + ", the server has the player at " + player.position());
            return;
        }

        var state = controller.state().copy();
        // what vanilla steps up from: the ground as the last step left it, which a push of this tick does not change yet
        boolean startedGrounded = state.grounded;
        if (payload.impulse().isPresent()) {
            var impulse = payload.impulse().get();
            var box = controller.world().box(from, state.pose);
            if (!impulseHoldsUp(player, controller, settings, box, new Vec3(state.vx, state.vy, state.vz), impulse)) {
                reject(player, controller, frame.tick(), "an unexplained change of velocity to " + impulse);
                return;
            }
            PlatformerSimulation.applyImpulse(state, impulse);
        }

        var tuning = controller.tuning();
        // the world is probed as the client probed it: some entities are only solid depending on
        // the velocity
        var vanillaVelocity = player.getDeltaMovement();
        player.setDeltaMovement(state.vx, state.vy, state.vz);
        MoveContext ctx;
        String reason;
        try {
            ctx = PlatformerSimulation.plan(state, frame, tuning, controller.world(), from);
            reason = implausibility(ctx, result, startedGrounded, tuning, settings);
        } finally {
            player.setDeltaMovement(vanillaVelocity);
        }
        if (reason != null) {
            reject(player, controller, frame.tick(), reason);
            return;
        }
        PlatformerSimulation.settle(ctx, result);
        if (state.negateFallDamage) {
            // the vanilla move packet right behind this one lands the player: the fall is forgotten
            // first, as on a ladder
            player.resetFallDistance();
        }

        controller.setState(state);
        controller.setOrbiting(!frame.coupled());
        validation.expectedPosition = from.add(result.dx(), result.dy(), result.dz());
        validation.accepted++;
        // the vanilla move packet right behind this one moves the hitbox, which needs the pose of
        // the step
        player.setPose(state.pose);
        if (player.isUsingItem() && controller.handsBusy()) {
            player.stopUsingItem();
        }
        controller.applyServerEffects(ctx);
        controller.updateVisual();

        if (state.fingerprint() != payload.fingerprint()) {
            validation.corrected++;
            ServerPlayNetworking.send(player, new PlatformerCorrectionPayload(frame.tick(), state.copy(), false));
        }
    }

    /**
     * A block the player is in or on did it, or it is small and there is budget left, or the server
     * pushed the player recently about that hard.
     */
    private static boolean impulseHoldsUp(ServerPlayer player, PlatformerController controller, PlatformerValidation settings, AABB box, Vec3 current, Vec3 impulse) {
        if (explainedByBlocks(player.level(), box, current, impulse, settings)) {
            return true;
        }
        var validation = controller.validation();
        double change = impulse.subtract(current).length();
        if (change <= settings.freeImpulse()) {
            return validation.spendFreeImpulse(player.level().getGameTime(), change, settings.freeImpulseBudget(), settings.freeImpulseRecovery());
        }
        long age = player.level().getGameTime() - validation.lastImpulseTime;
        return age >= 0 && age <= settings.impulseWindowTicks() && impulse.length() <= validation.lastImpulseStrength + current.length() + settings.impulseMargin();
    }

    /**
     * Bubble columns only change the vertical speed, by a little per cell; honey and slime only
     * slow the player down.
     */
    private static boolean explainedByBlocks(Level level, AABB box, Vec3 current, Vec3 impulse, PlatformerValidation settings) {
        var change = impulse.subtract(current);
        if (change.horizontalDistance() < IMPULSE_EPSILON) {
            long bubbles = level.getBlockStates(box).filter(state -> state.getBlock() instanceof BubbleColumnBlock).count();
            if (Math.abs(change.y) <= bubbles * settings.freeImpulse()) {
                return true;
            }
        }
        boolean slows = impulse.horizontalDistance() <= current.horizontalDistance() + IMPULSE_EPSILON
                && impulse.y * current.y >= 0.0D && Math.abs(impulse.y) <= Math.abs(current.y) + IMPULSE_EPSILON;
        // down to the block vanilla has the player step on
        return slows && level.getBlockStates(box.expandTowards(0.0D, -Entity.DELTA_AFFECTED_BY_BLOCKS_BELOW_0_2, 0.0D))
                .anyMatch(state -> state.getBlock() instanceof HoneyBlock || state.getBlock() instanceof SlimeBlock);
    }

    /**
     * Collisions only ever take away from a displacement, along each axis; stepping up is the one
     * thing vanilla adds.
     */
    @Nullable
    static String implausibility(MoveContext ctx, MoveResult result, boolean startedGrounded, PlatformerTuning tuning, PlatformerValidation settings) {
        var planned = ctx.total();
        double tolerance = settings.displacementTolerance();
        if (!withinAxis(result.dx(), planned.x, tolerance)) {
            return "moved " + result.dx() + " along x where " + planned.x + " was planned";
        }
        if (!withinAxis(result.dz(), planned.z, tolerance)) {
            return "moved " + result.dz() + " along z where " + planned.z + " was planned";
        }
        // a ceiling takes away from a step up as a floor does from one down: only falling further
        // than planned is unexplained
        if (result.dy() < Math.min(planned.y, 0.0D) - tolerance) {
            return "fell " + result.dy() + " where " + planned.y + " was planned";
        }
        double step = canStepUp(planned, result, startedGrounded) ? tuning.stepHeight() : 0.0D;
        double maxUp = Math.max(planned.y, 0.0D) + step + tolerance;
        if (result.dy() > maxUp) {
            return "rose " + result.dy() + " where at most " + maxUp + " was possible";
        }
        double ceiling = ctx.physics().safetyCeiling() + tolerance;
        if (result.horizontalDistance() > ceiling) {
            return "moved " + result.horizontalDistance() + " in a tick, past the safety ceiling";
        }
        if (result.onGround() && !supported(ctx, result)) {
            return "claims to stand on nothing at " + ctx.start().add(result.dx(), result.dy(), result.dz());
        }
        return null;
    }

    /** Only going sideways, from the ground or onto it, as in {@code Entity.collide}. */
    private static boolean canStepUp(Vec3 planned, MoveResult result, boolean startedGrounded) {
        return planned.horizontalDistanceSqr() > 0.0D && (startedGrounded || result.onGround());
    }

    /**
     * Collisions resolve the vertical axis first, so the support may be under where a leg of the
     * step started rather than where it ended.
     */
    private static boolean supported(MoveContext ctx, MoveResult result) {
        var start = ctx.start();
        var end = start.add(result.dx(), result.dy(), result.dz());
        var first = ctx.first();
        for (var at : new Vec3[]{end, new Vec3(start.x, end.y, start.z), new Vec3(start.x + first.x, end.y, start.z + first.z)}) {
            if (ctx.world().collides(ctx.world().box(at, ctx.pose()).move(0.0D, -0.05D, 0.0D))) {
                return true;
            }
        }
        return false;
    }

    private static boolean withinAxis(double actual, double planned, double tolerance) {
        return planned >= 0.0D
                ? actual >= -tolerance && actual <= planned + tolerance
                : actual <= tolerance && actual >= planned - tolerance;
    }

    private static void reject(ServerPlayer player, PlatformerController controller, int tick, String reason) {
        var validation = controller.validation();
        validation.rejected++;
        validation.lastRejection = "step " + tick + ": " + reason;
        validation.expectedPosition = null;
        LOGGER.debug("Rejected the platformer movement of {}: {}", player.getPlainTextName(), reason);
        validation.ownTeleport = true;
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        validation.ownTeleport = false;
        var state = controller.state();
        state.vx = 0.0D;
        state.vy = 0.0D;
        state.vz = 0.0D;
        ServerPlayNetworking.send(player, new PlatformerCorrectionPayload(tick, state.copy(), true));
    }

    /**
     * The position of a vanilla move packet has to be where the last validated step ended. Packets
     * no step announced are left to vanilla. Returns whether the step vouches for it, which turns
     * vanilla's speed check and floating kick off for it.
     */
    public static boolean checkMovePacket(ServerPlayer player, double x, double y, double z) {
        var controller = PlatformerController.of(player);
        var validation = controller.validation();
        var expected = validation.expectedPosition;
        if (!controller.isDriving() || expected == null || controller.profile() == null) {
            return false;
        }
        validation.expectedPosition = null;
        double tolerance = controller.profile().validation().positionTolerance();
        if (expected.distanceToSqr(x, y, z) > tolerance * tolerance) {
            reject(player, controller, validation.lastTick, "the move packet went to " + new Vec3(x, y, z) + " instead of " + expected);
            return false;
        }
        validation.vouched = true;
        return true;
    }
}
