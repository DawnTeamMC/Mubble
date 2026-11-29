package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import org.jspecify.annotations.Nullable;

public class SlideMove extends PlatformerMove {
    /** Share of the run speed. */
    public static final MoveParam MIN_SPEED = MoveParam.factor("min_speed", 0.6D);
    /** As height lost per block travelled. */
    public static final MoveParam MIN_SLOPE = MoveParam.factor("min_slope", 0.25D);
    /** Per unit of slope. */
    public static final MoveParam GAIN = MoveParam.speed("gain", 0.08D);
    public static final MoveParam FLAT_DECEL = MoveParam.speed("flat_decel", 0.02D);
    public static final MoveParam EXIT_SPEED = MoveParam.speed("exit_speed", 0.15D);
    public static final MoveParam TURN_SPEED = MoveParam.degrees("turn_speed", 6.0D);
    /** See {@link MoveContext#hugGround}. */
    public static final MoveParam SLOPE_GAIN = MoveParam.factor("slope_gain", 0.12D);

    public SlideMove(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        var state = ctx.state();
        return state.grounded
                && (state.move == PlatformerMoves.RUN || state.move == PlatformerMoves.LAND)
                && ctx.crouchPressed()
                && ctx.horizontalSpeed() >= ctx.param(this, MIN_SPEED) * ctx.tuning().effectiveRunSpeed()
                && state.slope() <= -ctx.param(this, MIN_SLOPE);
    }

    @Override
    public void tick(MoveContext ctx) {
        var state = ctx.state();
        double slope = state.slope();
        double speed = ctx.horizontalSpeed();
        if (slope < 0.0D) {
            speed += ctx.param(this, GAIN) * -slope;
        } else if (!ctx.onMomentumBlock()) {
            speed = Math.max(0.0D, speed - ctx.param(this, FLAT_DECEL) * ctx.grip());
        }
        float yaw = ctx.velocityYaw();
        if (ctx.hasStick()) {
            yaw = Mth.approachDegrees(yaw, ctx.stickYaw(), (float) ctx.param(this, TURN_SPEED));
        }
        ctx.setHorizontal(yaw, speed);
        ctx.faceYaw(yaw);
        ctx.gravity();
        ctx.hugGround(ctx.param(this, SLOPE_GAIN));
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        if (!ctx.crouchHeld() || ctx.horizontalSpeed() < ctx.param(this, EXIT_SPEED)) {
            return ctx.baseGroundMove();
        }
        return null;
    }

    @Override
    public boolean allowsInterruption(PlatformerMove next, MoveContext ctx) {
        return next.isAirborne() || next == PlatformerMoves.ROLL;
    }

    @Override
    public Pose pose(MoveContext ctx) {
        return Pose.CROUCHING;
    }
}
