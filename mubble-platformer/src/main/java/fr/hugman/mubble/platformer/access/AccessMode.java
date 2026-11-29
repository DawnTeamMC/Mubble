package fr.hugman.mubble.platformer.access;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/**
 * What a source says about one move: the strongest wins, {@code deny} over {@code force} over
 * {@code enable}.
 */
public enum AccessMode implements StringRepresentable {
    /** Only for a player who owns the move. */
    ENABLE("enable"),
    FORCE("force"),
    DENY("deny");

    public static final Codec<AccessMode> CODEC = StringRepresentable.fromEnum(AccessMode::values);
    public static final StreamCodec<ByteBuf, AccessMode> STREAM_CODEC = ByteBufCodecs.idMapper(ByIdMap.continuous(Enum::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Enum::ordinal);
    /** Items cannot deny, so that a trial can always lock a move. */
    public static final Codec<AccessMode> ITEM_CODEC = CODEC.validate(mode -> mode == DENY
            ? DataResult.error(() -> "Items cannot deny a move, only rulesets and commands can")
            : DataResult.success(mode));
    /** A stack a client sends in creative mode is held to what a data pack could give. */
    public static final StreamCodec<ByteBuf, AccessMode> ITEM_STREAM_CODEC = STREAM_CODEC.map(mode -> {
        if (mode == DENY) {
            throw new DecoderException("Items cannot deny a move, only rulesets and commands can");
        }
        return mode;
    }, mode -> mode);

    private final String name;

    AccessMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    public static AccessMode strongest(AccessMode a, AccessMode b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
