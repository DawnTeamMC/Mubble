package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;

public class BackflipMove extends ArcMove {
    public static final MoveParam BACK_SPEED = MoveParam.speed("back_speed", 0.08D);
    /** Share of the run speed above which crouching and jumping is a long jump instead. */
    public static final MoveParam MAX_SPEED = MoveParam.factor("max_speed", 0.3D);

    public BackflipMove(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        return ctx.state().grounded
                && ctx.crouchHeld()
                && ctx.jumpBuffered()
                && ctx.horizontalSpeed() <= ctx.param(this, MAX_SPEED) * ctx.tuning().effectiveRunSpeed();
    }

    @Override
    protected void launchHorizontally(MoveContext ctx) {
        float facing = ctx.state().facing;
        double speed = ctx.param(this, BACK_SPEED);
        ctx.setVelocity(-MoveContext.directionX(facing) * speed, ctx.state().vy, -MoveContext.directionZ(facing) * speed);
    }
}
