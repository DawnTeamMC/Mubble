package fr.hugman.mubble.platformer.client.animation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.hugman.mubble.Mubble;
import fr.hugman.mubble.platformer.animation.PlatformerAnimationData;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.EasingType;
import net.minecraft.util.profiling.ProfilerFiller;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Loads the platformer animations from
 * {@code assets/<namespace>/animations/platformer/<path>.json}, reloaded with the other resources.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerAnimationLoader extends SimplePreparableReloadListener<Map<Identifier, PlatformerAnimation>> {
    private static final Logger LOGGER = LogManager.getLogger(Mubble.MOD_ID);
    public static final FileToIdConverter LISTER = FileToIdConverter.json("animations/platformer");

    @Override
    protected Map<Identifier, PlatformerAnimation> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, PlatformerAnimation> animations = new HashMap<>();
        for (var entry : LISTER.listMatchingResources(manager).entrySet()) {
            var id = LISTER.fileToId(entry.getKey());
            try (Reader reader = entry.getValue().openAsReader()) {
                animations.put(id, parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception exception) {
                LOGGER.error("Could not load the platformer animation {} from {}", id, entry.getKey(), exception);
            }
        }
        return animations;
    }

    @Override
    protected void apply(Map<Identifier, PlatformerAnimation> animations, ResourceManager manager, ProfilerFiller profiler) {
        PlatformerAnimations.set(animations);
    }

    public static PlatformerAnimation parse(Identifier id, JsonObject json) {
        var data = PlatformerAnimationData.parse(json);
        var mirror = data.face() == PlatformerAnimationData.Facing.SIDE_TO_CAMERA
                ? build(id.withPath(path -> path + "/mirrored"), data.mirrored(), null)
                : null;
        return build(id, data, mirror);
    }

    private static PlatformerAnimation build(Identifier id, PlatformerAnimationData data, @Nullable PlatformerAnimation mirror) {
        var limbs = AnimationDefinition.Builder.withLength(data.length());
        if (data.loop()) {
            limbs.looping();
        }
        data.bones().forEach((bone, channels) -> addChannels(limbs, bone, channels, data.bedrock()));

        Optional<AnimationDefinition> body = data.body().map(channels -> {
            var builder = AnimationDefinition.Builder.withLength(data.length());
            if (data.loop()) {
                builder.looping();
            }
            addChannels(builder, PlatformerAnimation.BODY_BONE, channels, data.bedrock());
            return builder.build();
        });
        return new PlatformerAnimation(id, limbs.build(), body, new Vector3f(data.pivot()), data.linger(), data.blendIn(), data.face(), mirror);
    }

    private static void addChannels(AnimationDefinition.Builder builder, String bone, Map<PlatformerAnimationData.Target, List<PlatformerAnimationData.Frame>> channels, boolean bedrock) {
        channels.forEach((target, frames) -> {
            var keyframes = frames.stream().map(frame -> keyframe(frame, target, bedrock)).toArray(Keyframe[]::new);
            builder.addAnimation(bone, new AnimationChannel(channelTarget(target), keyframes));
        });
    }

    private static AnimationChannel.Target channelTarget(PlatformerAnimationData.Target target) {
        return switch (target) {
            case ROTATION -> AnimationChannel.Targets.ROTATION;
            case POSITION -> AnimationChannel.Targets.POSITION;
            case SCALE -> AnimationChannel.Targets.SCALE;
        };
    }

    private static Keyframe keyframe(PlatformerAnimationData.Frame frame, PlatformerAnimationData.Target target, boolean bedrock) {
        var curve = frame.smooth() ? AnimationChannel.Interpolations.CATMULLROM : AnimationChannel.Interpolations.LINEAR;
        var easing = frame.easing();
        // vanilla interpolates towards a keyframe with that keyframe's interpolation: its easing shapes the way to it
        AnimationChannel.Interpolation interpolation = easing == EasingType.LINEAR ? curve
                : (vector, alpha, keyframes, prev, next, scale) -> curve.apply(vector, easing.apply(alpha), keyframes, prev, next, scale);
        return new Keyframe(frame.time(), convert(frame.pre(), target, bedrock), convert(frame.post(), target, bedrock), interpolation);
    }

    private static Vector3f convert(Vector3f value, PlatformerAnimationData.Target target, boolean bedrock) {
        return switch (target) {
            case ROTATION -> bedrock
                    ? KeyframeAnimations.degreeVec(-value.x, -value.y, value.z)
                    : KeyframeAnimations.degreeVec(value.x, value.y, value.z);
            case POSITION -> bedrock
                    ? KeyframeAnimations.posVec(-value.x, value.y, value.z)
                    : KeyframeAnimations.posVec(value.x, value.y, value.z);
            case SCALE -> KeyframeAnimations.scaleVec(value.x, value.y, value.z);
        };
    }
}
