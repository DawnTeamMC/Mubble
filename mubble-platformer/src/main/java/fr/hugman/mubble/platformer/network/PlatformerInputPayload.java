package fr.hugman.mubble.platformer.network;

import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.MoveResult;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One step as a client took it. It goes out right before the vanilla move packet of the tick, so
 * that the server knows where that packet may end.
 */
public record PlatformerInputPayload(PlatformerInputFrame frame, Vec3 from, MoveResult result, long fingerprint, Optional<Vec3> impulse) implements CustomPacketPayload {
    public static final StreamCodec<ByteBuf, PlatformerInputPayload> STREAM_CODEC = StreamCodec.composite(
            PlatformerInputFrame.STREAM_CODEC, PlatformerInputPayload::frame,
            Vec3.STREAM_CODEC, PlatformerInputPayload::from,
            MoveResult.STREAM_CODEC, PlatformerInputPayload::result,
            ByteBufCodecs.LONG, PlatformerInputPayload::fingerprint,
            Vec3.STREAM_CODEC.apply(ByteBufCodecs::optional), PlatformerInputPayload::impulse,
            PlatformerInputPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return PlatformerPayloadTypes.PLATFORMER_INPUT;
    }
}
