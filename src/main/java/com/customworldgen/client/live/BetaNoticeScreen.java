package com.customworldgen.client.live;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Shown once, the first time the mod runs, to say the live world type is a beta feature.
 *
 * <p>The button waits five seconds before it can be pressed, and Escape will not dismiss the screen,
 * so the notice is actually read rather than clicked through on reflex.
 */
public class BetaNoticeScreen extends Screen {

    private static final int COUNTDOWN_SECONDS = 5;
    private static final int TICKS_PER_SECOND = 20;

    private final Screen parent;
    private Button acknowledge;
    private int ticksLeft = COUNTDOWN_SECONDS * TICKS_PER_SECOND;

    public BetaNoticeScreen(Screen parent) {
        super(Component.translatable("customworldgen.beta.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int width = Math.min(320, this.width - 40);

        addRenderableWidget(new MultiLineTextWidget(
                Component.translatable("customworldgen.beta.message"), font)
                .setMaxWidth(width)
                .setCentered(true))
                .setPosition(this.width / 2 - width / 2, this.height / 2 - 40);

        acknowledge = addRenderableWidget(Button.builder(buttonLabel(), b -> dismiss())
                .bounds(this.width / 2 - 100, this.height / 2 + 30, 200, 20)
                .build());
        acknowledge.active = false;
    }

    /** Rounded up, so the last part-second still reads as one rather than as zero. */
    static int secondsRemaining(int ticks) {
        return (ticks + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
    }

    private Component buttonLabel() {
        int seconds = secondsRemaining(ticksLeft);
        return seconds > 0
                ? Component.translatable("customworldgen.beta.wait", seconds)
                : CommonComponents.GUI_OK;
    }

    private void dismiss() {
        BetaNotice.remember();
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void tick() {
        if (ticksLeft <= 0) {
            return;
        }
        ticksLeft--;
        acknowledge.setMessage(buttonLabel());
        if (ticksLeft <= 0) {
            acknowledge.active = true;
        }
    }

    /** The notice is the point of the screen, so it cannot be skipped with Escape. */
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, height / 2 - 70, 0xFFFFFFFF);
    }
}
