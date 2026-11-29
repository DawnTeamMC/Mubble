package fr.hugman.mubble.platformer.sounds;

import fr.hugman.mubble.Mubble;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * The sounds of the platformer moves, one per cue of the shipped profiles.
 * <p>
 * TODO: give these sounds their files. They are defined, and the cues play them, but no {@code .ogg}
 *  ships yet: until then they play nothing, see the sounds provider of the datagen.
 */
public final class PlatformerSounds {
    private static final List<Holder.Reference<SoundEvent>> ALL = new ArrayList<>();

    public static final Holder.Reference<SoundEvent> JUMP = register("platformer.jump");
    public static final Holder.Reference<SoundEvent> DOUBLE_JUMP = register("platformer.double_jump");
    public static final Holder.Reference<SoundEvent> TRIPLE_JUMP = register("platformer.triple_jump");
    public static final Holder.Reference<SoundEvent> LONG_JUMP = register("platformer.long_jump");
    public static final Holder.Reference<SoundEvent> BACKFLIP = register("platformer.backflip");
    public static final Holder.Reference<SoundEvent> SIDE_SOMERSAULT = register("platformer.side_somersault");
    public static final Holder.Reference<SoundEvent> WALL_JUMP = register("platformer.wall_jump");
    public static final Holder.Reference<SoundEvent> SKID = register("platformer.skid");
    public static final Holder.Reference<SoundEvent> BOUNCE = register("platformer.bounce");
    public static final Holder.Reference<SoundEvent> GROUND_POUND = register("platformer.ground_pound");
    public static final Holder.Reference<SoundEvent> GROUND_POUND_LAND = register("platformer.ground_pound_land");
    public static final Holder.Reference<SoundEvent> GROUND_POUND_JUMP = register("platformer.ground_pound_jump");
    public static final Holder.Reference<SoundEvent> LEDGE_GRAB = register("platformer.ledge_grab");
    public static final Holder.Reference<SoundEvent> ROLL = register("platformer.roll");
    public static final Holder.Reference<SoundEvent> ROLL_BOOST = register("platformer.roll_boost");
    public static final Holder.Reference<SoundEvent> ROLL_JUMP = register("platformer.roll_jump");
    public static final Holder.Reference<SoundEvent> DIVE = register("platformer.dive");
    public static final Holder.Reference<SoundEvent> ROLLOUT = register("platformer.rollout");
    public static final Holder.Reference<SoundEvent> SPIN = register("platformer.spin");
    public static final Holder.Reference<SoundEvent> VAULT = register("platformer.vault");
    public static final Holder.Reference<SoundEvent> SWIM_STROKE = register("platformer.swim_stroke");
    public static final Holder.Reference<SoundEvent> SWIM_DASH = register("platformer.swim_dash");

    private PlatformerSounds() {
    }

    /** Every platformer sound, in the order they are declared. */
    public static List<Holder.Reference<SoundEvent>> all() {
        return Collections.unmodifiableList(ALL);
    }

    private static Holder.Reference<SoundEvent> register(String path) {
        Identifier id = Mubble.id(path);
        var sound = Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
        ALL.add(sound);
        return sound;
    }
}
