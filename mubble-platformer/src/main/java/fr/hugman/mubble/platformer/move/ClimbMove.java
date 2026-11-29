package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.sim.MoveContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/**
 * Climbing, on the numbers of vanilla: pushing into the wall or holding jump climbs, crouch holds
 * on, and the player otherwise slides down.
 */
public class ClimbMove extends PlatformerMove {
    public static final MoveParam CLIMB_SPEED = MoveParam.speed("climb_speed", 0.2D);
    public static final MoveParam MAX_SPEED = MoveParam.speed("speed_cap", 0.15D);
    public static final MoveParam ACCEL = MoveParam.speed("side_accel", 0.05D);
    public static final MoveParam TURN_SPEED = MoveParam.degrees("turn_speed", 20.0D);

    public ClimbMove(Properties properties) {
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
        state.spunThisAir = false;
    }

    @Override
    public void tick(MoveContext ctx) {
        var state = ctx.state();
        if (ctx.jumpBuffered()) {
            ctx.consumeJump();
        }

        double max = ctx.param(this, MAX_SPEED);
        double accel = ctx.param(this, ACCEL);
        double walk = ctx.tuning().walkSpeed();
        state.vx = Mth.clamp(state.vx + Mth.clamp(ctx.stickX() * walk - state.vx, -accel, accel), -max, max);
        state.vz = Mth.clamp(state.vz + Mth.clamp(ctx.stickZ() * walk - state.vz, -accel, accel), -max, max);
        if (ctx.hasStick()) {
            ctx.turnFacing(ctx.stickYaw(), ctx.param(this, TURN_SPEED));
        }

        // as vanilla: climbing sets the speed after the move. Crouch climbs down scaffolding and
        // sinks into powder snow rather than holding on
        boolean falling = state.vy <= 0.0D;
        double vy = Math.max(state.vy, -max);
        var climbable = ctx.climbable();
        if (vy < 0.0D && ctx.crouchHeld() && (climbable == null || !climbable.is(Blocks.SCAFFOLDING) && !climbable.is(Blocks.POWDER_SNOW))) {
            vy = 0.0D;
        }
        ctx.setDisplacement(state.vx, vy, state.vz);
        if (ctx.jumpHeld() || ctx.stickPushesIntoWall()) {
            vy = ctx.param(this, CLIMB_SPEED);
        }
        state.vy = (vy - ctx.tuning().effectiveGravity(falling)) * ctx.tuning().modifiedAirDrag(LivingEntity.BASE_VERTICAL_AIR_DRAG);
    }

    @Override
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        if (ctx.onClimbable()) {
            return null;
        }
        return ctx.state().grounded ? ctx.baseGroundMove() : PlatformerMoves.FALL;
    }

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
