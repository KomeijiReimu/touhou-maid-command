package dev.komeiji.maidcommand.client;

import dev.komeiji.maidcommand.CommandConfig;
import dev.komeiji.maidcommand.network.CommandSettingsNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

final class CommandSettingsScreen extends Screen {
    private static final Component TARGET_LABEL = Component.translatable("maid_command.configuration.allowPlayerTargets");
    private static final Component RANGE_LABEL = Component.translatable("maid_command.configuration.selectionRange");
    private static final Component ON = Component.translatable("options.on");
    private static final Component OFF = Component.translatable("options.off");
    private static final Component EMPTY_VALUE = Component.literal("—");
    private static final Component SAVE = Component.translatable("screen.maid_command.settings.save");
    private static final Component RETRY = Component.translatable("screen.maid_command.settings.retry");
    private static final String RANGE_BOUNDS = formatRange(CommandConfig.MIN_SELECTION_RANGE)
            + "–" + formatRange(CommandConfig.MAX_SELECTION_RANGE);
    private static final Pattern DECIMAL = Pattern.compile("[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+");
    private static final long REPLY_TIMEOUT = TimeUnit.SECONDS.toNanos(10);

    private static final int TEXT = 0xFFF3EDE2;
    private static final int MUTED = 0xFFC3BDB3;
    private static final int ERROR = 0xFFFFB6A5;

    // IDs are shared by every screen on the client thread, not restarted when the screen reopens.
    private static int nextRequestId;

    private final Screen parent;
    private final ClientPacketListener session;
    private Feedback feedback;
    private boolean hasSettings;
    private boolean draftAllowPlayers;
    private String draftRange = "";
    private int pendingRequestId;
    private long deadline;

    private Button playerTargets;
    private EditBox range;
    private Button action;
    private List<FormattedCharSequence> titleLines;
    private SettingRow targetRow;
    private SettingRow rangeRow;
    private int panelX, panelY, panelWidth, panelHeight;
    private int contentX, contentWidth, padding, lineHeight, statusTop, statusPadding;

    CommandSettingsScreen(Screen parent, ClientPacketListener session) {
        super(Component.translatable("maid_command.configuration.title"));
        this.parent = parent;
        this.session = session;
    }

    @Override
    protected void init() {
        int controlWidth = layout(false);
        if (panelHeight + 4 > height) {
            controlWidth = layout(true);
        }
        int actionsY = panelY + panelHeight - padding - 20;

        int controlX = contentX + contentWidth - controlWidth - 5;
        playerTargets = addRenderableWidget(Button.builder(EMPTY_VALUE, button -> {
                    draftAllowPlayers = !draftAllowPlayers;
                    draftChanged();
                }).bounds(controlX, panelY + targetRow.widgetTop(), controlWidth, 20)
                .createNarration(message -> TARGET_LABEL.copy().append(": ").append(message.get())).build());
        playerTargets.setTooltip(Tooltip.create(Component.translatable("maid_command.configuration.allowPlayerTargets.tooltip")));

        range = addRenderableWidget(new EditBox(font, controlX, panelY + rangeRow.widgetTop(), controlWidth, 20,
                RANGE_LABEL.copy().append(" (" + RANGE_BOUNDS + ")")));
        range.setMaxLength(24);
        range.setHint(EMPTY_VALUE);
        range.setTextColorUneditable(MUTED);
        range.setValue(draftRange);
        range.setResponder(value -> {
            if (!value.equals(draftRange)) {
                draftRange = value;
                draftChanged();
            }
        });
        range.setTooltip(Tooltip.create(Component.translatable("maid_command.configuration.selectionRange.tooltip")));

        int buttonWidth = (contentWidth - 6) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(contentX, actionsY, buttonWidth, 20).build());
        action = addRenderableWidget(Button.builder(SAVE, button -> sendRequest(hasSettings))
                .bounds(contentX + contentWidth - buttonWidth, actionsY, buttonWidth, 20).build());

        if (feedback == null) {
            sendRequest(false);
        } else {
            refreshControls();
        }
    }

    private int layout(boolean tight) {
        boolean compact = width < 260 || height < 194;
        int margin = tight ? 3 : compact ? 6 : 14;
        padding = tight ? 4 : compact ? 8 : 14;
        int gap = tight ? 2 : compact ? 7 : 11;
        int rowPadding = tight ? 2 : 6;
        statusPadding = tight ? 2 : 5;
        lineHeight = font.lineHeight + (tight ? 0 : 2);
        panelWidth = Math.min(298, width - 2 * margin);
        panelX = (width - panelWidth) / 2;
        contentX = panelX + padding;
        contentWidth = panelWidth - 2 * padding;
        int controlWidth = Math.min(82, contentWidth / (tight ? 4 : 3));
        titleLines = font.split(getTitle(), contentWidth);
        int labelWidth = contentWidth - controlWidth - 22;
        int rowTop = padding + titleLines.size() * lineHeight + gap;
        List<FormattedCharSequence> targetLabel = font.split(TARGET_LABEL, labelWidth);
        targetRow = new SettingRow(rowTop, Math.max(tight ? 20 : 24, targetLabel.size() * lineHeight + rowPadding), targetLabel);
        List<FormattedCharSequence> rangeLabel = font.split(RANGE_LABEL, labelWidth);
        rangeRow = new SettingRow(targetRow.top() + targetRow.height() + (tight ? 2 : 4),
                Math.max(tight ? 20 : 29, (rangeLabel.size() + 1) * lineHeight + rowPadding), rangeLabel);

        // Reserve enough space for the longest translated message; responses don't move the controls.
        int maxStatusLines = 1;
        for (Feedback state : Feedback.values()) {
            if (state.message != null) {
                maxStatusLines = Math.max(maxStatusLines, font.split(state.message, contentWidth - 20).size());
            }
        }
        statusTop = rangeRow.top() + rangeRow.height() + gap;
        int statusHeight = maxStatusLines * lineHeight + 2 * statusPadding;
        panelHeight = statusTop + statusHeight + gap + 20 + padding;
        panelY = Math.max(2, (height - panelHeight) / 2);
        return controlWidth;
    }

    private void sendRequest(boolean saving) {
        if (session == null) {
            showFeedback(Feedback.JOIN_WORLD);
            return;
        }
        if (!isCurrentSession()) {
            lockSettings(Feedback.DISCONNECTED);
            return;
        }
        if (!CommandSettingsNetwork.canRequest(session.getConnection())) {
            lockSettings(Feedback.UNSUPPORTED);
            return;
        }

        double value = 0.0;
        if (saving) {
            String text = draftRange.strip().replace(',', '.');
            value = DECIMAL.matcher(text).matches() ? Double.parseDouble(text) : Double.NaN;
            if (!(value >= CommandConfig.MIN_SELECTION_RANGE && value <= CommandConfig.MAX_SELECTION_RANGE)) {
                showFeedback(Feedback.INVALID);
                setInitialFocus(range);
                return;
            }
        }

        pendingRequestId = ++nextRequestId;
        deadline = System.nanoTime() + REPLY_TIMEOUT;
        showFeedback(saving ? Feedback.SAVING : Feedback.LOADING);
        if (saving) {
            CommandSettingsNetwork.save(pendingRequestId, draftAllowPlayers, value);
        } else {
            CommandSettingsNetwork.request(pendingRequestId);
        }
    }

    void acceptReply(CommandSettingsNetwork.Reply reply) {
        if (!isPending() || reply.requestId() != pendingRequestId || !isCurrentSession()) {
            return;
        }
        switch (reply.result()) {
            case READY, SAVED -> {
                boolean saved = reply.result() == CommandSettingsNetwork.Result.SAVED;
                if (saved != (feedback == Feedback.SAVING)) {
                    return;
                }
                double value = reply.selectionRange();
                if (!(value >= CommandConfig.MIN_SELECTION_RANGE && value <= CommandConfig.MAX_SELECTION_RANGE)) {
                    showFeedback(Feedback.UNAVAILABLE);
                    return;
                }
                hasSettings = true;
                draftAllowPlayers = reply.allowPlayerTargets();
                draftRange = formatRange(value);
                range.setValue(draftRange);
                showFeedback(saved ? Feedback.SAVED : Feedback.READY);
            }
            case DENIED -> lockSettings(Feedback.DENIED);
            case INVALID -> showFeedback(Feedback.INVALID);
            case UNAVAILABLE -> showFeedback(Feedback.UNAVAILABLE);
            case SAVE_FAILED -> showFeedback(Feedback.SAVE_FAILED);
        }
    }

    @Override
    public void tick() {
        if (session != null && feedback != Feedback.DISCONNECTED && !isCurrentSession()) {
            lockSettings(Feedback.DISCONNECTED);
        } else if (isPending() && System.nanoTime() - deadline >= 0) {
            showFeedback(Feedback.TIMEOUT);
        }
    }

    private boolean isCurrentSession() {
        return session != null && session == MaidCommandClient.currentPlayListener(minecraft);
    }

    private boolean isPending() {
        return feedback == Feedback.LOADING || feedback == Feedback.SAVING;
    }

    private static String formatRange(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private void lockSettings(Feedback state) {
        hasSettings = false;
        draftAllowPlayers = false;
        draftRange = "";
        range.setValue(draftRange);
        showFeedback(state);
    }

    private void draftChanged() {
        if (feedback == Feedback.SAVED || feedback == Feedback.INVALID) {
            showFeedback(Feedback.READY);
        } else {
            refreshControls();
        }
    }

    private void showFeedback(Feedback state) {
        feedback = state;
        refreshControls();
        triggerImmediateNarration(false);
    }

    private void refreshControls() {
        boolean editable = hasSettings && !isPending();
        playerTargets.active = editable;
        playerTargets.setMessage(hasSettings ? (draftAllowPlayers ? ON : OFF) : EMPTY_VALUE);
        range.active = editable;
        range.setEditable(editable);
        range.setTextColor(feedback == Feedback.INVALID ? ERROR : TEXT);

        boolean retry = !hasSettings && (feedback == Feedback.DENIED || feedback == Feedback.UNAVAILABLE || feedback == Feedback.TIMEOUT);
        action.setMessage(retry ? RETRY : SAVE);
        action.active = editable || retry;
    }

    @Override
    public Component getNarrationMessage() {
        return feedback == null || feedback.message == null ? getTitle() : getTitle().copy().append(". ").append(feedback.message);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(panelX + 3, panelY + 4, panelX + panelWidth + 3, panelY + panelHeight + 4, 0x68000000);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF21232A);
        graphics.renderOutline(panelX, panelY, panelWidth, panelHeight, 0xFF5A555A);
        graphics.fill(panelX + 1, panelY + 1, panelX + 43, panelY + 3, 0xFFE2C39C);
        drawLines(graphics, titleLines, contentX, panelY + padding, TEXT);

        drawRow(graphics, targetRow, false);
        drawRow(graphics, rangeRow, true);
        if (feedback != null && feedback.message != null) {
            int y = panelY + statusTop;
            List<FormattedCharSequence> lines = font.split(feedback.message, contentWidth - 20);
            int boxHeight = lines.size() * lineHeight + 2 * statusPadding;
            graphics.fill(contentX, y, contentX + contentWidth, y + boxHeight, 0xFF191B21);
            graphics.fill(contentX, y, contentX + 2, y + boxHeight, feedback.color);
            drawLines(graphics, lines, contentX + 10, y + statusPadding, feedback.color);
        }
    }

    private void drawRow(GuiGraphics graphics, SettingRow row, boolean showBounds) {
        int y = panelY + row.top();
        graphics.fill(contentX, y, contentX + contentWidth, y + row.height(), 0xFF2C2F38);
        int labelHeight = (row.label().size() + (showBounds ? 1 : 0)) * lineHeight;
        int labelY = y + (row.height() - labelHeight) / 2 + 1;
        drawLines(graphics, row.label(), contentX + 8, labelY, TEXT);
        if (showBounds) {
            graphics.drawString(font, RANGE_BOUNDS, contentX + 8, labelY + row.label().size() * lineHeight, MUTED, false);
        }
    }

    private void drawLines(GuiGraphics graphics, List<FormattedCharSequence> lines, int x, int y, int color) {
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, x, y, color, false);
            y += lineHeight;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        feedback = null;
        hasSettings = false;
        draftAllowPlayers = false;
        draftRange = "";
    }

    private record SettingRow(int top, int height, List<FormattedCharSequence> label) {
        int widgetTop() {
            return top + (height - 20) / 2;
        }
    }

    private enum Feedback {
        READY(null, TEXT),
        LOADING("loading", MUTED),
        SAVING("saving", MUTED),
        SAVED("saved", 0xFFC5E5AE),
        DENIED("denied", ERROR),
        INVALID("invalid", ERROR),
        UNAVAILABLE("unavailable", ERROR),
        DISCONNECTED("unavailable", ERROR),
        SAVE_FAILED("save_failed", ERROR),
        JOIN_WORLD("join_world", MUTED),
        UNSUPPORTED("server_unsupported", MUTED),
        TIMEOUT("timeout", ERROR);

        final Component message;
        final int color;

        Feedback(String key, int color) {
            this.message = key == null ? null : Component.translatable("screen.maid_command.settings." + key);
            this.color = color;
        }
    }
}
