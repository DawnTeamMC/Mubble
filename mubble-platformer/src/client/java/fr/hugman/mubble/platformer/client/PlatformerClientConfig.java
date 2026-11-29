package fr.hugman.mubble.platformer.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.hugman.mubble.Mubble;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The client settings, in {@code config/mubble-platformer-client.json}. Missing or invalid fields
 * keep their default, and the file is written back with every field, so that it documents itself.
 */
@Environment(EnvType.CLIENT)
public record PlatformerClientConfig(
        boolean orbitCamera,
        boolean autoCameraKeyboard,
        boolean autoCameraController,
        double autoCameraSpeed,
        double cameraDistanceScale,
        double cameraHeight,
        double cameraMargin,
        double recenterSpeed,
        double orbitSensitivity,
        double minPitch,
        double maxPitch,
        double fovKick,
        boolean respectProfileHints,
        boolean debugHud,
        boolean silhouette
) {
    private static final Logger LOGGER = LogManager.getLogger(Mubble.MOD_ID);
    public static final PlatformerClientConfig DEFAULT = new PlatformerClientConfig(true, false, true, 90.0D, 1.25D, 0.3D, 1.0D, 540.0D, 1.0D, -80.0D, 80.0D, 0.08D, true, false, true);

    public static final Codec<PlatformerClientConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            field(Codec.BOOL, "orbit_camera", DEFAULT.orbitCamera).forGetter(PlatformerClientConfig::orbitCamera),
            field(Codec.BOOL, "auto_camera_keyboard", DEFAULT.autoCameraKeyboard).forGetter(PlatformerClientConfig::autoCameraKeyboard),
            field(Codec.BOOL, "auto_camera_controller", DEFAULT.autoCameraController).forGetter(PlatformerClientConfig::autoCameraController),
            field(Codec.doubleRange(0.0D, 1000.0D), "auto_camera_speed", DEFAULT.autoCameraSpeed).forGetter(PlatformerClientConfig::autoCameraSpeed),
            field(Codec.doubleRange(0.25D, 8.0D), "camera_distance_scale", DEFAULT.cameraDistanceScale).forGetter(PlatformerClientConfig::cameraDistanceScale),
            field(Codec.doubleRange(-2.0D, 4.0D), "camera_height", DEFAULT.cameraHeight).forGetter(PlatformerClientConfig::cameraHeight),
            field(Codec.doubleRange(0.0D, 2.0D), "camera_margin", DEFAULT.cameraMargin).forGetter(PlatformerClientConfig::cameraMargin),
            field(Codec.doubleRange(0.0D, 10000.0D), "recenter_speed", DEFAULT.recenterSpeed).forGetter(PlatformerClientConfig::recenterSpeed),
            field(Codec.doubleRange(0.0D, 10.0D), "orbit_sensitivity", DEFAULT.orbitSensitivity).forGetter(PlatformerClientConfig::orbitSensitivity),
            field(Codec.doubleRange(-90.0D, 90.0D), "min_pitch", DEFAULT.minPitch).forGetter(PlatformerClientConfig::minPitch),
            field(Codec.doubleRange(-90.0D, 90.0D), "max_pitch", DEFAULT.maxPitch).forGetter(PlatformerClientConfig::maxPitch),
            field(Codec.doubleRange(0.0D, 1.0D), "fov_kick", DEFAULT.fovKick).forGetter(PlatformerClientConfig::fovKick),
            field(Codec.BOOL, "respect_profile_hints", DEFAULT.respectProfileHints).forGetter(PlatformerClientConfig::respectProfileHints),
            field(Codec.BOOL, "debug_hud", DEFAULT.debugHud).forGetter(PlatformerClientConfig::debugHud),
            field(Codec.BOOL, "silhouette", DEFAULT.silhouette).forGetter(PlatformerClientConfig::silhouette)
    ).apply(instance, PlatformerClientConfig::new));

    private static PlatformerClientConfig current = DEFAULT;

    public static PlatformerClientConfig get() {
        return current;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("mubble-platformer-client.json");
    }

    public static void load() {
        var path = path();
        try {
            if (Files.exists(path)) {
                var json = JsonParser.parseString(Files.readString(path));
                migrateCameraDistance(json);
                current = CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(PlatformerClientConfig::warnInvalid).orElse(DEFAULT);
            }
            write(path);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not read or write the platformer client config", exception);
        }
    }

    /** Files written before the distance was a scale had it in blocks. */
    private static void migrateCameraDistance(JsonElement json) {
        if (json instanceof JsonObject object && !object.has("camera_distance_scale")
                && object.get("camera_distance") instanceof JsonPrimitive blocks && blocks.isNumber()) {
            object.addProperty("camera_distance_scale", blocks.getAsDouble() / Attributes.CAMERA_DISTANCE.value().getDefaultValue());
        }
    }

    public PlatformerClientConfig withAutoCameraController(boolean on) {
        return new PlatformerClientConfig(this.orbitCamera, this.autoCameraKeyboard, on, this.autoCameraSpeed, this.cameraDistanceScale, this.cameraHeight,
                this.cameraMargin, this.recenterSpeed, this.orbitSensitivity, this.minPitch, this.maxPitch, this.fovKick, this.respectProfileHints, this.debugHud, this.silhouette);
    }

    public static void set(PlatformerClientConfig config) {
        current = config;
        try {
            write(path());
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not write the platformer client config", exception);
        }
    }

    private static void write(Path path) throws IOException {
        var encoded = CODEC.encodeStart(JsonOps.INSTANCE, current).getOrThrow();
        Files.createDirectories(path.getParent());
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(encoded));
    }

    private static <T> MapCodec<T> field(Codec<T> codec, String name, T defaultValue) {
        return codec.fieldOf(name).orElse(PlatformerClientConfig::warnInvalid, defaultValue);
    }

    private static void warnInvalid(String error) {
        LOGGER.warn("Invalid platformer client config, using defaults where needed: {}", error);
    }
}
