package com.customworldgen.rules;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Describes one editable rule: where it lives in {@link CustomRules}, how it is labelled, and what
 * range it accepts.
 *
 * <p>The editor screen is built by walking {@link RuleRegistry}, so adding a rule is a one-line
 * change here rather than new widget code — which is what keeps "basically every rule" tractable.
 */
public abstract class RuleDef<T> {

    public final String id;
    public final RuleCategory category;
    private Set<DimensionSlot> dimensions = EnumSet.allOf(DimensionSlot.class);

    protected RuleDef(String id, RuleCategory category) {
        this.id = id;
        this.category = category;
    }

    /**
     * Restricts a rule to the dimensions whose content it actually governs.
     *
     * <p>Each dimension generates genuinely different things — the End has no grass, flowers or
     * iron; the Nether has fungi and quartz instead of trees and coal — so a rule is only offered
     * where it does something. A slider that silently has no effect is worse than no slider.
     */
    public RuleDef<T> only(DimensionSlot... slots) {
        this.dimensions = EnumSet.copyOf(List.of(slots));
        return this;
    }

    public boolean appliesTo(DimensionSlot slot) {
        return dimensions.contains(slot);
    }

    public Component label() {
        return Component.translatable("customworldgen.rule." + id);
    }

    public Component tooltip() {
        return Component.translatable("customworldgen.rule." + id + ".tooltip");
    }

    public abstract T get(CustomRules rules);

    public abstract void set(CustomRules rules, T value);

    public abstract T defaultValue();

    /** Forces the stored value back into a legal range; called after loading untrusted files. */
    public abstract void clamp(CustomRules rules);

    public boolean isDefault(CustomRules rules) {
        return get(rules).equals(defaultValue());
    }

    public void reset(CustomRules rules) {
        set(rules, defaultValue());
    }

    // ------------------------------------------------------------------------------------------

    /** A continuous value rendered as a slider. */
    public static final class DoubleRule extends RuleDef<Double> {
        public final double min, max, step, def;
        private final Function<CustomRules, Double> getter;
        private final BiConsumer<CustomRules, Double> setter;
        private final Format format;

        public DoubleRule(String id, RuleCategory category, double min, double max, double step,
                          double def, Format format,
                          Function<CustomRules, Double> getter, BiConsumer<CustomRules, Double> setter) {
            super(id, category);
            this.min = min;
            this.max = max;
            this.step = step;
            this.def = def;
            this.format = format;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public Double get(CustomRules rules) {
            return getter.apply(rules);
        }

        @Override
        public void set(CustomRules rules, Double value) {
            setter.accept(rules, snap(Mth.clamp(value, min, max)));
        }

        @Override
        public Double defaultValue() {
            return def;
        }

        @Override
        public void clamp(CustomRules rules) {
            setter.accept(rules, snap(Mth.clamp(getter.apply(rules), min, max)));
        }

        private double snap(double v) {
            return step <= 0 ? v : Math.round(v / step) * step;
        }

        /** Slider position in 0..1 for the current value. */
        public double toSliderValue(CustomRules rules) {
            return max == min ? 0 : (get(rules) - min) / (max - min);
        }

        public void setFromSlider(CustomRules rules, double sliderValue) {
            set(rules, min + sliderValue * (max - min));
        }

        public Component display(CustomRules rules) {
            return format.apply(get(rules));
        }

        /** How the number reads next to the label. */
        public enum Format {
            /** "1.00x" — a scaling factor applied to a vanilla rate. */
            MULTIPLIER,
            /** "+0.25" — a signed offset around zero. */
            OFFSET,
            /** "125%" — a plain percentage. */
            PERCENT;

            Component apply(double v) {
                return switch (this) {
                    case MULTIPLIER -> Component.literal(String.format("%.2fx", v));
                    case OFFSET -> Component.literal(String.format("%+.2f", v));
                    case PERCENT -> Component.literal(Math.round(v * 100) + "%");
                };
            }
        }
    }

    /** A whole-number value rendered as a slider. */
    public static final class IntRule extends RuleDef<Integer> {
        public final int min, max, def;
        private final Function<CustomRules, Integer> getter;
        private final BiConsumer<CustomRules, Integer> setter;

        public IntRule(String id, RuleCategory category, int min, int max, int def,
                       Function<CustomRules, Integer> getter, BiConsumer<CustomRules, Integer> setter) {
            super(id, category);
            this.min = min;
            this.max = max;
            this.def = def;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public Integer get(CustomRules rules) {
            return getter.apply(rules);
        }

        @Override
        public void set(CustomRules rules, Integer value) {
            setter.accept(rules, Mth.clamp(value, min, max));
        }

        @Override
        public Integer defaultValue() {
            return def;
        }

        @Override
        public void clamp(CustomRules rules) {
            setter.accept(rules, Mth.clamp(getter.apply(rules), min, max));
        }

        public double toSliderValue(CustomRules rules) {
            return max == min ? 0 : (double) (get(rules) - min) / (max - min);
        }

        public void setFromSlider(CustomRules rules, double sliderValue) {
            set(rules, (int) Math.round(min + sliderValue * (max - min)));
        }

        public Component display(CustomRules rules) {
            return Component.literal(String.valueOf(get(rules)));
        }
    }

    /** An on/off value rendered as a toggle. */
    public static final class BoolRule extends RuleDef<Boolean> {
        public final boolean def;
        private final Function<CustomRules, Boolean> getter;
        private final BiConsumer<CustomRules, Boolean> setter;

        public BoolRule(String id, RuleCategory category, boolean def,
                        Function<CustomRules, Boolean> getter, BiConsumer<CustomRules, Boolean> setter) {
            super(id, category);
            this.def = def;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public Boolean get(CustomRules rules) {
            return getter.apply(rules);
        }

        @Override
        public void set(CustomRules rules, Boolean value) {
            setter.accept(rules, value);
        }

        @Override
        public Boolean defaultValue() {
            return def;
        }

        @Override
        public void clamp(CustomRules rules) {
            // Nothing to clamp — a boolean is always in range.
        }

        public void toggle(CustomRules rules) {
            set(rules, !get(rules));
        }
    }

    /**
     * A set of registry ids the user has switched off, rendered as a searchable picker.
     *
     * <p>The candidate list is read from the live registry rather than hardcoded, so modded biomes
     * and structure sets show up automatically and the rule survives version changes.
     */
    public static final class IdSetRule extends RuleDef<Set<String>> {
        public final ResourceKey<? extends net.minecraft.core.Registry<?>> registry;
        private final Function<CustomRules, Set<String>> getter;
        private final BiConsumer<CustomRules, Set<String>> setter;

        public IdSetRule(String id, RuleCategory category,
                         ResourceKey<? extends net.minecraft.core.Registry<?>> registry,
                         Function<CustomRules, Set<String>> getter,
                         BiConsumer<CustomRules, Set<String>> setter) {
            super(id, category);
            this.registry = registry;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public Set<String> get(CustomRules rules) {
            return getter.apply(rules);
        }

        @Override
        public void set(CustomRules rules, Set<String> value) {
            setter.accept(rules, value);
        }

        @Override
        public Set<String> defaultValue() {
            return Set.of();
        }

        @Override
        public void clamp(CustomRules rules) {
            // Unknown ids are simply ignored at generation time, so nothing to drop here: keeping
            // them means a settings file still works after re-enabling the mod that added them.
        }

        public static IdSetRule biomes(String id, RuleCategory category,
                                       Function<CustomRules, Set<String>> getter,
                                       BiConsumer<CustomRules, Set<String>> setter) {
            return new IdSetRule(id, category, Registries.BIOME, getter, setter);
        }

        public static IdSetRule blocks(String id, RuleCategory category,
                                       Function<CustomRules, Set<String>> getter,
                                       BiConsumer<CustomRules, Set<String>> setter) {
            return new IdSetRule(id, category, Registries.BLOCK, getter, setter);
        }

        public static IdSetRule structureSets(String id, RuleCategory category,
                                              Function<CustomRules, Set<String>> getter,
                                              BiConsumer<CustomRules, Set<String>> setter) {
            return new IdSetRule(id, category, Registries.STRUCTURE_SET, getter, setter);
        }
    }
}
