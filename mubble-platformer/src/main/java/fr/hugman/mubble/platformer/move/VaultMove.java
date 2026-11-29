package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import org.jspecify.annotations.Nullable;

/**
 * Mantling over an obstacle up to a block high without losing speed. A player the step stopped
 * still mantles if the stick asks for a run, which also gets them up a corner, one step after the
 * other.
 */
public class VaultMove extends PlatformerMove {
    public static final MoveParam MAX_HEIGHT = MoveParam.blocks("max_height", 1.0D);
    /** Share of the run speed to move at, or push the stick for. */
    public static final MoveParam MIN_SPEED = MoveParam.factor("min_speed", 0.5D);
    /** As the cosine of the largest angle allowed. */
    public static final MoveParam STICK_DOT = MoveParam.of("stick_dot", 0.5D, -1.0D, 1.0D, "cosine");
    /**
     * How far the obstacle may be from a player pushing towards it without the speed to reach it
     * this tick.
     */
    public static final MoveParam REACH = MoveParam.blocks("reach", 0.1D);
    /** For the animation: the lift itself is immediate. */
    public static final MoveParam TICKS = MoveParam.ticks("ticks", 4.0D);

    public VaultMove(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        var state = ctx.state();
        if (!state.grounded || (state.move != PlatformerMoves.RUN && state.move != PlatformerMoves.LAND)) {
            return false;
        }
        double speed = ctx.horizontalSpeed();
        double minSpeed = ctx.param(this, MIN_SPEED) * ctx.tuning().effectiveRunSpeed();
        double maxHeight = ctx.param(this, MAX_HEIGHT);
        double stickDot = ctx.param(this, STICK_DOT);
        double lift = 0.0D;
        if (speed >= minSpeed && ctx.stickAlong(state.vx, state.vz) >= stickDot) {
            lift = ctx.liftOver(maxHeight);
        }
        if (lift <= 0.0D && ctx.stickTargetSpeed(true) >= minSpeed) {
            lift = ctx.liftOverStick(maxHeight, Math.max(speed, ctx.param(this, REACH)), stickDot);
        }
        if (lift <= 0.0D) {
            return false;
        }
        state.anchorY = lift;
        return true;
    }

    @Override
    public void enter(MoveContext ctx) {
        ctx.nudge(0.0D, ctx.state().anchorY, 0.0D);
    }

    @Override
    public void tick(MoveContext ctx) {
        ctx.groundMotion(ctx.stickTargetSpeed(true));
        if (ctx.state().moveTicks == 0) {
            // over the obstacle before coming down onto it, as collisions resolve the vertical axis
            // first
            ctx.holdVertical();
        } else {
            ctx.gravity();
        }
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        return ctx.state().moveTicks >= ctx.settings(this).ticks(TICKS) ? ctx.baseGroundMove() : null;
    }

    @Override
    public PlatformerMove onLand(MoveContext ctx) {
        return this;
    }

    @Override
    @Nullable
    public PlatformerMove onLeaveGround(MoveContext ctx) {
        // the lift leaves the ground for an instant, which is the point
        return ctx.state().moveTicks == 0 ? null : PlatformerMoves.FALL;
    }
}
