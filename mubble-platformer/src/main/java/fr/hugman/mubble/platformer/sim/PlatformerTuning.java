package fr.hugman.mubble.platformer.sim;

import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import fr.hugman.mubble.platformer.PlatformerAttributes;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * The numbers one step runs on: the profile, through the attributes and effects the player has at
 * that moment. Both sides build it from synced data, so they agree.
 */
public record PlatformerTuning(
        PlatformerProfile profile,
        Predicate<PlatformerMove> allowed,
        double runSpeed,
        double movementSpeed,
        double speedRatio,
        double jumpHeight,
        double gravity,
        double airDrag,
        double airDragModifier,
        double airControl,
        int coyoteTicks,
        double rollBoost,
        double wallSlideSpeed,
        double groundPoundSpeed,
        double sneakingSpeed,
        double stepHeight,
        int levitation,
        boolean slowFalling,
        double waterEfficiency,
        boolean dolphinsGrace
) {
    /** As vanilla's {@code LivingEntity.getEffectiveGravity}. */
    private static final double SLOW_FALLING_GRAVITY = 0.01D;
    private static final Identifier SPRINTING_MODIFIER = Identifier.withDefaultNamespace("sprinting");

    public static PlatformerTuning of(Player player, PlatformerProfile profile, Predicate<PlatformerMove> allowed) {
        var levitation = player.getEffect(MobEffects.LEVITATION);
        var movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        double walkingSpeed = walkingSpeed(movementSpeed);
        return new PlatformerTuning(
                profile,
                allowed,
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_RUN_SPEED),
                walkingSpeed,
                movementSpeed == null || movementSpeed.getBaseValue() <= 0.0D ? 1.0D : walkingSpeed / movementSpeed.getBaseValue(),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_JUMP_HEIGHT) * jumpStrengthScale(player),
                player.getAttributeValue(Attributes.GRAVITY),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_AIR_DRAG),
                player.getAttributeValue(Attributes.AIR_DRAG_MODIFIER),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_AIR_CONTROL),
                (int) Math.round(player.getAttributeValue(PlatformerAttributes.PLATFORMER_COYOTE_TICKS)),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_ROLL_BOOST),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_WALL_SLIDE_SPEED),
                player.getAttributeValue(PlatformerAttributes.PLATFORMER_GROUND_POUND_SPEED),
                player.getAttributeValue(Attributes.SNEAKING_SPEED),
                player.getAttributeValue(Attributes.STEP_HEIGHT),
                levitation == null ? -1 : levitation.getAmplifier(),
                player.hasEffect(MobEffects.SLOW_FALLING),
                player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY),
                player.hasEffect(MobEffects.DOLPHINS_GRACE)
        );
    }

    /**
     * How much higher the vanilla jump strength and jump boost make a jump: vanilla takes off at
     * their sum, and a height goes with the square of the take-off speed.
     */
    private static double jumpStrengthScale(Player player) {
        double strength = player.getAttributeValue(Attributes.JUMP_STRENGTH) + player.getJumpBoostPower();
        double ratio = strength / Attributes.JUMP_STRENGTH.value().getDefaultValue();
        return ratio * ratio;
    }

    /** Without the sprinting bonus: the layer has its own run. */
    private static double walkingSpeed(@Nullable AttributeInstance instance) {
        if (instance == null) {
            return 0.0D;
        }
        double value = instance.getValue();
        var sprinting = instance.getModifier(SPRINTING_MODIFIER);
        if (sprinting != null && sprinting.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
            value /= 1.0D + sprinting.amount();
        }
        return value;
    }

    public double walkSpeed() {
        return this.profile.physics().ground().walkSpeed() * this.speedRatio;
    }

    public double effectiveRunSpeed() {
        return this.runSpeed * this.speedRatio;
    }

    public double effectiveAirDrag() {
        return this.modifiedAirDrag(this.airDrag);
    }

    /** As vanilla applies it to its own drags, in {@code LivingEntity.computeModifiedFriction}. */
    public double modifiedAirDrag(double drag) {
        return Mth.clamp(1.0D - (1.0D - drag) * this.airDragModifier, 0.0D, 1.0D);
    }

    public double baseGravity() {
        return this.profile.physics().gravity().baseGravity();
    }

    /** As {@code LivingEntity.getEffectiveGravity}: slow falling lowers it on the way down. */
    public double effectiveGravity(boolean falling) {
        return falling && this.slowFalling ? Math.min(this.gravity, SLOW_FALLING_GRAVITY) : this.gravity;
    }

    /**
     * The profile's gravities are written against the default gravity attribute, so that a gravity
     * modifier or slow falling bends them as it bends vanilla's.
     */
    public double gravityScale(boolean falling) {
        return this.effectiveGravity(falling) / Attributes.GRAVITY.value().getDefaultValue();
    }
}
