package fr.hugman.mubble.platformer.access;

import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.PlatformerUnlocks;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

/** The active profile and what each move resolves to, for one player. */
public record ResolvedAccess(
        Optional<ResourceKey<PlatformerProfile>> profile,
        Map<PlatformerMove, AccessMode> modes,
        PlatformerUnlocks unlocks,
        List<PlatformerSource> sources
) {
    public static final ResolvedAccess NONE = new ResolvedAccess(Optional.empty(), Map.of(), PlatformerUnlocks.NONE, List.of());

    /**
     * A profile is chosen and at least one move is available: an item that only enables moves does
     * nothing for a player who owns none.
     */
    public boolean isActive() {
        return this.profile.isPresent() && this.modes.keySet().stream().anyMatch(this::allows);
    }

    @Nullable
    public AccessMode mode(PlatformerMove move) {
        return this.modes.get(move.accessRoot());
    }

    /**
     * {@code deny} beats {@code force}, which beats {@code enable}, which only counts for an owned
     * move.
     */
    public boolean allows(PlatformerMove move) {
        if (move.isBase()) {
            return true;
        }
        var mode = this.mode(move);
        if (mode == null) {
            return false;
        }
        return switch (mode) {
            case DENY -> false;
            case FORCE -> true;
            case ENABLE -> this.unlocks.owns(move);
        };
    }
}
