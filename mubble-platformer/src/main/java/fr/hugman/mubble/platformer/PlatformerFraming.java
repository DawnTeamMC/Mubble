package fr.hugman.mubble.platformer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The point the orbit camera looks at. It leaves the player some room: a step aside or a jump
 * leaves it still, moving on catches up, and only the ground moves it up and down.
 */
public final class PlatformerFraming {
    public static final double SIDE_MARGIN = 1.0D;
    /** Past a plain jump. */
    public static final double ABOVE_MARGIN = 2.5D;
    public static final double BELOW_MARGIN = 0.75D;
    /** How far past a margin the player may get, once pushing the focus. */
    public static final double HARD_LIMIT = 1.2D;
    /** Share of the overshoot kept every tick: the focus follows softly rather than locked. */
    public static final double EDGE_KEEP = 0.5D;
    public static final double GROUND_KEEP = 0.75D;
    public static final double CATCH_UP = 1.15D;
    public static final double MOVING_SPEED = 0.05D;
    /** Ticks of moving for the focus to catch up at full speed, and of standing for it to stop. */
    public static final double ENGAGE_TICKS = 20.0D;
    public static final double RELEASE_TICKS = 6.0D;
    /** A step or two is not moving on. */
    public static final double ENGAGE_DELAY = 0.5D;
    public static final double RECENTER_KEEP = 0.6D;
    public static final double RECENTERED = 0.01D;
    /**
     * Degrees of camera turn that bring the player about two thirds of the way back to the middle.
     */
    public static final double TURN_RECENTER_DEGREES = 90.0D;
    /** Farther than this the player was teleported, and the focus snaps to them. */
    public static final double SNAP_DISTANCE = 8.0D;

    @Nullable
    private Vec3 focus;
    @Nullable
    private Vec3 previousTarget;
    private double engagement;
    private boolean recentering;

    @Nullable
    public Vec3 focus() {
        return this.focus;
    }

    public void reset() {
        this.focus = null;
        this.previousTarget = null;
        this.engagement = 0.0D;
        this.recentering = false;
    }

    /** Margins aside, the player ends in the middle of the screen. */
    public void recenter() {
        this.recentering = true;
    }

    public boolean isRecentering() {
        return this.recentering;
    }

    /** As when it would sit behind a block. */
    public void set(Vec3 focus) {
        this.focus = focus;
    }

    /**
     * One tick of the focus after the feet of the player. {@code supported}: on the ground, a
     * ladder, a wall or water. {@code margin} scales every margin, 0 keeping the player in the
     * middle. {@code turned}: how far the camera turned, in degrees.
     */
    public Vec3 tick(Vec3 target, boolean supported, double margin, double turned) {
        var focus = this.focus;
        var previous = this.previousTarget;
        this.previousTarget = target;
        if (focus == null || previous == null || focus.distanceTo(target) > SNAP_DISTANCE || previous.distanceTo(target) > SNAP_DISTANCE) {
            this.engagement = 0.0D;
            this.recentering = false;
            return this.focus = target;
        }
        if (this.recentering) {
            var gap = target.subtract(focus).scale(RECENTER_KEEP);
            if (gap.length() < RECENTERED) {
                this.recentering = false;
                return this.focus = target;
            }
            return this.focus = target.subtract(gap);
        }
        margin = Math.max(0.0D, margin);

        // sideways: catching up while the player keeps moving, pushed along past the margin
        double speed = Math.sqrt(Mth.square(target.x - previous.x) + Mth.square(target.z - previous.z));
        this.engagement = speed > MOVING_SPEED
                ? Math.min(1.0D, this.engagement + 1.0D / ENGAGE_TICKS)
                : Math.max(0.0D, this.engagement - 1.0D / RELEASE_TICKS);
        double gapX = target.x - focus.x;
        double gapZ = target.z - focus.z;
        double gap = Math.sqrt(gapX * gapX + gapZ * gapZ);
        double catchUp = Math.max(0.0D, (this.engagement - ENGAGE_DELAY) / (1.0D - ENGAGE_DELAY)) * CATCH_UP;
        double side = Math.max(0.0D, gap - catchUp * speed);
        side = soften(side, SIDE_MARGIN * margin, (SIDE_MARGIN + HARD_LIMIT) * margin);
        double scale = gap > 1.0E-9D ? side / gap : 0.0D;

        // upwards: the ground sets the height, the air only pushes it past the band
        double height = target.y - focus.y;
        if (supported) {
            height *= GROUND_KEEP;
        }
        if (height >= 0.0D) {
            height = soften(height, ABOVE_MARGIN * margin, (ABOVE_MARGIN + HARD_LIMIT) * margin);
        } else {
            height = -soften(-height, BELOW_MARGIN * margin, (BELOW_MARGIN + HARD_LIMIT) * margin);
        }

        // turning the camera lets go of the offset, as much as it turned: still, it stays
        double keep = Math.exp(-Math.abs(turned) / TURN_RECENTER_DEGREES);
        scale *= keep;
        height *= keep;

        return this.focus = new Vec3(target.x - gapX * scale, target.y - height, target.z - gapZ * scale);
    }

    private static double soften(double distance, double margin, double limit) {
        if (distance <= margin) {
            return distance;
        }
        return Math.min(margin + (distance - margin) * EDGE_KEEP, limit);
    }
}
