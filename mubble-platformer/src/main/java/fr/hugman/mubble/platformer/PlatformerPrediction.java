package fr.hugman.mubble.platformer;

import fr.hugman.mubble.platformer.network.PlatformerCorrectionPayload;
import fr.hugman.mubble.platformer.network.PlatformerInputPayload;
import fr.hugman.mubble.platformer.replay.PlatformerReplayer;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.PlatformerSimulation;
import fr.hugman.mubble.platformer.sim.MoveContext;
import java.util.Optional;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The predicting half of the lockstep: steps the client ahead of the server and takes its
 * corrections. Free of client classes, so that tests can drive it.
 */
public final class PlatformerPrediction {
    private static final double IMPULSE_EPSILON = 1.0E-6D;

    private PlatformerPrediction() {
    }

    public static Step step(Player player, PlatformerController controller, PlatformerInputFrame input) {
        if (controller.needsReset()) {
            controller.resetFromEntity();
        }
        var state = controller.state();
        // sanitized as the server sanitizes what it receives, so that both step on the same frame
        var frame = input.sanitized().slowedFor(player);

        // something outside the simulation set the velocity: knockback, an explosion, a bubble
        // column...
        var velocity = player.getDeltaMovement();
        Optional<Vec3> impulse = Optional.empty();
        if (velocity.distanceToSqr(controller.writtenVelocity()) > IMPULSE_EPSILON * IMPULSE_EPSILON) {
            impulse = Optional.of(velocity);
            PlatformerSimulation.applyImpulse(state, velocity);
        }

        var from = player.position();
        var ctx = PlatformerSimulation.plan(state, frame, controller.tuning(), controller.world(), from);
        if (state.negateFallDamage) {
            // the landing hurts during the move: the fall is forgotten before, as on a ladder
            player.resetFallDistance();
        }
        var result = new PlatformerReplayer.EntityBody(player).move(ctx.pose(), ctx.first(), ctx.second());
        PlatformerSimulation.settle(ctx, result);
        controller.remember(new PlatformerController.HistoryEntry(frame, from, ctx.result(), impulse));

        var written = new Vec3(state.vx, state.vy, state.vz);
        player.setDeltaMovement(written);
        controller.setWrittenVelocity(written);
        player.setSprinting(false);
        controller.setOrbiting(!frame.coupled());
        if (!frame.coupled() || frame.isHeld(PlatformerInputFrame.AIMING) && state.move.facesItsOwnWay()) {
            player.setYRot(state.facing);
        }
        if (player.isUsingItem() && controller.handsBusy()) {
            player.stopUsingItem();
        }
        return new Step(ctx, new PlatformerInputPayload(frame, from, ctx.result(), state.fingerprint(), impulse));
    }

    /**
     * The server's state is the truth as of the step it names: the steps taken since are replayed
     * on top, as the server does with the inputs still on their way.
     */
    public static void correct(Player player, PlatformerController controller, PlatformerCorrectionPayload payload) {
        if (!controller.isDriving()) {
            return;
        }
        var state = payload.state().copy();
        if (!payload.rejected() && controller.profile() != null) {
            var tuning = controller.tuning();
            for (var entry : controller.history()) {
                if (entry.frame().tick() <= payload.tick()) {
                    continue;
                }
                entry.impulse().ifPresent(impulse -> PlatformerSimulation.applyImpulse(state, impulse));
                var ctx = PlatformerSimulation.plan(state, entry.frame(), tuning, controller.world(), entry.from());
                PlatformerSimulation.settle(ctx, entry.result());
            }
        } else {
            controller.history().clear();
        }
        if (payload.rejected()) {
            // the teleport that came with it asked to start over: this state is that start
            controller.clearReset();
        }
        state.events.clear();
        controller.setState(state);
        var velocity = new Vec3(state.vx, state.vy, state.vz);
        player.setDeltaMovement(velocity);
        controller.setWrittenVelocity(velocity);
    }

    public record Step(MoveContext context, PlatformerInputPayload payload) {
    }
}
