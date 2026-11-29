package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Applied through vanilla's {@code fall_damage_multiplier} and {@code safe_fall_distance} while the
 * profile is active. Some landings negate the fall whatever these say.
 */
public record PlatformerFallDamage(double multiplier, double safeDistanceBonus) {
    public static final Codec<PlatformerFallDamage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0.0D, 16.0D).fieldOf("multiplier").forGetter(PlatformerFallDamage::multiplier),
            Codec.doubleRange(0.0D, 256.0D).fieldOf("safe_distance_bonus").forGetter(PlatformerFallDamage::safeDistanceBonus)
    ).apply(instance, PlatformerFallDamage::new));
}
