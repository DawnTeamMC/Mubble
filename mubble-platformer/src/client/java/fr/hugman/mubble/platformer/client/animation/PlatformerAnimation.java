package fr.hugman.mubble.platformer.client.animation;

import fr.hugman.mubble.platformer.animation.PlatformerAnimationData;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The animation of one platformer move, as loaded: the limbs played with the vanilla keyframe API,
 * the whole body read back from a channel of its own.
 */
@Environment(EnvType.CLIENT)
public record PlatformerAnimation(Identifier id, AnimationDefinition limbs, Optional<AnimationDefinition> body, Vector3f pivot, boolean linger, float blendIn,
                              PlatformerAnimationData.Facing face, @Nullable PlatformerAnimation mirror) {
    public static final String BODY_BONE = "body_transform";
    /** A model of a single bone, which the whole body channel animates to read the values back. */
    static final ModelPart BODY_ROOT = new ModelPart(List.of(), Map.of(BODY_BONE, new ModelPart(List.of(), Map.of())));
    static final ModelPart BODY_PART = BODY_ROOT.getChild(BODY_BONE);

    public float lengthInSeconds() {
        return Math.max(this.limbs.lengthInSeconds(), this.body.map(AnimationDefinition::lengthInSeconds).orElse(0.0F));
    }

    public boolean looping() {
        return this.limbs.looping();
    }

    /**
     * Itself when the path is to the left of the player, its mirror image when it is to the right.
     */
    public PlatformerAnimation turned(float turn) {
        return turn < 0.0F && this.mirror != null ? this.mirror : this;
    }

    KeyframeAnimation bakedBody() {
        return this.body.orElseThrow().bake(BODY_ROOT);
    }
}
