package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;

public class SideSomersaultMove extends ArcMove {
    public static final MoveParam SIDE_SPEED = MoveParam.speed("side_speed", 0.15D);

    public SideSomersaultMove(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEnter(MoveContext ctx) {
        return ctx.state().move == PlatformerMoves.SKID && ctx.jumpBuffered();
    }

    @Override
    protected void launchHorizontally(MoveContext ctx) {
        float yaw = SkidMove.targetYaw(ctx);
        ctx.setHorizontal(yaw, ctx.param(this, SIDE_SPEED));
        ctx.faceYaw(yaw);
    }
}
