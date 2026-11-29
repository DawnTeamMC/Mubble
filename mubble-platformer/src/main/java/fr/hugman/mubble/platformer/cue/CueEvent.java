package fr.hugman.mubble.platformer.cue;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum CueEvent implements StringRepresentable {
    START("start"),
    TICK("tick"),
    LAND("land"),
    /** A move-specific burst: a roll boost, a bounce... */
    BOOST("boost");

    public static final Codec<CueEvent> CODEC = StringRepresentable.fromEnum(CueEvent::values);

    private final String name;

    CueEvent(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
