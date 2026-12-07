package dev.komeiji.maidcommand;

import dev.komeiji.maidcommand.combat.CombatSupport;
import dev.komeiji.maidcommand.network.CommandNetwork;
import dev.komeiji.maidcommand.network.CommandSettingsNetwork;
import dev.komeiji.maidcommand.server.CommandService;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(MaidCommand.ID)
public final class MaidCommand {
    public static final String ID = "maid_command";

    public MaidCommand(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, CommandConfig.SPEC);
        modBus.addListener(CommandNetwork::register);
        modBus.addListener(CommandSettingsNetwork::register);
        CommandService.register(NeoForge.EVENT_BUS);
        CombatSupport.register(NeoForge.EVENT_BUS);
    }
}
