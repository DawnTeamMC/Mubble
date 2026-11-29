package fr.hugman.mubble.platformer.tags;

import fr.hugman.mubble.tags.MubbleBlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public class PlatformerBlockTags {
    public static final TagKey<Block> NO_WALL_JUMP = MubbleBlockTags.bind("no_wall_jump");
    public static final TagKey<Block> NO_LEDGE_GRAB = MubbleBlockTags.bind("no_ledge_grab");
    public static final TagKey<Block> KEEPS_MOMENTUM = MubbleBlockTags.bind("keeps_momentum");
    /** Never slippery, whatever their friction. */
    public static final TagKey<Block> NOT_SLIPPERY = MubbleBlockTags.bind("not_slippery");
}
