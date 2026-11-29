package fr.hugman.mubble.world.level.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A block that reacts to being pounded from above, such as by a ground pound landing on it. */
public interface PoundableBlock {
    /** Called on the server, once per block landed on. */
    void onPounded(Level level, BlockState state, BlockPos pos, Entity entity);
}
