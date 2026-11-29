package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What a profile suggests to the camera, which a player can tell the client to ignore. Hence a
 * scale rather than a modifier on {@code minecraft:camera_distance}, which would come from the
 * server and move the vanilla camera too.
 */
public record PlatformerCameraHints(double distanceScale, double fovKickScale) {
    public static final PlatformerCameraHints NEUTRAL = new PlatformerCameraHints(1.0D, 1.0D);
    public static final Codec<PlatformerCameraHints> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0.0D, 4.0D).fieldOf("distance_scale").forGetter(PlatformerCameraHints::distanceScale),
            Codec.doubleRange(0.0D, 4.0D).fieldOf("fov_kick_scale").forGetter(PlatformerCameraHints::fovKickScale)
    ).apply(instance, PlatformerCameraHints::new));
}
