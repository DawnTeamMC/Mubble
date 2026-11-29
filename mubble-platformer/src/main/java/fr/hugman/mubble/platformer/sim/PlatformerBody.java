package fr.hugman.mubble.platformer.sim;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/**
 * Carries out the displacement a step planned: the player entity on the client, the validator on
 * the server.
 */
public interface PlatformerBody {
    Vec3 position();

    /**
     * Two moves, because vanilla resolves the vertical axis first: staying on a step down, or
     * sliding around a corner, needs the horizontal part done on its own first.
     */
    MoveResult move(Pose pose, Vec3 first, Vec3 second);
}
