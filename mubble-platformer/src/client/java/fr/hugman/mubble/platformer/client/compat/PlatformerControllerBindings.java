package fr.hugman.mubble.platformer.client.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec2;
import org.jspecify.annotations.Nullable;

/**
 * What the layer needs from a controller mod besides the keys it presses: Controlify fills it in
 * when installed.
 */
@Environment(EnvType.CLIENT)
public interface PlatformerControllerBindings {
    /** Relative to the view: x to the left, y forward. */
    Vec2 stick();

    boolean usingController();

    void rumble(float strong, float weak, int ticks);

    final class Holder {
        @Nullable
        public static PlatformerControllerBindings instance;

        private Holder() {
        }
    }
}
