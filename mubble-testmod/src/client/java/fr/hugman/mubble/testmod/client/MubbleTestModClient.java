package fr.hugman.mubble.testmod.client;

import fr.hugman.mubble.testmod.client.platformer.PlatformerRecorder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** The client side of the sandbox: the tools only a developer needs, such as the platformer recorder. */
@Environment(EnvType.CLIENT)
public class MubbleTestModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PlatformerRecorder.register();
    }
}
