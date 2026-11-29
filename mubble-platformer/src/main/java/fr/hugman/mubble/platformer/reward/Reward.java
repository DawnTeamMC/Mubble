package fr.hugman.mubble.platformer.reward;

import fr.hugman.mubble.platformer.registries.PlatformerBuiltInRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.server.level.ServerPlayer;

/**
 * Something a player earns, dispatched on its {@code type}. The story systems that hand rewards out
 * are still to come.
 */
public interface Reward {
    Codec<Reward> CODEC = PlatformerBuiltInRegistries.REWARD_TYPE.byNameCodec().dispatch(Reward::type, RewardType::codec);

    RewardType<?> type();

    void grant(ServerPlayer player);

    record Type<R extends Reward>(MapCodec<R> codec) implements RewardType<R> {
    }
}
