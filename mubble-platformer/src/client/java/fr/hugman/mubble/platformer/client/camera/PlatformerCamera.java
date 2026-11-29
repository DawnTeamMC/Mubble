package fr.hugman.mubble.platformer.client.camera;

import fr.hugman.mubble.platformer.client.PlatformerClientConfig;
import fr.hugman.mubble.platformer.client.compat.PlatformerControllerBindings;
import fr.hugman.mubble.platformer.client.mixin.CameraInvoker;
import fr.hugman.mubble.platformer.PlatformerAim;
import fr.hugman.mubble.platformer.PlatformerCameraFollow;
import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.PlatformerFraming;
import fr.hugman.mubble.platformer.PlatformerShoulder;
import fr.hugman.mubble.world.power_up.PowerUp;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The orbit camera, in the third person view from the back. It has a rotation of its own, and the
 * stick moves the player relative to it.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerCamera {
    private static final float BLEND_SECONDS = 0.25F;
    private static final float HEAD_LEVEL_SPEED = 8.0F;
    /** Room kept around the camera's own box before it moves in from a block. */
    private static final double OBSTRUCTION_MARGIN = 0.3D;
    private static final double CAMERA_BOX = 0.1D;
    /** Share of the way left covered per second, as a rate. */
    private static final double MOVE_IN_RATE = 14.0D;
    private static final double MOVE_OUT_RATE = 3.0D;
    private static final float AIM_SECONDS = 0.15F;
    /** Behind the eyes, to their right, above them, at the scale of a player. */
    private static final double AIM_DISTANCE = 1.6D;
    private static final double AIM_SIDE = 0.6D;
    private static final double AIM_HEIGHT = 0.15D;
    /** Past it, the body looks along the view. */
    private static final double AIM_RANGE = 96.0D;
    /** So that shots in a row do not swing the body back and forth. */
    private static final float AIM_LINGER_SECONDS = 0.5F;
    private static final float AIM_PITCH = 90.0F;

    private static float yaw;
    private static float pitch;
    private static float tickYaw;
    private static float tickPitch;
    private static boolean orbiting;
    private static boolean recentering;
    private static final PlatformerFraming FRAMING = new PlatformerFraming();
    private static final PlatformerCameraFollow FOLLOW = new PlatformerCameraFollow();
    @Nullable
    private static Vec3 focus;
    @Nullable
    private static Vec3 focusO;
    /** 0 is the vanilla view, 1 the orbit. */
    private static float blend;
    /** 0 frames the player, 1 aims over the shoulder. */
    private static float aim;
    private static long lastUseNanos;
    private static long lastFrameNanos;
    /** Below 0 before the first frame. */
    private static double distance = -1.0D;

    private PlatformerCamera() {
    }

    public static boolean isOrbiting() {
        return orbiting && Minecraft.getInstance().player != null;
    }

    /**
     * Hands the view over when the orbit starts or stops. Never called while a frame is drawn,
     * since handing over turns the player.
     */
    private static boolean settleOrbit() {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        boolean now = player != null
                && PlatformerClientConfig.get().orbitCamera()
                && minecraft.options.getCameraType() == CameraType.THIRD_PERSON_BACK
                && PlatformerController.of(player).isDriving();
        if (now && !orbiting) {
            // the orbit starts where the vanilla camera was
            yaw = player.getYRot();
            pitch = player.getXRot();
        } else if (!now && orbiting && player != null) {
            // and hands back to vanilla looking where it looked, so that the view goes on from there
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.yRotO = yaw;
            player.xRotO = pitch;
            player.setYHeadRot(yaw);
            player.yHeadRotO = yaw;
        }
        orbiting = now;
        return now;
    }

    public static boolean isAiming() {
        var player = Minecraft.getInstance().player;
        return isOrbiting() && PlatformerShoulder.aims(player);
    }

    /**
     * Aiming, while the weapon is in use and for a moment after: the rest of the time the body
     * faces where it goes.
     */
    public static boolean facesCrosshair() {
        var player = Minecraft.getInstance().player;
        return isAiming() && (player.isUsingItem() || System.nanoTime() - lastUseNanos < AIM_LINGER_SECONDS * 1.0E9F);
    }

    public static boolean coupled() {
        return !isOrbiting() || facesCrosshair();
    }

    /**
     * Aiming, the body turns to the crosshair at once, so that a loaded crossbow shoots where it
     * points. Returns whether it turned, and the hands have to pick again.
     */
    public static boolean onUse(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null || !isAiming()) {
            return false;
        }
        lastUseNanos = System.nanoTime();
        var camera = minecraft.gameRenderer.mainCamera();
        aimBody(player, player.getEyePosition(), camera.position(), Vec3.directionFromRotation(camera.xRot(), camera.yRot()));
        return true;
    }

    /**
     * A power-up that shoots turns the body to the crosshair, and the server hears of the turn
     * before the trigger.
     */
    public static void beforePowerUp(LocalPlayer player, PowerUp powerUp) {
        if (powerUp.aims() && onUse(Minecraft.getInstance())) {
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
        }
    }

    public static float aim() {
        return aim;
    }

    public static boolean showsCrosshair() {
        return aim >= 0.5F && isAiming();
    }

    /**
     * Stepping the focus once a tick and interpolating keeps the trailing smooth at any frame rate.
     */
    public static void tick(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null) {
            reset();
            return;
        }
        if (!settleOrbit() && blend <= 0.0F) {
            FRAMING.reset();
            focus = null;
            focusO = null;
            return;
        }
        var target = player.position();
        focusO = focus == null ? target : focus;
        // however it turned (the mouse, the stick, following the player), turning lets go of the offset
        double turned = Math.abs(Mth.degreesDifference(tickYaw, yaw)) + Math.abs(pitch - tickPitch);
        tickYaw = yaw;
        tickPitch = pitch;
        focus = FRAMING.tick(target, supported(player), PlatformerClientConfig.get().cameraMargin(), turned);
        // the focus must not slip behind a block, which would put the camera inside it
        focus = PlatformerAim.trail(player.level(), player, target, focus, player.getEyeHeight() + PlatformerClientConfig.get().cameraHeight());
        FRAMING.set(focus);
    }

    public static void reset() {
        orbiting = false;
        recentering = false;
        blend = 0.0F;
        aim = 0.0F;
        distance = -1.0D;
        focus = null;
        focusO = null;
        lastUseNanos = 0L;
        lastFrameNanos = 0L;
        FRAMING.reset();
        FOLLOW.reset();
    }

    /** On the ground, a ladder, a wall or in water, not in the air. */
    private static boolean supported(LocalPlayer player) {
        var controller = PlatformerController.of(player);
        if (controller.isDriving()) {
            var state = controller.state();
            return state.grounded || state.move.kind() != PlatformerMove.Kind.AIR;
        }
        return player.onGround() || player.isInWater() || player.onClimbable();
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /** As {@code Entity.turn} does, with what the mouse or the right stick moved. */
    public static void turn(double yawDelta, double pitchDelta) {
        var config = PlatformerClientConfig.get();
        // aiming turns the view as the first person view does
        double scale = 0.15D * Mth.lerp(aim, config.orbitSensitivity(), 1.0D);
        yaw = Mth.wrapDegrees((float) (yaw + yawDelta * scale));
        pitch = Mth.clamp((float) (pitch + pitchDelta * scale), minPitch(), maxPitch());
        if (yawDelta != 0.0D || pitchDelta != 0.0D) {
            // a controller turns by nothing every frame its stick rests, which must not cancel
            // anything
            recentering = false;
            FOLLOW.touch();
        }
    }

    public static void recenter() {
        recentering = true;
        FRAMING.recenter();
    }

    private static float minPitch() {
        return Mth.lerp(aim, (float) PlatformerClientConfig.get().minPitch(), -AIM_PITCH);
    }

    private static float maxPitch() {
        return Mth.lerp(aim, (float) PlatformerClientConfig.get().maxPitch(), AIM_PITCH);
    }

    /**
     * Puts the camera in place once vanilla aligned it with the player, blending with the vanilla
     * view going in and out of the orbit.
     */
    public static void frame(Camera camera, LocalPlayer player, float partialTicks) {
        long now = System.nanoTime();
        float seconds = lastFrameNanos == 0L ? 0.0F : Math.min(0.25F, (now - lastFrameNanos) / 1.0E9F);
        lastFrameNanos = now;

        boolean orbit = settleOrbit();
        boolean blendable = Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_BACK;
        float targetBlend = orbit ? 1.0F : 0.0F;
        blend = blendable ? Mth.approach(blend, targetBlend, seconds / BLEND_SECONDS) : targetBlend;
        boolean aiming = orbit && PlatformerShoulder.aims(player);
        float previousAim = aim;
        aim = blend > 0.0F ? Mth.approach(aim, aiming ? 1.0F : 0.0F, seconds / AIM_SECONDS) : 0.0F;
        if (blend <= 0.0F) {
            return;
        }
        pitch = Mth.clamp(pitch, minPitch(), maxPitch());

        var config = PlatformerClientConfig.get();
        if (aiming) {
            recentering = false;
        }
        if (recentering && orbit) {
            float target = player.getYRot();
            float step = (float) (config.recenterSpeed() * seconds);
            yaw = Mth.approachDegrees(yaw, target, step);
            float horizon = (float) Mth.clamp(0.0D, config.minPitch(), config.maxPitch());
            pitch = Mth.approach(pitch, horizon, step);
            if (Math.abs(Mth.degreesDifference(yaw, target)) < 0.5F && Math.abs(pitch - horizon) < 0.5F) {
                recentering = false;
            }
        }

        if (orbit && !recentering && !aiming) {
            follow(player, seconds);
        } else {
            FOLLOW.halt();
        }

        var invoker = (CameraInvoker) camera;
        var position = player.getPosition(partialTicks);
        var feet = focus != null && focusO != null
                ? focusO.lerp(focus, partialTicks)
                : position;
        // aiming, the camera leaves the framing for the player themselves
        feet = feet.lerp(position, aim);
        // the eye height vanilla smooths, so that changing pose (a roll, a dive) does not jerk the view
        float eye = Mth.lerp(partialTicks, invoker.mubble$getEyeHeightOld(), invoker.mubble$getEyeHeight());
        var center = feet.add(0.0D, eye + Mth.lerp(aim, config.cameraHeight(), AIM_HEIGHT * player.getScale()), 0.0D);
        var forward = Vec3.directionFromRotation(pitch, yaw);
        if (aim > 0.0F) {
            var right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
            double side = PlatformerAim.clearDistance(player.level(), player, center, right.scale(-1.0D), AIM_SIDE * player.getScale() * aim, CAMERA_BOX);
            center = center.add(right.scale(side));
        }
        var orbitPosition = center.subtract(forward.scale(distance(player, center, forward, seconds, aim != previousAim)));

        if (blend >= 1.0F) {
            invoker.mubble$setRotation(yaw, pitch);
            invoker.mubble$setPosition(orbitPosition);
        } else {
            float t = blend * blend * (3.0F - 2.0F * blend);
            var vanillaPosition = camera.position();
            float vanillaYaw = camera.yRot();
            float vanillaPitch = camera.xRot();
            invoker.mubble$setRotation(vanillaYaw + Mth.degreesDifference(vanillaYaw, yaw) * t, Mth.lerp(t, vanillaPitch, pitch));
            invoker.mubble$setPosition(vanillaPosition.lerp(orbitPosition, t));
        }
        // a roll or a dive turns the body its own way meanwhile, see PlatformerInputFrame.AIMING
        if (facesCrosshair() && !PlatformerController.of(player).state().move.facesItsOwnWay()) {
            aimBody(player, player.getEyePosition(partialTicks), camera.position(), Vec3.directionFromRotation(camera.xRot(), camera.yRot()));
        }
    }

    /**
     * As far as {@code minecraft:camera_distance} times the setting. Blocks between the camera and
     * the player leave it there, the player showing through; the camera only eases in when its own
     * spot runs into a block.
     */
    private static double distance(LocalPlayer player, Vec3 center, Vec3 forward, float seconds, boolean aimMoving) {
        var level = player.level();
        double orbit = player.getAttributeValue(Attributes.CAMERA_DISTANCE) * PlatformerClientConfig.get().cameraDistanceScale() * hintDistanceScale(player);
        double wanted = Mth.lerp(aim, orbit, AIM_DISTANCE) * player.getScale();
        double target = PlatformerAim.clearDistance(level, player, center, forward, wanted, OBSTRUCTION_MARGIN);
        // going to the shoulder and back is already eased
        if (distance < 0.0D || blend < 1.0F || aimMoving) {
            distance = target;
        } else {
            double rate = target < distance ? MOVE_IN_RATE : MOVE_OUT_RATE;
            distance += (target - distance) * (1.0D - Math.exp(-rate * seconds));
            if (!PlatformerAim.cameraFits(level, player, center.subtract(forward.scale(distance)), CAMERA_BOX)) {
                distance = Math.min(distance, PlatformerAim.clearDistance(level, player, center, forward, distance, 0.0D));
            }
        }
        return distance;
    }

    /**
     * So that what the player shoots or reaches is what the crosshair shows, wherever the camera
     * sits beside them.
     */
    private static void aimBody(LocalPlayer player, Vec3 eye, Vec3 camera, Vec3 forward) {
        var target = PlatformerAim.shoulderTarget(player.level(), player, camera, forward, eye, AIM_RANGE);
        var look = target.subtract(eye);
        var rotation = look.lengthSqr() > 1.0D && look.dot(forward) > 0.0D
                ? PlatformerShoulder.lookAt(eye, target)
                : new Vec2(pitch, yaw);
        player.setXRot(rotation.x);
        player.setYRot(rotation.y);
        player.setYHeadRot(rotation.y);
    }

    public static boolean autoCamera() {
        var config = PlatformerClientConfig.get();
        var controller = PlatformerControllerBindings.Holder.instance;
        return controller != null && controller.usingController() ? config.autoCameraController() : config.autoCameraKeyboard();
    }

    private static void follow(LocalPlayer player, float seconds) {
        var controller = PlatformerController.of(player);
        var profile = controller.profile();
        if (!autoCamera() || profile == null) {
            FOLLOW.reset();
            return;
        }
        double speed = controller.state().horizontalSpeed();
        double run = profile.physics().ground().runSpeed();
        yaw = Mth.wrapDegrees(yaw + FOLLOW.step(yaw, player.getYRot(), speed, run, PlatformerClientConfig.get().autoCameraSpeed(), seconds));
    }

    private static double hintDistanceScale(LocalPlayer player) {
        var profile = PlatformerController.of(player).profile();
        return profile != null && PlatformerClientConfig.get().respectProfileHints() ? profile.camera().distanceScale() : 1.0D;
    }

    public static float fovKick(LocalPlayer player) {
        var controller = PlatformerController.of(player);
        var profile = controller.profile();
        if (!controller.isDriving() || profile == null) {
            return 1.0F;
        }
        double run = Math.max(1.0E-3D, profile.physics().ground().runSpeed());
        double share = Math.min(1.5D, controller.state().horizontalSpeed() / run);
        double hint = PlatformerClientConfig.get().respectProfileHints() ? profile.camera().fovKickScale() : 1.0D;
        // aiming, the view keeps still: a drawn bow zooms in already
        return (float) (1.0D + PlatformerClientConfig.get().fovKick() * hint * share * (1.0F - aim));
    }

    public static HitResult pick(LocalPlayer player, float partialTicks) {
        return PlatformerAim.pickAhead(player, player.getEyePosition(partialTicks), player.getYRot());
    }

    /** The hands reach out where the body faces, whatever the camera looks at. */
    public static void levelHead(LocalPlayer player) {
        if (isOrbiting()) {
            player.setXRot(Mth.approach(player.getXRot(), 0.0F, HEAD_LEVEL_SPEED));
        }
    }
}
