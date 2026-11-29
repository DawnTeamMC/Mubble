package fr.hugman.mubble.platformer.registries;

import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import fr.hugman.mubble.platformer.reward.RewardType;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.minecraft.core.Registry;

public class PlatformerBuiltInRegistries {
    public static final Registry<PlatformerMove> PLATFORMER_MOVE = FabricRegistryBuilder.create(PlatformerRegistries.PLATFORMER_MOVE).attribute(RegistryAttribute.SYNCED).buildAndRegister();
    public static final Registry<RewardType<?>> REWARD_TYPE = FabricRegistryBuilder.create(PlatformerRegistries.REWARD_TYPE).buildAndRegister();

    public static void register() {
        DynamicRegistries.registerSynced(PlatformerRegistries.PLATFORMER_PROFILE, PlatformerProfile.DIRECT_CODEC);
    }
}
