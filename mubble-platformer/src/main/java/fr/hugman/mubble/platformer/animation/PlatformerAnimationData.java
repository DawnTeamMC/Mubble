package fr.hugman.mubble.platformer.animation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.EasingType;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * A platformer animation as authored, read and checked here so that files can be checked without a
 * client. The format is on the Resource packs page of the wiki.
 */
public record PlatformerAnimationData(float length, boolean loop, boolean linger, float blendIn, boolean bedrock, Facing face,
                                  Map<String, Map<Target, List<Frame>>> bones, Optional<Map<Target, List<Frame>>> body, Vector3f pivot) {
    public static final Set<String> PLAYER_BONES = Set.of("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg");
    private static final Vector3f DEFAULT_PIVOT = new Vector3f(0.0F, 0.9F, 0.0F);
    public static final float DEFAULT_BLEND_IN = 0.12F;

    public enum Target {
        ROTATION("rotation"),
        POSITION("position"),
        SCALE("scale");

        private final String key;

        Target(String key) {
            this.key = key;
        }
    }

    public enum Facing {
        FORWARD("forward"),
        /**
         * Side on to the path, the side looking at whoever watches. Authored for a player going
         * towards its left, and mirrored for one going right.
         */
        SIDE_TO_CAMERA("side_to_camera");

        private final String key;

        Facing(String key) {
            this.key = key;
        }

        static Facing byKey(String key) {
            for (var facing : values()) {
                if (facing.key.equals(key)) {
                    return facing;
                }
            }
            throw new JsonParseException("Unknown face '" + key + "', expected 'forward' or 'side_to_camera'");
        }
    }

    /**
     * The quarter turn that puts a player going towards {@code travelYaw} side on to its path,
     * facing a camera that sees it towards {@code viewYaw}: {@code 90} leaves the path to the left
     * of the body, {@code -90} to the right.
     */
    public static float sideTurnToCamera(float travelYaw, float viewYaw) {
        // the player faces the camera as much as it can: its front against the line of sight
        return Mth.sin((travelYaw - viewYaw) * Mth.DEG_TO_RAD) >= -1.0E-4F ? 90.0F : -90.0F;
    }

    public PlatformerAnimationData mirrored() {
        Map<String, Map<Target, List<Frame>>> bones = new LinkedHashMap<>();
        this.bones.forEach((bone, channels) -> bones.put(mirroredBone(bone), mirrored(channels)));
        return new PlatformerAnimationData(this.length, this.loop, this.linger, this.blendIn, this.bedrock, this.face,
                bones, this.body.map(PlatformerAnimationData::mirrored), new Vector3f(-this.pivot.x, this.pivot.y, this.pivot.z));
    }

    private static String mirroredBone(String bone) {
        if (bone.startsWith("right_")) {
            return "left_" + bone.substring("right_".length());
        }
        if (bone.startsWith("left_")) {
            return "right_" + bone.substring("left_".length());
        }
        return bone;
    }

    private static Map<Target, List<Frame>> mirrored(Map<Target, List<Frame>> channels) {
        Map<Target, List<Frame>> mirrored = new EnumMap<>(Target.class);
        channels.forEach((target, frames) -> mirrored.put(target, frames.stream()
                .map(frame -> new Frame(frame.time, mirrored(frame.pre, target), mirrored(frame.post, target), frame.smooth, frame.easing))
                .toList()));
        return mirrored;
    }

    /**
     * A turn around the sideways axis stays, the two others turn the other way, and a move sideways
     * goes to the other side.
     */
    private static Vector3f mirrored(Vector3f value, Target target) {
        return switch (target) {
            case ROTATION -> new Vector3f(value.x, -value.y, -value.z);
            case POSITION -> new Vector3f(-value.x, value.y, value.z);
            case SCALE -> new Vector3f(value);
        };
    }

    public record Frame(float time, Vector3f pre, Vector3f post, boolean smooth, EasingType easing) {
    }

    public static PlatformerAnimationData parse(JsonObject json) {
        float length = GsonHelper.getAsFloat(json, "length");
        if (length <= 0.0F) {
            throw new JsonParseException("An animation needs a positive length, got " + length);
        }
        boolean loop = GsonHelper.getAsBoolean(json, "loop", false);
        boolean linger = GsonHelper.getAsBoolean(json, "linger", false);
        float blendIn = GsonHelper.getAsFloat(json, "blend_in", DEFAULT_BLEND_IN);
        if (blendIn < 0.0F) {
            throw new JsonParseException("blend_in cannot be negative, got " + blendIn);
        }
        var axes = GsonHelper.getAsString(json, "axes", "java");
        if (!axes.equals("java") && !axes.equals("bedrock")) {
            throw new JsonParseException("Unknown axes '" + axes + "', expected 'java' or 'bedrock'");
        }
        var face = Facing.byKey(GsonHelper.getAsString(json, "face", "forward"));

        Map<String, Map<Target, List<Frame>>> bones = new LinkedHashMap<>();
        for (var bone : GsonHelper.getAsJsonObject(json, "bones", new JsonObject()).entrySet()) {
            if (!PLAYER_BONES.contains(bone.getKey())) {
                throw new JsonParseException("Unknown bone '" + bone.getKey() + "', expected one of " + PLAYER_BONES);
            }
            bones.put(bone.getKey(), channels(GsonHelper.convertToJsonObject(bone.getValue(), bone.getKey()), length));
        }

        Optional<Map<Target, List<Frame>>> body = Optional.empty();
        var pivot = DEFAULT_PIVOT;
        if (json.has("body")) {
            var bodyJson = GsonHelper.getAsJsonObject(json, "body");
            body = Optional.of(channels(bodyJson, length));
            if (bodyJson.has("pivot")) {
                pivot = vector(GsonHelper.getAsJsonArray(bodyJson, "pivot"));
            }
        }
        return new PlatformerAnimationData(length, loop, linger, blendIn, axes.equals("bedrock"), face, bones, body, pivot);
    }

    private static Map<Target, List<Frame>> channels(JsonObject json, float length) {
        Map<Target, List<Frame>> channels = new EnumMap<>(Target.class);
        for (var target : Target.values()) {
            if (json.has(target.key)) {
                var frames = frames(json.get(target.key));
                for (var frame : frames) {
                    if (frame.time < 0.0F || frame.time > length + 1.0E-4F) {
                        throw new JsonParseException("A keyframe at " + frame.time + "s is outside of the animation, which lasts " + length + "s");
                    }
                }
                if (!frames.isEmpty()) {
                    channels.put(target, frames);
                }
            }
        }
        return channels;
    }

    private static List<Frame> frames(JsonElement element) {
        List<Frame> frames = new ArrayList<>();
        if (element.isJsonArray() && !isVector(element.getAsJsonArray())) {
            for (var frame : element.getAsJsonArray()) {
                var object = GsonHelper.convertToJsonObject(frame, "keyframe");
                frames.add(frame(GsonHelper.getAsFloat(object, "time"), object.has("value") ? object.get("value") : object));
            }
        } else if (element.isJsonObject()) {
            for (var frame : element.getAsJsonObject().entrySet()) {
                float time;
                try {
                    time = Float.parseFloat(frame.getKey());
                } catch (NumberFormatException e) {
                    throw new JsonParseException("Keyframes keyed by time need numbers as keys, got '" + frame.getKey() + "'");
                }
                frames.add(frame(time, frame.getValue()));
            }
        } else {
            frames.add(frame(0.0F, element));
        }
        frames.sort(Comparator.comparingDouble(Frame::time));
        return frames;
    }

    private static Frame frame(float time, JsonElement value) {
        if (value.isJsonObject()) {
            var object = value.getAsJsonObject();
            var mode = GsonHelper.getAsString(object, "lerp_mode", GsonHelper.getAsString(object, "interpolation", "linear"));
            if (!mode.equals("linear") && !mode.equals("catmullrom")) {
                throw new JsonParseException("Unknown lerp_mode '" + mode + "', expected 'linear' or 'catmullrom'");
            }
            var postJson = object.has("post") ? object.get("post") : object.has("vector") ? object.get("vector") : object.get("value");
            if (postJson == null || !postJson.isJsonArray()) {
                throw new JsonParseException("A keyframe needs a 'post', 'vector' or 'value' of three numbers");
            }
            var post = vector(postJson.getAsJsonArray());
            var pre = object.has("pre") ? vector(GsonHelper.getAsJsonArray(object, "pre")) : post;
            var easing = object.has("easing")
                    ? EasingType.CODEC.parse(JsonOps.INSTANCE, object.get("easing")).getOrThrow(error -> new JsonParseException("Unknown easing " + object.get("easing") + ": " + error))
                    : EasingType.LINEAR;
            return new Frame(time, pre, post, mode.equals("catmullrom"), easing);
        }
        if (!value.isJsonArray()) {
            throw new JsonParseException("A keyframe value is three numbers, got " + value);
        }
        var vector = vector(value.getAsJsonArray());
        return new Frame(time, vector, vector, false, EasingType.LINEAR);
    }

    private static boolean isVector(JsonArray array) {
        return array.size() == 3 && array.get(0).isJsonPrimitive();
    }

    private static Vector3f vector(JsonArray array) {
        if (array.size() != 3) {
            throw new JsonParseException("Expected three numbers, got " + array);
        }
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }
}
