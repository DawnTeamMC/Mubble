package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;

/** The jump, and the double and triple jumps it chains into, right after landing while moving. */
public class JumpMove extends ArcMove {
    /** Share of the run speed needed for the jump to chain. */
    public static final MoveParam MIN_SPEED = MoveParam.factor("min_speed", 0.0D);

    /** 0 for the jump, 1 for the double, 2 for the triple. */
    private final int chainIndex;

    public JumpMove(Properties properties, int chainIndex) {
        super(properties);
        this.chainIndex = chainIndex;
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        if (!ctx.canJumpFromHere() || !ctx.jumpBuffered()) {
            return false;
        }
        if (this.chainIndex == 0) {
            return true;
        }
        var state = ctx.state();
        return state.chainIndex == this.chainIndex
                && state.chainWindow > 0
                && ctx.horizontalSpeed() >= ctx.param(this, MIN_SPEED) * ctx.tuning().effectiveRunSpeed();
    }
}
