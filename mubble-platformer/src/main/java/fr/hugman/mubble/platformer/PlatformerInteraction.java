package fr.hugman.mubble.platformer;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

/**
 * What the hands may do: nothing during a move with busy hands, and what the
 * {@link InteractionPolicy} of the profile allows otherwise. With the orbit camera, never a block.
 * Checked on both sides, so that a client never swings at what the server refuses.
 */
public final class PlatformerInteraction {
    private PlatformerInteraction() {
    }

    public static void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refused(player, Kind.ATTACK) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register((player, level, hand) -> refused(player, Kind.USE_ITEM) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> refused(player, Kind.BLOCK) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> refused(player, Kind.BLOCK) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refused(player, Kind.ENTITY) ? InteractionResult.FAIL : InteractionResult.PASS);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !refused(player, Kind.BLOCK));
    }

    public static boolean refused(Player player, Kind kind) {
        var controller = PlatformerController.of(player);
        if (!controller.isDriving()) {
            return false;
        }
        if (controller.handsBusy()) {
            return true;
        }
        var policy = controller.interaction();
        return switch (kind) {
            case ATTACK -> !policy.allowsAttackingEntities();
            case USE_ITEM -> !policy.allowsUsingItems();
            case BLOCK -> !policy.allowsWorldInteraction() || controller.orbiting();
            case ENTITY -> !policy.allowsWorldInteraction();
        };
    }

    public enum Kind {
        ATTACK,
        /** On nothing in particular: a bow, food, a shield. */
        USE_ITEM,
        BLOCK,
        ENTITY
    }
}
