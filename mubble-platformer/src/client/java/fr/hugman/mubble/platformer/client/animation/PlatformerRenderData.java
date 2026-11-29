package fr.hugman.mubble.platformer.client.animation;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.AnimationState;
import org.jspecify.annotations.Nullable;

/**
 * What the render state of a player carries about its platformer animation. {@link #NONE} leaves
 * the model alone.
 *
 * @param weight how far the model is into {@code animation}, from 0 (all {@code previous}) to 1
 * @param turn the side-on turn of the animation, in degrees towards the left of the way the move
 *     faces
 */
@Environment(EnvType.CLIENT)
public record PlatformerRenderData(@Nullable PlatformerAnimation animation, AnimationState state,
                               @Nullable PlatformerAnimation previous, AnimationState previousState, float weight, float turn) {
    public static final PlatformerRenderData NONE = new PlatformerRenderData(null, new AnimationState(), null, new AnimationState(), 1.0F, 0.0F);

    public boolean isPlaying() {
        return this.animation != null || this.blending() && this.previous != null;
    }

    public boolean blending() {
        return this.weight < 1.0F;
    }

    /** Vanilla's own body rotations then stay out of it. */
    public boolean drivesBody() {
        return this.turn != 0.0F
                || this.animation != null && this.animation.body().isPresent()
                || this.blending() && this.previous != null && this.previous.body().isPresent();
    }
}
