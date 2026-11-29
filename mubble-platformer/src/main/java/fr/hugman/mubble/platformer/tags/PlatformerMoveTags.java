package fr.hugman.mubble.platformer.tags;

import fr.hugman.mubble.platformer.registries.PlatformerRegistries;
import fr.hugman.mubble.Mubble;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import net.minecraft.tags.TagKey;

public class PlatformerMoveTags {
    public static final TagKey<PlatformerMove> ALL = bind("all");
    public static final TagKey<PlatformerMove> AERIAL = bind("aerial");
    public static final TagKey<PlatformerMove> WALL = bind("wall");
    public static final TagKey<PlatformerMove> LEDGE = bind("ledge");
    /** Like sprinting, they need enough food when the profile says so. */
    public static final TagKey<PlatformerMove> SPEED = bind("speed");
    public static final TagKey<PlatformerMove> GROUND = bind("ground");

    public static TagKey<PlatformerMove> bind(String path) {
        return TagKey.create(PlatformerRegistries.PLATFORMER_MOVE, Mubble.id(path));
    }
}
