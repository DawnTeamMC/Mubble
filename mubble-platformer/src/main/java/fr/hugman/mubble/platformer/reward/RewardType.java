package fr.hugman.mubble.platformer.reward;

import com.mojang.serialization.MapCodec;

public interface RewardType<R extends Reward> {
    MapCodec<R> codec();
}
