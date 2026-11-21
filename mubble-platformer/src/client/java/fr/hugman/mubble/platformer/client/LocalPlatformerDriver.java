package fr.hugman.mubble.platformer.client;

import fr.hugman.mubble.platformer.client.animation.PlatformerPlayerAnimator;
import fr.hugman.mubble.platformer.client.camera.PlatformerCamera;
import fr.hugman.mubble.platformer.client.cue.PlatformerCuePlayer;
import fr.hugman.mubble.platformer.network.PlatformerCorrectionPayload;
import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.PlatformerLocalDriver;
import fr.hugman.mubble.platformer.PlatformerPrediction;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Drives the player of this client: every tick, the shared step runs in place of vanilla travel,
 * moves the player through vanilla collisions, and tells the server what it did.
 */
@Environment(EnvType.CLIENT)
public final class LocalPlatformerDriver implements PlatformerLocalDriver {
    /**
     * Asked before every step for an input to play instead of the player's own, such as a recording
     * played back: the first one given is taken.
     */
    public static final Event<InputOverride> INPUT_OVERRIDE = EventFactory.createArrayBacked(InputOverride.class, callbacks -> (player, tick) -> {
        for (var callback : callbacks) {
            var frame = callback.frame(player, tick);
            if (frame.isPresent()) {
                return frame;
            }
        }
        return Optional.empty();
    });

    /** Called after every step the player of this client took, with what the server is told of it. */
    public static final Event<AfterStep> AFTER_STEP = EventFactory.createArrayBacked(AfterStep.class, callbacks -> (player, step) -> {
        for (var callback : callbacks) {
            callback.afterStep(player, step);
        }
    });

    @Override
    public void travel(Player player, PlatformerController controller) {
        if (!(player instanceof LocalPlayer localPlayer)) {
            return;
        }
        int tick = controller.nextTick();
        var frame = INPUT_OVERRIDE.invoker().frame(localPlayer, tick).orElseGet(() -> PlatformerClientInput.frame(localPlayer, tick));
        var step = PlatformerPrediction.step(player, controller, frame);
        AFTER_STEP.invoker().afterStep(localPlayer, step);
        if (!frame.coupled()) {
            PlatformerCamera.levelHead(localPlayer);
        }
        ClientPlayNetworking.send(step.payload());
        var state = controller.state();
        PlatformerCuePlayer.play(player, step.context().profile(), state.events);
        PlatformerPlayerAnimator.onLocalStep(player, state);
    }

    public static void onCorrection(PlatformerCorrectionPayload payload) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            PlatformerPrediction.correct(player, PlatformerController.of(player), payload);
        }
    }

    @FunctionalInterface
    public interface InputOverride {
        /** The input of the step numbered {@code tick}, or nothing to leave it to the player. */
        Optional<PlatformerInputFrame> frame(LocalPlayer player, int tick);
    }

    @FunctionalInterface
    public interface AfterStep {
        void afterStep(LocalPlayer player, PlatformerPrediction.Step step);
    }
}
