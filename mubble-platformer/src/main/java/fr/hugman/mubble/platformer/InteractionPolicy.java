package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** What the hands may still do under a profile, on top of moves with busy hands. */
public enum InteractionPolicy implements StringRepresentable {
    FULL("full"),
    /** Fighting and using items only. */
    COMBAT_ONLY("combat_only"),
    NONE("none");

    public static final Codec<InteractionPolicy> CODEC = StringRepresentable.fromEnum(InteractionPolicy::values);

    private final String name;

    InteractionPolicy(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    public boolean allowsAttackingEntities() {
        return this != NONE;
    }

    public boolean allowsUsingItems() {
        return this != NONE;
    }

    public boolean allowsWorldInteraction() {
        return this == FULL;
    }
}
