package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How lenient the server is with what a client claims: margins for rounding and latency, not
 * gameplay.
 *
 * @param impulseWindowTicks how long after the server pushed a player a client may report that push
 * @param freeImpulse a change of velocity small enough to come from the world, such as entities
 *     shoving each other
 * @param freeImpulseBudget how much such changes may add up to in a row: without a bound, claiming
 *     one every tick would beat gravity
 * @param freeImpulseRecovery how much of the budget comes back every tick, kept under gravity
 */
public record PlatformerValidation(double positionTolerance, double displacementTolerance, int impulseWindowTicks, double freeImpulse, double impulseMargin,
                                   double freeImpulseBudget, double freeImpulseRecovery) {
    public static final PlatformerValidation DEFAULT = new PlatformerValidation(0.1D, 0.05D, 40, 0.15D, 0.3D, 0.45D, 0.02D);
    public static final Codec<PlatformerValidation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0.0D, 16.0D).fieldOf("position_tolerance").forGetter(PlatformerValidation::positionTolerance),
            Codec.doubleRange(0.0D, 16.0D).fieldOf("displacement_tolerance").forGetter(PlatformerValidation::displacementTolerance),
            Codec.intRange(0, 1200).fieldOf("impulse_window_ticks").forGetter(PlatformerValidation::impulseWindowTicks),
            Codec.doubleRange(0.0D, 16.0D).fieldOf("free_impulse").forGetter(PlatformerValidation::freeImpulse),
            Codec.doubleRange(0.0D, 16.0D).fieldOf("impulse_margin").forGetter(PlatformerValidation::impulseMargin),
            Codec.doubleRange(0.0D, 16.0D).optionalFieldOf("free_impulse_budget", DEFAULT.freeImpulseBudget()).forGetter(PlatformerValidation::freeImpulseBudget),
            Codec.doubleRange(0.0D, 16.0D).optionalFieldOf("free_impulse_recovery", DEFAULT.freeImpulseRecovery()).forGetter(PlatformerValidation::freeImpulseRecovery)
    ).apply(instance, PlatformerValidation::new));
}
