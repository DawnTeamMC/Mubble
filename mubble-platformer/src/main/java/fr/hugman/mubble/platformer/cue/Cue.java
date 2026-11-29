package fr.hugman.mubble.platformer.cue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;

/**
 * A sound, particles and a rumble a move plays at some point, see {@link CueEvent}. With
 * {@code surface}, the particles are those of the block touched, so that a landing on sand looks
 * like sand.
 *
 * @param countPerSpeed more particles per block per tick of speed: the landing speed for a landing,
 *     the horizontal speed otherwise
 * @param interval ticks between two plays of a {@link CueEvent#TICK} cue
 */
public record Cue(
        Optional<Holder<SoundEvent>> sound,
        float volume,
        float pitch,
        Optional<ParticleOptions> particle,
        boolean surface,
        CueShape shape,
        int count,
        float countPerSpeed,
        float spread,
        float speed,
        int interval,
        Optional<Rumble> rumble
) {
    public static final Codec<Cue> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            SoundEvent.CODEC.optionalFieldOf("sound").forGetter(Cue::sound),
            ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("volume", 1.0F).forGetter(Cue::volume),
            ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("pitch", 1.0F).forGetter(Cue::pitch),
            ParticleTypes.CODEC.optionalFieldOf("particle").forGetter(Cue::particle),
            Codec.BOOL.optionalFieldOf("surface", false).forGetter(Cue::surface),
            CueShape.CODEC.optionalFieldOf("shape", CueShape.BURST).forGetter(Cue::shape),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("count", 0).forGetter(Cue::count),
            Codec.floatRange(0.0F, 1000.0F).optionalFieldOf("count_per_speed", 0.0F).forGetter(Cue::countPerSpeed),
            Codec.floatRange(0.0F, 16.0F).optionalFieldOf("spread", 0.3F).forGetter(Cue::spread),
            Codec.floatRange(0.0F, 16.0F).optionalFieldOf("speed", 0.05F).forGetter(Cue::speed),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("interval", 1).forGetter(Cue::interval),
            Rumble.CODEC.optionalFieldOf("rumble").forGetter(Cue::rumble)
    ).apply(instance, Cue::new));

    public int particleCount(double speed) {
        return this.count + (int) Math.floor(this.countPerSpeed * Math.max(0.0D, speed));
    }

    /** A short rumble of the controller, from 0 to 1 on each motor. */
    public record Rumble(float strong, float weak, int ticks, boolean scaleWithSpeed) {
        public static final Codec<Rumble> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("strong", 0.0F).forGetter(Rumble::strong),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("weak", 0.0F).forGetter(Rumble::weak),
                Codec.intRange(1, 100).optionalFieldOf("ticks", 2).forGetter(Rumble::ticks),
                Codec.BOOL.optionalFieldOf("scale_with_speed", false).forGetter(Rumble::scaleWithSpeed)
        ).apply(instance, Rumble::new));

        public float scale(double speed) {
            return this.scaleWithSpeed ? (float) Math.clamp(speed, 0.0D, 1.0D) : 1.0F;
        }
    }
}
