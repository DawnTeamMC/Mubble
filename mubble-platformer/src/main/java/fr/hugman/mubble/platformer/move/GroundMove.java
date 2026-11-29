package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import org.jspecify.annotations.Nullable;

/** Walking, running, and the landing that leads back to either. */
public class GroundMove extends PlatformerMove {
    public static final MoveParam EXHAUSTION_PER_BLOCK = MoveParam.factor("exhaustion_per_block", 0.0D);
    /** See {@link MoveContext#hugGround}. */
    public static final MoveParam SLOPE_GAIN = MoveParam.factor("slope_gain", 0.02D);

    private final Variant variant;

    public GroundMove(Properties properties, Variant variant) {
        super(properties);
        this.variant = variant;
    }

    @Override
    public void tick(MoveContext ctx) {
        boolean canRun = this.variant == Variant.RUN || (this.variant == Variant.LAND && ctx.allowed(PlatformerMoves.RUN));
        ctx.groundMotion(ctx.stickTargetSpeed(canRun));
        ctx.gravity();
        if (this.variant == Variant.RUN) {
            ctx.hugGround(ctx.param(this, SLOPE_GAIN));
        }
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        if (this.variant == Variant.LAND && ctx.state().moveTicks >= ctx.grace().landingLagTicks()) {
            return ctx.baseGroundMove();
        }
        return null;
    }

    @Override
    public double exhaustionPerBlock(MoveContext ctx) {
        return this.variant == Variant.RUN ? ctx.param(this, EXHAUSTION_PER_BLOCK) : 0.0D;
    }

    public enum Variant {
        WALK,
        RUN,
        LAND
    }
}
