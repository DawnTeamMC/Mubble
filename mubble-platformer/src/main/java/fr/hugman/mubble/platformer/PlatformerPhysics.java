package fr.hugman.mubble.platformer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The physics block of a profile. Speeds are in blocks per tick, durations in ticks.
 *
 * @param safetyCeiling the speed nothing may exceed, enforced again by the server
 */
public record PlatformerPhysics(Ground ground, Air air, Gravity gravity, Slope slope, Bounce bounce, double safetyCeiling) {
    public static final Codec<PlatformerPhysics> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Ground.CODEC.fieldOf("ground").forGetter(PlatformerPhysics::ground),
            Air.CODEC.fieldOf("air").forGetter(PlatformerPhysics::air),
            Gravity.CODEC.fieldOf("gravity").forGetter(PlatformerPhysics::gravity),
            Slope.CODEC.fieldOf("slope").forGetter(PlatformerPhysics::slope),
            Bounce.CODEC.fieldOf("bounce").forGetter(PlatformerPhysics::bounce),
            Codec.doubleRange(0.1D, 16.0D).fieldOf("safety_ceiling").forGetter(PlatformerPhysics::safetyCeiling)
    ).apply(instance, PlatformerPhysics::new));

    /**
     * @param overCapDrag what speed above the run speed keeps each tick on the ground
     * @param analogRunThreshold stick tilt above which an analog stick runs rather than walks
     * @param minGrip the least grip a slippery block leaves, as a share of a plain block's
     */
    public record Ground(double walkSpeed, double runSpeed, double accelTicks, double decelTicks, double turnSpeed,
                         double overCapDrag, double analogRunThreshold, double stickDeadzone, double minGrip) {
        public static final Codec<Ground> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.0D, 4.0D).fieldOf("walk_speed").forGetter(Ground::walkSpeed),
                Codec.doubleRange(0.0D, 4.0D).fieldOf("run_speed").forGetter(Ground::runSpeed),
                Codec.doubleRange(1.0D, 200.0D).fieldOf("accel_ticks").forGetter(Ground::accelTicks),
                Codec.doubleRange(1.0D, 200.0D).fieldOf("decel_ticks").forGetter(Ground::decelTicks),
                Codec.doubleRange(0.0D, 180.0D).fieldOf("turn_speed").forGetter(Ground::turnSpeed),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("over_cap_drag").forGetter(Ground::overCapDrag),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("analog_run_threshold").forGetter(Ground::analogRunThreshold),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("stick_deadzone").forGetter(Ground::stickDeadzone),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("min_grip").forGetter(Ground::minGrip)
        ).apply(instance, Ground::new));
    }

    /**
     * @param brake speed lost per tick while the stick points against the velocity
     */
    public record Air(double drag, double control, double accelTicks, double turnSpeed, double brake) {
        public static final Codec<Air> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.0D, 1.0D).fieldOf("drag").forGetter(Air::drag),
                Codec.doubleRange(0.0D, 4.0D).fieldOf("control").forGetter(Air::control),
                Codec.doubleRange(1.0D, 200.0D).fieldOf("accel_ticks").forGetter(Air::accelTicks),
                Codec.doubleRange(0.0D, 180.0D).fieldOf("turn_speed").forGetter(Air::turnSpeed),
                Codec.doubleRange(0.0D, 4.0D).fieldOf("brake").forGetter(Air::brake)
        ).apply(instance, Air::new));
    }

    /**
     * @param apexHangMultiplier what is left of gravity just past the apex, while jump is held
     * @param releaseCut what upward speed keeps when jump is released early
     * @param terminalVelocity at the default gravity, which it scales with as vanilla's does
     */
    public record Gravity(double baseGravity, double fallMultiplier, double apexHangMultiplier, double apexHangThreshold,
                          double releaseCut, double terminalVelocity, double jumpHeightMultiplier) {
        public static final Codec<Gravity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.0D, 4.0D).fieldOf("base_gravity").forGetter(Gravity::baseGravity),
                Codec.doubleRange(0.0D, 16.0D).fieldOf("fall_multiplier").forGetter(Gravity::fallMultiplier),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("apex_hang_multiplier").forGetter(Gravity::apexHangMultiplier),
                Codec.doubleRange(0.0D, 4.0D).fieldOf("apex_hang_threshold").forGetter(Gravity::apexHangThreshold),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("release_cut").forGetter(Gravity::releaseCut),
                Codec.doubleRange(0.0D, 16.0D).fieldOf("terminal_velocity").forGetter(Gravity::terminalVelocity),
                Codec.doubleRange(0.0D, 16.0D).fieldOf("jump_height_multiplier").forGetter(Gravity::jumpHeightMultiplier)
        ).apply(instance, Gravity::new));
    }

    /**
     * @param windowTicks how many ticks the slope is measured over
     * @param snapDown the deepest step down the moves that hug the ground stay on
     */
    public record Slope(int windowTicks, double snapDown) {
        public static final Codec<Slope> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 10).fieldOf("window_ticks").forGetter(Slope::windowTicks),
                Codec.doubleRange(0.0D, 1.0D).fieldOf("snap_down").forGetter(Slope::snapDown)
        ).apply(instance, Slope::new));
    }

    /**
     * @param height of a bounce off a fully bouncy block, such as slime; others bounce as much
     *     lower as their restitution says
     */
    public record Bounce(double height, double ticksToApex, double groundPoundHeight, double minFallSpeed) {
        public static final Codec<Bounce> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.0D, 64.0D).fieldOf("height").forGetter(Bounce::height),
                Codec.doubleRange(1.0D, 100.0D).fieldOf("ticks_to_apex").forGetter(Bounce::ticksToApex),
                Codec.doubleRange(0.0D, 64.0D).fieldOf("ground_pound_height").forGetter(Bounce::groundPoundHeight),
                Codec.doubleRange(0.0D, 16.0D).fieldOf("min_fall_speed").forGetter(Bounce::minFallSpeed)
        ).apply(instance, Bounce::new));
    }
}
