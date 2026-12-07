package com.customworldgen.client.gui;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.RuleDef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Searchable on/off list for a registry-backed rule (which biomes may appear, which structure sets
 * are allowed).
 *
 * <p>Entries come from the live registry in the world creation context, so datapack and mod content
 * is listed alongside vanilla without this screen knowing anything about either.
 */
public class IdSelectionScreen extends Screen {

    private static final int HEADER = 52;
    private static final int FOOTER = 32;

    private final RulesEditorScreen parent;
    private final WorldCreationContext context;
    private final RuleDef.IdSetRule rule;
    private final CustomRules rules;
    private final Runnable onChanged;
    /** Edited live; the rule set is replaced wholesale on close. */
    private final Set<String> disabled;

    private List<String> allIds = List.of();
    private EditBox search;
    private EntryList list;

    public IdSelectionScreen(RulesEditorScreen parent, WorldCreationContext context,
                             RuleDef.IdSetRule rule, CustomRules rules, Runnable onChanged) {
        super(rule.label());
        this.parent = parent;
        this.context = context;
        this.rule = rule;
        this.rules = rules;
        this.onChanged = onChanged;
        this.disabled = new LinkedHashSet<>(rule.get(rules));
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    protected void init() {
        Registry<?> registry = context.worldgenLoadContext()
                .lookupOrThrow((ResourceKey) rule.registry);
        this.allIds = registry.keySet().stream()
                .map(Identifier::toString)
                .sorted()
                .toList();

        this.search = new EditBox(font, width / 2 - 150, 26, 300, 20,
                Component.translatable("customworldgen.idset.search"));
        this.search.setHint(Component.translatable("customworldgen.idset.search")
                .withStyle(s -> s.withColor(0x808080)));
        this.search.setResponder(text -> list.refresh(text));
        addWidget(search);
        setInitialFocus(search);

        this.list = new EntryList(minecraft, width, height - FOOTER - HEADER, HEADER, 22);
        addWidget(list);
        list.refresh("");

        int third = Math.min(140, (width - 32) / 3);
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.idset.enable_all"), b -> {
            disabled.clear();
            list.refresh(search.getValue());
        }).bounds(width / 2 - third - third / 2 - 4, height - FOOTER + 5, third, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("customworldgen.idset.disable_all"), b -> {
            disabled.addAll(allIds);
            list.refresh(search.getValue());
        }).bounds(width / 2 - third / 2, height - FOOTER + 5, third, 20).build());

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 + third / 2 + 4, height - FOOTER + 5, third, 20).build());
    }

    @Override
    public void onClose() {
        rule.set(rules, new LinkedHashSet<>(disabled));
        onChanged.run();
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Must come first: Screen.render draws the background and blurs the framebuffer, so
        // anything drawn ahead of it ends up smeared.
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        search.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        graphics.centeredText(font,
                Component.translatable("customworldgen.idset.summary",
                        allIds.size() - disabled.size(), allIds.size()),
                width / 2, height - FOOTER - 12, 0xFFA0A0A0);
    }

    private class EntryList extends ContainerObjectSelectionList<EntryList.IdEntry> {

        EntryList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        void refresh(String query) {
            clearEntries();
            String needle = query.trim().toLowerCase(Locale.ROOT);
            for (String id : allIds) {
                if (needle.isEmpty() || id.toLowerCase(Locale.ROOT).contains(needle)) {
                    addEntry(new IdEntry(id));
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

        class IdEntry extends ContainerObjectSelectionList.Entry<IdEntry> {
            private final List<AbstractWidget> widgets = new ArrayList<>();

            IdEntry(String id) {
                Button button = Button.builder(label(id), b -> {
                    if (!disabled.remove(id)) {
                        disabled.add(id);
                    }
                    b.setMessage(label(id));
                }).bounds(0, 0, 300, 20).build();
                widgets.add(button);
            }

            private Component label(String id) {
                boolean on = !disabled.contains(id);
                return Component.literal(id).append(": ")
                        .append((on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF)
                                .copy().withStyle(s -> s.withColor(on ? 0x7FDF7F : 0xDF7F7F)));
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
