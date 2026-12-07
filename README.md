# Custom World Generation

A Fabric mod that adds a **Custom** world type with a full world-generation rules editor, a live
spinning 3D preview, and settings import/export.

- **Minecraft** 1.21.1
- **Loader** Fabric 0.16.14 · **Fabric API** 0.116.15
- **Build** Gradle 9.7 + Fabric Loom 1.17.19, compiled against Mojang official mappings
- **JDK** 21 (Temurin)

> Each supported Minecraft version lives on its own branch: `main` is 1.20.1, `1.21.1` is this one.
> Check out the branch matching your target and run `./gradlew build`.

## Using it

1. Create a new world and cycle the **World Type** button to **Custom**.
2. The button beside it becomes **Edit Rules** — press it.
3. Adjust rules across the seven tabs, press **Generate Preview** to see a 2×2 chunk sample of the
   terrain those rules produce, then **Save**.
4. Create the world. It generates with exactly the rules you chose.

**Cancel** discards your edits (with a confirmation if anything changed). **Import Settings** and
**Export Settings** read and write JSON in `config/customworldgen/presets/`, and both also work via
the clipboard so settings can be shared as text.

Rules are stored inside the world's dimension data, so they travel with the world and reopening the
editor shows what that world is actually using.

## What the rules do

| Tab | Covers |
|---|---|
| **Terrain** | Height, land level, landmass size, erosion, ridges, vertical detail, sea level, amplified / floating islands, flat bedrock |
| **Caves** | Noise cave density, cave roominess, tunnel and ravine frequency, lava level, aquifers, carver toggle |
| **Biomes** | Per-biome allow/deny, biome size, temperature / humidity / weirdness bias, ocean coverage, beaches |
| **Vegetation** | Tree density and clumping, grass, flowers, mushrooms, cactus, sugar cane, kelp |
| **Ores** | Global multiplier, vein size, and per-ore rates for all eight overworld ores, large veins |
| **Structures** | Master toggle, frequency, spacing, strongholds, per-structure-set allow/deny |
| **Features** | Lakes, lava lakes, springs, geodes, dungeons, fossils, boulders, icebergs |

## How it works

The mod extends vanilla generation rather than replacing it, which is what keeps surfaces,
aquifers, structures and decoration behaving correctly:

- `CustomChunkGenerator` extends `NoiseBasedChunkGenerator` and is handed a rewritten
  `NoiseGeneratorSettings`. Terrain rules are expressed by wrapping the vanilla noise router's
  density functions with vanilla arithmetic nodes, so the result stays serialisable.
- Terrain amplitude works on the **depth gradient**, not the final density — scaling density by a
  positive constant would leave the surface exactly where it was.
- `RuleBiomeSource` filters the vanilla biome source, stretching lookup coordinates for biome size
  and remapping disabled biomes to whichever allowed biome borders them.
- Vegetation, ore and feature densities hook `RepeatingPlacement` and `RarityFilter` — the two
  modifiers every vanilla density is ultimately expressed through. Features are identified by
  inspecting their configuration (a tree is a tree feature; copper ore is whatever places copper),
  so modded content is categorised on the same terms as vanilla.
- Structure rules filter `ChunkGeneratorStructureState`'s set list and recompute
  `RandomSpreadStructurePlacement`'s grid with adjusted spacing, derived per world from the state
  being placed into rather than from global state.

Rules reach placement and structure code through the `PlacementContext` and the structure state, so
they only ever affect worlds that use the custom generator — a vanilla world in the same session
generates unchanged.

### One approximation

The preview generates terrain, water level and biomes with the **real** chunk generator, so what you
see is what you get. Trees in the preview are indicative: placing real trees needs a live
`WorldGenLevel` that does not exist during world creation, so they are scattered from each biome's
tag-derived woodiness scaled by the vegetation rules. They respond correctly to the sliders but are
not block-exact. Everything else in the preview is exact.

## Building

```bash
./gradlew build
```

The jar lands in `build/libs/`. To run a development client:

```bash
./gradlew runClient
```

`gradle.properties` pins `org.gradle.java.home` to Temurin 21; change it if your JDK lives
elsewhere.
