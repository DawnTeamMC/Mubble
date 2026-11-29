package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import org.jspecify.annotations.Nullable;

public class GroundPoundLandMove extends PlatformerMove {
    public static final MoveParam TICKS = MoveParam.ticks("ticks", 8.0D);
    /** Ticks after the impact during which a jump is a ground pound jump. */
    public static final MoveParam JUMP_WINDOW = MoveParam.ticks("jump_window_ticks", 5.0D);
    /** Ticks after the impact during which crouch and action roll out of it. */
    public static final MoveParam ROLL_WINDOW = MoveParam.ticks("roll_window_ticks", 6.0D);
    public static final MoveParam ROLL_SPEED = MoveParam.speed("roll_speed", 0.8D);

    public GroundPoundLandMove(Properties properties) {
        super(properties);
    }

    @Override
    public void tick(MoveContext ctx) {
        ctx.setHorizontal(ctx.state().facing, 0.0D);
        ctx.gravity();
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        return ctx.state().moveTicks >= ctx.settings(this).ticks(TICKS) ? ctx.baseGroundMove() : null;
    }

    @Override
    public boolean allowsInterruption(PlatformerMove next, MoveContext ctx) {
        if (next == PlatformerMoves.GROUND_POUND_JUMP) {
            return true;
        }
        return next == PlatformerMoves.ROLL && ctx.state().moveTicks < ctx.settings(this).ticks(ROLL_WINDOW);
    }
}
