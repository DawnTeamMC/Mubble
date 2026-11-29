package fr.hugman.mubble.platformer;

import fr.hugman.mubble.platformer.registries.PlatformerBuiltInRegistries;
import fr.hugman.mubble.platformer.registries.PlatformerRegistries;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

/**
 * What other players need to show the platformer movement of a player, synced with the entity like
 * the pose.
 *
 * @param seq changes even when the same move starts again
 * @param intensity the landing speed of a landing, the speed otherwise
 */
public record PlatformerVisual(@Nullable PlatformerMove move, int seq, float intensity, @Nullable ResourceKey<PlatformerProfile> profile) {
    public static final PlatformerVisual NONE = new PlatformerVisual(null, 0, 0.0F, null);

    public static final StreamCodec<ByteBuf, PlatformerVisual> STREAM_CODEC = StreamCodec.of(
            (buf, visual) -> {
                var out = new FriendlyByteBuf(buf);
                out.writeVarInt(visual.move == null ? 0 : PlatformerBuiltInRegistries.PLATFORMER_MOVE.getId(visual.move) + 1);
                out.writeVarInt(visual.seq);
                out.writeFloat(visual.intensity);
                out.writeBoolean(visual.profile != null);
                if (visual.profile != null) {
                    out.writeIdentifier(visual.profile.identifier());
                }
            },
            buf -> {
                var in = new FriendlyByteBuf(buf);
                int id = in.readVarInt();
                var move = id == 0 ? null : PlatformerBuiltInRegistries.PLATFORMER_MOVE.byId(id - 1);
                int seq = in.readVarInt();
                float intensity = in.readFloat();
                ResourceKey<PlatformerProfile> profile = in.readBoolean() ? ResourceKey.create(PlatformerRegistries.PLATFORMER_PROFILE, in.readIdentifier()) : null;
                return new PlatformerVisual(move, seq, intensity, profile);
            }
    );

    public boolean isActive() {
        return this.move != null;
    }
}
