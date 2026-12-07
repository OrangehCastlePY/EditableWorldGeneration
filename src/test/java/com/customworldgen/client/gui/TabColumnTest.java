package com.customworldgen.client.gui;

import com.customworldgen.rules.RuleCategory;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The category column draws and hit-tests its own buttons rather than registering them with the
 * screen, so nothing but this arithmetic decides which category a click selects. A mistake here is
 * invisible to a compile and presents as a tab that simply does nothing when clicked.
 */
class TabColumnTest {

    private static final int X = 8;
    private static final int Y = 46;
    private static final int WIDTH = 98;
    private static final int BUTTON_WIDTH = 92;
    private static final int HEIGHT = 200;
    private static final int SPACING = 22;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static TabColumn column(List<RuleCategory> chosen) {
        TabColumn column = new TabColumn(BUTTON_WIDTH, chosen::add);
        column.layout(X, Y, WIDTH, HEIGHT, RuleCategory.TERRAIN);
        return column;
    }

    @Test
    void clickingARowSelectsThatCategory() {
        List<RuleCategory> chosen = new ArrayList<>();
        TabColumn column = column(chosen);

        boolean handled = column.mouseClicked(X + 20, Y + SPACING + 5, null);

        assertTrue(handled, "the column should take the click");
        assertEquals(List.of(RuleCategory.CAVES), chosen);
    }

    /** Every row must be reachable, not just the first. */
    @Test
    void everyCategoryCanBeReached() {
        RuleCategory[] categories = RuleCategory.values();
        for (int i = 1; i < categories.length; i++) {
            List<RuleCategory> chosen = new ArrayList<>();
            column(chosen).mouseClicked(X + 20, Y + i * SPACING + 5, null);
            assertEquals(List.of(categories[i]), chosen,
                    "row " + i + " did not select " + categories[i]);
        }
    }

    /** The row already being shown is greyed out, so clicking it selects nothing. */
    @Test
    void clickingTheSelectedRowDoesNothing() {
        List<RuleCategory> chosen = new ArrayList<>();
        TabColumn column = column(chosen);

        assertTrue(column.mouseClicked(X + 20, Y + 5, null));
        assertEquals(List.of(), chosen);
    }

    /** A click outside the column belongs to whatever is underneath it. */
    @Test
    void clicksOutsideThePanelAreNotTaken() {
        List<RuleCategory> chosen = new ArrayList<>();
        TabColumn column = column(chosen);

        assertFalse(column.mouseClicked(X + WIDTH + 10, Y + SPACING + 5, null));
        assertFalse(column.mouseClicked(X + 20, Y - 5, null));
        assertEquals(List.of(), chosen);
    }
}
