package fr.hugman.mubble.platformer.client;

import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The hands while the layer drives, sharing the platformer attack and use keys with the moves, see
 * {@link PlatformerController#handsGoToMoves}. A press given to the moves is kept from the hands
 * until the key is let go, so that holding it does not start eating or mining once the move is
 * over.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerHands {
    private static boolean attackKept;
    private static boolean useKept;

    private PlatformerHands() {
    }

    /** The platformer attack or use while the layer drives, nothing otherwise. */
    @Nullable
    public static KeyMapping standIn(Minecraft minecraft, KeyMapping key) {
        var player = minecraft.player;
        if (player == null || !PlatformerController.of(player).isDriving()) {
            return null;
        }
        if (key == minecraft.options.keyAttack) {
            return PlatformerKeyMappings.ATTACK;
        }
        return key == minecraft.options.keyUse ? PlatformerKeyMappings.USE : null;
    }

    /** Whether a click vanilla is about to act on goes to the moves instead, as an action press. */
    public static boolean takeForMoves(Minecraft minecraft, KeyMapping key) {
        var player = minecraft.player;
        if (player == null || !PlatformerController.of(player).handsGoToMoves(PlatformerClientInput.crouchHeld())) {
            return false;
        }
        PlatformerClientInput.pressAction();
        if (key == PlatformerKeyMappings.ATTACK) {
            attackKept = true;
        } else {
            useKept = true;
        }
        return true;
    }

    public static boolean kept(KeyMapping key) {
        return key == PlatformerKeyMappings.ATTACK && attackKept || key == PlatformerKeyMappings.USE && useKept;
    }

    /** Every frame: a key let go goes back to the hands. */
    static int onFrame() {
        attackKept &= PlatformerKeyMappings.ATTACK.isDown();
        useKept &= PlatformerKeyMappings.USE.isDown();
        return attackKept || useKept ? PlatformerInputFrame.ACTION : 0;
    }

    static void reset() {
        attackKept = false;
        useKept = false;
    }
}
