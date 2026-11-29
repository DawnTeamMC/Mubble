package fr.hugman.mubble.platformer.cue;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum CueShape implements StringRepresentable {
    BURST("burst"),
    /** On a flat ring, flying outwards: the ground pound shockwave. */
    RING("ring"),
    TRAIL("trail");

    public static final Codec<CueShape> CODEC = StringRepresentable.fromEnum(CueShape::values);

    private final String name;

    CueShape(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
