package com.customworldgen.client.live;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.RuleCategory;
import com.customworldgen.rules.RuleDef;
import com.customworldgen.rules.RuleRegistry;
import com.customworldgen.rules.DimensionSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The in-game rules panel for the live world type.
 *
 * <p>Occupies the top third and leaves the rest of the view clear, so the world stays visible while
 * rules are changed. It is a screen rather than a HUD overlay because a screen is the only thing
 * Minecraft will route a cursor and clicks to; it does not pause, so the world keeps running
 * underneath, and it closes the moment the hold key is let go.
 *
 * <p>It edits whichever dimension the player is standing in. A tab per dimension would mean editing
 * terrain nobody is looking at, and the change only becomes visible where chunks are loaded.
 */
public class LiveEditorScreen extends Screen {

    private static final int PANEL_BORDER = 0xFF6E6E6E;
    private static final int PANEL_FILL = 0xC0101015;
    private static final int ROW_HEIGHT = 22;

    private final DimensionSlot slot;
    private final CustomRules working;
    private final Consumer<CustomRules> onApply;
    /**
     * Whether the keyboard could be read when the panel opened.
     *
     * <p>If it could, letting go is noticed by polling it. If it could not — the panel was opened from
     * the key mapping alone — polling would report "released" immediately and the panel would vanish
     * as fast as it appeared, so in that case it waits for the key-release event instead.
     */
    private final boolean pollKeyboard;

    private RuleCategory category = RuleCategory.TERRAIN;
    private RuleList list;
    private Button categoryButton;
    private boolean dirty;

    public LiveEditorScreen(DimensionSlot slot, CustomRules current, boolean pollKeyboard,
                            Consumer<CustomRules> onApply) {
        super(Component.translatable("customworldgen.live.title"));
        this.slot = slot;
        this.working = current.copy();
        this.pollKeyboard = pollKeyboard;
        this.onApply = onApply;
    }

    /** Three quarters of the view: it is only on screen while the key is held. */
    private int panelHeight() {
        return Math.max(100, height * 3 / 4);
    }

    private int titleY() {
        return 8;
    }

    private int navY() {
        return titleY() + 14;
    }

    @Override
    protected void init() {
        int panelBottom = panelHeight();

        // The title gets a row to itself. Sharing one with the category buttons meant the centred
        // text ran straight through them on anything but a very wide window.
        int nav = navY();
        int arrow = 20;
        int categoryWidth = Math.min(180, Math.max(90, width - 2 * (8 + arrow + 4) - 16));
        int categoryX = 8 + arrow + 4;

        addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleCategory(-1))
                .bounds(8, nav, arrow, 20).build());
        categoryButton = addRenderableWidget(Button.builder(categoryLabel(), b -> cycleCategory(1))
                .bounds(categoryX, nav, categoryWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleCategory(1))
                .bounds(categoryX + categoryWidth + 4, nav, arrow, 20).build());

        int listTop = nav + 26;
        this.list = new RuleList(minecraft, Math.min(420, width - 16), panelBottom - listTop - 6,
                listTop, ROW_HEIGHT);
        this.list.setX(8);
        this.list.reload();
        addWidget(list);
    }

    private Component categoryLabel() {
        return Component.translatable(category.titleKey());
    }

    private void cycleCategory(int direction) {
        RuleCategory[] values = RuleCategory.values();
        int next = (category.ordinal() + direction + values.length) % values.length;
        category = values[next];
        categoryButton.setMessage(categoryLabel());
        list.reload();
    }

    /**
     * Rules are written into the scratch copy as a slider moves, but the world is only told once the
     * mouse is let go — regenerating chunks on every pixel of a drag would be unusable.
     */
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = super.mouseReleased(event);
        if (dirty) {
            dirty = false;
            onApply.accept(working.copy());
        }
        return handled;
    }

    @Override
    public void tick() {
        if (pollKeyboard && !LiveEditorKeys.keyboardDown()) {
            onClose();
        }
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (LiveEditorKeys.matches(event.input())) {
            onClose();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Deliberately not calling super: it would draw the menu background, which blurs the whole
        // view. Only the panel is drawn, and its widgets are extracted by hand.
        int bottom = panelHeight();
        graphics.fill(0, 0, width, bottom, PANEL_FILL);
        graphics.fill(0, bottom - 1, width, bottom, PANEL_BORDER);

        graphics.centeredText(font, Component.translatable("customworldgen.live.editing",
                Component.translatable(slot.titleKey())), width / 2, titleY(), 0xFFFFFFFF);

        list.extractRenderState(graphics, mouseX, mouseY, partialTick);
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget) {
                widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }
    }

    private class RuleList extends ContainerObjectSelectionList<RuleList.RuleEntry> {

        private final int listWidth;

        RuleList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
            this.listWidth = width;
        }

        void reload() {
            clearEntries();
            for (RuleDef<?> def : RuleRegistry.forCategory(category, slot)) {
                if (def instanceof RuleDef.DoubleRule doubleRule) {
                    addEntry(new SliderEntry(doubleRule));
                } else if (def instanceof RuleDef.IntRule intRule) {
                    addEntry(new SliderEntry(intRule));
                } else if (def instanceof RuleDef.BoolRule boolRule) {
                    addEntry(new ToggleEntry(boolRule));
                }
                // Id sets and block substitutions open screens of their own, which would fight the
                // hold-to-edit key, so they stay in the creation-time editor.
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
                AbstractWidget widget = widgets.get(0);
                widget.setX(getContentX());
                widget.setY(getContentY());
                widget.setWidth(getContentWidth());
                widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }

        class SliderEntry extends RuleEntry {
            SliderEntry(RuleDef.DoubleRule rule) {
                widgets.add(new RuleSlider(rule.toSliderValue(working),
                        () -> Component.translatable("customworldgen.rule.label",
                                rule.label(), rule.display(working)),
                        value -> {
                            rule.setFromSlider(working, value);
                            dirty = true;
                        }));
            }

            SliderEntry(RuleDef.IntRule rule) {
                widgets.add(new RuleSlider(rule.toSliderValue(working),
                        () -> Component.translatable("customworldgen.rule.label",
                                rule.label(), rule.display(working)),
                        value -> {
                            rule.setFromSlider(working, value);
                            dirty = true;
                        }));
            }
        }

        class ToggleEntry extends RuleEntry {
            ToggleEntry(RuleDef.BoolRule rule) {
                Button button = Button.builder(toggleLabel(rule), b -> {
                    rule.toggle(working);
                    b.setMessage(toggleLabel(rule));
                    // A toggle has no drag to finish, so it takes effect at once.
                    onApply.accept(working.copy());
                }).bounds(0, 0, 100, 20).build();
                widgets.add(button);
            }

            private Component toggleLabel(RuleDef.BoolRule rule) {
                return Component.translatable("customworldgen.rule.label", rule.label(),
                        rule.get(working) ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            }
        }
    }

    /**
     * A slider that shows its rule and value.
     *
     * <p>A named class rather than an anonymous one because the label has to be set during
     * construction: {@code AbstractSliderButton} does not call {@code updateMessage} itself, so an
     * anonymous subclass with no constructor body renders permanently blank.
     */
    static class RuleSlider extends AbstractSliderButton {

        private final java.util.function.Supplier<Component> label;
        private final java.util.function.DoubleConsumer apply;

        RuleSlider(double initial, java.util.function.Supplier<Component> label,
                   java.util.function.DoubleConsumer apply) {
            super(0, 0, 100, 20, Component.empty(), initial);
            this.label = label;
            this.apply = apply;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            // Called once from the constructor, before the field is assigned on that path.
            if (label != null) {
                setMessage(label.get());
            }
        }

        @Override
        protected void applyValue() {
            apply.accept(value);
        }

        /** Moves the slider as a drag would. Package-private so the label behaviour can be tested. */
        void moveTo(double newValue) {
            setValue(newValue);
        }
    }
}
