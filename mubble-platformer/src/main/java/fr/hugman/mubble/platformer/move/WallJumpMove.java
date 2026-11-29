package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;

/** Kicking off a wall, up and away from it, while sliding down it or a few ticks after. */
public class WallJumpMove extends ArcMove {
    public static final MoveParam PUSH = MoveParam.speed("push", 0.35D);
    /** So that the kick is not undone right away. */
    public static final MoveParam LOCK_TICKS = MoveParam.ticks("lock_ticks", 6.0D);

    public WallJumpMove(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        var state = ctx.state();
        return !state.grounded && ctx.jumpBuffered() && (state.move == PlatformerMoves.WALL_SLIDE || state.wallLeniency > 0);
    }

    @Override
    protected void launchHorizontally(MoveContext ctx) {
        var state = ctx.state();
        double push = ctx.param(this, PUSH);
        state.vx = state.wallNormalX * push;
        state.vz = state.wallNormalZ * push;
        state.wallLeniency = 0;
        state.controlLock = ctx.settings(this).ticks(LOCK_TICKS);
        ctx.faceYaw(MoveContext.yawOf(state.wallNormalX, state.wallNormalZ));
    }

    @Override
    public void tick(MoveContext ctx) {
        ctx.airMotion(ctx.state().controlLock > 0 ? 0.0D : ctx.param(this, AIR_CONTROL));
        ctx.gravity();
    }
}
