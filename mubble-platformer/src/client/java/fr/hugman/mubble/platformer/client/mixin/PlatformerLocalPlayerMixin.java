package fr.hugman.mubble.platformer.client.mixin;

import fr.hugman.mubble.platformer.client.PlatformerClientInput;
import fr.hugman.mubble.platformer.client.camera.PlatformerCamera;
import fr.hugman.mubble.platformer.PlatformerController;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public class PlatformerLocalPlayerMixin {
    /**
     * With the orbit camera, the hands reach out where the body faces, never to a block; aiming
     * over the shoulder, to the crosshair, as vanilla's do.
     */
    @Inject(method = "raycastHitResult", at = @At("HEAD"), cancellable = true)
    private void mubble$pickFromTheOrbit(float partialTicks, Entity cameraEntity, CallbackInfoReturnable<HitResult> cir) {
        var player = (LocalPlayer) (Object) this;
        if (cameraEntity == player && !PlatformerCamera.coupled()) {
            cir.setReturnValue(PlatformerCamera.pick(player, partialTicks));
        }
    }

    /**
     * Vanilla crouches whenever sneak is held, which for the layer also pounds, rolls or dives: the
     * player crouches when the move does, as other clients see it.
     */
    @Inject(method = "isCrouching", at = @At("HEAD"), cancellable = true)
    private void mubble$crouchWithTheMove(CallbackInfoReturnable<Boolean> cir) {
        var player = (LocalPlayer) (Object) this;
        if (PlatformerController.of(player).isDriving()) {
            cir.setReturnValue(player.hasPose(Pose.CROUCHING));
        }
    }

    /**
     * So that what vanilla does with the input, such as the server hearing of sneaking, follows the
     * platformer keys.
     */
    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V", shift = At.Shift.AFTER))
    private void mubble$platformerKeys(CallbackInfo ci) {
        var player = (LocalPlayer) (Object) this;
        if (PlatformerController.of(player).isDriving()) {
            player.input.keyPresses = PlatformerClientInput.standIn(player.input.keyPresses);
        }
    }

    /** Auto-jump would fight the platformer jumps. */
    @Inject(method = "isAutoJumpEnabled", at = @At("HEAD"), cancellable = true)
    private void mubble$noAutoJump(CallbackInfoReturnable<Boolean> cir) {
        if (PlatformerController.of((LocalPlayer) (Object) this).isDriving()) {
            cir.setReturnValue(false);
        }
    }
}
