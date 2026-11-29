package fr.hugman.mubble.platformer.client.compat.controlify;

import dev.isxander.controlify.bindings.BindContext;
import dev.isxander.controlify.bindings.input.EmptyInput;
import dev.isxander.controlify.bindings.input.Input;
import dev.isxander.controlify.controller.input.InputComponent;
import fr.hugman.mubble.Mubble;
import fr.hugman.mubble.platformer.PlatformerController;
import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The controller bindings of the platformer layer, in a context that only applies while the layer
 * drives and no screen is open. Buttons are named after their place, as Controlify names them:
 * {@code east} is A on a Switch controller, B on an Xbox one.
 * <p>
 * Controlify has no API for a mod to take a button over for a while: {@link #yields} is the one
 * place reaching into it.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerControllerLayout {
    public static final BindContext CONTEXT = new BindContext(Mubble.id("platformer"), minecraft -> active());
    static final Set<Identifier> BINDINGS = new LinkedHashSet<>();

    private PlatformerControllerLayout() {
    }

    public static boolean active() {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        return player != null && minecraft.gui.screen() == null && PlatformerController.of(player).isDriving();
    }

    /**
     * Whether a Controlify binding on a button the layout uses gives way right now. It then reads
     * as unbound: it neither acts, nor presses its key, nor shows in the button guide. Screens see
     * it as it is.
     */
    public static boolean yields(InputComponent component, Identifier id, Input bound) {
        if (BINDINGS.contains(id) || EmptyInput.equals(bound) || !active()) {
            return false;
        }
        for (var platformer : BINDINGS) {
            var binding = component.getBinding(platformer);
            if (binding != null && bound.equals(binding.boundInput())) {
                return true;
            }
        }
        return false;
    }
}
