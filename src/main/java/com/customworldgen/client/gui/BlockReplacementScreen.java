package com.customworldgen.client.gui;

import com.customworldgen.rules.CustomRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Edits the block substitution list: which block becomes which during generation.
 *
 * <p>Adding a pair walks two pickers in turn, one for each side, rather than presenting a form —
 * there are thousands of block ids, so choosing from a searchable list is the only workable way in.
 */
public class BlockReplacementScreen extends Screen {

    private static final int HEADER = 30;
    private static final int FOOTER = 56;

    private final Screen parent;
    private final CustomRules rules;
    private final Runnable onChanged;
    /** Edited live; written back to the rules on close. */
    private final Map<String, String> replacements;

    private PairList list;

    public BlockReplacementScreen(Screen parent, CustomRules rules, Runnable onChanged) {
        super(Component.translatable("customworldgen.blocks.replacements.title"));
        this.parent = parent;
        this.rules = rules;
        this.onChanged = onChanged;
        this.replacements = new LinkedHashMap<>(rules.blocks.replacements);
    }

    @Override
    protected void init() {
        this.list = new PairList(minecraft, width, height - FOOTER - HEADER, HEADER, 22);
        addWidget(list);
        list.reload();

        int half = Math.min(180, (width - 24) / 2);
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.blocks.replacements.add"),
                        b -> beginAdd())
                .bounds(width / 2 - half - 2, height - FOOTER + 4, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.blocks.replacements.clear"),
                        b -> {
                            replacements.clear();
                            list.reload();
                        })
                .bounds(width / 2 + 2, height - FOOTER + 4, half, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - half - 2, height - 26, half * 2 + 4, 20).build());
    }

    /** Pick the block being replaced, then the block it becomes. */
    private void beginAdd() {
        minecraft.setScreenAndShow(new BlockPickerScreen(this,
                Component.translatable("customworldgen.blocks.replacements.pick_from"),
                from -> minecraft.setScreenAndShow(new BlockPickerScreen(this,
                        Component.translatable("customworldgen.blocks.replacements.pick_to"),
                        to -> {
                            if (!from.equals(to)) {
                                replacements.put(from, to);
                            }
                            minecraft.setScreenAndShow(this);
                        }))));
    }

    @Override
    public void onClose() {
        rules.blocks.replacements = new LinkedHashMap<>(replacements);
        onChanged.run();
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        if (replacements.isEmpty()) {
            graphics.centeredText(font,
                    Component.translatable("customworldgen.blocks.replacements.empty"),
                    width / 2, height / 2 - 4, 0xFFA0A0A0);
        }
    }

    private class PairList extends ContainerObjectSelectionList<PairList.PairEntry> {

        PairList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        void reload() {
            clearEntries();
            replacements.forEach((from, to) -> addEntry(new PairEntry(from, to)));
        }

        @Override
        public int getRowWidth() {
            return 320;
        }

        @Override
        protected int scrollBarX() {
            return width / 2 + 165;
        }

        class PairEntry extends ContainerObjectSelectionList.Entry<PairEntry> {
            private final List<AbstractWidget> widgets = new ArrayList<>();

            PairEntry(String from, String to) {
                // Clicking the row removes the pair; there is nothing else to do to one.
                widgets.add(Button.builder(
                                Component.translatable("customworldgen.blocks.replacements.entry", from, to),
                                b -> {
                                    replacements.remove(from);
                                    reload();
                                })
                        .bounds(0, 0, 320, 20).build());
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
                AbstractWidget widget = widgets.get(0);
                widget.setX(getContentX());
                widget.setY(getContentY());
                widget.setWidth(getContentWidth());
                widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }
    }
}
