package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.cue.CueEvent;
import fr.hugman.mubble.platformer.sim.MoveContext;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * Swimming, on the numbers of vanilla. On top, jump strokes up or jumps out from the surface,
 * crouch pounds, and action dashes.
 */
public class SwimMove extends PlatformerMove {
    public static final MoveParam ACCEL = MoveParam.speed("accel", LivingEntity.BASE_SWIM_SPEED);
    public static final MoveParam DRAG = MoveParam.factor("drag", LivingEntity.WATER_DRAG);
    public static final MoveParam SPRINT_DRAG = MoveParam.factor("sprint_drag", LivingEntity.SPRINTING_WATER_DRAG);
    public static final MoveParam RISE = MoveParam.speed("rise", 0.04D);
    public static final MoveParam SINK = MoveParam.speed("sink", 0.04D);
    /** Upward speed a press of jump strokes up to, under the surface. */
    public static final MoveParam STROKE = MoveParam.speed("stroke", 0.2D);
    /** The deepest the feet may be for jump to jump out of the water rather than stroke. */
    public static final MoveParam SURFACE_DEPTH = MoveParam.blocks("surface_depth", 1.4D);
    public static final MoveParam TURN_SPEED = MoveParam.degrees("turn_speed", 15.0D);

    /** As vanilla's, which only writes it out in {@code LivingEntity.travelInWater}. */
    private static final double STRIDER_DRAG = 0.546D;

    public SwimMove(Properties properties) {
        super(properties);
    }

    @Override
    public void enter(MoveContext ctx) {
        var state = ctx.state();
        state.chainIndex = 0;
        state.chainWindow = 0;
        state.arcGravity = 0.0D;
        state.jumpCut = true;
        state.divedThisAir = false;
    }

    @Override
    public void tick(MoveContext ctx) {
        var state = ctx.state();
        boolean falling = state.vy <= 0.0D;
        if (ctx.jumpBuffered()) {
            ctx.consumeJump();
            state.vy = Math.max(state.vy, ctx.param(this, STROKE));
            ctx.emit(CueEvent.BOOST, state.vy);
        }
        if (ctx.jumpHeld() && ctx.inDeepWater()) {
            state.vy += ctx.param(this, RISE);
        }
        if (ctx.crouchHeld()) {
            state.vy -= ctx.param(this, SINK);
        }

        var tuning = ctx.tuning();
        double drag = ctx.param(this, ctx.sprintHeld() ? SPRINT_DRAG : DRAG);
        double accel = ctx.param(this, ACCEL);
        double strider = tuning.waterEfficiency() * (state.grounded ? 1.0D : 0.5D);
        if (strider > 0.0D) {
            drag += (STRIDER_DRAG - drag) * strider;
            accel += (tuning.movementSpeed() - accel) * strider;
        }
        if (tuning.dolphinsGrace()) {
            drag = LivingEntity.DOLPHINS_GRACE_WATER_DRAG;
        }
        state.vx += ctx.stickX() * accel;
        state.vz += ctx.stickZ() * accel;
        if (ctx.hasStick()) {
            ctx.turnFacing(ctx.stickYaw(), ctx.param(this, TURN_SPEED));
        }

        // as vanilla: the player moves with the speed of the tick, then the water slows it down
        ctx.setDisplacement(state.vx, state.vy, state.vz);
        state.vx *= drag;
        state.vz *= drag;
        // vanilla's vertical drag, and its slow sink of a player who does nothing in water
        state.vy = state.vy * LivingEntity.WATER_DRAG - tuning.effectiveGravity(falling) / 16.0D;
    }

    @Override
    public boolean allowsInterruption(PlatformerMove next, MoveContext ctx) {
        return next == PlatformerMoves.JUMP || next == PlatformerMoves.GROUND_POUND || next == PlatformerMoves.SWIM_DASH || next == PlatformerMoves.LEDGE_GRAB;
    }

    /** Touching the bottom is not a landing. */
    @Override
    @Nullable
    public PlatformerMove onLand(MoveContext ctx) {
        return null;
    }

    @Override
    public boolean negatesFallDamage(MoveContext ctx) {
        return true;
    }
}
