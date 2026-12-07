package com.customworldgen.client.gui;

import com.customworldgen.rules.RuleCategory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.customworldgen.CustomWorldGen.LOGGER;

/**
 * The category tabs down the left edge of the editor, as a scrolling column.
 *
 * <p>Plain buttons in a fixed column overflowed into the footer once there were eight categories,
 * which put Features and Blocks on top of Import and Cancel. Scrolling keeps the column inside its
 * own area no matter how many categories exist.
 *
 * <p>Deliberately not built on {@code AbstractSelectionList}: that would be the obvious choice, but
 * its row geometry is derived from the list's centre, so placing rows hard against the left edge
 * fights the built-in hit test, and the scrollbar hook has been renamed more than once between 1.20
 * and 26.x. Drawing and hit-testing here instead keeps this to the handful of GUI calls that have
 * not changed shape across any of the supported versions.
 *
 * <p>The buttons are intentionally not registered with the screen. Registering them would let the
 * screen dispatch clicks using each button's current position, and a button scrolled out of view
 * still sits at real coordinates — over the footer, in the worst case — so clicks meant for Cancel
 * would land on a hidden tab.
 */
public final class TabColumn {

    private static final int BUTTON_HEIGHT = 20;
    private static final int SPACING = 22;
    private static final int BAR_WIDTH = 4;
    private static final int BAR_GAP = 2;
    private static final int BAR_TRACK = 0x80000000;
    private static final int BAR_THUMB = 0xFF8B8B8B;
    private static final int BAR_THUMB_HIGHLIGHT = 0xFFC6C6C6;

    private final List<Button> buttons = new ArrayList<>();
    private final List<RuleCategory> values = new ArrayList<>();
    private final Consumer<RuleCategory> onSelect;
    private final int buttonWidth;

    private int x;
    private int y;
    private int width;
    private int height;
    private int scroll;
    private boolean draggingBar;

    public TabColumn(int buttonWidth, Consumer<RuleCategory> onSelect) {
        this.buttonWidth = buttonWidth;
        this.onSelect = onSelect;
    }

    /** Rebuilds the column. Called from {@code init}, so it has to survive a resize. */
    public void layout(int x, int y, int width, int height, RuleCategory selected) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = Math.max(height, SPACING);

        buttons.clear();
        values.clear();
        for (RuleCategory value : RuleCategory.values()) {
            Button button = Button.builder(Component.translatable(value.titleKey()), b -> onSelect.accept(value))
                    .bounds(x, y, buttonWidth, BUTTON_HEIGHT)
                    .build();
            buttons.add(button);
            values.add(value);
        }
        setSelected(selected);
        clampScroll();
    }

    /** Greys out the tab already being shown, matching how the dimension tabs read. */
    public void setSelected(RuleCategory selected) {
        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).active = values.get(i) != selected;
        }
    }

    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        clampScroll();
        boolean inside = isInside(mouseX, mouseY);

        graphics.enableScissor(x, y, x + width, y + height);
        for (int i = 0; i < buttons.size(); i++) {
            Button button = buttons.get(i);
            button.setX(x);
            button.setY(y + i * SPACING - scroll);
            // Hovering is resolved against the clipped column, so a tab scrolled under the footer
            // never lights up because the pointer happens to be over Cancel.
            button.extractRenderState(graphics, inside ? mouseX : Integer.MIN_VALUE, inside ? mouseY : Integer.MIN_VALUE,
                    partialTick);
        }
        graphics.disableScissor();

        renderScrollBar(graphics);
    }

    private void renderScrollBar(GuiGraphicsExtractor graphics) {
        int max = maxScroll();
        if (max <= 0) {
            return;
        }
        int barX = x + buttonWidth + BAR_GAP;
        int content = contentHeight();
        int thumbHeight = Math.max(12, height * height / content);
        int thumbY = y + (int) ((long) (height - thumbHeight) * scroll / max);

        graphics.fill(barX, y, barX + BAR_WIDTH, y + height, BAR_TRACK);
        graphics.fill(barX, thumbY, barX + BAR_WIDTH, thumbY + thumbHeight, BAR_THUMB);
        graphics.fill(barX, thumbY, barX + BAR_WIDTH - 1, thumbY + thumbHeight - 1, BAR_THUMB_HIGHLIGHT);
    }

    /**
     * Returns true when the click belongs to the column, which includes empty space inside it — the
     * column sits over nothing else, and swallowing keeps a stray click from reaching the rule list.
     */
    public boolean mouseClicked(double mouseX, double mouseY, SoundManager sounds) {
        // Logged because the column hit-tests itself: if a click never arrives, or arrives in a
        // different coordinate space than the panel was laid out in, nothing else would show it.
        // Clicks in an editor are rare enough that one line each costs nothing.
        LOGGER.info("Category column click at {},{} — panel x {}..{}, y {}..{}, scroll {}",
                mouseX, mouseY, x, x + width, y, y + height, scroll);

        if (!isInside(mouseX, mouseY)) {
            return false;
        }
        if (maxScroll() > 0 && mouseX >= x + buttonWidth + BAR_GAP) {
            draggingBar = true;
            dragTo(mouseY);
            return true;
        }
        if (mouseX < x + buttonWidth) {
            for (int i = 0; i < buttons.size(); i++) {
                int top = y + i * SPACING - scroll;
                if (mouseY >= top && mouseY < top + BUTTON_HEIGHT) {
                    Button button = buttons.get(i);
                    LOGGER.info("Category column row {} is {} ({})", i, values.get(i),
                            button.active ? "selectable" : "already shown");
                    if (button.active) {
                        if (sounds != null) {
                            button.playDownSound(sounds);
                        }
                        onSelect.accept(values.get(i));
                    }
                    return true;
                }
            }
        }
        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY) {
        if (!draggingBar) {
            return false;
        }
        dragTo(mouseY);
        return true;
    }

    public void mouseReleased() {
        draggingBar = false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!isInside(mouseX, mouseY) || maxScroll() <= 0) {
            return false;
        }
        scroll -= (int) (amount * SPACING);
        clampScroll();
        return true;
    }

    private void dragTo(double mouseY) {
        int max = maxScroll();
        if (max <= 0) {
            return;
        }
        int thumbHeight = Math.max(12, height * height / contentHeight());
        double travel = Math.max(1, height - thumbHeight);
        double offset = mouseY - y - thumbHeight / 2.0;
        scroll = (int) Math.round(offset / travel * max);
        clampScroll();
    }

    private boolean isInside(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private int contentHeight() {
        return Math.max(1, buttons.size() * SPACING - (SPACING - BUTTON_HEIGHT));
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() - height);
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }
}
