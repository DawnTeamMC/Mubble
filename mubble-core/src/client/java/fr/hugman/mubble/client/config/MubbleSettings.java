package fr.hugman.mubble.client.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;

/** The settings of Mubble and of its modules, one section each on {@link MubbleSettingsScreen}. */
@Environment(EnvType.CLIENT)
public final class MubbleSettings {
    private static final List<Section> SECTIONS = new ArrayList<>();

    private MubbleSettings() {
    }

    public static void register(Section section) {
        SECTIONS.add(section);
    }

    public static List<Section> sections() {
        return Collections.unmodifiableList(SECTIONS);
    }

    public interface Section {
        String modId();

        Component title();

        /** Made anew every time the screen opens; {@link #save} writes their values down. */
        List<OptionInstance<?>> options();

        void save();
    }
}
