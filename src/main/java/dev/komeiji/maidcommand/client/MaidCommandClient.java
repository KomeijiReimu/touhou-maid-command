package dev.komeiji.maidcommand.client;

import dev.komeiji.maidcommand.network.CommandNetwork;
import dev.komeiji.maidcommand.network.CommandSettingsNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "maid_command", dist = Dist.CLIENT)
public final class MaidCommandClient {
    private ClientPacketListener queuedSettings;

    public MaidCommandClient(ModContainer container) {
        CommandNetwork.bindClientReceiver(CommandClient::handle);
        CommandSettingsNetwork.bindClientReceiver(reply -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> {
                if (minecraft.screen instanceof CommandSettingsScreen settings) {
                    settings.acceptReply(reply);
                }
            });
        });
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) ->
                new CommandSettingsScreen(parent, currentPlayListener(Minecraft.getInstance())));
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        NeoForge.EVENT_BUS.addListener(this::openQueuedSettings);
    }

    private void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("maidcommand")
                .then(Commands.literal("settings").executes(context -> {
                    queuedSettings = currentPlayListener(Minecraft.getInstance());
                    return queuedSettings == null ? 0 : 1;
                })));
    }

    private void openQueuedSettings(ClientTickEvent.Post event) {
        if (queuedSettings == null) {
            return;
        }
        // Let the chat screen close before replacing it, and never carry the command across servers.
        ClientPacketListener session = queuedSettings;
        queuedSettings = null;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && session == currentPlayListener(minecraft)) {
            minecraft.setScreen(new CommandSettingsScreen(null, session));
        }
    }

    static ClientPacketListener currentPlayListener(Minecraft minecraft) {
        ClientPacketListener listener = minecraft.getConnection();
        return minecraft.level != null && listener != null && listener.isAcceptingMessages() ? listener : null;
    }
}
