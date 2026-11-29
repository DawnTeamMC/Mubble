package fr.hugman.mubble.test.gametest.platformer;

import fr.hugman.mubble.platformer.tags.PlatformerMoveTags;
import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.PlatformerPrediction;
import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.access.AccessMode;
import fr.hugman.mubble.platformer.access.PlatformerSource;
import fr.hugman.mubble.platformer.access.PlatformerSources;
import fr.hugman.mubble.platformer.access.MoveSelector;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.MoveContext;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A stand-in client for the platformer layer: a mock player outside the level, moving through the
 * same vanilla collisions with nothing else ticking it.
 */
public final class PlatformerTestKit {
    public static final String LANE = "mubble-gametest:platformer_lane";
    public static final int LANE_WIDTH = 10;
    public static final int LANE_LENGTH = 48;
    public static final Identifier SOURCE = Identifier.fromNamespaceAndPath("mubble-gametest", "platformer");

    private PlatformerTestKit() {
    }

    public static void floor(GameTestHelper helper) {
        floor(helper, Blocks.STONE.defaultBlockState());
    }

    public static void floor(GameTestHelper helper, BlockState state) {
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(LANE_WIDTH - 1, 0, LANE_LENGTH - 1), state);
    }

    public static void fill(GameTestHelper helper, BlockPos from, BlockPos to, BlockState state) {
        for (var pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, state);
        }
    }

    public static void force(Player player, ResourceKey<PlatformerProfile> profile) {
        PlatformerSources.add(player, new PlatformerSource(SOURCE, Optional.of(profile), Map.of(MoveSelector.tag(PlatformerMoveTags.ALL), AccessMode.FORCE), 100, Optional.empty()));
        PlatformerController.of(player).tick();
    }

    public static Player client(GameTestHelper helper, BlockPos pos, ResourceKey<PlatformerProfile> profile) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var absolute = helper.absoluteVec(Vec3.atBottomCenterOf(pos));
        player.setPos(absolute);
        player.setOldPosAndRot();
        player.setYRot(0.0F);
        player.setYHeadRot(0.0F);
        force(player, profile);
        return player;
    }

    public static MoveContext step(Player player, PlatformerInputFrame frame) {
        var controller = PlatformerController.of(player);
        controller.tick();
        player.setOldPosAndRot();
        return PlatformerPrediction.step(player, controller, frame).context();
    }

    /** Coupled to a view looking south (+z), where the stick points by default. */
    public static final class Frames {
        private int tick;
        private float stickX;
        private float stickZ;
        private float yaw;
        private int held;
        private boolean coupled = true;

        public Frames orbit() {
            this.coupled = false;
            return this;
        }

        public Frames stick(float x, float z) {
            this.stickX = x;
            this.stickZ = z;
            return this;
        }

        public Frames forward() {
            return this.stick(0.0F, 1.0F);
        }

        public Frames release() {
            return this.stick(0.0F, 0.0F);
        }

        public Frames yaw(float yaw) {
            this.yaw = yaw;
            return this;
        }

        public Frames hold(int actions) {
            this.held |= actions;
            return this;
        }

        public Frames letGo(int actions) {
            this.held &= ~actions;
            return this;
        }

        public PlatformerInputFrame next() {
            return this.frame(0);
        }

        /** The actions stay held afterwards. */
        public PlatformerInputFrame press(int actions) {
            this.held |= actions;
            return this.frame(actions);
        }

        /** Pressed and released between two ticks. */
        public PlatformerInputFrame tap(int actions) {
            return this.frame(actions);
        }

        private PlatformerInputFrame frame(int pressed) {
            return new PlatformerInputFrame(this.tick++, this.stickX, this.stickZ, this.yaw, this.coupled, (byte) this.held, (byte) pressed, (short) 0, (short) 0);
        }
    }
}
