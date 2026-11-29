package fr.hugman.mubble.platformer;

import net.minecraft.util.Mth;

/**
 * How the orbit camera swings round behind the player on its own, so slowly that the player hardly
 * notices. It follows more readily the faster the player goes and the longer they go one way, never
 * when they run towards it, and not for a while after they turned it by hand.
 */
public final class PlatformerCameraFollow {
    public static final double TOUCH_DELAY = 2.5D;
    public static final double RESUME_SECONDS = 1.5D;
    /** Standing still, the camera never moves. */
    public static final double MIN_SPEED = 0.02D;
    /**
     * Shares of the run speed between which speed alone brings following from nothing to its full
     * rate.
     */
    public static final double SPEED_FROM = 0.9D;
    public static final double SPEED_TO = 2.0D;
    /** Blocks in one direction before the distance starts to count, and counts in full. */
    public static final double TRAVEL_FROM = 10.0D;
    public static final double TRAVEL_TO = 32.0D;
    /** At the run speed and below. */
    public static final double TRAVEL_GAIN = 0.3D;
    public static final double HEADING_TOLERANCE = 45.0D;
    /** In degrees per second. */
    public static final double HEADING_FOLLOW = 60.0D;
    /** Seconds for the distance to fade by two thirds while the player stands. */
    public static final double STOP_FADE = 0.75D;
    /** In degrees per second, every second. */
    public static final double ACCELERATION = 60.0D;
    /**
     * Degrees from where the player goes past which they run towards the camera, and it lets go.
     */
    public static final double FACING_FROM = 90.0D;
    public static final double FACING_TO = 135.0D;

    private double travel;
    private float heading;
    private boolean headed;
    private double rate;
    private double sinceTouch = Double.MAX_VALUE;

    /** It stays where the player left it a while, and the distance counts afresh. */
    public void touch() {
        this.sinceTouch = 0.0D;
        this.rate = 0.0D;
        this.travel = 0.0D;
    }

    public void halt() {
        this.rate = 0.0D;
    }

    public void reset() {
        this.travel = 0.0D;
        this.headed = false;
        this.rate = 0.0D;
        this.sinceTouch = Double.MAX_VALUE;
    }

    public double rate() {
        return this.rate;
    }

    public double travel() {
        return this.travel;
    }

    /**
     * One step of following: returns the new camera yaw. Speeds are in blocks per tick, angles in
     * degrees.
     */
    public float step(float cameraYaw, float playerYaw, double speed, double runSpeed, double topRate, double seconds) {
        if (seconds <= 0.0D) {
            return 0.0F;
        }
        this.sinceTouch = Math.min(this.sinceTouch + seconds, Double.MAX_VALUE / 2.0D);
        double share = speed / Math.max(1.0E-3D, runSpeed);
        boolean moving = speed >= MIN_SPEED;

        // how far the player went in one direction: a gentle curve keeps counting, a sharp turn starts afresh
        if (!moving) {
            this.travel *= Math.exp(-seconds / STOP_FADE);
        } else if (!this.headed || Math.abs(Mth.degreesDifference(this.heading, playerYaw)) > HEADING_TOLERANCE) {
            this.heading = playerYaw;
            this.headed = true;
            this.travel = speed * 20.0D * seconds;
        } else {
            this.heading = Mth.approachDegrees(this.heading, playerYaw, (float) (HEADING_FOLLOW * seconds));
            this.travel += speed * 20.0D * seconds;
        }

        // how readily the camera follows: speed, then the way gone, then how long since the hand let go
        double gain = 0.0D;
        if (moving) {
            double fromSpeed = smoothstep((share - SPEED_FROM) / (SPEED_TO - SPEED_FROM));
            double fromTravel = TRAVEL_GAIN * smoothstep((this.travel - TRAVEL_FROM) / (TRAVEL_TO - TRAVEL_FROM)) * Math.min(1.0D, share);
            gain = Math.min(1.0D, fromSpeed + fromTravel);
        }
        gain *= smoothstep((this.sinceTouch - TOUCH_DELAY) / RESUME_SECONDS);

        // the more sideways the player goes, the faster, but never round when they run at the camera
        double gap = Mth.degreesDifference(cameraYaw, playerYaw);
        double off = Math.abs(gap);
        double sideways = Math.sin(off * Mth.DEG_TO_RAD) * (1.0D - smoothstep((off - FACING_FROM) / (FACING_TO - FACING_FROM)));
        double target = Math.signum(gap) * topRate * gain * sideways;

        // the angular speed eases towards what it should be, and the camera never turns past the player
        double change = ACCELERATION * seconds;
        this.rate += Mth.clamp(target - this.rate, -change, change);
        double turn = this.rate * seconds;
        if (turn * gap > 0.0D && Math.abs(turn) > off) {
            turn = gap;
        }
        return (float) turn;
    }

    private static double smoothstep(double t) {
        t = Mth.clamp(t, 0.0D, 1.0D);
        return t * t * (3.0D - 2.0D * t);
    }
}
