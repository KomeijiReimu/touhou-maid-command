package dev.komeiji.maidcommand.network;

import java.util.UUID;

import dev.komeiji.maidcommand.MaidCommand;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public record CommandStatus(Phase phase, Notice notice, int ticket, int targetId, UUID targetUuid,
                            Component targetName, int count, int skipped, @Nullable Previous previous) implements CustomPacketPayload {
    public record Previous(int targetId, UUID targetUuid, Component targetName, int count) {}

    public CommandStatus(Phase phase, Notice notice, int ticket, int targetId, UUID targetUuid,
                         Component targetName, int count, int skipped) {
        this(phase, notice, ticket, targetId, targetUuid, targetName, count, skipped, null);
    }

    public static final UUID NO_TARGET_UUID = new UUID(0, 0);
    public static final Type<CommandStatus> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MaidCommand.ID, "status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CommandStatus> CODEC = StreamCodec.of(
            (buffer, status) -> {
                buffer.writeEnum(status.phase).writeEnum(status.notice).writeVarInt(status.ticket)
                        .writeVarInt(status.targetId).writeUUID(status.targetUuid);
                ComponentSerialization.STREAM_CODEC.encode(buffer, status.targetName);
                buffer.writeVarInt(status.count).writeVarInt(status.skipped);
                buffer.writeBoolean(status.previous != null);
                if (status.previous != null) {
                    buffer.writeVarInt(status.previous.targetId).writeUUID(status.previous.targetUuid);
                    ComponentSerialization.STREAM_CODEC.encode(buffer, status.previous.targetName);
                    buffer.writeVarInt(status.previous.count);
                }
            },
            buffer -> new CommandStatus(buffer.readEnum(Phase.class), buffer.readEnum(Notice.class),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readUUID(),
                    ComponentSerialization.STREAM_CODEC.decode(buffer), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readBoolean() ? new Previous(buffer.readVarInt(), buffer.readUUID(),
                            ComponentSerialization.STREAM_CODEC.decode(buffer), buffer.readVarInt()) : null));

    @Override
    public Type<CommandStatus> type() {
        return TYPE;
    }

    public enum Phase { IDLE, PENDING, ACTIVE }

    public enum Notice {
        NONE, SELECTED, ORDERED, CANCELED, NO_TARGET, TARGET_DENIED, TARGET_LOST,
        EXPIRED, NO_MAIDS, MAIDS_LOST, COMPLETE, ALREADY_ACTIVE,
        MAID_DENIED, SWITCH_FAILED, SWITCH_ABORTED, LOCK_TOO_FAR
    }
}
