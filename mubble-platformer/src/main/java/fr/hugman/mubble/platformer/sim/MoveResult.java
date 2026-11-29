package fr.hugman.mubble.platformer.sim;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** What the world did with the displacement a step asked for. */
public record MoveResult(double dx, double dy, double dz, boolean onGround, boolean horizontalCollision, boolean verticalCollision) {
    public static final StreamCodec<ByteBuf, MoveResult> STREAM_CODEC = StreamCodec.of(
            (buf, result) -> {
                var out = new FriendlyByteBuf(buf);
                out.writeDouble(result.dx);
                out.writeDouble(result.dy);
                out.writeDouble(result.dz);
                out.writeBoolean(result.onGround);
                out.writeBoolean(result.horizontalCollision);
                out.writeBoolean(result.verticalCollision);
            },
            buf -> {
                var in = new FriendlyByteBuf(buf);
                return new MoveResult(in.readDouble(), in.readDouble(), in.readDouble(), in.readBoolean(), in.readBoolean(), in.readBoolean());
            }
    );

    public double horizontalDistance() {
        return Math.sqrt(this.dx * this.dx + this.dz * this.dz);
    }

    public boolean isFinite() {
        return Double.isFinite(this.dx) && Double.isFinite(this.dy) && Double.isFinite(this.dz);
    }
}
