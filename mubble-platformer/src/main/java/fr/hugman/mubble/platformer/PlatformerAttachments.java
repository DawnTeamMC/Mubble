package fr.hugman.mubble.platformer;

import fr.hugman.mubble.Mubble;
import com.mojang.serialization.Codec;
import fr.hugman.mubble.platformer.access.PlatformerSources;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public class PlatformerAttachments {
    /** Only their own client hears of them: it predicts their movement. */
    public static final AttachmentType<PlatformerSources> SOURCES = AttachmentRegistry.<PlatformerSources>builder()
            .persistent(PlatformerSources.CODEC)
            .copyOnDeath()
            .syncWith(PlatformerSources.STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
            .buildAndRegister(Mubble.id("platformer_sources"));

    public static final AttachmentType<PlatformerUnlocks> UNLOCKS = AttachmentRegistry.<PlatformerUnlocks>builder()
            .persistent(PlatformerUnlocks.CODEC)
            .copyOnDeath()
            .syncWith(PlatformerUnlocks.STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
            .buildAndRegister(Mubble.id("platformer_unlocks"));

    /** See {@link PlatformerAttributes#resetLegacyBases}. Server only. */
    public static final AttachmentType<Boolean> LEGACY_BASES_RESET = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL)
            .copyOnDeath()
            .buildAndRegister(Mubble.id("platformer_legacy_bases_reset"));
}
