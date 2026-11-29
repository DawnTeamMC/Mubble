package fr.hugman.mubble.platformer.data;

import fr.hugman.mubble.platformer.sounds.PlatformerSounds;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.datagen.v1.builder.SoundTypeBuilder;
import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricSoundsProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.sounds.SoundEvents;

public class PlatformerSoundsProvider extends FabricSoundsProvider {
    public PlatformerSoundsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registriesFuture) {
        super(output, registriesFuture);
    }

    @Override
    public String getName() {
        return "Sounds";
    }

    @Override
    protected void configure(HolderLookup.Provider registries, SoundExporter exporter) {
        // TODO: point each sound at its own .ogg files, with a subtitle, once they exist. Until then they
        //  stand for vanilla's intentionally empty event, so the cues play nothing, without a warning.
        for (var sound : PlatformerSounds.all()) {
            exporter.add(sound, SoundTypeBuilder.of().sound(SoundTypeBuilder.RegistrationBuilder.ofEvent(SoundEvents.EMPTY)));
        }
    }
}
