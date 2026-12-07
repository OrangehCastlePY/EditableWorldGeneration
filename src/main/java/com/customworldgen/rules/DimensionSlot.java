package com.customworldgen.rules;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import org.jetbrains.annotations.Nullable;

/** The three vanilla dimensions the editor can configure, in tab order. */
public enum DimensionSlot {
    OVERWORLD("overworld", LevelStem.OVERWORLD),
    NETHER("nether", LevelStem.NETHER),
    END("end", LevelStem.END);

    private final String id;
    private final ResourceKey<LevelStem> stem;

    DimensionSlot(String id, ResourceKey<LevelStem> stem) {
        this.id = id;
        this.stem = stem;
    }

    public String id() {
        return id;
    }

    /** The level stem this slot edits, used to swap that dimension's generator. */
    public ResourceKey<LevelStem> stem() {
        return stem;
    }

    /** The running dimension this slot configures, for the in-game editor. */
    public ResourceKey<Level> levelKey() {
        return switch (this) {
            case OVERWORLD -> Level.OVERWORLD;
            case NETHER -> Level.NETHER;
            case END -> Level.END;
        };
    }

    /** The slot a running dimension belongs to, or null for one a datapack added. */
    @Nullable
    public static DimensionSlot forLevel(ResourceKey<Level> level) {
        for (DimensionSlot slot : values()) {
            if (slot.levelKey().equals(level)) {
                return slot;
            }
        }
        return null;
    }

    public String titleKey() {
        return "customworldgen.dimension." + id;
    }
}
