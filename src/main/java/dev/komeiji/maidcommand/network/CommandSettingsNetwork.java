package dev.komeiji.maidcommand.network;

import dev.komeiji.maidcommand.CommandConfig;
import dev.komeiji.maidcommand.MaidCommand;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public final class CommandSettingsNetwork {
    private static Consumer<Reply> clientReceiver;

    private CommandSettingsNetwork() {}

    public static void bindClientReceiver(Consumer<Reply> receiver) {
        clientReceiver = receiver;
    }

    public static boolean canRequest(Connection connection) {
        return connection != null && connection.isConnected()
                && NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, Request.TYPE.id())
                && NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, Save.TYPE.id())
                && NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, Reply.TYPE.id());
    }

    public static void request(int requestId) {
        PacketDistributor.sendToServer(new Request(requestId));
    }

    public static void save(int requestId, boolean allowPlayerTargets, double selectionRange) {
        PacketDistributor.sendToServer(new Save(requestId, allowPlayerTargets, selectionRange));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> handle(request.requestId(), null, context));
        registrar.playToServer(Save.TYPE, Save.CODEC, (save, context) -> handle(save.requestId(), save, context));
        registrar.playToClient(Reply.TYPE, Reply.CODEC, (reply, context) -> {
            if (clientReceiver != null) {
                clientReceiver.accept(reply);
            }
        });
    }

    private static void handle(int requestId, @Nullable Save save, IPayloadContext context) {
        if (!NetworkRegistry.hasChannel(context.connection(), ConnectionProtocol.PLAY, Reply.TYPE.id())
                || !(context.player() instanceof ServerPlayer player)) {
            return;
        }

        boolean authorized = player.server.isDedicatedServer()
                ? player.hasPermissions(4)
                : player.server.isSingleplayerOwner(player.getGameProfile());
        Result result;
        if (!authorized) {
            result = Result.DENIED;
        } else if (!CommandConfig.isLoaded()) {
            result = Result.UNAVAILABLE;
        } else if (save == null) {
            result = Result.READY;
        } else if (!Double.isFinite(save.selectionRange()) || save.selectionRange() < CommandConfig.MIN_SELECTION_RANGE
                || save.selectionRange() > CommandConfig.MAX_SELECTION_RANGE) {
            result = Result.INVALID;
        } else {
            result = CommandConfig.saveSettings(save.allowPlayerTargets(), save.selectionRange())
                    ? Result.SAVED : Result.SAVE_FAILED;
        }

        context.reply(result == Result.READY || result == Result.SAVED
                ? new Reply(requestId, result, CommandConfig.allowPlayerTargets(), CommandConfig.selectionRange())
                : new Reply(requestId, result, false, 0.0));
    }

    public enum Result { READY, SAVED, DENIED, INVALID, UNAVAILABLE, SAVE_FAILED }

    public record Reply(int requestId, Result result, boolean allowPlayerTargets, double selectionRange)
            implements CustomPacketPayload {
        private static final Type<Reply> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MaidCommand.ID, "settings_reply"));
        private static final StreamCodec<FriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (buffer, reply) -> buffer.writeVarInt(reply.requestId).writeEnum(reply.result)
                        .writeBoolean(reply.allowPlayerTargets).writeDouble(reply.selectionRange),
                buffer -> new Reply(buffer.readVarInt(), buffer.readEnum(Result.class), buffer.readBoolean(), buffer.readDouble()));

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }

    private record Request(int requestId) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MaidCommand.ID, "settings_request"));
        private static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buffer, request) -> buffer.writeVarInt(request.requestId),
                buffer -> new Request(buffer.readVarInt()));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    private record Save(int requestId, boolean allowPlayerTargets, double selectionRange) implements CustomPacketPayload {
        private static final Type<Save> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MaidCommand.ID, "settings_save"));
        private static final StreamCodec<FriendlyByteBuf, Save> CODEC = StreamCodec.of(
                (buffer, save) -> buffer.writeVarInt(save.requestId).writeBoolean(save.allowPlayerTargets).writeDouble(save.selectionRange),
                buffer -> new Save(buffer.readVarInt(), buffer.readBoolean(), buffer.readDouble()));

        @Override
        public Type<Save> type() {
            return TYPE;
        }
    }
}
