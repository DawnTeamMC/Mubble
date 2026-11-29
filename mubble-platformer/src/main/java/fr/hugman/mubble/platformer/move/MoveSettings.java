package fr.hugman.mubble.platformer.move;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.hugman.mubble.platformer.cue.MoveCues;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * What a profile says about one of its moves. A move the profile does not list is never available
 * under it.
 */
public record MoveSettings(
        float exhaustion,
        Optional<Boolean> handsBusy,
        Optional<Identifier> animation,
        MoveCues cues,
        Map<String, Double> params
) {
    public static final MoveSettings DEFAULT = new MoveSettings(0.0F, Optional.empty(), Optional.empty(), MoveCues.NONE, Map.of());

    private static final Codec<MoveSettings> UNCHECKED_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.floatRange(0.0F, 40.0F).optionalFieldOf("exhaustion", 0.0F).forGetter(MoveSettings::exhaustion),
            Codec.BOOL.optionalFieldOf("hands_busy").forGetter(MoveSettings::handsBusy),
            Identifier.CODEC.optionalFieldOf("animation").forGetter(MoveSettings::animation),
            MoveCues.CODEC.optionalFieldOf("cues", MoveCues.NONE).forGetter(MoveSettings::cues),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("params", Map.of()).forGetter(MoveSettings::params)
    ).apply(instance, MoveSettings::new));

    /**
     * An unknown or out-of-range parameter fails the profile, since a typo would otherwise look
     * like a parameter left at its default.
     */
    public static Codec<MoveSettings> codecFor(PlatformerMove move) {
        return UNCHECKED_CODEC.validate(settings -> {
            for (var entry : settings.params.entrySet()) {
                var param = move.param(entry.getKey());
                if (param.isEmpty()) {
                    return DataResult.error(() -> "Unknown parameter '" + entry.getKey() + "' for move " + move + ", expected one of " + move.params().stream().map(MoveParam::name).toList());
                }
                if (!param.get().accepts(entry.getValue())) {
                    return DataResult.error(() -> "Parameter '" + entry.getKey() + "' of move " + move + " must be within [" + param.get().min() + ", " + param.get().max() + "], got " + entry.getValue());
                }
            }
            return DataResult.success(settings);
        });
    }

    public double get(MoveParam param) {
        var value = this.params.get(param.name());
        return value == null ? param.defaultValue() : value;
    }

    public int ticks(MoveParam param) {
        return (int) Math.round(this.get(param));
    }

    public boolean handsBusy(PlatformerMove move) {
        return this.handsBusy.orElse(move.handsBusyByDefault());
    }
}
