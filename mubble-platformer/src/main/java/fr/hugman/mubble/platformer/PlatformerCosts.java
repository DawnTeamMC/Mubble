package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * @param hungerGatesSpeedMoves whether the {@code #mubble:speed} moves need food, as sprinting does
 */
public record PlatformerCosts(boolean exhaustion, boolean hungerGatesSpeedMoves) {
    public static final Codec<PlatformerCosts> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("exhaustion").forGetter(PlatformerCosts::exhaustion),
            Codec.BOOL.fieldOf("hunger_gates_speed_moves").forGetter(PlatformerCosts::hungerGatesSpeedMoves)
    ).apply(instance, PlatformerCosts::new));
}
