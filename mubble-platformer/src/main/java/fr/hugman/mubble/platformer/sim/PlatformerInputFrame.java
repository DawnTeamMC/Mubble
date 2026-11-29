package fr.hugman.mubble.platformer.sim;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.UseEffects;

/**
 * What the player asked for during one tick. A press between two ticks is not lost: it shows in
 * {@link #pressed()}, with how long ago it happened, so that buffers keep their full length despite
 * the 50 ms tick.
 *
 * @param stickX world-space x of the movement stick, already turned by the camera
 * @param coupled whether the body follows the view (first person) rather than the stick
 */
public record PlatformerInputFrame(
        int tick,
        float stickX,
        float stickZ,
        float viewYaw,
        boolean coupled,
        byte held,
        byte pressed,
        short jumpAgeMs,
        short actionAgeMs
) {
    public static final int JUMP = 1;
    public static final int CROUCH = 1 << 1;
    public static final int ACTION = 1 << 2;
    public static final int SPRINT = 1 << 3;
    public static final int SPIN = 1 << 4;
    /**
     * Not a button: the hands use an item. The stick is already slowed down, and running is off.
     */
    public static final int USING_ITEM = 1 << 5;
    /**
     * Not a button: the camera aims over the shoulder, and the body faces the view, unless the move
     * {@linkplain fr.hugman.mubble.platformer.move.PlatformerMove#facesItsOwnWay faces its own way}.
     */
    public static final int AIMING = 1 << 6;

    public static final PlatformerInputFrame IDLE = new PlatformerInputFrame(0, 0.0F, 0.0F, 0.0F, true, (byte) 0, (byte) 0, (short) 0, (short) 0);

    public static final StreamCodec<ByteBuf, PlatformerInputFrame> STREAM_CODEC = StreamCodec.of(
            (buf, frame) -> frame.write(new FriendlyByteBuf(buf)),
            buf -> read(new FriendlyByteBuf(buf))
    );

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.tick);
        buf.writeFloat(this.stickX);
        buf.writeFloat(this.stickZ);
        buf.writeFloat(this.viewYaw);
        buf.writeBoolean(this.coupled);
        buf.writeByte(this.held);
        buf.writeByte(this.pressed);
        buf.writeShort(this.jumpAgeMs);
        buf.writeShort(this.actionAgeMs);
    }

    public static PlatformerInputFrame read(FriendlyByteBuf buf) {
        var frame = new PlatformerInputFrame(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readShort(), buf.readShort());
        return frame.sanitized();
    }

    /**
     * Clamps whatever a hostile client could send back into range, the same however many times it
     * goes through: the client sanitizes before predicting, the server what it receives.
     */
    public PlatformerInputFrame sanitized() {
        float x = Float.isFinite(this.stickX) ? this.stickX : 0.0F;
        float z = Float.isFinite(this.stickZ) ? this.stickZ : 0.0F;
        for (float length = Mth.sqrt(x * x + z * z); length > 1.0F; length = Mth.sqrt(x * x + z * z)) {
            x /= length;
            z /= length;
        }
        float yaw = Float.isFinite(this.viewYaw) ? Mth.wrapDegrees(this.viewYaw) : 0.0F;
        short jumpAge = (short) Mth.clamp(this.jumpAgeMs, 0, 1000);
        short actionAge = (short) Mth.clamp(this.actionAgeMs, 0, 1000);
        return new PlatformerInputFrame(this.tick, x, z, yaw, this.coupled, this.held, this.pressed, jumpAge, actionAge);
    }

    public boolean isHeld(int action) {
        return (this.held & action) != 0;
    }

    public boolean wasPressed(int action) {
        return (this.pressed & action) != 0;
    }

    public double stickMagnitude() {
        return Math.sqrt((double) this.stickX * this.stickX + (double) this.stickZ * this.stickZ);
    }

    /**
     * Scales the stick by the speed the item in use allows, as vanilla does. This is how the server
     * holds a client to the item it knows the player uses.
     */
    public PlatformerInputFrame slowedFor(Player player) {
        if (!player.isUsingItem() || player.isPassenger()) {
            return this;
        }
        var effects = player.getUseItem().getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT);
        float speed = Math.min(1.0F, effects.speedMultiplier());
        if (effects.canSprint() && speed >= 1.0F) {
            return this;
        }
        double magnitude = this.stickMagnitude();
        float scale = !this.isHeld(USING_ITEM) ? speed : magnitude > speed ? (float) (speed / magnitude) : 1.0F;
        return new PlatformerInputFrame(this.tick, this.stickX * scale, this.stickZ * scale, this.viewYaw, this.coupled, (byte) (this.held | USING_ITEM), this.pressed, this.jumpAgeMs, this.actionAgeMs);
    }

    public PlatformerInputFrame aiming() {
        return new PlatformerInputFrame(this.tick, this.stickX, this.stickZ, this.viewYaw, this.coupled, (byte) (this.held | AIMING), this.pressed, this.jumpAgeMs, this.actionAgeMs);
    }
}
