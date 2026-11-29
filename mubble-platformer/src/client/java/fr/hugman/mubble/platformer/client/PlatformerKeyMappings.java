package fr.hugman.mubble.platformer.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.hugman.mubble.Mubble;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The keys of the platformer layer, all its own. The basic ones default to the vanilla keys:
 * vanilla does not flag keys left on their defaults as conflicts, and only one set acts at a time.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerKeyMappings {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Mubble.id("platformer"));

    public static final KeyMapping FORWARD = register("platformer_forward", GLFW.GLFW_KEY_W);
    public static final KeyMapping BACKWARD = register("platformer_backward", GLFW.GLFW_KEY_S);
    public static final KeyMapping LEFT = register("platformer_left", GLFW.GLFW_KEY_A);
    public static final KeyMapping RIGHT = register("platformer_right", GLFW.GLFW_KEY_D);
    public static final KeyMapping JUMP = register("platformer_jump", GLFW.GLFW_KEY_SPACE);
    public static final KeyMapping JUMP_ALT = register("platformer_jump_alt", InputConstants.UNKNOWN.getValue());
    public static final KeyMapping CROUCH = register("platformer_crouch", GLFW.GLFW_KEY_LEFT_SHIFT);
    public static final KeyMapping SPRINT = register("platformer_sprint", GLFW.GLFW_KEY_LEFT_CONTROL);
    public static final KeyMapping ATTACK = register("platformer_attack", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    public static final KeyMapping USE = register("platformer_use", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    // B: free in vanilla and in Mubble, and at the same place on QWERTY and AZERTY
    public static final KeyMapping SPIN = register("platformer_spin", GLFW.GLFW_KEY_B);
    public static final KeyMapping RECENTER = register("platformer_recenter", InputConstants.UNKNOWN.getValue());
    public static final KeyMapping DEBUG_HUD = register("platformer_debug_hud", InputConstants.UNKNOWN.getValue());

    public static final List<KeyMapping> DRIVING = List.of(FORWARD, BACKWARD, LEFT, RIGHT, JUMP, JUMP_ALT, CROUCH, SPRINT, ATTACK, USE, SPIN, RECENTER);

    private PlatformerKeyMappings() {
    }

    private static KeyMapping register(String name, int key) {
        return register(name, InputConstants.Type.KEYSYM, key);
    }

    private static KeyMapping register(String name, InputConstants.Type type, int key) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + Mubble.MOD_ID + "." + name, type, key, CATEGORY));
    }

    public static void init() {
    }
}
