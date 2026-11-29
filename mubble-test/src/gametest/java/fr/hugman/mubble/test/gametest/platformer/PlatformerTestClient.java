package fr.hugman.mubble.test.gametest.platformer;

import com.mojang.authlib.GameProfile;
import fr.hugman.mubble.platformer.network.PlatformerCorrectionPayload;
import fr.hugman.mubble.platformer.network.PlatformerInputPayload;
import fr.hugman.mubble.test.gametest.support.TestFlight;
import fr.hugman.mubble.platformer.PlatformerAttachments;
import fr.hugman.mubble.platformer.PlatformerController;
import fr.hugman.mubble.platformer.PlatformerPrediction;
import fr.hugman.mubble.platformer.PlatformerProfile;
import fr.hugman.mubble.platformer.sim.PlatformerInputFrame;
import fr.hugman.mubble.platformer.sim.MoveResult;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A client of the platformer layer, connected through a real {@link Connection} to an actual
 * survival {@link ServerPlayer}, so that every packet goes through the vanilla handlers and checks.
 * The client side steps through {@link PlatformerPrediction}, the code the game client runs.
 */
public final class PlatformerTestClient {
    private final GameTestHelper helper;
    private final ServerPlayer server;
    private Player self;
    private final Connection connection;
    private final EmbeddedChannel channel;
    private final List<String> events = new ArrayList<>();

    private Vec3 lastSent;
    private boolean lastOnGround;
    private boolean lastHorizontalCollision;
    private int positionReminder;

    private int teleports;
    private int corrections;
    private int rejections;
    private int motions;
    private boolean kicked;

    private PlatformerTestClient(GameTestHelper helper, ServerPlayer server, Player self, Connection connection, EmbeddedChannel channel) {
        this.helper = helper;
        this.server = server;
        this.self = self;
        this.connection = connection;
        this.channel = channel;
    }

    /**
     * Joins as a survival player standing at the center of {@code pos}, in structure coordinates,
     * with every move of {@code profile} forced on.
     */
    public static PlatformerTestClient join(GameTestHelper helper, BlockPos pos, @Nullable ResourceKey<PlatformerProfile> profile) {
        return join(helper, Vec3.atBottomCenterOf(pos), profile);
    }

    public static PlatformerTestClient join(GameTestHelper helper, Vec3 position, @Nullable ResourceKey<PlatformerProfile> profile) {
        var level = helper.getLevel();
        var minecraftServer = level.getServer();
        var uuid = UUID.randomUUID();
        // at most 16 characters: the tests resolve the player by name
        var cookie = CommonListenerCookie.createInitial(new GameProfile(uuid, "plat-" + uuid.toString().substring(0, 8)), false);
        var player = new ServerPlayer(minecraftServer, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        minecraftServer.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        new ServerboundPlayerLoadedPacket().handle(player.connection);

        var self = helper.makeMockPlayer(GameType.SURVIVAL);
        var client = new PlatformerTestClient(helper, player, self, connection, channel);
        var at = helper.absoluteVec(position);
        player.connection.teleport(at.x, at.y, at.z, 0.0F, 0.0F);
        client.receive();
        client.teleports = 0;
        client.events.clear();

        if (profile != null) {
            PlatformerTestKit.force(player, profile);
            PlatformerTestKit.force(self, profile);
        }
        return client;
    }

    /** As {@link GameTestHelper#makeMockPlayer} makes them. */
    private static Player mockPlayer(net.minecraft.world.level.Level level) {
        return new Player(level, new GameProfile(UUID.randomUUID(), "plat-client-self")) {
            @Override
            public GameType gameMode() {
                return GameType.SURVIVAL;
            }

            @Override
            public boolean isClientAuthoritative() {
                return false;
            }
        };
    }

    public ServerPlayer server() {
        return this.server;
    }

    public Player self() {
        return this.self;
    }

    public PlatformerController controller() {
        return PlatformerController.of(this.self);
    }

    public PlatformerController serverController() {
        return PlatformerController.of(this.server);
    }

    /** One tick of the client, then of the connection on the server. */
    public void tick(PlatformerInputFrame frame) {
        this.receive();
        if (this.kicked) {
            return;
        }
        var controller = this.controller();
        controller.tick();
        this.self.setOldPosAndRot();
        var step = PlatformerPrediction.step(this.self, controller, frame);
        this.applyEffectsFromBlocks(step.payload());
        new ServerboundCustomPayloadPacket(step.payload()).handle(this.server.connection);
        this.sendPosition();
        this.server.connection.tick();
    }

    /**
     * A client lying about its step: it reports, and moves, {@code extraX} blocks further along x
     * than the simulation took it.
     */
    public void tickTampered(PlatformerInputFrame frame, double extraX) {
        this.tickTampered(frame, new Vec3(extraX, 0.0D, 0.0D));
    }

    public void tickTampered(PlatformerInputFrame frame, Vec3 extra) {
        this.receive();
        if (this.kicked) {
            return;
        }
        var controller = this.controller();
        controller.tick();
        this.self.setOldPosAndRot();
        var payload = PlatformerPrediction.step(this.self, controller, frame).payload();
        var result = payload.result();
        var forged = new MoveResult(result.dx() + extra.x, result.dy() + extra.y, result.dz() + extra.z, result.onGround(), result.horizontalCollision(), result.verticalCollision());
        this.self.setPos(this.self.position().add(extra));
        new ServerboundCustomPayloadPacket(new PlatformerInputPayload(payload.frame(), payload.from(), forged, payload.fingerprint(), payload.impulse())).handle(this.server.connection);
        this.sendPosition();
        this.server.connection.tick();
    }

    /**
     * What vanilla does right after the player travelled, as the game client does in
     * {@code aiStep}.
     */
    private void applyEffectsFromBlocks(PlatformerInputPayload step) {
        this.self.applyEffectsFromBlocks(step.from(), this.self.position());
    }

    public void tickServer() {
        this.server.connection.tick();
    }

    /** A client that does not run the platformer layer: it only reports {@code position}. */
    public void tickVanilla(Vec3 position, boolean onGround) {
        this.receive();
        if (this.kicked) {
            return;
        }
        this.self.setPos(position);
        this.self.setOnGround(onGround);
        this.sendPosition();
        this.server.connection.tick();
    }

    /** When it moved, and at least once a second, as the game client does. */
    private void sendPosition() {
        var position = this.self.position();
        this.positionReminder++;
        boolean move = this.lastSent == null || position.distanceToSqr(this.lastSent) > Mth.square(2.0E-4D) || this.positionReminder >= 20;
        boolean onGround = this.self.onGround();
        boolean horizontalCollision = this.self.horizontalCollision;
        if (move) {
            new ServerboundMovePlayerPacket.PosRot(position, this.self.getYRot(), this.self.getXRot(), onGround, horizontalCollision).handle(this.server.connection);
            this.lastSent = position;
            this.positionReminder = 0;
        } else if (onGround != this.lastOnGround || horizontalCollision != this.lastHorizontalCollision) {
            new ServerboundMovePlayerPacket.StatusOnly(onGround, horizontalCollision).handle(this.server.connection);
        }
        this.lastOnGround = onGround;
        this.lastHorizontalCollision = horizontalCollision;
    }

    public void receive() {
        Object message;
        while ((message = this.channel.readOutbound()) != null) {
            if (message instanceof Packet<?> packet) {
                this.handle(packet);
            }
        }
        if (!this.kicked && !this.connection.isConnected()) {
            this.kicked = true;
            this.events.add("disconnected");
        }
    }

    private void handle(Packet<?> packet) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            bundle.subPackets().forEach(this::handle);
        } else if (packet instanceof ClientboundPlayerPositionPacket position) {
            // what the vanilla client does: take the position, accept the teleport, report back
            this.teleports++;
            this.events.add("teleported to " + position.change().position());
            var current = new PositionMoveRotation(this.self.position(), this.self.getDeltaMovement(), this.self.getYRot(), this.self.getXRot());
            var target = PositionMoveRotation.calculateAbsolute(current, position.change(), position.relatives());
            this.self.setPos(target.position());
            this.self.setDeltaMovement(target.deltaMovement());
            this.self.setYRot(target.yRot());
            this.self.setXRot(target.xRot());
            this.self.setOldPosAndRot();
            this.controller().markReset();
            new ServerboundAcceptTeleportationPacket(position.id()).handle(this.server.connection);
            new ServerboundMovePlayerPacket.PosRot(target.position(), target.yRot(), target.xRot(), false, false).handle(this.server.connection);
            this.lastSent = target.position();
        } else if (packet instanceof ClientboundRespawnPacket) {
            // the game client makes a new player for the new dimension, and carries the attachments over
            var level = this.server.level();
            var fresh = mockPlayer(level);
            fresh.setAttached(PlatformerAttachments.SOURCES, this.self.getAttached(PlatformerAttachments.SOURCES));
            fresh.setAttached(PlatformerAttachments.UNLOCKS, this.self.getAttached(PlatformerAttachments.UNLOCKS));
            fresh.setPos(this.self.position());
            this.self = fresh;
            this.lastSent = null;
            this.events.add("respawned in " + level.dimension().identifier());
        } else if (packet instanceof ClientboundSetEntityMotionPacket motion) {
            if (motion.id() == this.server.getId()) {
                this.motions++;
                this.self.setDeltaMovement(motion.movement());
            }
        } else if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof PlatformerCorrectionPayload correction) {
            if (correction.rejected()) {
                this.rejections++;
                this.events.add("rejected (" + this.serverController().validation().lastRejection + ")");
            } else {
                this.corrections++;
                this.events.add("corrected at step " + correction.tick());
            }
            PlatformerPrediction.correct(this.self, this.controller(), correction);
        } else if (packet instanceof ClientboundDisconnectPacket disconnect) {
            this.kicked = true;
            this.events.add("kicked: " + disconnect.reason().getString());
        }
    }

    /**
     * Plays {@code ticks} ticks, one per game tick so that the server runs its own schedule in
     * between.
     */
    public void play(int ticks, IntConsumer step, Runnable end) {
        long start = this.helper.getTick();
        for (int i = 0; i < ticks; i++) {
            int t = i;
            this.helper.runAtTickTime(start + 1 + t, () -> this.guarded(() -> step.accept(t)));
        }
        this.helper.runAtTickTime(start + 1 + ticks, () -> this.guarded(() -> {
            end.run();
            this.leave();
            this.helper.succeed();
        }));
    }

    private void guarded(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            this.leave();
            throw e;
        }
    }

    /** So that the player does not linger in the level after the test. */
    public void leave() {
        TestFlight.reset(this.server);
        var players = this.helper.getLevel().getServer().getPlayerList();
        if (players.getPlayer(this.server.getUUID()) == this.server) {
            players.remove(this.server);
        }
    }

    /** With {@code @self} standing for this player. */
    public void serverCommand(String command) {
        var server = this.helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command.replace("@self", this.server.getScoreboardName()));
    }

    public int teleports() {
        return this.teleports;
    }

    public int corrections() {
        return this.corrections;
    }

    public int rejections() {
        return this.rejections;
    }

    public int motions() {
        return this.motions;
    }

    public boolean kicked() {
        return this.kicked;
    }

    public String events() {
        return this.events.isEmpty() ? "nothing" : String.join(", ", this.events);
    }

    public void assertUndisturbed(String what) {
        this.receive();
        this.helper.assertFalse(this.kicked, what + ": the player was kicked (" + this.events() + ")");
        this.helper.assertValueEqual(this.teleports, 0, what + ": teleports by the server (" + this.events() + ")");
        this.helper.assertValueEqual(this.rejections, 0, what + ": rejected steps (" + this.events() + ")");
        this.helper.assertTrue(this.server.position().distanceTo(this.self.position()) < 1.0E-6D,
                what + ": the server has the player at " + this.server.position() + ", the client at " + this.self.position());
    }
}
