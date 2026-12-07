package com.customworldgen.rules;

/** Editor tabs. Order here is the order the tabs appear in. */
public enum RuleCategory {
    TERRAIN("terrain"),
    CAVES("caves"),
    BIOMES("biomes"),
    VEGETATION("vegetation"),
    ORES("ores"),
    STRUCTURES("structures"),
    FEATURES("features"),
    BLOCKS("blocks");

    private final String id;

    RuleCategory(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String titleKey() {
        return "customworldgen.category." + id;
    }
}
