package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Applies rule changes to a running world, then brings the loaded chunks up to date.
 *
 * <p>Two mechanisms, because no single one can do the whole job.
 *
 * <p>Almost everything is genuinely unloaded and regenerated. Vanilla writes generated blocks through
 * a region built from the chunk system's own holders, so real generation cannot be run on a chunk
 * evicted by hand — it has to go through the normal load path. The way to get a chunk down that path
 * again is to stop keeping it loaded: the view distance is squeezed to its minimum, which unloads the
 * outer chunks through vanilla's own machinery, their saved data is erased, and then the view distance
 * grows back in rings of four so they regenerate from nothing. That yields real terrain — carvers,
 * aquifers, structures and features all included — with no loading screen.
 *
 * <p>Erasing has to wait until a chunk has actually gone, because unloading saves it on the way out;
 * erase too early and the old terrain is simply written back over the top.
 *
 * <p>The minimum view distance is two chunks, so the square immediately around each player never
 * unloads. Those few are rebuilt in place instead: their blocks are replaced against what is actually
 * in the chunk, and decoration is run again so the features come back. It is an approximation —
 * carvers do not re-run — but it is the only thing that can touch the chunk a player is standing in.
 *
 * <p>Sampling for that in-place pass runs off the server thread against the controller's own random
 * state, never the one the level is generating with, and the block writes are held to a slice of each
 * tick so the world keeps running smoothly.
 */
public final class LiveWorldController {

    /** Rings are four chunks wide, nearest first. */
    private static final int RING_STEP = 4;

    /** Chunks this close to a player cannot be unloaded, so they are rebuilt in place. */
    static final int CORE_RADIUS = 2;

    /** What the view distance is squeezed down to. Minecraft will not go below two. */
    static final int MIN_VIEW_DISTANCE = 2;

    /** Never wait forever for an unload or a reload; a stuck sweep must still let go. */
    private static final int MAX_WAIT_TICKS = 200;

    /** How much of a tick the rebuild may take. The rest of the server still has to run. */
    private static final long TICK_BUDGET_NANOS = 8_000_000L;

    /** Chunks sampled ahead of the writer, so the server thread rarely waits for one. */
    private static final int SAMPLES_AHEAD = 3;

    private static final Map<ServerLevel, LiveWorldController> ACTIVE = new ConcurrentHashMap<>();

    private final ServerLevel level;
    private final Queue<ChunkPos> pending = new ArrayDeque<>();
    private final Queue<Rebuilt> ready = new ConcurrentLinkedQueue<>();
    private final AtomicInteger inFlight = new AtomicInteger();

    private ChunkGenerator generator;
    private RandomState randomState;

    private Phase phase = Phase.IDLE;
    private final Set<ChunkPos> awaitingUnload = new LinkedHashSet<>();
    private final List<CompletableFuture<Void>> erasures = new ArrayList<>();
    private int savedViewDistance;
    private int grownTo;
    private int waited;

    /** Where the sweep is up to. */
    private enum Phase {
        IDLE,
        /** Waiting for the squeezed view distance to take effect and the outer chunks to go. */
        UNLOADING,
        /** Deleting the saved data of chunks that have gone, so they cannot come back unchanged. */
        ERASING,
        /** Letting the view distance back out a ring at a time; each ring regenerates as it arrives. */
        REGROWING,
        /** Rebuilding the few chunks around each player that never unloaded. */
        CORE
    }

    /** A chunk's new terrain, sampled off-thread and waiting to be written. */
    private record Rebuilt(ChunkPos pos, BlockState[] blocks, int minY, int height) {
        BlockState at(int x, int y, int z) {
            return blocks[((y - minY) * 16 + x) * 16 + z];
        }
    }

    private LiveWorldController(ServerLevel level) {
        this.level = level;
    }

    public static LiveWorldController of(ServerLevel level) {
        return ACTIVE.computeIfAbsent(level, LiveWorldController::new);
    }

    public static void forget(ServerLevel level) {
        ACTIVE.remove(level);
    }

    /** Ticks only levels that have actually been edited, so untouched worlds cost nothing. */
    public static void tickLevel(ServerLevel level) {
        LiveWorldController controller = ACTIVE.get(level);
        if (controller != null) {
            controller.tick();
        }
    }

    /** Dropped wholesale when the server stops, so a closed world is not held in memory. */
    public static void clearAll() {
        ACTIVE.clear();
    }

    /** True when this level was created from the live world type. */
    public static boolean isLive(ServerLevel level) {
        return level.getChunkSource().getGenerator() instanceof CustomChunkGenerator custom
                && custom.rules().live;
    }

    /**
     * Swaps in the new rules and queues the loaded chunks, nearest ring first.
     *
     * <p>Must run on the server thread: it replaces state the chunk system reads.
     */
    public void apply(CustomRules rules) {
        RegistryAccess registries = level.getServer().registryAccess();
        ChunkGenerator existing = level.getChunkSource().getGenerator();

        CustomRules applied = rules.copy();
        // The flag is what keeps the editor available; losing it would strand the world.
        applied.live = true;

        ChunkGenerator replacement = CustomChunkGenerator.from(registries, existing, applied);
        RandomState newRandomState = randomStateFor(registries, replacement);
        if (newRandomState == null) {
            return;
        }
        HolderLookup<StructureSet> structureSets = registries.lookupOrThrow(Registries.STRUCTURE_SET);
        ChunkGeneratorStructureState structureState =
                replacement.createState(structureSets, newRandomState, level.getSeed());

        this.generator = replacement;
        this.randomState = newRandomState;

        ((LiveWorldGen) level.getChunkSource().chunkMap)
                .customworldgen$swapGeneration(replacement, newRandomState, structureState);

        // A sweep already under way is abandoned: its samples describe terrain that is now out of date.
        ready.clear();
        pending.clear();

        // A sweep already under way is abandoned, and the view distance it squeezed is handed back
        // first so this one starts from a known state rather than compounding it.
        if (phase != Phase.IDLE) {
            restoreViewDistance();
        }
        savedViewDistance = Math.max(MIN_VIEW_DISTANCE,
                level.getServer().getPlayerList().getViewDistance());

        // Nearest first, as asked: the square around the player cannot be unloaded, so it is rebuilt
        // in place straight away and the squeeze follows for everything beyond it.
        queueCore();
        phase = Phase.CORE;
        waited = 0;
    }

    /**
     * Snapshots what is loaded, then squeezes the view distance so the outer chunks unload.
     *
     * <p>The snapshot is taken now because once the view distance drops there is no longer any record
     * of which chunks were on screen, and those are exactly the ones whose data has to be erased.
     */
    private void beginSqueeze() {
        awaitingUnload.clear();
        erasures.clear();
        waited = 0;

        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            finish();
            return;
        }
        List<ChunkPos> centres = players.stream().map(ServerPlayer::chunkPosition).toList();

        for (ChunkPos pos : ringOrder(centres, savedViewDistance, RING_STEP)) {
            if (withinCore(centres, pos)) {
                continue;
            }
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) {
                awaitingUnload.add(pos);
            }
        }

        grownTo = MIN_VIEW_DISTANCE;
        level.getServer().getPlayerList().setViewDistance(MIN_VIEW_DISTANCE);
        phase = Phase.UNLOADING;
    }

    static boolean withinCore(List<ChunkPos> centres, ChunkPos pos) {
        for (ChunkPos centre : centres) {
            if (centre.getChessboardDistance(pos) <= CORE_RADIUS) {
                return true;
            }
        }
        return false;
    }

    /** Ends the sweep, always handing the view distance back. */
    private void finish() {
        restoreViewDistance();
        awaitingUnload.clear();
        erasures.clear();
        pending.clear();
        ready.clear();
        phase = Phase.IDLE;
    }

    private void restoreViewDistance() {
        if (savedViewDistance >= MIN_VIEW_DISTANCE) {
            level.getServer().getPlayerList().setViewDistance(savedViewDistance);
        }
    }

    /**
     * A private random state for sampling, rather than the level's.
     *
     * <p>Two states built from the same seed and settings produce the same terrain, so this is exact —
     * and it keeps the sampling thread off the caches the server generates chunks with.
     */
    private RandomState randomStateFor(RegistryAccess registries, ChunkGenerator candidate) {
        if (!(candidate instanceof NoiseBasedChunkGenerator noise)) {
            // A datapack could replace a dimension with something that is not noise-based; there is
            // nothing to sample, so the rebuild is skipped rather than guessed at.
            return null;
        }
        Holder<NoiseGeneratorSettings> settings = noise.generatorSettings();
        return RandomState.create(registries.lookupOrThrow(Registries.NOISE), level.getSeed(),
                settings.value());
    }

    /**
     * The order chunks are rebuilt in: everything within one ring of a player, then the next ring out,
     * and so on to the view distance.
     *
     * <p>Kept free of the level so the ordering can be tested on its own — it is the part of the sweep
     * that is actually specified, and getting it wrong would show up as the change appearing somewhere
     * other than where the player is looking.
     */
    static List<ChunkPos> ringOrder(List<ChunkPos> centres, int viewDistance, int ringStep) {
        int reach = Math.max(ringStep, viewDistance);
        // A LinkedHashSet keeps the ring order while dropping the overlap between rings, and between
        // players standing near each other.
        Set<ChunkPos> queued = new LinkedHashSet<>();

        for (int radius = ringStep; ; radius += ringStep) {
            int capped = Math.min(radius, reach);
            for (ChunkPos centre : centres) {
                for (int dx = -capped; dx <= capped; dx++) {
                    for (int dz = -capped; dz <= capped; dz++) {
                        ChunkPos pos = new ChunkPos(centre.x() + dx, centre.z() + dz);
                        if (centre.getChessboardDistance(pos) <= capped) {
                            queued.add(pos);
                        }
                    }
                }
            }
            if (capped >= reach) {
                break;
            }
        }
        return List.copyOf(queued);
    }

    /** Called once per level tick; does nothing unless a sweep is in flight. */
    public void tick() {
        if (generator == null || phase == Phase.IDLE) {
            return;
        }
        if (level.players().isEmpty()) {
            // Nobody left to regenerate around, and leaving the view distance squeezed would quietly
            // shrink the world for whoever joins next.
            finish();
            return;
        }
        waited++;
        switch (phase) {
            case UNLOADING -> tickUnloading();
            case ERASING -> tickErasing();
            case REGROWING -> tickRegrowing();
            case CORE -> tickCore();
            default -> {
            }
        }
    }

    /** Unloading is asynchronous, so this waits for the chunks to actually go before erasing them. */
    private void tickUnloading() {
        awaitingUnload.removeIf(pos -> {
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) {
                return false;
            }
            // Gone, and therefore already saved — now it is safe to erase. A null tag is how the
            // region storage is told to delete a chunk; the cast picks that overload over the
            // supplier one, which the literal null is equally valid for.
            erasures.add(level.getChunkSource().chunkMap.write(pos, (CompoundTag) null));
            return true;
        });
        if (awaitingUnload.isEmpty() || waited > MAX_WAIT_TICKS) {
            // Anything still loaded after the wait is left alone rather than erased underneath the
            // chunk system, and will be picked up by the in-place pass if it is near a player.
            awaitingUnload.clear();
            phase = Phase.ERASING;
            waited = 0;
        }
    }

    /**
     * Waits for the deletions to reach disk.
     *
     * <p>Letting the view distance back out before then would race the writes: the chunk would be read
     * back before its data had gone and would return exactly as it was.
     */
    private void tickErasing() {
        boolean done = erasures.stream().allMatch(CompletableFuture::isDone);
        if (done || waited > MAX_WAIT_TICKS) {
            erasures.clear();
            phase = Phase.REGROWING;
            waited = 0;
        }
    }

    /** Lets the view distance out a ring at a time; each ring regenerates as it comes into range. */
    private void tickRegrowing() {
        if (grownTo >= savedViewDistance) {
            finish();
            return;
        }
        // One ring per tick reaches the full view distance quickly while still arriving in order;
        // vanilla spreads the generation itself across the ticks that follow.
        grownTo = Math.min(savedViewDistance, grownTo + RING_STEP);
        level.getServer().getPlayerList().setViewDistance(grownTo);
    }

    /** The square around each player never unloaded, so it is rebuilt in place. */
    private void tickCore() {
        startSampling();

        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        Rebuilt next;
        while (System.nanoTime() < deadline && (next = ready.poll()) != null) {
            write(next);
            startSampling();
        }
        if (pending.isEmpty() && ready.isEmpty() && inFlight.get() == 0) {
            beginSqueeze();
        }
    }

    private void queueCore() {
        pending.clear();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        List<ChunkPos> centres = players.stream().map(ServerPlayer::chunkPosition).toList();
        pending.addAll(ringOrder(centres, CORE_RADIUS, CORE_RADIUS));
    }

    private void startSampling() {
        while (inFlight.get() < SAMPLES_AHEAD && !pending.isEmpty()) {
            ChunkPos pos = pending.poll();
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) == null) {
                continue;
            }
            ChunkGenerator sampledWith = generator;
            RandomState sampledState = randomState;
            inFlight.incrementAndGet();
            net.minecraft.util.Util.backgroundExecutor().execute(() -> {
                try {
                    ready.add(sample(pos, sampledWith, sampledState));
                } catch (RuntimeException e) {
                    // A rebuild is cosmetic; a failure must not take the world down with it.
                    ready.add(new Rebuilt(pos, null, 0, 0));
                } finally {
                    inFlight.decrementAndGet();
                }
            });
        }
    }

    private Rebuilt sample(ChunkPos pos, ChunkGenerator with, RandomState state) {
        int minY = level.getMinY();
        int height = level.getHeight();
        BlockState[] blocks = new BlockState[16 * 16 * height];

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                NoiseColumn column = with.getBaseColumn(pos.getMinBlockX() + x, pos.getMinBlockZ() + z,
                        level, state);
                for (int y = 0; y < height; y++) {
                    blocks[(y * 16 + x) * 16 + z] = column.getBlock(minY + y);
                }
            }
        }
        return new Rebuilt(pos, blocks, minY, height);
    }

    private void write(Rebuilt rebuilt) {
        if (rebuilt.blocks() == null) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(rebuilt.pos().x(), rebuilt.pos().z());
        if (chunk == null) {
            return;
        }

        // Written straight into the sections: heightmaps, light and the client's copy are all rebuilt
        // below, so paying for them per block would be waste, and neighbour updates during a sweep
        // would knock over the very features that are about to be replaced.
        LevelChunkSection[] sections = chunk.getSections();
        boolean[] touched = new boolean[sections.length];
        boolean[] wasEmpty = new boolean[sections.length];
        for (int i = 0; i < sections.length; i++) {
            wasEmpty[i] = sections[i].hasOnlyAir();
        }
        int minY = rebuilt.minY();

        for (int y = minY; y < minY + rebuilt.height(); y++) {
            int index = chunk.getSectionIndex(y);
            if (index < 0 || index >= sections.length) {
                continue;
            }
            LevelChunkSection section = sections[index];
            int localY = y & 15;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockState target = rebuilt.at(x, y, z);
                    // Compared against what is really in the chunk, not against a guess at what used
                    // to generate there. That is what leaves nothing behind.
                    if (section.getBlockState(x, localY, z) != target) {
                        section.setBlockState(x, localY, z, target, false);
                        touched[index] = true;
                    }
                }
            }
        }

        ThreadedLevelLightEngine lighting = level.getChunkSource().getLightEngine();
        for (int i = 0; i < sections.length; i++) {
            if (!touched[i]) {
                continue;
            }
            sections[i].recalcBlockCounts();

            // The light engine keeps data only for sections that hold something, and writing into the
            // sections directly bypasses the notification that tells it when that changes. Skipping
            // this leaves it with light updates queued against a section it has no data layer for; it
            // dies on a null layer, light futures stop completing, and the chunk system waits on them
            // forever — the whole game hangs. Moving the land level is the surest way to trigger it,
            // since shifting terrain vertically empties and fills whole sections at once.
            boolean nowEmpty = sections[i].hasOnlyAir();
            if (nowEmpty != wasEmpty[i]) {
                lighting.updateSectionStatus(
                        SectionPos.of(rebuilt.pos().x(), chunk.getSectionYFromSectionIndex(i),
                                rebuilt.pos().z()),
                        nowEmpty);
            }
        }

        Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));

        // Decoration comes after the heightmaps, which is what features place against.
        try {
            generator.applyBiomeDecoration(level, chunk, level.structureManager());
        } catch (RuntimeException e) {
            // Features are the least predictable part of generation and the least important to get
            // right here; bare terrain is a better outcome than a broken world.
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
        chunk.markUnsaved();

        lighting.lightChunk(chunk, false).thenAcceptAsync(lit -> resend(rebuilt.pos(), chunk),
                level.getServer());
    }

    private void resend(ChunkPos pos, LevelChunk chunk) {
        ChunkMap chunkMap = level.getChunkSource().chunkMap;
        List<ServerPlayer> watching = chunkMap.getPlayers(pos, false);
        if (watching.isEmpty()) {
            return;
        }
        ClientboundLevelChunkWithLightPacket packet =
                new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        for (ServerPlayer player : watching) {
            player.connection.send(packet);
        }
    }
}
