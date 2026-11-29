package fr.hugman.mubble.platformer.sim;

import fr.hugman.mubble.platformer.tags.PlatformerBlockTags;
import fr.hugman.mubble.platformer.PlatformerGrace;
import fr.hugman.mubble.platformer.PlatformerPhysics;
import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.cue.CueEvent;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import fr.hugman.mubble.platformer.move.PlatformerMoves;
import fr.hugman.mubble.platformer.move.SwimMove;
import fr.hugman.mubble.platformer.move.MoveParam;
import fr.hugman.mubble.platformer.move.MoveSettings;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One step of the simulation, as the moves see it.
 * <p>
 * It has to stay deterministic: angles go through the tables of {@link Mth}, never through
 * {@link Math#sin}, which may differ from one JVM to another.
 */
public final class MoveContext {
    /** As vanilla's fluid jump threshold. */
    public static final double SWIM_DEPTH = 0.4D;

    private static final float DEGREES_TO_RADIANS = Mth.DEG_TO_RAD;
    private static final double EPSILON = 1.0E-7D;
    private static final double SPIN_STICK_TILT = 0.75D;
    private static final double PLAIN_FRICTION = 0.6D;
    /** Ice is 0.98 and up; slime, at 0.8, is not slippery. */
    private static final double SLIPPERY_FRICTION = 0.9D;
    public static final int TICK_MS = 50;
    /** As vanilla's {@code LivingEntity.travelInAir}. */
    private static final double LEVITATION_SPEED_PER_LEVEL = 0.05D;
    private static final double LEVITATION_RESPONSE = 0.2D;

    private final PlatformerState state;
    private final PlatformerInputFrame input;
    private final PlatformerTuning tuning;
    private final PlatformerWorld world;
    private final Vec3 start;
    private final PlatformerPhysics physics;
    private final PlatformerGrace grace;

    private final double stickX;
    private final double stickZ;
    private final double stickMagnitude;
    private final boolean jumpPressed;
    private final boolean jumpReleased;
    private boolean crouchPressed;
    private final boolean actionPressed;
    private final boolean spinPressed;

    private double firstX;
    private double firstY;
    private double firstZ;
    private double dx;
    private double dy;
    private double dz;
    private boolean verticalDecided;
    private boolean horizontalDecided;
    private boolean displacementFixed;
    @Nullable
    private PlatformerMove previous;
    private Pose pose = Pose.STANDING;

    @Nullable
    private MoveResult result;
    private double waterDepth = -1.0D;
    @Nullable
    private BlockState climbable;
    private boolean climbableProbed;

    MoveContext(PlatformerState state, PlatformerInputFrame input, PlatformerTuning tuning, PlatformerWorld world, Vec3 start) {
        this.state = state;
        this.input = input;
        this.tuning = tuning;
        this.world = world;
        this.start = start;
        this.physics = tuning.profile().physics();
        this.grace = tuning.profile().grace();

        double magnitude = input.stickMagnitude();
        if (magnitude < this.physics.ground().stickDeadzone()) {
            this.stickX = 0.0D;
            this.stickZ = 0.0D;
            this.stickMagnitude = 0.0D;
        } else {
            this.stickX = input.stickX();
            this.stickZ = input.stickZ();
            this.stickMagnitude = Math.min(1.0D, magnitude);
        }

        boolean jumpHeld = input.isHeld(PlatformerInputFrame.JUMP);
        this.jumpPressed = input.wasPressed(PlatformerInputFrame.JUMP);
        // a press and release within the same tick is a release too
        this.jumpReleased = (state.jumpHeld || this.jumpPressed) && !jumpHeld;
        this.crouchPressed = input.wasPressed(PlatformerInputFrame.CROUCH);
        this.actionPressed = input.wasPressed(PlatformerInputFrame.ACTION);
        this.spinPressed = input.wasPressed(PlatformerInputFrame.SPIN);
    }

    public PlatformerState state() {
        return this.state;
    }

    public PlatformerInputFrame input() {
        return this.input;
    }

    public PlatformerTuning tuning() {
        return this.tuning;
    }

    public PlatformerWorld world() {
        return this.world;
    }

    public PlatformerProfile profile() {
        return this.tuning.profile();
    }

    public PlatformerPhysics physics() {
        return this.physics;
    }

    public PlatformerGrace grace() {
        return this.grace;
    }

    public Vec3 start() {
        return this.start;
    }

    public MoveSettings settings(PlatformerMove move) {
        return this.profile().settingsOrDefault(move);
    }

    public double param(PlatformerMove move, MoveParam param) {
        return this.settings(move).get(param);
    }

    public boolean allowed(PlatformerMove move) {
        return move.isBase() || this.tuning.allowed().test(move);
    }

    public int cancelWindow(PlatformerMove move) {
        return move.param(PlatformerMoves.CANCEL_WINDOW.name()).map(param -> this.settings(move).ticks(param)).orElse(0);
    }

    /** Only available while settling. */
    public MoveResult result() {
        if (this.result == null) {
            throw new IllegalStateException("The step is not settled yet");
        }
        return this.result;
    }

    void setResult(MoveResult result) {
        this.result = result;
    }

    public boolean hasStick() {
        return this.stickMagnitude > 0.0D;
    }

    public double stickMagnitude() {
        return this.stickMagnitude;
    }

    public double stickX() {
        return this.stickX;
    }

    public double stickZ() {
        return this.stickZ;
    }

    public float stickYaw() {
        return yawOf(this.stickX, this.stickZ);
    }

    public double stickAlong(double x, double z) {
        if (!this.hasStick()) {
            return 0.0D;
        }
        double length = Math.sqrt(x * x + z * z);
        return length < EPSILON ? 0.0D : (this.stickX * x + this.stickZ * z) / (this.stickMagnitude * length);
    }

    public boolean jumpHeld() {
        return this.state.jumpHeld;
    }

    public boolean crouchPressed() {
        return this.crouchPressed;
    }

    /** So that the press does not start another move too. */
    public void consumeCrouch() {
        this.crouchPressed = false;
    }

    public boolean crouchHeld() {
        return this.state.crouchHeld;
    }

    public boolean spinPressed() {
        return this.spinPressed;
    }

    public boolean sprintHeld() {
        return this.input.isHeld(PlatformerInputFrame.SPRINT) && !this.usingItem();
    }

    public boolean usingItem() {
        return this.input.isHeld(PlatformerInputFrame.USING_ITEM);
    }

    public boolean jumpBuffered() {
        return this.state.jumpBufferMs > 0;
    }

    public void consumeJump() {
        this.state.jumpBufferMs = 0;
    }

    public boolean actionBuffered() {
        return this.state.actionBufferMs > 0;
    }

    public void consumeAction() {
        this.state.actionBufferMs = 0;
    }

    /** On the ground, within coyote time, or at the surface of water. */
    public boolean canJumpFromHere() {
        if (this.state.move == PlatformerMoves.SWIM) {
            return this.waterDepth() <= this.param(PlatformerMoves.SWIM, SwimMove.SURFACE_DEPTH);
        }
        return this.state.grounded || this.state.coyote > 0;
    }

    public double waterDepth() {
        if (this.waterDepth < 0.0D) {
            this.waterDepth = this.world.waterDepth(this.box());
        }
        return this.waterDepth;
    }

    public boolean inDeepWater() {
        return this.waterDepth() > SWIM_DEPTH;
    }

    @Nullable
    public BlockState climbable() {
        if (!this.climbableProbed) {
            this.climbable = this.world.climbable(this.start, this.box());
            this.climbableProbed = true;
        }
        return this.climbable;
    }

    public boolean onClimbable() {
        return this.climbable() != null;
    }

    /** On something to climb, that is what climbs it, as walking into a ladder does in vanilla. */
    public boolean stickPushesIntoWall() {
        if (!this.hasStick()) {
            return false;
        }
        double reach = WALL_PROBE / this.stickMagnitude;
        return this.world.collides(this.box().move(this.stickX * reach, 0.0D, this.stickZ * reach));
    }

    /** Whether the stick came full circle lately, tilted well over, and has not spun since. */
    public boolean spinGesture() {
        float turned = 0.0F;
        for (float turn : this.state.spinTurns) {
            turned += turn;
        }
        return Math.abs(turned) >= 360.0F;
    }

    public void consumeSpinGesture() {
        Arrays.fill(this.state.spinTurns, 0.0F);
    }

    void beginTick() {
        var s = this.state;
        if (this.jumpPressed) {
            s.jumpBufferMs = Math.max(s.jumpBufferMs - TICK_MS, this.grace.jumpBufferMs() - this.input.jumpAgeMs());
        } else {
            s.jumpBufferMs = Math.max(0, s.jumpBufferMs - TICK_MS);
        }
        if (this.actionPressed) {
            s.actionBufferMs = Math.max(s.actionBufferMs - TICK_MS, this.grace.actionBufferMs() - this.input.actionAgeMs());
        } else {
            s.actionBufferMs = Math.max(0, s.actionBufferMs - TICK_MS);
        }
        s.jumpHeld = this.input.isHeld(PlatformerInputFrame.JUMP);
        s.crouchHeld = this.input.isHeld(PlatformerInputFrame.CROUCH);
        s.actionHeld = this.input.isHeld(PlatformerInputFrame.ACTION);

        // relative to the view, so that turning the camera with the stick held does not spin
        float turn = 0.0F;
        if (this.hasStick() && this.stickMagnitude >= SPIN_STICK_TILT) {
            float angle = Mth.wrapDegrees(this.stickYaw() - this.input.viewYaw());
            if (s.stickTracked) {
                turn = Mth.degreesDifference(s.stickAngle, angle);
            }
            s.stickAngle = angle;
            s.stickTracked = true;
        } else {
            s.stickTracked = false;
        }
        s.spinTurns[s.spinIndex] = turn;
        s.spinIndex = (s.spinIndex + 1) % PlatformerState.SPIN_GESTURE_TICKS;

        if (this.input.coupled() && !(this.aiming() && s.move.facesItsOwnWay())) {
            s.facing = Mth.wrapDegrees(this.input.viewYaw());
        }
    }

    private boolean aiming() {
        return this.input.isHeld(PlatformerInputFrame.AIMING);
    }

    void endPlan() {
        var s = this.state;
        if (s.coyote > 0) {
            s.coyote--;
        }
        if (s.chainWindow > 0) {
            s.chainWindow--;
            if (s.chainWindow == 0) {
                s.chainIndex = 0;
            }
        }
        if (s.wallLeniency > 0) {
            s.wallLeniency--;
        }
        if (s.controlLock > 0) {
            s.controlLock--;
        }
        if (s.ledgeRegrab > 0) {
            s.ledgeRegrab--;
        }
        if (s.rollBoostCooldown > 0) {
            s.rollBoostCooldown--;
        }
    }

    public void switchTo(PlatformerMove next) {
        var s = this.state;
        this.previous = s.move;
        s.move = next;
        s.moveTicks = 0;
        s.moveSeq++;
        this.verticalDecided = false;
        this.horizontalDecided = false;
        next.enter(this);
        this.emit(CueEvent.START, s.horizontalSpeed());
    }

    @Nullable
    public PlatformerMove previousMove() {
        return this.previous;
    }

    public void emit(CueEvent type, double intensity) {
        this.state.events.add(new MoveEvent(type, this.state.move, intensity));
    }

    public boolean wouldRollOnLanding() {
        return this.state.crouchHeld && this.actionBuffered() && this.allowed(PlatformerMoves.ROLL);
    }

    public PlatformerMove landingMove() {
        if (this.wouldRollOnLanding()) {
            this.consumeAction();
            this.state.negateFallDamage = true;
            return PlatformerMoves.ROLL;
        }
        return PlatformerMoves.LAND;
    }

    public PlatformerMove baseGroundMove() {
        if (this.state.crouchHeld && this.allowed(PlatformerMoves.CROUCH)) {
            return PlatformerMoves.CROUCH;
        }
        return PlatformerMoves.runOrWalk(this::allowed);
    }

    public double horizontalSpeed() {
        return this.state.horizontalSpeed();
    }

    public float velocityYaw() {
        return this.state.horizontalSpeed() < EPSILON ? this.state.facing : yawOf(this.state.vx, this.state.vz);
    }

    public void setHorizontal(float yaw, double speed) {
        this.state.vx = directionX(yaw) * speed;
        this.state.vz = directionZ(yaw) * speed;
        this.horizontalDecided = true;
    }

    public void setVelocity(double vx, double vy, double vz) {
        this.state.vx = vx;
        this.state.vy = vy;
        this.state.vz = vz;
    }

    /** Ignored while the body follows the view. */
    public void turnFacing(float yaw, double maxTurn) {
        if (!this.input.coupled()) {
            this.state.facing = Mth.wrapDegrees(Mth.approachDegrees(this.state.facing, yaw, (float) maxTurn));
        }
    }

    /** Ignored while the body follows the view, unless the camera aims over the shoulder. */
    public void faceYaw(float yaw) {
        if (!this.input.coupled() || this.aiming()) {
            this.state.facing = Mth.wrapDegrees(yaw);
        }
    }

    /** 1 on a plain block, close to 0 on ice. */
    public double grip() {
        double friction = this.world.friction(this.start);
        double grip = (1.0D - friction) / (1.0D - PLAIN_FRICTION);
        return Mth.clamp(grip, this.physics.ground().minGrip(), 1.0D);
    }

    public boolean onMomentumBlock() {
        var pos = this.world.supportingPos(this.start);
        return this.world.is(pos, PlatformerBlockTags.KEEPS_MOMENTUM) || this.slippery(pos, this.world.friction(this.start));
    }

    private boolean refusesWallJump(BlockPos pos) {
        return this.world.is(pos, PlatformerBlockTags.NO_WALL_JUMP) || this.slippery(pos, this.modifiedFriction(pos));
    }

    private boolean slippery(BlockPos pos, double friction) {
        return friction >= SLIPPERY_FRICTION && !this.world.is(pos, PlatformerBlockTags.NOT_SLIPPERY);
    }

    private double modifiedFriction(BlockPos pos) {
        float friction = this.world.blockState(pos).getBlock().getFriction();
        float modifier = (float) this.world.player().getAttributeValue(Attributes.FRICTION_MODIFIER);
        return Math.clamp(1.0F - (1.0F - friction) * modifier, 0.0F, 1.0F);
    }

    public double stickTargetSpeed(boolean canRun) {
        if (!this.hasStick()) {
            return 0.0D;
        }
        double walk = this.tuning.walkSpeed();
        if (!canRun || this.usingItem()) {
            return walk * this.stickMagnitude;
        }
        double threshold = this.physics.ground().analogRunThreshold();
        if (this.stickMagnitude < threshold) {
            return walk * (this.stickMagnitude / Math.max(threshold, EPSILON));
        }
        double t = threshold >= 1.0D ? 1.0D : (this.stickMagnitude - threshold) / (1.0D - threshold);
        return Mth.lerp(t, walk, this.tuning.effectiveRunSpeed());
    }

    /**
     * Accelerates along the stick and brakes when it is released, while speed above the run speed
     * only decays. Ice keeps its slide and soul sand stays slow.
     */
    public void groundMotion(double targetSpeed) {
        var ground = this.physics.ground();
        double grip = this.grip();
        boolean keepsMomentum = this.onMomentumBlock();
        double factor = this.world.speedFactor(this.start);
        double runSpeed = this.tuning.effectiveRunSpeed();
        double cap = runSpeed * factor;
        double target = Math.min(targetSpeed * factor, cap);
        double accel = runSpeed / ground.accelTicks() * grip;
        double decel = runSpeed / ground.decelTicks() * grip;
        double overCap = 1.0D - (1.0D - ground.overCapDrag()) * grip;

        double speed = this.state.horizontalSpeed();
        float yaw = this.velocityYaw();
        if (this.hasStick()) {
            float stickYaw = this.stickYaw();
            if (speed <= accel) {
                yaw = stickYaw;
            } else {
                double t = Mth.clamp(speed / Math.max(runSpeed, EPSILON), 0.0D, 1.0D);
                double maxTurn = Mth.lerp(t, 180.0D, ground.turnSpeed()) * grip;
                yaw = Mth.approachDegrees(yaw, stickYaw, (float) maxTurn);
            }
            if (speed > cap) {
                speed = keepsMomentum ? speed : Math.max(cap, speed * overCap);
            } else if (this.sprintHeld() && target >= cap - EPSILON) {
                // the sprint key is the keyboard's way of being at full speed right away
                speed = target;
            } else if (speed < target) {
                speed = Math.min(target, speed + accel);
            } else {
                speed = Math.max(target, speed - decel);
            }
        } else if (!keepsMomentum) {
            speed = speed > cap ? Math.max(0.0D, speed * overCap - decel) : Math.max(0.0D, speed - decel);
        }
        this.setHorizontal(yaw, speed);
        if (speed > EPSILON) {
            this.turnFacing(yaw, 180.0D);
        }
    }

    /** The stick steers the velocity, and only feeds it up to the run speed. */
    public void airMotion(double controlScale) {
        var air = this.physics.air();
        double control = this.tuning.airControl() * controlScale;
        double drag = this.tuning.effectiveAirDrag();
        double vx = this.state.vx * drag;
        double vz = this.state.vz * drag;
        if (this.hasStick() && control > 0.0D) {
            double runSpeed = this.tuning.effectiveRunSpeed();
            double cap = runSpeed * this.stickMagnitude;
            double speed = Math.sqrt(vx * vx + vz * vz);
            double sx = this.stickX / this.stickMagnitude;
            double sz = this.stickZ / this.stickMagnitude;
            if (speed > cap && speed > EPSILON) {
                float yaw = yawOf(vx, vz);
                float turned = Mth.approachDegrees(yaw, this.stickYaw(), (float) (air.turnSpeed() * control * this.stickMagnitude));
                if ((vx * sx + vz * sz) / speed < -0.5D) {
                    speed = Math.max(0.0D, speed - air.brake() * control * this.stickMagnitude);
                }
                vx = directionX(turned) * speed;
                vz = directionZ(turned) * speed;
            } else {
                double accel = runSpeed / air.accelTicks() * control * this.stickMagnitude;
                vx += sx * accel;
                vz += sz * accel;
                double next = Math.sqrt(vx * vx + vz * vz);
                double limit = Math.max(cap, speed);
                if (next > limit && next > EPSILON) {
                    vx *= limit / next;
                    vz *= limit / next;
                }
            }
            this.turnFacing(this.stickYaw(), air.turnSpeed() * control);
        }
        this.state.vx = vx;
        this.state.vz = vz;
        this.horizontalDecided = true;
    }

    /**
     * Integrated with the trapezoidal rule ({@code dy = vy - g / 2}), which lands an arc exactly on
     * its authored height. Everything scales with the vanilla gravity, so that slow falling slows
     * the fall as in vanilla.
     */
    public void gravity() {
        var gravity = this.physics.gravity();
        double vy = this.state.vy;
        if (this.jumpReleased && vy > 0.0D && !this.state.jumpCut) {
            vy *= gravity.releaseCut();
            this.state.jumpCut = true;
        }
        double displacement;
        if (this.tuning.levitation() >= 0) {
            double target = LEVITATION_SPEED_PER_LEVEL * (this.tuning.levitation() + 1);
            double next = vy + (target - vy) * LEVITATION_RESPONSE;
            displacement = (vy + next) * 0.5D;
            vy = next;
        } else {
            double arc = this.state.arcGravity > 0.0D ? this.state.arcGravity : this.tuning.baseGravity();
            boolean falling = vy <= 0.0D;
            double g;
            if (vy > 0.0D) {
                g = arc;
            } else if (this.state.jumpHeld && !this.state.jumpCut && vy > -gravity.apexHangThreshold() && !this.state.grounded) {
                g = arc * gravity.apexHangMultiplier();
            } else {
                g = arc * gravity.fallMultiplier();
            }
            g *= this.tuning.gravityScale(falling);
            displacement = vy - g * 0.5D;
            vy -= g;
            double terminal = gravity.terminalVelocity() * this.tuning.gravityScale(true);
            vy = Math.max(vy, -terminal);
            displacement = Math.max(displacement, -terminal);
        }
        this.state.vy = vy;
        this.dy = displacement;
        this.verticalDecided = true;
    }

    public void cappedGravity(double maxFallSpeed) {
        this.gravity();
        if (this.state.vy < -maxFallSpeed) {
            this.state.vy = -maxFallSpeed;
        }
        if (this.dy < -maxFallSpeed) {
            this.dy = -maxFallSpeed;
        }
    }

    /**
     * Gravity and take-off speed follow from the height and the ticks ({@code g = 2h/t²},
     * {@code v = 2h/t}). The height scales with {@link PlatformerTuning#jumpHeight()} and the jump
     * factor of the block underfoot.
     */
    public void launch(double height, double ticksToApex, boolean variable) {
        double h = height * this.tuning.jumpHeight() * this.world.jumpFactor(this.start);
        double t = Math.max(1.0D, ticksToApex);
        this.state.arcGravity = 2.0D * h / (t * t);
        this.state.vy = 2.0D * h / t;
        this.state.jumpCut = !variable;
        this.state.coyote = 0;
        this.consumeJump();
    }

    public void holdVertical() {
        this.state.vy = 0.0D;
        this.dy = 0.0D;
        this.verticalDecided = true;
    }

    public void setDisplacement(double x, double y, double z) {
        this.dx = x;
        this.dy = y;
        this.dz = z;
        this.verticalDecided = true;
        this.horizontalDecided = true;
        this.displacementFixed = true;
    }

    /** Carried out before the main leg. */
    public void nudge(double x, double y, double z) {
        this.firstX += x;
        this.firstY += y;
        this.firstZ += z;
    }

    /** In the pose the previous step ended in. */
    public AABB box() {
        return this.world.box(this.start, this.state.pose);
    }

    public AABB box(Pose pose) {
        return this.world.box(this.start, pose);
    }

    public double heightAboveGround(double max) {
        double distance = this.world.distanceToGround(this.box(), max);
        return distance < 0.0D ? max : distance;
    }

    public static Direction horizontalDirection(double x, double z) {
        return Math.abs(x) > Math.abs(z) ? (x > 0.0D ? Direction.EAST : Direction.WEST) : (z > 0.0D ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * Covering at least the upper half of the body. Null when there is none, or when it refuses
     * wall jumps.
     */
    @Nullable
    public Wall findWall(Direction direction, double reach) {
        var box = this.box();
        var axis = direction.getAxis();
        double step = direction.getAxisDirection().getStep() * reach;
        double allowed = this.world.sweep(box, axis, step);
        if (Math.abs(allowed) >= reach - EPSILON) {
            return null;
        }
        var upper = new AABB(box.minX, (box.minY + box.maxY) * 0.5D, box.minZ, box.maxX, box.maxY, box.maxZ);
        if (Math.abs(this.world.sweep(upper, axis, step)) >= reach - EPSILON) {
            return null;
        }
        double distance = Math.abs(allowed);
        var contact = this.contactPos(box, direction, distance, (box.minY + box.maxY) * 0.5D);
        if (this.refusesWallJump(contact)) {
            return null;
        }
        return new Wall(direction, distance, contact);
    }

    /** Null when there is none within reach. */
    @Nullable
    public Ledge findLedge(Direction direction, double hangDepth, double grabBand, double minHeight) {
        var axis = direction.getAxis();
        double towards = direction.getAxisDirection().getStep() * (axis == Direction.Axis.X ? this.state.vx : this.state.vz);
        return this.findLedge(this.start, direction, hangDepth, grabBand, minHeight, this.grace.ledgeMagnetism() + Math.max(0.0D, towards), Math.max(0.0D, -this.state.vy));
    }

    @Nullable
    public Ledge findLedge(Vec3 from, Direction direction, double hangDepth, double grabBand, double minHeight, double reach, double fall) {
        var box = this.world.box(from, Pose.STANDING);
        var axis = direction.getAxis();
        int sign = direction.getAxisDirection().getStep();
        double magnetism = this.grace.ledgeMagnetism();
        double allowed = this.world.sweep(box, axis, sign * reach);
        if (Math.abs(allowed) >= reach - EPSILON) {
            return null;
        }
        var atWall = box.move(axis == Direction.Axis.X ? allowed : 0.0D, 0.0D, axis == Direction.Axis.Z ? allowed : 0.0D);

        // the surface right beyond the face of the wall, searched from above the reach of the hands
        double searchTop = atWall.maxY + magnetism;
        double searchBottom = atWall.maxY - hangDepth - grabBand - fall;
        double inset = 0.1D;
        double faceMin = sign > 0 ? (axis == Direction.Axis.X ? atWall.maxX : atWall.maxZ) : (axis == Direction.Axis.X ? atWall.minX : atWall.minZ) - 0.25D;
        double faceMax = faceMin + 0.25D;
        AABB column = axis == Direction.Axis.X
                ? new AABB(faceMin, searchTop, atWall.minZ + inset, faceMax, searchTop + 0.05D, atWall.maxZ - inset)
                : new AABB(atWall.minX + inset, searchTop, faceMin, atWall.maxX - inset, searchTop + 0.05D, faceMax);
        if (this.world.collides(column)) {
            // the wall goes on above the reach of the hands
            return null;
        }
        double drop = this.world.distanceToGround(column, searchTop - searchBottom);
        if (drop < 0.0D) {
            return null;
        }
        double top = searchTop - drop;
        if (top < atWall.minY + minHeight) {
            return null;
        }
        var edgePos = BlockPos.containing((column.minX + column.maxX) * 0.5D, top - 0.01D, (column.minZ + column.maxZ) * 0.5D);
        if (this.world.is(edgePos, PlatformerBlockTags.NO_LEDGE_GRAB)) {
            return null;
        }
        // there has to be room to climb up, at least crouching
        var crouching = this.world.dimensions(Pose.CROUCHING);
        double width = crouching.width();
        double centerX = axis == Direction.Axis.X ? faceMin + (sign > 0 ? width * 0.5D + 0.01D : 0.25D - width * 0.5D - 0.01D) : (atWall.minX + atWall.maxX) * 0.5D;
        double centerZ = axis == Direction.Axis.Z ? faceMin + (sign > 0 ? width * 0.5D + 0.01D : 0.25D - width * 0.5D - 0.01D) : (atWall.minZ + atWall.maxZ) * 0.5D;
        var onTop = crouching.makeBoundingBox(centerX, top + 0.001D, centerZ);
        if (this.world.collides(onTop)) {
            return null;
        }
        // where the player hangs: against the wall, the top of the hitbox a little under the edge
        double height = atWall.getYsize();
        var hang = new Vec3((atWall.minX + atWall.maxX) * 0.5D, top - hangDepth - height, (atWall.minZ + atWall.maxZ) * 0.5D);
        var hangBox = this.world.box(hang, Pose.STANDING);
        if (this.world.collides(hangBox.deflate(1.0E-4D))) {
            return null;
        }
        return new Ledge(direction, top, hang);
    }

    private BlockPos contactPos(AABB box, Direction direction, double distance, double y) {
        double x = (box.minX + box.maxX) * 0.5D;
        double z = (box.minZ + box.maxZ) * 0.5D;
        double reach = distance + 0.01D;
        switch (direction) {
            case EAST -> x = box.maxX + reach;
            case WEST -> x = box.minX - reach;
            case SOUTH -> z = box.maxZ + reach;
            case NORTH -> z = box.minZ - reach;
            default -> {
            }
        }
        return BlockPos.containing(x, y, z);
    }

    void finishPlan() {
        var s = this.state;
        if (!this.verticalDecided) {
            this.gravity();
        }

        double ceiling = this.physics.safetyCeiling();
        double speed = s.horizontalSpeed();
        if (speed > ceiling) {
            s.vx *= ceiling / speed;
            s.vz *= ceiling / speed;
        }
        s.vy = Mth.clamp(s.vy, -ceiling, ceiling);
        if (!this.displacementFixed) {
            this.dx = s.vx;
            this.dz = s.vz;
        } else {
            // a displacement a move set itself was set before the ceiling held the velocity
            double fixed = Math.sqrt(this.dx * this.dx + this.dz * this.dz);
            if (fixed > ceiling) {
                this.dx *= ceiling / fixed;
                this.dz *= ceiling / fixed;
            }
        }
        this.dy = Mth.clamp(this.dy, -ceiling, ceiling);

        this.pose = this.resolvePose(s.move.pose(this));
        if (!s.grounded && !this.displacementFixed) {
            this.cornerCorrection();
        }
    }

    /**
     * A jump clipping the edge of a ceiling slides around it, and feet clipping the top of a wall
     * are lifted over.
     */
    private void cornerCorrection() {
        double reach = this.grace.cornerCorrection();
        if (reach <= 0.0D) {
            return;
        }
        var box = this.world.box(this.start, this.pose);
        if (this.dy > 0.0D && this.world.collides(box.move(0.0D, this.dy, 0.0D))) {
            for (double offset = 0.05D; offset <= reach + EPSILON; offset += 0.05D) {
                for (var direction : CORNER_DIRECTIONS) {
                    double ox = direction.getStepX() * offset;
                    double oz = direction.getStepZ() * offset;
                    var shifted = box.move(ox, 0.0D, oz);
                    if (!this.world.collides(shifted) && !this.world.collides(shifted.move(0.0D, this.dy, 0.0D))) {
                        this.nudge(ox, 0.0D, oz);
                        return;
                    }
                }
            }
        }
        if ((this.dx != 0.0D || this.dz != 0.0D) && this.world.collides(box.move(this.dx, 0.0D, this.dz)) && this.dy > -reach) {
            for (double lift = 0.05D; lift <= reach + EPSILON; lift += 0.05D) {
                var lifted = box.move(0.0D, lift, 0.0D);
                if (!this.world.collides(lifted) && !this.world.collides(lifted.move(this.dx, 0.0D, this.dz))) {
                    this.nudge(0.0D, lift, 0.0D);
                    return;
                }
            }
        }
    }

    private static final Direction[] CORNER_DIRECTIONS = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};

    /** Nobody stands up into a ceiling. */
    private Pose resolvePose(Pose requested) {
        if (this.fits(requested)) {
            return requested;
        }
        if (requested != Pose.SWIMMING && this.fits(Pose.CROUCHING)) {
            return Pose.CROUCHING;
        }
        return Pose.SWIMMING;
    }

    private boolean fits(Pose pose) {
        return !this.world.collides(this.world.box(this.start, pose).deflate(1.0E-7D));
    }

    public Pose pose() {
        return this.pose;
    }

    public Vec3 first() {
        return new Vec3(this.firstX, this.firstY, this.firstZ);
    }

    public Vec3 second() {
        return new Vec3(this.dx, this.dy, this.dz);
    }

    public Vec3 total() {
        return new Vec3(this.firstX + this.dx, this.firstY + this.dy, this.firstZ + this.dz);
    }

    /**
     * Keeps a ground move on stairs and slabs going down, sideways first then down, and turns the
     * height given up into speed. Returns how far down it went.
     */
    public double hugGround(double gainPerBlock) {
        var s = this.state;
        if (!s.grounded || s.vy > 0.0D) {
            return 0.0D;
        }
        var box = this.box();
        var moved = box.move(s.vx, 0.0D, s.vz);
        if (this.world.collides(moved) || this.world.collides(moved.move(0.0D, -SUPPORT_PROBE, 0.0D))) {
            // blocked (vanilla steps up on its own), or still supported
            return 0.0D;
        }
        double drop = this.world.distanceToGround(moved, this.physics.slope().snapDown() + SUPPORT_PROBE);
        if (drop < 0.0D) {
            // a real edge: the player leaves the ground
            return 0.0D;
        }
        this.firstX += s.vx;
        this.firstZ += s.vz;
        this.dx = 0.0D;
        this.dz = 0.0D;
        this.dy = -(drop + 1.0E-4D);
        this.verticalDecided = true;
        this.displacementFixed = true;
        s.vy = 0.0D;
        double speed = s.horizontalSpeed();
        if (gainPerBlock > 0.0D && speed > EPSILON) {
            double gained = speed + gainPerBlock * drop;
            s.vx *= gained / speed;
            s.vz *= gained / speed;
        }
        return drop;
    }

    /**
     * How high to lift the player onto a step the velocity runs them into, higher than vanilla
     * steps up and no higher than {@code maxHeight}; 0 if there is none.
     */
    public double liftOver(double maxHeight) {
        return this.liftOver(maxHeight, this.state.vx, this.state.vz);
    }

    /**
     * The same, for a step the stick pushes into. Each axis is probed on its own, so that a stick
     * pointed into a corner gets onto the lower step, and one pointed along a step does not.
     */
    public double liftOverStick(double maxHeight, double reach, double facingDot) {
        if (!this.hasStick()) {
            return 0.0D;
        }
        double alongX = this.stickX / this.stickMagnitude;
        double alongZ = this.stickZ / this.stickMagnitude;
        boolean xFirst = Math.abs(alongX) >= Math.abs(alongZ);
        for (int i = 0; i < 2; i++) {
            boolean onX = xFirst == (i == 0);
            double along = onX ? alongX : alongZ;
            if (Math.abs(along) < facingDot || Math.abs(along) < EPSILON) {
                continue;
            }
            double step = Math.signum(along) * reach;
            double lift = this.liftOver(maxHeight, onX ? step : 0.0D, onX ? 0.0D : step);
            if (lift > 0.0D) {
                return lift;
            }
        }
        return 0.0D;
    }

    private double liftOver(double maxHeight, double x, double z) {
        var box = this.box();
        var ahead = box.move(x, 0.0D, z);
        if (!this.world.collides(ahead)) {
            return 0.0D;
        }
        double top = maxHeight + 0.01D;
        var raised = ahead.move(0.0D, top, 0.0D);
        if (this.world.collides(raised) || this.world.collides(box.move(0.0D, top, 0.0D))) {
            return 0.0D;
        }
        double drop = this.world.distanceToGround(raised, top);
        if (drop < 0.0D) {
            return 0.0D;
        }
        double lift = top - drop;
        return lift > this.tuning.stepHeight() + 1.0E-3D && lift <= maxHeight + 1.0E-3D ? lift + 1.0E-3D : 0.0D;
    }

    private static final double WALL_PROBE = 0.05D;

    private static final double SUPPORT_PROBE = 0.1D;

    public void setVerticalDisplacement(double dy) {
        this.dy = dy;
        this.verticalDecided = true;
    }

    public static float yawOf(double x, double z) {
        return (float) (Mth.atan2(-x, z) * Mth.RAD_TO_DEG);
    }

    public static double directionX(float yaw) {
        return -Mth.sin(yaw * DEGREES_TO_RADIANS);
    }

    public static double directionZ(float yaw) {
        return Mth.cos(yaw * DEGREES_TO_RADIANS);
    }

    public record Wall(Direction direction, double distance, BlockPos contact) {
        public double normalX() {
            return -this.direction.getStepX();
        }

        public double normalZ() {
            return -this.direction.getStepZ();
        }
    }

    public record Ledge(Direction direction, double top, Vec3 hangPosition) {
    }
}
