package dev.komeiji.maidcommand.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.komeiji.maidcommand.network.CommandNetwork;
import dev.komeiji.maidcommand.network.CommandStatus;
import dev.komeiji.maidcommand.network.CommandStatus.Phase;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@EventBusSubscriber(modid = "maid_command", value = Dist.CLIENT)
public final class CommandClient {
    private static final String CATEGORY = "key.categories.maid_command";
    private static final KeyMapping COMMAND_KEY = new KeyMapping("key.maid_command.command",
            KeyConflictContext.IN_GAME, KeyModifier.NONE, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    private static final KeyMapping CANCEL_KEY = new KeyMapping("key.maid_command.cancel",
            KeyConflictContext.IN_GAME, KeyModifier.NONE, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);
    private static final int AMBER = 0xFFF4CB82;
    private static final int CORAL = 0xFFFFA18C;
    private static final int PULSE_MILLIS = 240;

    private static CommandStatus status;
    private static TargetMarker activeMarker;
    private static TargetMarker pendingMarker;
    private static long activatedAt;

    private CommandClient() {
    }

    @EventBusSubscriber(modid = "maid_command", value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(COMMAND_KEY);
            event.register(CANCEL_KEY);
        }

        @SubscribeEvent
        public static void registerHud(RegisterGuiLayersEvent event) {
            event.registerBelow(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath("maid_command", "target_command"), CommandClient::renderHud);
        }
    }

    public static void handle(CommandStatus update) {
        if (update.notice() == CommandStatus.Notice.ORDERED) {
            activatedAt = System.nanoTime();
        }
        status = update.phase() == Phase.IDLE ? null : update;
        activeMarker = null;
        pendingMarker = null;

        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        Component message = switch (update.notice()) {
            case NONE, SELECTED -> null;
            case ORDERED -> update.skipped() > 0
                    ? Component.translatable("notice.maid_command.ordered", update.targetName(), update.count(), update.skipped())
                    : Component.translatable("notice.maid_command.ordered_all", update.targetName(), update.count());
            default -> Component.translatable("notice.maid_command." + update.notice().name().toLowerCase(Locale.ROOT),
                    update.targetName());
        };
        if (message != null) {
            player.displayClientMessage(message, true);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        status = null;
        activeMarker = null;
        pendingMarker = null;
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            onPress(InputConstants.getKey(event.getKey(), event.getScanCode()));
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && onPress(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            event.setCanceled(true);
        }
    }

    private static boolean onPress(InputConstants.Key input) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.isSpectator() || client.screen != null || client.getOverlay() != null
                || !client.mouseHandler.isMouseGrabbed() || !client.isWindowActive()) {
            return false;
        }
        if (status != null && CANCEL_KEY.isActiveAndMatches(input)) {
            CommandNetwork.cancel(status.ticket());
            return true;
        }
        if (!COMMAND_KEY.isActiveAndMatches(input)) {
            return false;
        }
        if (status != null && status.phase() == Phase.PENDING) {
            CommandNetwork.confirm(status.ticket());
        } else {
            CommandNetwork.select();
        }
        return true;
    }

    @SubscribeEvent
    public static void captureMarker(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        activeMarker = null;
        pendingMarker = null;
        Minecraft client = Minecraft.getInstance();
        if (status == null || !showHud(client)) {
            return;
        }
        TargetMarker primary = projectTracked(client, event, status.targetId(), status.targetUuid());
        if (status.phase() == Phase.PENDING) {
            pendingMarker = primary;
            var previous = status.previous();
            if (previous != null) {
                activeMarker = projectTracked(client, event, previous.targetId(), previous.targetUuid());
            }
        } else {
            activeMarker = primary;
        }
    }

    private static TargetMarker projectTracked(Minecraft client, RenderLevelStageEvent event, int id, UUID uuid) {
        Entity target = client.level.getEntity(id);
        return target != null && target.getUUID().equals(uuid) && target.isAlive() && !target.isInvisibleTo(client.player)
                ? TargetMarker.project(event, target) : null;
    }

    private static boolean showHud(Minecraft client) {
        return client.level != null && client.player != null && !client.player.isSpectator()
                && client.screen == null && client.getOverlay() == null && !client.options.hideGui;
    }

    private static void renderHud(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (status == null || !showHud(client)) {
            return;
        }
        boolean pending = status.phase() == Phase.PENDING;
        int color = pending ? AMBER : CORAL;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        TargetMarker.ScreenBounds active = null;
        if (activeMarker != null) {
            double progress = pending ? 1 : (System.nanoTime() - activatedAt) / (PULSE_MILLIS * 1_000_000.0);
            int spread = progress >= 1 ? 0 : (int) Math.round(4 * (1 - progress) * (1 - progress));
            active = activeMarker.toScreen(width, height, spread);
            if (active != null) {
                active.draw(graphics, false, CORAL);
            }
        }
        TargetMarker.ScreenBounds candidate = null;
        if (pendingMarker != null) {
            candidate = pendingMarker.toScreen(width, height, 0);
            if (candidate != null) {
                if (active != null && candidate.coincidesWith(active)) {
                    // Two entities can line up exactly. Keep both strokes visible around the same center.
                    var outer = pendingMarker.toScreen(width, height, 4);
                    candidate = outer != null ? outer : pendingMarker.toScreen(width, height, -3);
                }
                candidate.draw(graphics, true, AMBER);
            }
        }

        int textLimit = Math.min(240, width - 28);
        if (textLimit < 36) {
            return;
        }
        var font = client.font;
        int nameLimit = Math.min(104, textLimit / 2);
        Component name = markerName(font, status.targetName(), nameLimit, color);
        var cancelKey = CANCEL_KEY.getTranslatedKeyMessage();
        Component label;
        if (pending) {
            var confirmKey = COMMAND_KEY.getTranslatedKeyMessage();
            var previous = status.previous();
            label = previous == null ? Component.translatable("hud.maid_command.pending", name, confirmKey)
                    : Component.translatable("hud.maid_command.switch_pending", name, confirmKey,
                            markerName(font, previous.targetName(), nameLimit, CORAL), cancelKey);
        } else if (status.count() == 0) {
            label = Component.translatable("hud.maid_command.waiting", name, cancelKey);
        } else {
            label = Component.translatable("hud.maid_command.active", name, status.count(), cancelKey);
        }
        List<FormattedCharSequence> lines = font.split(label, textLimit);
        int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
        int pillWidth = textWidth + 16;
        int pillHeight = lines.size() * (font.lineHeight + 1) + 6;
        // Keep the crosshair, its attack indicator, and the vanilla action bar clear.
        int x = (width - pillWidth) / 2;
        int below = height / 2 + 22;
        int above = height / 2 - 17 - pillHeight;
        int y = labelY(active, candidate, x, pillWidth, pillHeight, below, above, height - 73 - pillHeight);
        if (y < 4) {
            return;
        }
        graphics.fill(x + 2, y, x + pillWidth - 2, y + pillHeight, 0xDD20191A);
        graphics.fill(x + 1, y + 1, x + 2, y + pillHeight - 1, 0xDD20191A);
        graphics.fill(x + pillWidth - 2, y + 1, x + pillWidth - 1, y + pillHeight - 1, 0xDD20191A);
        graphics.fill(x + 2, y + 1, x + 3, y + pillHeight - 1, color);
        int textY = y + 4;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, (width - font.width(line)) / 2, textY, 0xFFFFF4E6, true);
            textY += font.lineHeight + 1;
        }
    }

    private static Component markerName(Font font, Component name, int limit, int color) {
        String text = name.getString();
        if (font.width(text) > limit) {
            text = font.plainSubstrByWidth(text, limit - font.width("…")) + "…";
        }
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color & 0xFFFFFF));
    }

    private static int labelY(TargetMarker.ScreenBounds active, TargetMarker.ScreenBounds pending,
                              int x, int width, int height, int below, int above, int lastY) {
        if (below <= lastY && clearOfMarkers(active, pending, x, below, width, height)) {
            return below;
        }
        if (above >= 4 && clearOfMarkers(active, pending, x, above, width, height)) {
            return above;
        }
        // Both default slots are blocked. Check only the outer edges of the frames we actually draw.
        for (int i = 0; i < 2; i++) {
            var frame = i == 0 ? active : pending;
            if (frame == null) {
                continue;
            }
            int lower = frame.bottom() + 4;
            if (lower > below && lower <= lastY && clearOfMarkers(active, pending, x, lower, width, height)) {
                return lower;
            }
            int upper = frame.top() - 4 - height;
            if (upper < above && upper >= 4 && clearOfMarkers(active, pending, x, upper, width, height)) {
                return upper;
            }
        }
        // On a cramped screen, keep the text legible rather than searching through every pixel.
        return below <= lastY ? below : above;
    }

    private static boolean clearOfMarkers(TargetMarker.ScreenBounds active, TargetMarker.ScreenBounds pending,
                                          int x, int y, int width, int height) {
        return (active == null || !active.overlapsCorners(x, y, width, height))
                && (pending == null || !pending.overlapsCorners(x, y, width, height));
    }
}
