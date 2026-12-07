package com.customworldgen.client.gui;

import com.customworldgen.rules.WorldRules;
import com.customworldgen.rules.RulesIO;
import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;

import static com.customworldgen.CustomWorldGen.LOGGER;

/** Names and writes the current rules to a shareable JSON file, or copies them to the clipboard. */
public class ExportRulesScreen extends Screen {

    private final Screen parent;
    private final WorldRules rules;
    private EditBox nameBox;
    private Component status = CommonComponents.EMPTY;

    public ExportRulesScreen(Screen parent, WorldRules rules) {
        super(Component.translatable("customworldgen.export.title"));
        this.parent = parent;
        this.rules = rules;
    }

    @Override
    protected void init() {
        int centreY = height / 2;

        nameBox = new EditBox(font, width / 2 - 150, centreY - 30, 300, 20,
                Component.translatable("customworldgen.export.name"));
        nameBox.setValue(rules.name);
        nameBox.setMaxLength(64);
        addWidget(nameBox);
        setInitialFocus(nameBox);

        addRenderableWidget(Button.builder(Component.translatable("customworldgen.export.save"), b -> saveToFile())
                .bounds(width / 2 - 150, centreY + 2, 148, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.export.clipboard"), b -> {
            minecraft.keyboardHandler.setClipboard(RulesIO.toJson(withName()));
            status = Component.translatable("customworldgen.export.copied").withStyle(s -> s.withColor(0x7FDF7F));
        }).bounds(width / 2 + 2, centreY + 2, 148, 20).build());

        // 26.3 moved the "ask the OS to open this" hook from Util.getPlatform() to Blaze3D, and it
        // now takes a Path rather than a File.
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.open_folder"),
                        b -> Blaze3D.openPath(RulesIO.presetsDir()))
                .bounds(width / 2 - 150, centreY + 26, 300, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 150, centreY + 54, 300, 20).build());
    }

    /** Exports carry the name the user typed, so a re-import is recognisable in the list. */
    private WorldRules withName() {
        WorldRules copy = rules.copy();
        copy.name = nameBox.getValue().isBlank() ? "Custom" : nameBox.getValue().trim();
        return copy;
    }

    private void saveToFile() {
        WorldRules named = withName();
        try {
            Path file = RulesIO.save(named, named.name);
            // Keep the editor's name in step so a later export defaults to the same file.
            rules.name = named.name;
            status = Component.translatable("customworldgen.export.saved", file.getFileName().toString())
                    .withStyle(s -> s.withColor(0x7FDF7F));
        } catch (IOException e) {
            LOGGER.error("Could not export world generation rules", e);
            status = Component.translatable("customworldgen.export.failed", String.valueOf(e.getMessage()))
                    .withStyle(s -> s.withColor(0xFF6B6B));
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render already draws the background; calling it again here would blur the
        // framebuffer a second time.
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        graphics.text(font, Component.translatable("customworldgen.export.name"),
                width / 2 - 150, height / 2 - 42, 0xFFA0A0A0, false);
        nameBox.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (status != CommonComponents.EMPTY) {
            graphics.centeredText(font, status, width / 2, height / 2 + 82, 0xFFFFFFFF);
        }
    }
}
