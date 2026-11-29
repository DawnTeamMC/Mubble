package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import org.jspecify.annotations.Nullable;

public class SkidMove extends PlatformerMove {
    /** Share of the run speed. */
    public static final MoveParam MIN_SPEED = MoveParam.factor("min_speed", 0.6D);
    /** As the cosine of the angle between the stick and the velocity. */
    public static final MoveParam REVERSE_DOT = MoveParam.of("reverse_dot", -0.5D, -1.0D, 1.0D, "cosine");
    public static final MoveParam TICKS = MoveParam.ticks("ticks", 6.0D);
    /** Share of its speed lost every tick. */
    public static final MoveParam BRAKE = MoveParam.factor("brake", 0.3D);
    /** Speed the player sets off at in the new direction. */
    public static final MoveParam EXIT_SPEED = MoveParam.speed("exit_speed", 0.1D);

    public SkidMove(Properties properties) {
        super(properties);
    }

    /** Kept in the anchor of the state for the somersault. */
    public static float targetYaw(MoveContext ctx) {
        return (float) ctx.state().anchorX;
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        var state = ctx.state();
        if (!state.grounded || state.move != PlatformerMoves.RUN || ctx.stickMagnitude() < 0.5D) {
            return false;
        }
        double speed = ctx.horizontalSpeed();
        return speed >= ctx.param(this, MIN_SPEED) * ctx.tuning().effectiveRunSpeed()
                && ctx.stickAlong(state.vx, state.vz) <= ctx.param(this, REVERSE_DOT);
    }

    @Override
    public void enter(MoveContext ctx) {
        ctx.state().anchorX = ctx.stickYaw();
    }

    @Override
    public void tick(MoveContext ctx) {
        if (ctx.hasStick()) {
            ctx.state().anchorX = ctx.stickYaw();
        }
        double speed = ctx.horizontalSpeed() * (1.0D - ctx.param(this, BRAKE) * ctx.grip());
        ctx.setHorizontal(ctx.velocityYaw(), speed);
        ctx.gravity();
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        if (ctx.state().moveTicks >= ctx.settings(this).ticks(TICKS)) {
            float yaw = targetYaw(ctx);
            ctx.setHorizontal(yaw, ctx.param(this, EXIT_SPEED));
            ctx.faceYaw(yaw);
            return ctx.baseGroundMove();
        }
        return null;
    }

    @Override
    public boolean allowsInterruption(PlatformerMove next, MoveContext ctx) {
        return next == PlatformerMoves.SIDE_SOMERSAULT || (next == PlatformerMoves.JUMP && !ctx.allowed(PlatformerMoves.SIDE_SOMERSAULT));
    }
}
