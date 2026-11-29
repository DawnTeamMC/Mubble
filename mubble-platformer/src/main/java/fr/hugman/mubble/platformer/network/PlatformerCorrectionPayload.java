package fr.hugman.mubble.platformer.network;

import fr.hugman.mubble.platformer.sim.PlatformerState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The state the server ended a step in, when the client's does not match. The client replays its
 * later steps on top of it, as the server does with the inputs on their way.
 *
 * @param tick the tick of the frame the state follows, or -1 for a fresh start
 * @param rejected whether the player was also sent back, which leaves nothing to replay
 */
public record PlatformerCorrectionPayload(int tick, PlatformerState state, boolean rejected) implements CustomPacketPayload {
    public static final StreamCodec<ByteBuf, PlatformerCorrectionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PlatformerCorrectionPayload::tick,
            PlatformerState.STREAM_CODEC, PlatformerCorrectionPayload::state,
            ByteBufCodecs.BOOL, PlatformerCorrectionPayload::rejected,
            PlatformerCorrectionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return PlatformerPayloadTypes.PLATFORMER_CORRECTION;
    }
}
