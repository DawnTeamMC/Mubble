package fr.hugman.mubble.platformer.access;

import fr.hugman.mubble.platformer.item.PlatformerDataComponents;
import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.PlatformerUnlocks;
import fr.hugman.mubble.platformer.move.PlatformerMove;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

/** Resolves the sources of a player into their {@link ResolvedAccess}. */
public final class PlatformerAccess {
    private PlatformerAccess() {
    }

    public static ResolvedAccess of(Player player) {
        var sources = new ArrayList<>(PlatformerSources.get(player).sources());
        sources.addAll(equipmentSources(player));
        return resolve(sources, PlatformerUnlocks.get(player), player.level().getGameTime());
    }

    public static ResolvedAccess resolve(List<PlatformerSource> sources, PlatformerUnlocks unlocks, long gameTime) {
        var counting = sources.stream().filter(source -> !source.isExpired(gameTime)).toList();
        if (counting.isEmpty()) {
            return new ResolvedAccess(Optional.empty(), Map.of(), unlocks, List.of());
        }

        Optional<ResourceKey<PlatformerProfile>> profile = counting.stream()
                .filter(source -> source.profile().isPresent())
                .max(Comparator.comparingInt(PlatformerSource::priority).thenComparing(source -> source.id().toString()))
                .flatMap(PlatformerSource::profile);

        Map<PlatformerMove, AccessMode> modes = new HashMap<>();
        for (var source : counting) {
            for (var entry : source.moves().entrySet()) {
                var mode = entry.getValue();
                entry.getKey().forEachMove(move -> modes.merge(move.accessRoot(), mode, AccessMode::strongest));
            }
        }
        return new ResolvedAccess(profile, Map.copyOf(modes), unlocks, List.copyOf(counting));
    }

    public static List<PlatformerSource> equipmentSources(Player player) {
        List<PlatformerSource> sources = null;
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            var stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            var component = stack.get(PlatformerDataComponents.PLATFORMER_MOVEMENT);
            if (component == null || !component.slots().test(slot)) {
                continue;
            }
            var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            var id = Identifier.fromNamespaceAndPath(itemId.getNamespace(), "equipment/" + slot.getName() + "/" + itemId.getPath());
            if (sources == null) {
                sources = new ArrayList<>();
            }
            sources.add(new PlatformerSource(id, component.profile(), component.moves(), 0, Optional.empty()));
        }
        return sources == null ? List.of() : sources;
    }
}
