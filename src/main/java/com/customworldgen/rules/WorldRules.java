package com.customworldgen.rules;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * One {@link CustomRules} per dimension — what a whole world's generation is configured with.
 *
 * <p>{@code CustomRules} deliberately stays the per-dimension unit rather than growing dimension
 * awareness itself: each dimension gets its own generator carrying its own rules, so nothing about
 * how rules are stored in a world had to change to support the Nether and the End.
 */
public class WorldRules {

    /** 2 added the Nether and the End; version 1 files hold overworld rules at the top level. */
    public static final int FORMAT_VERSION = 2;

    /**
     * The current shape. {@code overworld} is deliberately <em>required</em>: it is what tells this
     * codec apart from a version 1 file, which has no dimension keys at all. Were it optional, a
     * legacy file would parse "successfully" into an all-defaults rule set and silently discard
     * everything the user had configured.
     */
    private static final Codec<WorldRules> MODERN = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("format_version", FORMAT_VERSION).forGetter(r -> r.formatVersion),
            Codec.STRING.optionalFieldOf("name", "Custom").forGetter(r -> r.name),
            CustomRules.CODEC.fieldOf("overworld").forGetter(r -> r.get(DimensionSlot.OVERWORLD)),
            CustomRules.CODEC.optionalFieldOf("nether", CustomRules.defaultsFor(DimensionSlot.NETHER))
                    .forGetter(r -> r.get(DimensionSlot.NETHER)),
            CustomRules.CODEC.optionalFieldOf("end", CustomRules.defaultsFor(DimensionSlot.END))
                    .forGetter(r -> r.get(DimensionSlot.END))
    ).apply(i, WorldRules::new));

    /** Falls back to reading a version 1 file, treating its rules as the overworld's. */
    public static final Codec<WorldRules> CODEC = Codec.either(MODERN, CustomRules.CODEC)
            .xmap(either -> either.map(java.util.function.Function.identity(), WorldRules::fromLegacy),
                    Either::left);

    public int formatVersion;
    public String name;
    private final Map<DimensionSlot, CustomRules> byDimension = new EnumMap<>(DimensionSlot.class);

    public WorldRules(int formatVersion, String name, CustomRules overworld, CustomRules nether, CustomRules end) {
        this.formatVersion = formatVersion;
        this.name = name;
        byDimension.put(DimensionSlot.OVERWORLD, overworld);
        byDimension.put(DimensionSlot.NETHER, nether);
        byDimension.put(DimensionSlot.END, end);
    }

    public WorldRules() {
        this(FORMAT_VERSION, "Custom",
                CustomRules.defaultsFor(DimensionSlot.OVERWORLD),
                CustomRules.defaultsFor(DimensionSlot.NETHER),
                CustomRules.defaultsFor(DimensionSlot.END));
    }

    public static WorldRules defaults() {
        return new WorldRules();
    }

    private static WorldRules fromLegacy(CustomRules overworld) {
        // The other two dimensions get their own vanilla defaults, not blank ones — a plain
        // CustomRules carries the overworld's sea level, which would flood the End on import.
        return new WorldRules(FORMAT_VERSION, overworld.name, overworld,
                CustomRules.defaultsFor(DimensionSlot.NETHER),
                CustomRules.defaultsFor(DimensionSlot.END));
    }

    public CustomRules get(DimensionSlot slot) {
        return byDimension.get(slot);
    }

    public void set(DimensionSlot slot, CustomRules rules) {
        byDimension.put(slot, rules);
    }

    public WorldRules copy() {
        return new WorldRules(formatVersion, name,
                get(DimensionSlot.OVERWORLD).copy(),
                get(DimensionSlot.NETHER).copy(),
                get(DimensionSlot.END).copy());
    }

    public WorldRules sanitised() {
        byDimension.values().forEach(CustomRules::sanitised);
        return this;
    }

    /** True when this dimension is left exactly as vanilla, so its generator can be left alone. */
    public boolean isDefault(DimensionSlot slot) {
        return get(slot).equals(CustomRules.defaultsFor(slot));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorldRules other)) return false;
        return Objects.equals(name, other.name) && byDimension.equals(other.byDimension);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, byDimension);
    }
}
