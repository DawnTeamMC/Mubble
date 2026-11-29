package fr.hugman.mubble.platformer;

import fr.hugman.mubble.platformer.access.PlatformerAccess;
import fr.hugman.mubble.platformer.access.PlatformerSources;
import fr.hugman.mubble.platformer.access.ResolvedAccess;
import fr.hugman.mubble.platformer.cue.CueEvent;
import fr.hugman.mubble.platformer.move.ArcMove;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import fr.hugman.mubble.platformer.move.PlatformerMoves;
import fr.hugman.mubble.platformer.move.SpinMove;
import fr.hugman.mubble.platformer.registries.PlatformerBuiltInRegistries;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.PlatformerState;
import fr.hugman.mubble.platformer.sim.PlatformerTuning;
import fr.hugman.mubble.platformer.sim.PlatformerWorld;
import fr.hugman.mubble.platformer.sim.MoveContext;
import fr.hugman.mubble.platformer.sim.MoveResult;
import fr.hugman.mubble.platformer.tags.PlatformerMoveTags;
import fr.hugman.mubble.world.level.block.PoundableBlock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The platformer movement layer of one player, on one side. Without an active source it touches
 * nothing, and vanilla stays exactly as it is.
 */
public final class PlatformerController {
    public static final int HISTORY_SIZE = 64;

    private final Player player;
    private final PlatformerWorld world;
    private PlatformerState state = new PlatformerState();
    private ResolvedAccess access = ResolvedAccess.NONE;
    @Nullable
    private PlatformerProfile profile;
    private boolean suspended;
    private boolean inLava;
    private boolean orbiting;
    private boolean needsReset = true;

    // the side predicting the movement
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    private int nextTick;
    private Vec3 writtenVelocity = Vec3.ZERO;

    // the side validating it
    private final Validation validation = new Validation();

    public PlatformerController(Player player) {
        this.player = player;
        this.world = new PlatformerWorld(player);
    }

    public static PlatformerController of(Player player) {
        return ((PlatformerPlayer) player).mubble$platformer();
    }

    /** Called at the start of every player tick, on both sides. */
    public void tick() {
        var level = this.player.level();
        if (!level.isClientSide()) {
            PlatformerSources.pruneExpired(this.player, level.getGameTime());
        }
        boolean wasDriving = this.isDriving();
        this.access = PlatformerAccess.of(this.player);
        this.profile = this.access.isActive() ? this.access.profile().flatMap(key -> PlatformerProfiles.get(level, key)).orElse(null) : null;
        this.applyProfileModifiers();
        this.suspended = this.profile != null && this.shouldSuspend();

        if (wasDriving && !this.isDriving()) {
            this.stop();
        } else if (!wasDriving && this.isDriving()) {
            this.needsReset = true;
        }
    }

    private boolean shouldSuspend() {
        var p = this.player;
        if (p.isDeadOrDying() || p.isSleeping() || p.isPassenger() || p.isSpectator() || p.isFallFlying() || p.getAbilities().flying) {
            return true;
        }
        if (this.inLava()) {
            return true;
        }
        return p instanceof ServerPlayer serverPlayer && serverPlayer.isChangingDimension();
    }

    /**
     * Lava only lets go once the player is out of it and standing: holding jump, vanilla bobs them
     * in and out of the surface, and the movement must not change hands with every bob.
     */
    private boolean inLava() {
        var p = this.player;
        // the fluid height rather than isInLava, which says no on the first tick of the entity
        if (p.getFluidHeight(FluidTags.LAVA) > 0.0D) {
            this.inLava = true;
        } else if (p.onGround()) {
            this.inLava = false;
        }
        return this.inLava;
    }

    /** Leaves no state, pose or visual behind for vanilla to trip on. */
    private void stop() {
        this.state = new PlatformerState();
        this.needsReset = true;
        this.history.clear();
        this.validation.clear();
        ((PlatformerPlayer) this.player).mubble$setPlatformerVisual(PlatformerVisual.NONE);
    }

    /**
     * Checked every tick, so that a reloaded profile, or a client told otherwise by the server,
     * catches up at once.
     */
    private void applyProfileModifiers() {
        if (!this.player.level().isClientSide()) {
            PlatformerAttributes.resetLegacyBases(this.player);
        }
        for (var entry : PlatformerAttributes.PROFILE.entrySet()) {
            var instance = this.player.getAttribute(entry.getKey());
            if (instance == null) {
                continue;
            }
            if (this.profile == null) {
                instance.removeModifier(PlatformerAttributes.PROFILE_MODIFIER_ID);
                continue;
            }
            var modifier = entry.getValue().apply(this.profile);
            // put back only when it changed: every change sends the attribute to the clients
            if (!modifier.equals(instance.getModifier(PlatformerAttributes.PROFILE_MODIFIER_ID))) {
                instance.addOrUpdateTransientModifier(modifier);
            }
        }
    }

    public boolean isActive() {
        return this.profile != null;
    }

    public boolean isSuspended() {
        return this.suspended;
    }

    public boolean isDriving() {
        return this.profile != null && !this.suspended;
    }

    @Nullable
    public PlatformerProfile profile() {
        return this.profile;
    }

    public ResolvedAccess access() {
        return this.access;
    }

    public PlatformerState state() {
        return this.state;
    }

    public void setState(PlatformerState state) {
        this.state = state;
    }

    public PlatformerWorld world() {
        return this.world;
    }

    public Player player() {
        return this.player;
    }

    /**
     * Allowed by the sources and the profile, and for {@code #mubble:speed} moves, possible the way
     * sprinting is.
     */
    public boolean allows(PlatformerMove move) {
        if (move.isBase()) {
            return true;
        }
        var profile = this.profile;
        if (profile == null || !profile.supports(move.accessRoot()) || !this.access.allows(move)) {
            return false;
        }
        if (!this.isSprintingPossible(profile) && isTagged(move, PlatformerMoveTags.SPEED)) {
            return false;
        }
        return true;
    }

    /** As {@code LocalPlayer.isSprintingPossible}. */
    private boolean isSprintingPossible(PlatformerProfile profile) {
        if (this.player.isMobilityRestricted()) {
            return false;
        }
        return !profile.costs().hungerGatesSpeedMoves() || this.player.getFoodData().hasEnoughFood() || this.player.getAbilities().mayfly;
    }

    private static boolean isTagged(PlatformerMove move, net.minecraft.tags.TagKey<PlatformerMove> tag) {
        return PlatformerBuiltInRegistries.PLATFORMER_MOVE.getResourceKey(move.accessRoot())
                .flatMap(PlatformerBuiltInRegistries.PLATFORMER_MOVE::get)
                .map(holder -> holder.is(tag))
                .orElse(false);
    }

    public PlatformerTuning tuning() {
        return PlatformerTuning.of(this.player, Objects.requireNonNull(this.profile, "No active profile"), this::allows);
    }

    public boolean handsBusy() {
        return this.isDriving() && this.profile.settingsOrDefault(this.state.move).handsBusy(this.state.move);
    }

    /**
     * While crouch is held, and while the move keeps the hands busy (a dive out of a ground pound,
     * a roll boost).
     */
    public boolean handsGoToMoves(boolean crouchHeld) {
        if (!this.isDriving()) {
            return false;
        }
        if (this.handsBusy()) {
            return true;
        }
        if (this.state.move == PlatformerMoves.CLIMB) {
            // crouch holds on to what the player climbs, the hands stay theirs
            return false;
        }
        boolean swimming = this.state.move.kind() == PlatformerMove.Kind.WATER;
        return crouchHeld && (swimming ? this.allows(PlatformerMoves.SWIM_DASH) : this.allows(PlatformerMoves.ROLL));
    }

    /** Then the hands reach out where the body faces, never at a block. */
    public boolean orbiting() {
        return this.isDriving() && this.orbiting;
    }

    public void setOrbiting(boolean orbiting) {
        this.orbiting = orbiting;
    }

    public InteractionPolicy interaction() {
        return this.isDriving() ? this.profile.interaction() : InteractionPolicy.FULL;
    }

    public boolean needsReset() {
        return this.needsReset;
    }

    public void markReset() {
        this.needsReset = true;
    }

    public void clearReset() {
        this.needsReset = false;
    }

    /** Starts the simulation over from what the entity looks like now. */
    public void resetFromEntity() {
        var fresh = new PlatformerState();
        fresh.grounded = this.player.onGround();
        fresh.move = fresh.grounded ? PlatformerMoves.runOrWalk(this::allows) : PlatformerMoves.FALL;
        var velocity = this.player.getDeltaMovement();
        double ceiling = this.profile == null ? 0.0D : this.profile.physics().safetyCeiling();
        double speed = velocity.length();
        if (speed > ceiling && speed > 0.0D) {
            velocity = velocity.scale(ceiling / speed);
        }
        fresh.vx = velocity.x;
        fresh.vy = fresh.grounded ? 0.0D : velocity.y;
        fresh.vz = velocity.z;
        // wrapped, as the server has it: the view of a client turns round and round without ever wrapping
        fresh.facing = Mth.wrapDegrees(this.player.getYRot());
        fresh.pose = this.player.getPose();
        this.state = fresh;
        this.needsReset = false;
        this.history.clear();
        this.writtenVelocity = velocity;
    }

    public void applyServerEffects(MoveContext ctx) {
        var profile = ctx.profile();
        for (var event : this.state.events) {
            if (event.type() != CueEvent.START) {
                continue;
            }
            if (profile.costs().exhaustion()) {
                float exhaustion = ctx.settings(event.move()).exhaustion();
                if (exhaustion > 0.0F) {
                    this.player.causeFoodExhaustion(exhaustion);
                }
            }
            if (event.move() instanceof ArcMove || event.move() instanceof SpinMove) {
                this.player.awardStat(Stats.JUMP);
            }
        }
        if (this.state.events.stream().anyMatch(event -> event.type() == CueEvent.START && event.move() == PlatformerMoves.GROUND_POUND_LAND)) {
            var result = ctx.result();
            this.poundBlocksUnder(ctx.start().add(result.dx(), result.dy(), result.dz()));
        }
        if (this.state.move == PlatformerMoves.CLIMB) {
            // a climber does not fall, as in vanilla
            this.player.resetFallDistance();
        }
        if (profile.costs().exhaustion() && this.state.grounded) {
            double perBlock = this.state.move.exhaustionPerBlock(ctx);
            if (perBlock > 0.0D) {
                this.player.causeFoodExhaustion((float) (perBlock * ctx.result().horizontalDistance()));
            }
        }
    }

    private void poundBlocksUnder(Vec3 feet) {
        var box = this.world.box(feet, Pose.STANDING);
        var level = this.player.level();
        var under = new AABB(box.minX + 1.0E-3D, box.minY - 0.1D, box.minZ + 1.0E-3D, box.maxX - 1.0E-3D, box.minY - 1.0E-3D, box.maxZ - 1.0E-3D);
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(under.minX, under.minY, under.minZ), BlockPos.containing(under.maxX, under.maxY, under.maxZ))) {
            var blockState = level.getBlockState(pos);
            if (blockState.getBlock() instanceof PoundableBlock poundable) {
                poundable.onPounded(level, blockState, pos.immutable(), this.player);
            }
        }
    }

    public void updateVisual() {
        var platformerPlayer = (PlatformerPlayer) this.player;
        var current = platformerPlayer.mubble$platformerVisual();
        if (current.move() != this.state.move || current.seq() != this.state.moveSeq) {
            float intensity = this.state.events.stream()
                    .filter(event -> event.move() == this.state.move)
                    .map(event -> (float) event.intensity())
                    .reduce((first, second) -> second)
                    .orElse((float) this.state.horizontalSpeed());
            platformerPlayer.mubble$setPlatformerVisual(new PlatformerVisual(this.state.move, this.state.moveSeq, intensity, this.access.profile().orElse(null)));
        }
    }

    public int nextTick() {
        return this.nextTick++;
    }

    public void remember(HistoryEntry entry) {
        this.history.addLast(entry);
        while (this.history.size() > HISTORY_SIZE) {
            this.history.removeFirst();
        }
    }

    public Deque<HistoryEntry> history() {
        return this.history;
    }

    public Vec3 writtenVelocity() {
        return this.writtenVelocity;
    }

    public void setWrittenVelocity(Vec3 velocity) {
        this.writtenVelocity = velocity;
    }

    /**
     * One step as the predicting side took it, kept to be replayed. {@code impulse} is the velocity
     * something outside the simulation set right before it.
     */
    public record HistoryEntry(PlatformerInputFrame frame, Vec3 from, MoveResult result, Optional<Vec3> impulse) {
    }

    public Validation validation() {
        return this.validation;
    }

    public static final class Validation {
        /** Enough for a client catching up after a stall. */
        public static final int MAX_STEPS_PER_TICK = 20;

        /** Which the next vanilla move packet has to match. */
        @Nullable
        public Vec3 expectedPosition;
        /** Knockback, explosions... */
        public long lastImpulseTime = Long.MIN_VALUE;
        public double lastImpulseStrength;
        public double freeImpulseSpent;
        public long freeImpulseTime;
        public int lastTick = -1;
        private int stepsTick = -1;
        private int steps;
        /** Which keeps the floating kick off. */
        public boolean vouched;
        public boolean ownTeleport;
        public int accepted;
        public int rejected;
        public int corrected;
        @Nullable
        public String lastRejection;

        public void clear() {
            this.expectedPosition = null;
            this.lastTick = -1;
            this.vouched = false;
        }

        /**
         * Past {@link #MAX_STEPS_PER_TICK} steps in one server tick, the rest are left unanswered.
         */
        public boolean takesStep(int serverTick) {
            if (serverTick != this.stepsTick) {
                this.stepsTick = serverTick;
                this.steps = 0;
            }
            return ++this.steps <= MAX_STEPS_PER_TICK;
        }

        public void recordImpulse(long gameTime, double strength) {
            // two pushes on the same tick add up, at worst
            this.lastImpulseStrength = gameTime == this.lastImpulseTime ? this.lastImpulseStrength + strength : strength;
            this.lastImpulseTime = gameTime;
        }

        /** The budget fills back up by {@code recovery} every tick, up to {@code budget}. */
        public boolean spendFreeImpulse(long gameTime, double amount, double budget, double recovery) {
            long elapsed = Math.max(0L, gameTime - this.freeImpulseTime);
            double spent = Math.max(0.0D, this.freeImpulseSpent - elapsed * recovery);
            if (spent + amount > budget) {
                return false;
            }
            this.freeImpulseSpent = spent + amount;
            this.freeImpulseTime = gameTime;
            return true;
        }
    }
}
