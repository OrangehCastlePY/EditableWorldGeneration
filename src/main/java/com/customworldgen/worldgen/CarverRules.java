package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import org.jetbrains.annotations.Nullable;

/**
 * Makes the active rules visible to carver code for the duration of one carving pass.
 *
 * <p>Carvers are started from {@code ConfiguredWorldCarver}, which has no reference back to the
 * chunk generator, and worldgen runs chunks in parallel — so the rules ride along on the thread
 * doing the carving rather than in a shared field. Set and cleared around the vanilla call in
 * {@link CustomChunkGenerator#applyCarvers}, which bounds it to custom worlds only.
 */
public final class CarverRules {

    private static final ThreadLocal<CustomRules> CURRENT = new ThreadLocal<>();

    private CarverRules() {
    }

    public static void push(CustomRules rules) {
        CURRENT.set(rules);
    }

    public static void pop() {
        CURRENT.remove();
    }

    @Nullable
    public static CustomRules current() {
        return CURRENT.get();
    }
}
