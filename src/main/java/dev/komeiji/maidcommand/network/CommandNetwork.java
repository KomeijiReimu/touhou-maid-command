package dev.komeiji.maidcommand.network;

import dev.komeiji.maidcommand.MaidCommand;
import dev.komeiji.maidcommand.server.CommandService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.function.Consumer;

public final class CommandNetwork {
    private static Consumer<CommandStatus> clientReceiver;

    private CommandNetwork() {}

    public static void bindClientReceiver(Consumer<CommandStatus> receiver) {
        clientReceiver = receiver;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                switch (request.action()) {
                    case SELECT -> CommandService.select(player);
                    case CONFIRM -> CommandService.confirm(player, request.ticket());
                    case CANCEL -> CommandService.cancel(player, request.ticket());
                }
            }
        });
        registrar.playToClient(CommandStatus.TYPE, CommandStatus.CODEC, (status, context) -> {
            if (clientReceiver != null) {
                clientReceiver.accept(status);
            }
        });
    }

    public static void select() {
        PacketDistributor.sendToServer(new Request(Action.SELECT, 0));
    }

    public static void confirm(int ticket) {
        PacketDistributor.sendToServer(new Request(Action.CONFIRM, ticket));
    }

    public static void cancel(int ticket) {
        PacketDistributor.sendToServer(new Request(Action.CANCEL, ticket));
    }

    public static void send(ServerPlayer player, CommandStatus status) {
        PacketDistributor.sendToPlayer(player, status);
    }

    private enum Action { SELECT, CONFIRM, CANCEL }

    private record Request(Action action, int ticket) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MaidCommand.ID, "request"));
        private static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buffer, request) -> buffer.writeEnum(request.action).writeVarInt(request.ticket),
                buffer -> new Request(buffer.readEnum(Action.class), buffer.readVarInt()));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }
}
