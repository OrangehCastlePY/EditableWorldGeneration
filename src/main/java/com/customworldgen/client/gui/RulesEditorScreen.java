package com.customworldgen.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.customworldgen.client.preview.PreviewData;
import com.customworldgen.client.preview.PreviewGenerator;
import com.customworldgen.client.preview.PreviewRenderer;
import com.customworldgen.client.preview.PreviewTask;
import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.DimensionSlot;
import com.customworldgen.rules.RuleCategory;
import com.customworldgen.rules.RuleDef;
import com.customworldgen.rules.RuleRegistry;
import com.customworldgen.rules.WorldRules;
import com.customworldgen.worldgen.CustomChunkGenerator;
import com.customworldgen.worldgen.WorldDimensionsSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldDimensions;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The "Edit Rules" editor.
 *
 * <p>Two levels of tabs: the dimension being configured across the top, and the rule category down
 * the side. Edits happen on a scratch copy, so Cancel is a discard and Save is the only thing that
 * touches the world being created.
 */
public class RulesEditorScreen extends Screen {

    private static final int DIMENSION_ROW_Y = 20;
    private static final int HEADER = 46;
    private static final int FOOTER = 56;
    private static final int TAB_WIDTH = 92;
    private static final int ITEM_HEIGHT = 25;
    private static final int PANEL_BORDER = 0xFF6E6E6E;
    private static final int PANEL_FILL = 0xC0101015;
    /** One full turn every twelve seconds. */
    private static final float SPIN_PERIOD_MS = 12_000f;

    private final CreateWorldScreen parent;
    private final WorldCreationContext context;
    private final WorldRules original;
    private final WorldRules working;

    private DimensionSlot dimension = DimensionSlot.OVERWORLD;
    private RuleCategory category = RuleCategory.TERRAIN;
    private RuleList list;
    private final List<Button> dimensionButtons = new ArrayList<>();
    private final TabColumn tabColumn = new TabColumn(TAB_WIDTH, this::selectCategory);

    private final PreviewRenderer previewRenderer = new PreviewRenderer();
    private PreviewTask previewTask;
    private PreviewData preview;
    private String previewError;
    private float spinOffset;
    private float tilt = 30.0f;
    private boolean draggingPreview;

    private int previewX, previewY, previewWidth, previewHeight;

    public RulesEditorScreen(CreateWorldScreen parent, WorldCreationContext context, WorldRules current) {
        super(Component.translatable("customworldgen.editor.title"));
        this.parent = parent;
        this.context = context;
        this.original = current.copy();
        this.working = current.copy();
    }

    /** The rules for the dimension currently being edited. Resolved live so imports take effect. */
    private CustomRules activeRules() {
        return working.get(dimension);
    }

    @Override
    protected void init() {
        int previewW = Math.max(110, Math.min(190, width / 4));
        int previewLeft = width - previewW - 8;
        int listX = 8 + TAB_WIDTH + 8;
        int listW = previewLeft - listX - 8;

        this.previewX = previewLeft;
        this.previewY = HEADER;
        this.previewWidth = previewW;
        this.previewHeight = height - FOOTER - HEADER - 26;

        buildDimensionTabs();
        buildCategoryTabs();

        this.list = new RuleList(minecraft, listW, height - FOOTER - HEADER, HEADER, ITEM_HEIGHT);
        this.list.setX(listX);
        this.list.reload(category, dimension);
        addWidget(list);

        addRenderableWidget(Button.builder(
                        Component.translatable("customworldgen.button.generate_preview"), b -> startPreview())
                .bounds(previewX, previewY + previewHeight + 4, previewWidth, 20)
                .build());

        buildFooter();
    }

    private void buildDimensionTabs() {
        dimensionButtons.clear();
        DimensionSlot[] slots = DimensionSlot.values();
        int gap = 4;
        int available = width - 16 - gap * (slots.length - 1);
        int each = available / slots.length;

        for (int i = 0; i < slots.length; i++) {
            DimensionSlot slot = slots[i];
            Button button = Button.builder(Component.translatable(slot.titleKey()), b -> selectDimension(slot))
                    .bounds(8 + i * (each + gap), DIMENSION_ROW_Y, each, 20)
                    .build();
            button.active = slot != dimension;
            dimensionButtons.add(button);
            addRenderableWidget(button);
        }
    }

    private void buildCategoryTabs() {
        // Bounded by the footer rather than by the number of categories, so the column scrolls
        // instead of growing down over Import and Cancel.
        tabColumn.layout(8, HEADER, TAB_WIDTH + 6, height - FOOTER - HEADER, category);
    }

    private void buildFooter() {
        int rowOne = height - FOOTER + 4;
        int rowTwo = height - 26;
        int third = (width - 16 - 8) / 3;

        addRenderableWidget(Button.builder(Component.translatable("customworldgen.button.import"),
                        b -> minecraft.setScreenAndShow(new ImportRulesScreen(this, this::applyImported)))
                .bounds(8, rowOne, third, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.button.export"),
                        b -> minecraft.setScreenAndShow(new ExportRulesScreen(this, working)))
                .bounds(8 + third + 4, rowOne, third, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.button.reset_tab"),
                        b -> {
                            RuleRegistry.resetCategory(activeRules(), category, dimension);
                            list.reload(category, dimension);
                        })
                .bounds(8 + (third + 4) * 2, rowOne, third, 20).build());

        int half = (width - 16 - 4) / 2;
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(8, rowTwo, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customworldgen.button.save"), b -> save())
                .bounds(8 + half + 4, rowTwo, half, 20).build());
    }

    private void selectDimension(DimensionSlot slot) {
        this.dimension = slot;
        DimensionSlot[] slots = DimensionSlot.values();
        for (int i = 0; i < dimensionButtons.size(); i++) {
            dimensionButtons.get(i).active = slots[i] != slot;
        }
        // The preview belongs to the dimension it was generated for.
        preview = null;
        previewError = null;
        if (previewTask != null) {
            previewTask.cancel();
            previewTask = null;
        }
        list.reload(category, dimension);
    }

    private void selectCategory(RuleCategory value) {
        this.category = value;
        tabColumn.setSelected(value);
        list.reload(value, dimension);
    }

    private void applyImported(WorldRules imported) {
        working.name = imported.name;
        for (DimensionSlot slot : DimensionSlot.values()) {
            working.set(slot, imported.get(slot));
        }
        list.reload(category, dimension);
        preview = null;
        previewError = null;
    }

    private void startPreview() {
        if (previewTask != null) {
            previewTask.cancel();
        }
        previewError = null;
        preview = null;

        try {
            ChunkGenerator base = WorldDimensionsSupport.generatorFor(
                    context.selectedDimensions(), dimension.stem());
            if (base == null) {
                previewError = missingDimensionMessage();
                return;
            }
            CustomRules rules = activeRules().copy();
            CustomChunkGenerator generator = CustomChunkGenerator.from(
                    context.worldgenLoadContext(), base, rules);
            long seed = RandomSupport.generateUniqueSeed();
            DimensionSlot slot = dimension;
            previewTask = PreviewTask.start(sink -> PreviewGenerator.generate(
                    context.worldgenLoadContext(), generator, rules, slot, seed,
                    generator.generatorSettings(), sink));
        } catch (RuntimeException e) {
            previewError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
    }

    private String missingDimensionMessage() {
        return Component.translatable("customworldgen.preview.no_dimension",
                Component.translatable(dimension.titleKey())).getString();
    }

    private void save() {
        parent.getUiState().updateDimensions((frozen, dimensions) -> {
            WorldDimensions result = dimensions;
            for (DimensionSlot slot : DimensionSlot.values()) {
                ChunkGenerator existing = WorldDimensionsSupport.generatorFor(result, slot.stem());
                if (existing == null) {
                    // A datapack may have removed this dimension entirely; nothing to configure.
                    continue;
                }
                ChunkGenerator replacement = generatorFor(frozen, slot, existing);
                if (replacement != existing) {
                    result = WorldDimensionsSupport.replaceGenerator(result, slot.stem(), replacement);
                }
            }
            return result;
        });
        minecraft.setScreenAndShow(parent);
    }

    /**
     * Wraps a dimension's generator with its rules — or unwraps it again when the user has reset
     * that dimension back to defaults, so an untouched dimension ends up with the exact vanilla
     * generator rather than a custom one that merely behaves like it.
     */
    private ChunkGenerator generatorFor(net.minecraft.core.RegistryAccess registries,
                                        DimensionSlot slot,
                                        ChunkGenerator existing) {
        if (working.isDefault(slot)) {
            if (existing instanceof CustomChunkGenerator custom) {
                return new NoiseBasedChunkGenerator(custom.baseBiomeSource(), custom.baseSettings());
            }
            return existing;
        }
        return CustomChunkGenerator.from(registries, existing, working.get(slot).copy());
    }

    @Override
    public void removed() {
        // The preview owns a GPU texture; leaving the screen must release it.
        previewRenderer.close();
        if (previewTask != null) {
            previewTask.cancel();
        }
        super.removed();
    }

    @Override
    public void onClose() {
        if (working.equals(original)) {
            minecraft.setScreenAndShow(parent);
            return;
        }
        minecraft.setScreenAndShow(new ConfirmScreen(
                confirmed -> minecraft.setScreenAndShow(confirmed ? parent : this),
                Component.translatable("customworldgen.discard.title"),
                Component.translatable("customworldgen.discard.message"),
                Component.translatable("customworldgen.discard.confirm"),
                CommonComponents.GUI_CANCEL));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render draws the background itself, and that runs a blur post-process over the
        // whole framebuffer. Anything drawn before this call gets caught by it — so the list has to
        // come after, or it renders smeared while everything around it stays sharp.
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        tabColumn.render(graphics, mouseX, mouseY, partialTick);
        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        renderPreview(graphics);
    }

    private void renderPreview(GuiGraphicsExtractor graphics) {
        graphics.fill(previewX, previewY, previewX + previewWidth, previewY + previewHeight, PANEL_FILL);
        drawOutline(graphics, previewX, previewY, previewWidth, previewHeight, PANEL_BORDER);

        if (previewTask != null && previewTask.isRunning()) {
            drawCentredLines(graphics,
                    Component.translatable("customworldgen.preview.generating"),
                    Component.literal(Math.round(previewTask.progress() * 100) + "%"));
            drawProgressBar(graphics, previewTask.progress());
            return;
        }
        if (previewTask != null && previewTask.error() != null) {
            previewError = previewTask.error();
            previewTask = null;
        }
        if (previewTask != null && previewTask.result() != null) {
            preview = previewTask.result();
            previewTask = null;
        }

        if (previewError != null) {
            drawCentredLines(graphics,
                    Component.translatable("customworldgen.preview.failed").withStyle(s -> s.withColor(0xFF6B6B)),
                    Component.literal(previewError));
            return;
        }
        if (preview == null) {
            drawCentredLines(graphics, Component.translatable("customworldgen.preview.empty"), null);
            return;
        }

        float spin = (System.currentTimeMillis() % (long) SPIN_PERIOD_MS) / SPIN_PERIOD_MS * 360.0f + spinOffset;
        previewRenderer.render(graphics, preview, previewX + 1, previewY + 1,
                previewWidth - 2, previewHeight - 2, spin, tilt);

        // Show where the patch was taken from when it is not the origin, so an End preview visibly
        // reports which part of the outer ring it sampled.
        Component caption = preview.originX() == 0 && preview.originZ() == 0
                ? Component.translatable("customworldgen.preview.seed", Long.toString(preview.seed()))
                : Component.translatable("customworldgen.preview.seed_at",
                        Long.toString(preview.seed()), preview.originX(), preview.originZ());
        graphics.text(font, caption, previewX + 4, previewY + previewHeight - 12, 0xFFC0C0C0, false);
    }


    /**
     * A one-pixel border drawn from four fills.
     *
     * <p>GuiGraphics has its own outline helper, but its name and signature move between versions;
     * fill does not, so this keeps the screen identical across branches.
     */
    private static void drawOutline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int colour) {
        graphics.fill(x, y, x + w, y + 1, colour);
        graphics.fill(x, y + h - 1, x + w, y + h, colour);
        graphics.fill(x, y + 1, x + 1, y + h - 1, colour);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    /** A bar under the progress text, so the generating state is unmistakable while it lasts. */
    private void drawProgressBar(GuiGraphicsExtractor graphics, float progress) {
        int barWidth = Math.min(previewWidth - 24, 120);
        int x = previewX + (previewWidth - barWidth) / 2;
        int y = previewY + previewHeight / 2 + 16;
        graphics.fill(x, y, x + barWidth, y + 4, 0xFF303038);
        graphics.fill(x, y, x + Math.round(barWidth * Math.max(0.0f, Math.min(1.0f, progress))), y + 4,
                0xFF7FBF7F);
    }

    private void drawCentredLines(GuiGraphicsExtractor graphics, Component first, Component second) {
        int centreX = previewX + previewWidth / 2;
        int centreY = previewY + previewHeight / 2;
        graphics.centeredText(font, first, centreX, centreY - (second == null ? 4 : 10), 0xFFFFFFFF);
        if (second != null) {
            graphics.centeredText(font, second, centreX, centreY + 2, 0xFFA0A0A0);
        }
    }

    private boolean overPreview(double mouseX, double mouseY) {
        return mouseX >= previewX && mouseX < previewX + previewWidth
                && mouseY >= previewY && mouseY < previewY + previewHeight;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Compared against the constant, not against zero: 26.3 renumbered the mouse buttons when it
        // moved to SDL, and left click became 1. Hardcoding zero silently disabled everything this
        // screen hit-tests by hand — the category tabs and dragging the preview — while vanilla's own
        // widgets carried on working, which made it look like a problem with the tabs themselves.
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && preview != null && overPreview(event.x(), event.y())) {
            draggingPreview = true;
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && tabColumn.mouseClicked(event.x(), event.y(), minecraft.getSoundManager())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tabColumn.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingPreview = false;
        tabColumn.mouseReleased();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (tabColumn.mouseDragged(event.x(), event.y())) {
            return true;
        }
        if (draggingPreview) {
            spinOffset += (float) dragX;
            tilt = (float) Math.max(-5.0, Math.min(85.0, tilt + dragY));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    private Component replacementSummary() {
        int count = activeRules().blocks.replacements.size();
        return count == 0
                ? Component.translatable("customworldgen.blocks.replacements.none")
                : Component.translatable("customworldgen.blocks.replacements.count", count);
    }

    // ----------------------------------------------------------------------------------------------
    // Rule list
    // ----------------------------------------------------------------------------------------------

    class RuleList extends ContainerObjectSelectionList<RuleList.RuleEntry> {

        private final int listWidth;

        RuleList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
            this.listWidth = width;
        }

        void reload(RuleCategory category, DimensionSlot slot) {
            clearEntries();
            for (RuleDef<?> def : RuleRegistry.forCategory(category, slot)) {
                if (def instanceof RuleDef.DoubleRule doubleRule) {
                    addEntry(new SliderEntry(doubleRule));
                } else if (def instanceof RuleDef.IntRule intRule) {
                    addEntry(new SliderEntry(intRule));
                } else if (def instanceof RuleDef.BoolRule boolRule) {
                    addEntry(new ToggleEntry(boolRule));
                } else if (def instanceof RuleDef.IdSetRule idSetRule) {
                    addEntry(new IdSetEntry(idSetRule));
                }
            }
            // Substitutions are pairs rather than a value, so they get their own editor rather
            // than a slider or a toggle.
            if (category == RuleCategory.BLOCKS) {
                addEntry(new ActionEntry(
                        () -> Component.translatable("customworldgen.rule.label",
                                Component.translatable("customworldgen.blocks.replacements"),
                                replacementSummary()),
                        button -> minecraft.setScreenAndShow(new BlockReplacementScreen(
                                RulesEditorScreen.this, activeRules(),
                                () -> button.setMessage(Component.translatable("customworldgen.rule.label",
                                        Component.translatable("customworldgen.blocks.replacements"),
                                        replacementSummary()))))));
            }
            setScrollAmount(0);
        }

        @Override
        public int getRowWidth() {
            return listWidth - 14;
        }

        @Override
        protected int scrollBarX() {
            return getX() + listWidth - 6;
        }

        abstract class RuleEntry extends ContainerObjectSelectionList.Entry<RuleEntry> {
            final List<AbstractWidget> widgets = new ArrayList<>();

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

        class SliderEntry extends RuleEntry {
            SliderEntry(RuleDef.DoubleRule rule) {
                RuleSlider slider = new RuleSlider(rule.toSliderValue(activeRules()),
                        () -> Component.translatable("customworldgen.rule.label",
                                rule.label(), rule.display(activeRules())),
                        value -> rule.setFromSlider(activeRules(), value));
                slider.setTooltip(Tooltip.create(rule.tooltip()));
                widgets.add(slider);
            }

            SliderEntry(RuleDef.IntRule rule) {
                RuleSlider slider = new RuleSlider(rule.toSliderValue(activeRules()),
                        () -> Component.translatable("customworldgen.rule.label",
                                rule.label(), rule.display(activeRules())),
                        value -> rule.setFromSlider(activeRules(), value));
                slider.setTooltip(Tooltip.create(rule.tooltip()));
                widgets.add(slider);
            }
        }

        class ToggleEntry extends RuleEntry {
            ToggleEntry(RuleDef.BoolRule rule) {
                Button button = Button.builder(toggleLabel(rule), b -> {
                    rule.toggle(activeRules());
                    b.setMessage(toggleLabel(rule));
                }).bounds(0, 0, 100, 20).build();
                button.setTooltip(Tooltip.create(rule.tooltip()));
                widgets.add(button);
            }

            private Component toggleLabel(RuleDef.BoolRule rule) {
                return Component.translatable("customworldgen.rule.label", rule.label(),
                        rule.get(activeRules()) ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            }
        }

        class ActionEntry extends RuleEntry {
            ActionEntry(java.util.function.Supplier<Component> label,
                        java.util.function.Consumer<Button> onPress) {
                Button button = Button.builder(label.get(), onPress::accept)
                        .bounds(0, 0, 100, 20).build();
                widgets.add(button);
            }
        }

        class IdSetEntry extends RuleEntry {
            IdSetEntry(RuleDef.IdSetRule rule) {
                Button button = Button.builder(setLabel(rule), b -> minecraft.setScreenAndShow(
                        new IdSelectionScreen(RulesEditorScreen.this, context, rule, activeRules(), () -> {
                            b.setMessage(setLabel(rule));
                        }))).bounds(0, 0, 100, 20).build();
                button.setTooltip(Tooltip.create(rule.tooltip()));
                widgets.add(button);
            }

            private Component setLabel(RuleDef.IdSetRule rule) {
                Set<String> disabled = rule.get(activeRules());
                Component count = disabled.isEmpty()
                        ? Component.translatable("customworldgen.idset.none")
                        : Component.translatable("customworldgen.idset.count", disabled.size());
                return Component.translatable("customworldgen.rule.label", rule.label(), count);
            }
        }
    }

    /** Slider bound to a rule; the label and the value live in the slider's own message. */
    private static class RuleSlider extends AbstractSliderButton {
        private final java.util.function.Supplier<Component> message;
        private final java.util.function.DoubleConsumer apply;

        RuleSlider(double initial, java.util.function.Supplier<Component> message,
                   java.util.function.DoubleConsumer apply) {
            super(0, 0, 100, 20, Component.empty(), initial);
            this.message = message;
            this.apply = apply;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(message.get());
        }

        @Override
        protected void applyValue() {
            apply.accept(value);
        }
    }
}
