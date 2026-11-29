package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The grace mechanics of a profile.
 *
 * @param ledgeFacingDot how squarely the player has to face a ledge, as the cosine of the largest
 *     angle allowed
 * @param landingLagTicks ticks of the landing state, which every move can cancel anyway
 */
public record PlatformerGrace(
        int coyoteTicks,
        int jumpBufferMs,
        int actionBufferMs,
        int chainWindowTicks,
        double ledgeMagnetism,
        double ledgeFacingDot,
        int ledgeRegrabTicks,
        double cornerCorrection,
        int wallJumpLeniencyTicks,
        int landingLagTicks
) {
    public static final Codec<PlatformerGrace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 40).fieldOf("coyote_ticks").forGetter(PlatformerGrace::coyoteTicks),
            Codec.intRange(0, 2000).fieldOf("jump_buffer_ms").forGetter(PlatformerGrace::jumpBufferMs),
            Codec.intRange(0, 2000).fieldOf("action_buffer_ms").forGetter(PlatformerGrace::actionBufferMs),
            Codec.intRange(0, 40).fieldOf("chain_window_ticks").forGetter(PlatformerGrace::chainWindowTicks),
            Codec.doubleRange(0.0D, 2.0D).fieldOf("ledge_magnetism").forGetter(PlatformerGrace::ledgeMagnetism),
            Codec.doubleRange(-1.0D, 1.0D).fieldOf("ledge_facing_dot").forGetter(PlatformerGrace::ledgeFacingDot),
            Codec.intRange(0, 200).fieldOf("ledge_regrab_ticks").forGetter(PlatformerGrace::ledgeRegrabTicks),
            Codec.doubleRange(0.0D, 1.0D).fieldOf("corner_correction").forGetter(PlatformerGrace::cornerCorrection),
            Codec.intRange(0, 40).fieldOf("wall_jump_leniency_ticks").forGetter(PlatformerGrace::wallJumpLeniencyTicks),
            Codec.intRange(0, 40).fieldOf("landing_lag_ticks").forGetter(PlatformerGrace::landingLagTicks)
    ).apply(instance, PlatformerGrace::new));
}
