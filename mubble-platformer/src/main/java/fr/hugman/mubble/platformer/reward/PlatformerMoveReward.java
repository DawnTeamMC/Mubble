package fr.hugman.mubble.platformer.reward;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.hugman.mubble.platformer.PlatformerUnlocks;
import fr.hugman.mubble.platformer.access.MoveSelector;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;

/**
 * Unlocks platformer moves, which sources that {@code enable} them then let the player use. A tag
 * unlocks the moves it holds at the time.
 */
public record PlatformerMoveReward(List<MoveSelector> moves) implements Reward {
    public static final MapCodec<PlatformerMoveReward> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ExtraCodecs.nonEmptyList(MoveSelector.CODEC.listOf()).fieldOf("moves").forGetter(PlatformerMoveReward::moves)
    ).apply(instance, PlatformerMoveReward::new));

    @Override
    public RewardType<?> type() {
        return PlatformerRewardTypes.PLATFORMER_MOVE;
    }

    @Override
    public void grant(ServerPlayer player) {
        this.moves.forEach(selector -> PlatformerUnlocks.unlock(player, selector));
    }
}
