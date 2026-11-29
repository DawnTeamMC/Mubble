package fr.hugman.mubble.platformer.mixin;

import fr.hugman.mubble.platformer.PlatformerController;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class ServerPlayerPlatformerMixin {
    /**
     * The server counts and charges a jump when a client leaves the ground going up: under the
     * layer, the validated step already did both.
     */
    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void mubble$noVanillaJump(CallbackInfo ci) {
        if (PlatformerController.of((ServerPlayer) (Object) this).isDriving()) {
            ci.cancel();
        }
    }
}
