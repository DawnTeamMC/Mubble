package fr.hugman.mubble.platformer.sim;

import net.minecraft.util.Mth;

/**
 * Folds the inputs sampled every frame into one {@link PlatformerInputFrame} per tick, so that a
 * press shorter than a tick is caught, and the jump buffer counts from the press itself.
 */
public final class PlatformerInputCollector {
    private static final int[] ACTIONS = {PlatformerInputFrame.JUMP, PlatformerInputFrame.CROUCH, PlatformerInputFrame.ACTION, PlatformerInputFrame.SPRINT, PlatformerInputFrame.SPIN};
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private int held;
    private int pressedSinceTick;
    private final long[] lastPress = new long[ACTIONS.length];

    /**
     * @param clicks the actions pressed since the previous frame, even if already released
     */
    public void sampleFrame(long nanos, int down, int clicks) {
        int presses = (down & ~this.held) | clicks;
        for (int i = 0; i < ACTIONS.length; i++) {
            if ((presses & ACTIONS[i]) != 0) {
                this.lastPress[i] = nanos;
            }
        }
        this.pressedSinceTick |= presses;
        this.held = down;
    }

    public PlatformerInputFrame tick(int tick, long nanos, float stickX, float stickZ, float viewYaw, boolean coupled) {
        var frame = new PlatformerInputFrame(
                tick, stickX, stickZ, viewYaw, coupled,
                (byte) this.held,
                (byte) this.pressedSinceTick,
                this.ageMs(0, PlatformerInputFrame.JUMP, nanos),
                this.ageMs(2, PlatformerInputFrame.ACTION, nanos)
        );
        this.pressedSinceTick = 0;
        return frame;
    }

    private short ageMs(int index, int action, long nanos) {
        if ((this.pressedSinceTick & action) == 0) {
            return 0;
        }
        return (short) Mth.clamp((nanos - this.lastPress[index]) / NANOS_PER_MILLI, 0L, 1000L);
    }

    public void reset() {
        this.held = 0;
        this.pressedSinceTick = 0;
    }
}
