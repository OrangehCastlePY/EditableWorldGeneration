package com.customworldgen.client.gui;

import com.customworldgen.rules.WorldRules;
import com.customworldgen.rules.RulesIO;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Picks a settings file to import.
 *
 * <p>Minecraft has no native file chooser, so importing works from a known folder plus the
 * clipboard — which also covers the "someone posted their settings online" case.
 */
public class ImportRulesScreen extends Screen {

    private static final int HEADER = 30;
    private static final int FOOTER = 56;

    private final Screen parent;
    private final Consumer<WorldRules> onImported;
    private Component status = CommonComponents.EMPTY;
    private FileList list;

    public ImportRulesScreen(Screen parent, Consumer<WorldRules> onImported) {
        super(Component.translatable("customworldgen.import.title"));
        this.parent = parent;
        this.onImported = onImported;
    }

    @Override
    protected void init() {
        this.list = new FileList(minecraft, width, height - FOOTER - HEADER, HEADER, 22);
        addWidget(list);
        list.reload();

        int half = Math.min(180, (width - 24) / 2);
        int rowOne = height - FOOTER + 4;

        addRenderableWidget(Button.builder(Component.translatable("customworldgen.import.clipboard"),
                        b -> importFrom(RulesIO.fromJson(minecraft.keyboardHandler.getClipboard())))
                .bounds(width / 2 - half - 2, rowOne, half, 20).build());
        // 26.3 moved the "ask the OS to open this" hook from Util.getPlatform() to Blaze3D, and it
        // now takes a Path rather than a File.
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.open_folder"),
                        b -> Blaze3D.openPath(RulesIO.presetsDir()))
                .bounds(width / 2 + 2, rowOne, half, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(width / 2 - half - 2, height - 26, half * 2 + 4, 20).build());
    }

    private void importFrom(DataResult<WorldRules> result) {
        // Uses the result()/error() Optionals rather than get(): the Either-returning get() is gone
        // from newer DataFixerUpper, and these two have been stable across every version so far.
        Optional<WorldRules> imported = result.result();
        if (imported.isPresent()) {
            onImported.accept(imported.get());
            minecraft.setScreenAndShow(parent);
            return;
        }
        String message = result.error().map(error -> error.message()).orElse("unknown error");
        status = Component.translatable("customworldgen.import.failed", message)
                .withStyle(s -> s.withColor(0xFF6B6B));
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Must come first: Screen.render draws the background and blurs the framebuffer, so
        // anything drawn ahead of it ends up smeared.
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        if (status != CommonComponents.EMPTY) {
            graphics.centeredText(font, status, width / 2, height - FOOTER - 12, 0xFFFFFFFF);
        } else if (list.children().isEmpty()) {
            graphics.centeredText(font, Component.translatable("customworldgen.import.empty"),
                    width / 2, height / 2 - 4, 0xFFA0A0A0);
        }
    }

    private class FileList extends ContainerObjectSelectionList<FileList.FileEntry> {

        FileList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        void reload() {
            clearEntries();
            for (Path file : RulesIO.listPresets()) {
                addEntry(new FileEntry(file));
            }
        }

        @Override
        public int getRowWidth() {
            return 300;
        }

        @Override
        protected int scrollBarX() {
            return width / 2 + 155;
        }

        class FileEntry extends ContainerObjectSelectionList.Entry<FileEntry> {
            private final List<AbstractWidget> widgets = new ArrayList<>();

            FileEntry(Path file) {
                String name = file.getFileName().toString().replaceFirst("\\.json$", "");
                widgets.add(Button.builder(Component.literal(name),
                                b -> importFrom(RulesIO.load(file)))
                        .bounds(0, 0, 300, 20).build());
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return widgets;
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return widgets;
            }

            @Override
            public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                      boolean hovered, float partialTick) {
                // Entries now carry their own bounds rather than being handed them each frame.
                AbstractWidget widget = widgets.get(0);
                widget.setX(getContentX());
                widget.setY(getContentY());
                widget.setWidth(getContentWidth());
                widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }
    }
}
