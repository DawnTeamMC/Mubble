package fr.hugman.mubble.platformer;

import fr.hugman.mubble.platformer.tags.PlatformerItemTags;
import fr.hugman.mubble.world.power_up.PowerUp;
import fr.hugman.mubble.world.power_up.PowerUpHolder;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Whether the orbit camera aims over the shoulder: as long as a weapon that aims is held, not only
 * while it charges, so that shots in a row keep the camera still, or the power-up aims (see
 * {@link PowerUp#aims()}).
 */
public final class PlatformerShoulder {
    private PlatformerShoulder() {
    }

    public static boolean aims(LivingEntity entity) {
        if (entity instanceof PowerUpHolder holder && holder.getPowerUp().map(powerUp -> powerUp.value().aims()).orElse(false)) {
            return true;
        }
        for (var hand : InteractionHand.values()) {
            if (aimsWith(entity.getItemInHand(hand))) {
                return true;
            }
        }
        return false;
    }

    public static boolean aimsWith(ItemStack stack) {
        if (stack.is(PlatformerItemTags.AIMS_WHILE_HELD)) {
            return true;
        }
        var animation = stack.getUseAnimation();
        return animation == ItemUseAnimation.BOW || animation == ItemUseAnimation.CROSSBOW || animation == ItemUseAnimation.TRIDENT;
    }

    /** As vanilla's {@code Entity.lookAt}: pitch in x, yaw in y. */
    public static Vec2 lookAt(Vec3 eye, Vec3 target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F);
        float pitch = Mth.wrapDegrees((float) -(Mth.atan2(dy, horizontal) * Mth.RAD_TO_DEG));
        return new Vec2(pitch, yaw);
    }
}
