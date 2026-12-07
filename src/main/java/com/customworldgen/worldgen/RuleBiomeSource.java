package com.customworldgen.worldgen;

import com.customworldgen.rules.CustomRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Wraps the vanilla biome source and applies the biome rules on top of it.
 *
 * <p>Rather than rebuilding the multi-noise parameter table — which would break the moment a mod
 * adds a biome — this filters the vanilla result: it stretches the lookup coordinates for biome
 * size, then remaps any biome the user switched off to the nearest one they kept.
 */
public class RuleBiomeSource extends BiomeSource {

    public static final MapCodec<RuleBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("base").forGetter(source -> source.base),
            CustomRules.CODEC.fieldOf("rules").forGetter(source -> source.rules)
    ).apply(instance, RuleBiomeSource::new));

    /** Quart-space rings searched for a replacement before falling back to the first allowed biome. */
    private static final int[] SEARCH_RADII = {1, 2, 4, 8, 16, 32};

    private final BiomeSource base;
    private final CustomRules rules;
    private final Set<String> blocked;
    private final List<Holder<Biome>> allowed;
    private final Holder<Biome> fallback;
    private final Holder<Biome> forced;

    public RuleBiomeSource(BiomeSource base, CustomRules rules) {
        this.base = base;
        this.rules = rules;
        this.blocked = Set.copyOf(rules.biomes.disabledBiomes);

        List<Holder<Biome>> possible = base.possibleBiomes().stream().toList();
        List<Holder<Biome>> kept = possible.stream().filter(this::isAllowed).toList();
        // Never let the user strand the generator with nothing to place.
        this.allowed = kept.isEmpty() ? possible : kept;
        this.fallback = this.allowed.isEmpty() ? null : this.allowed.get(0);

        this.forced = rules.biomes.singleBiome
                .flatMap(id -> possible.stream().filter(h -> idOf(h).equals(id)).findFirst())
                .orElse(null);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return forced != null ? Stream.of(forced) : allowed.stream();
    }

    /**
     * 26.3 asks for a resolver rather than answering one position at a time, which suits this wrapper:
     * the base resolver and the scale are computed once per chunk batch instead of per lookup.
     */
    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        if (forced != null) {
            return (quartX, quartY, quartZ) -> forced;
        }

        BiomeResolver delegate = base.createResolver(sampler);
        double scale = Math.max(rules.biomes.biomeScale, 0.05);

        return (quartX, quartY, quartZ) -> {
            int x = (int) Math.round(quartX / scale);
            int z = (int) Math.round(quartZ / scale);

            Holder<Biome> found = delegate.getNoiseBiome(x, quartY, z);
            if (isAllowed(found)) {
                return found;
            }

            // Walk outwards until an allowed biome turns up, so a disabled biome is replaced by
            // whatever genuinely borders it instead of by an arbitrary global default.
            for (int radius : SEARCH_RADII) {
                for (int[] offset : new int[][]{{radius, 0}, {-radius, 0}, {0, radius}, {0, -radius},
                        {radius, radius}, {-radius, -radius}, {radius, -radius}, {-radius, radius}}) {
                    Holder<Biome> candidate = delegate.getNoiseBiome(x + offset[0], quartY, z + offset[1]);
                    if (isAllowed(candidate)) {
                        return candidate;
                    }
                }
            }
            return fallback != null ? fallback : found;
        };
    }

    private boolean isAllowed(Holder<Biome> holder) {
        String id = idOf(holder);
        if (blocked.contains(id)) {
            return false;
        }
        return rules.biomes.beaches || !isBeach(id);
    }

    private static boolean isBeach(String id) {
        return id.equals("minecraft:beach")
                || id.equals("minecraft:snowy_beach")
                || id.equals("minecraft:stony_shore");
    }

    private static String idOf(Holder<Biome> holder) {
        return holder.unwrapKey().map(key -> key.identifier().toString()).orElse("");
    }

    public BiomeSource base() {
        return base;
    }

    public CustomRules rules() {
        return rules;
    }

    /** Registry id for this biome source type. */
    public static Identifier typeId() {
        return Identifier.fromNamespaceAndPath("customworldgen", "rule_filtered");
    }
}
