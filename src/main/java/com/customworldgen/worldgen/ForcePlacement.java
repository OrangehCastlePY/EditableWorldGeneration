package com.customworldgen.worldgen;

/**
 * Marks the stretch of generation where placement checks are ignored.
 *
 * <p>Set around decoration only, so the checks still apply everywhere else — a player planting a
 * sapling on stone is unaffected, and blocks placed at runtime behave normally.
 *
 * <p>The armed flag exists because the checks this gates are some of the hottest calls in the game.
 * Until a world actually asks for forced placement it stays false, and the guard is a single static
 * read rather than a thread-local lookup.
 */
public final class ForcePlacement {

    private static volatile boolean armed;
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();

    private ForcePlacement() {
    }

    /** Called when a generator is built with the rule on; never cleared, as it only gates a fast path. */
    public static void arm() {
        armed = true;
    }

    public static void push() {
        ACTIVE.set(Boolean.TRUE);
    }

    public static void pop() {
        ACTIVE.remove();
    }

    public static boolean active() {
        return armed && Boolean.TRUE.equals(ACTIVE.get());
    }
}
