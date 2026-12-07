package com.customworldgen.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Picks a single block id, with a search box.
 *
 * <p>Separate from {@link IdSelectionScreen}, which toggles many ids at once. Choosing one value and
 * returning it is a different interaction, and the replacement editor needs it twice in a row.
 */
public class BlockPickerScreen extends Screen {

    private static final int HEADER = 52;
    private static final int FOOTER = 32;

    private final Screen parent;
    private final Consumer<String> onPicked;
    private final List<String> allIds;

    private EditBox search;
    private BlockList list;

    public BlockPickerScreen(Screen parent, Component title, Consumer<String> onPicked) {
        super(title);
        this.parent = parent;
        this.onPicked = onPicked;
        this.allIds = BuiltInRegistries.BLOCK.keySet().stream()
                .map(Identifier::toString)
                .sorted()
                .toList();
    }

    @Override
    protected void init() {
        this.search = new EditBox(font, width / 2 - 150, 26, 300, 20,
                Component.translatable("customworldgen.idset.search"));
        this.search.setHint(Component.translatable("customworldgen.idset.search")
                .withStyle(s -> s.withColor(0x808080)));
        this.search.setResponder(text -> list.refresh(text));
        addWidget(search);
        setInitialFocus(search);

        this.list = new BlockList(minecraft, width, height - FOOTER - HEADER, HEADER, 22);
        addWidget(list);
        list.refresh("");

        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(width / 2 - 100, height - FOOTER + 5, 200, 20).build());
    }

    private void pick(String id) {
        onPicked.accept(id);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        search.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
    }

    private class BlockList extends ContainerObjectSelectionList<BlockList.BlockEntry> {

        BlockList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        void refresh(String query) {
            clearEntries();
            String needle = query.trim().toLowerCase(Locale.ROOT);
            for (String id : allIds) {
                if (needle.isEmpty() || id.toLowerCase(Locale.ROOT).contains(needle)) {
                    addEntry(new BlockEntry(id));
                }
            }
            setScrollAmount(0);
        }

        @Override
        public int getRowWidth() {
            return 300;
        }

        @Override
        protected int scrollBarX() {
            return width / 2 + 155;
        }

        class BlockEntry extends ContainerObjectSelectionList.Entry<BlockEntry> {
            private final List<AbstractWidget> widgets = new ArrayList<>();

            BlockEntry(String id) {
                widgets.add(Button.builder(Component.literal(id), b -> pick(id))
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
                AbstractWidget widget = widgets.get(0);
                widget.setX(getContentX());
                widget.setY(getContentY());
                widget.setWidth(getContentWidth());
                widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }
    }
}
