package fr.hugman.mubble.client.compat.controlify;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;
import dev.isxander.controlify.bindings.BindContext;
import dev.isxander.controlify.bindings.input.ButtonInput;
import fr.hugman.mubble.Mubble;
import fr.hugman.mubble.client.keybind.MubbleKeyBindings;
import fr.hugman.mubble.keybind.MubbleKeyBindingsKeys;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Controller bindings for the keys of Mubble, which Controlify would otherwise leave unbound. */
@Environment(EnvType.CLIENT)
public final class MubbleControlifyEntrypoint implements ControlifyEntrypoint {
    @Override
    public void onControlifyPreInit(PreInitContext context) {
        context.bindings().registerBinding(builder -> builder
                .id(Mubble.id("trigger_power_up"))
                .name(Component.translatable(MubbleKeyBindingsKeys.TRIGGER_POWER_UP))
                .category(KeyMapping.Category.GAMEPLAY.label())
                .allowedContexts(BindContext.IN_GAME)
                .keyEmulation(MubbleKeyBindings.TRIGGER_POWER_UP)
                // B, the one button Controlify leaves free in game
                .defaultInput(new ButtonInput(Identifier.fromNamespaceAndPath("controlify", "button/east"))));
    }

    @Override
    public void onControlifyInit(InitContext context) {
    }

    @Override
    public void onControllersDiscovered(ControlifyApi controlify) {
    }
}
