package fr.hugman.mubble.platformer.move;

/**
 * One number a move reads from its profile: moves hold no tuning constant of their own. The default
 * stands in for a profile that leaves it out.
 */
public record MoveParam(String name, double defaultValue, double min, double max, String unit) {
    public static MoveParam of(String name, double defaultValue, double min, double max, String unit) {
        return new MoveParam(name, defaultValue, min, max, unit);
    }

    public static MoveParam blocks(String name, double defaultValue) {
        return of(name, defaultValue, 0.0D, 64.0D, "blocks");
    }

    public static MoveParam speed(String name, double defaultValue) {
        return of(name, defaultValue, 0.0D, 16.0D, "blocks/tick");
    }

    public static MoveParam ticks(String name, double defaultValue) {
        return of(name, defaultValue, 0.0D, 1200.0D, "ticks");
    }

    public static MoveParam factor(String name, double defaultValue) {
        return of(name, defaultValue, 0.0D, 16.0D, "factor");
    }

    public static MoveParam degrees(String name, double defaultValue) {
        return of(name, defaultValue, 0.0D, 360.0D, "degrees");
    }

    public boolean accepts(double value) {
        return value >= this.min && value <= this.max && !Double.isNaN(value);
    }
}
