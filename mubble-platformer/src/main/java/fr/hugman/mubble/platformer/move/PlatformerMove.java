package fr.hugman.mubble.platformer.move;

import fr.hugman.mubble.platformer.registries.PlatformerBuiltInRegistries;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.MoveContext;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Pose;
import org.jspecify.annotations.Nullable;

/**
 * One state of the platformer movement. Each tick, the current move may {@linkplain #exit end},
 * then every other move, highest {@linkplain Properties#entryPriority priority} first, may
 * {@linkplain #canEnter start} if the current one {@linkplain #allowsInterruption lets it}, and the
 * move then {@linkplain #tick ticks}. Its numbers are its {@link #params()}, given by the profile.
 */
public abstract class PlatformerMove {
    private final Properties properties;

    protected PlatformerMove(Properties properties) {
        this.properties = properties;
    }

    public ResourceKey<PlatformerMove> key() {
        return PlatformerBuiltInRegistries.PLATFORMER_MOVE.getResourceKey(this).orElseThrow(() -> new IllegalStateException("Unregistered move " + this.getClass().getSimpleName()));
    }

    public Identifier id() {
        var id = PlatformerBuiltInRegistries.PLATFORMER_MOVE.getKey(this);
        return id == null ? Identifier.withDefaultNamespace("unregistered") : id;
    }

    public List<MoveParam> params() {
        return this.properties.params;
    }

    public Optional<MoveParam> param(String name) {
        return this.properties.params.stream().filter(param -> param.name().equals(name)).findFirst();
    }

    public Kind kind() {
        return this.properties.kind;
    }

    public boolean isAirborne() {
        return this.properties.kind == Kind.AIR;
    }

    /** States that are not moves of their own, like falling. */
    public boolean isBase() {
        return this.properties.base;
    }

    /**
     * A ledge climb follows the ledge grab, a rollout the dive: denying, forcing or unlocking the
     * parent covers them.
     */
    public PlatformerMove accessRoot() {
        return this.properties.accessParent == null ? this : this.properties.accessParent.get().accessRoot();
    }

    public boolean handsBusyByDefault() {
        return this.properties.handsBusy;
    }

    /**
     * Along a roll, a dive, off a wall: aiming over the shoulder, the body leaves the crosshair for
     * it.
     */
    public boolean facesItsOwnWay() {
        return this.properties.facesItsOwnWay;
    }

    public int entryPriority() {
        return this.properties.entryPriority;
    }

    /** Sub-states are only reached from their parent. */
    public boolean isEnteredByItself() {
        return this.properties.entryPriority >= 0;
    }

    /** A lower one is used when it does not fit. */
    public Pose pose(MoveContext ctx) {
        return Pose.STANDING;
    }

    /** Access and interruption were already checked. */
    public boolean canEnter(MoveContext ctx) {
        return false;
    }

    public void enter(MoveContext ctx) {
    }

    public abstract void tick(MoveContext ctx);

    /** Considered before anything else, such as the end of a timed move. */
    @Nullable
    public PlatformerMove exit(MoveContext ctx) {
        return null;
    }

    /**
     * By default, ground moves give way to anything, and air moves to the aerial follow-ups once
     * they lasted a few ticks.
     */
    public boolean allowsInterruption(PlatformerMove next, MoveContext ctx) {
        return switch (this.properties.kind) {
            case GROUND -> true;
            case AIR -> next.kind() != Kind.GROUND && PlatformerMoves.isAerialFollowUp(next) && ctx.state().moveTicks >= ctx.cancelWindow(this);
            case ATTACHED, WATER -> false;
        };
    }

    @Nullable
    public PlatformerMove onLand(MoveContext ctx) {
        return ctx.landingMove();
    }

    @Nullable
    public PlatformerMove onLeaveGround(MoveContext ctx) {
        return this.properties.kind == Kind.GROUND ? PlatformerMoves.FALL : null;
    }

    public void onBonk(MoveContext ctx) {
        ctx.state().vy = Math.min(ctx.state().vy, 0.0D);
    }

    public double exhaustionPerBlock(MoveContext ctx) {
        return 0.0D;
    }

    public boolean negatesFallDamage(MoveContext ctx) {
        return false;
    }

    @Override
    public String toString() {
        return this.id().toString();
    }

    /** Decides the transitions a move goes through by default. */
    public enum Kind {
        GROUND,
        AIR,
        /** Only the move itself decides how it ends. */
        ATTACHED,
        WATER
    }

    public static final class Properties {
        private Kind kind = Kind.GROUND;
        private boolean base;
        @Nullable
        private Supplier<PlatformerMove> accessParent;
        private boolean handsBusy;
        private boolean facesItsOwnWay;
        private int entryPriority = -1;
        private List<MoveParam> params = List.of();

        public static Properties of(Kind kind) {
            var properties = new Properties();
            properties.kind = kind;
            return properties;
        }

        public Properties base() {
            this.base = true;
            return this;
        }

        public Properties accessParent(Supplier<PlatformerMove> parent) {
            this.accessParent = parent;
            return this;
        }

        public Properties handsBusy() {
            this.handsBusy = true;
            return this;
        }

        public Properties facesItsOwnWay() {
            this.facesItsOwnWay = true;
            return this;
        }

        public Properties entryPriority(int priority) {
            this.entryPriority = priority;
            return this;
        }

        public Properties params(MoveParam... params) {
            this.params = List.of(params);
            return this;
        }
    }
}
