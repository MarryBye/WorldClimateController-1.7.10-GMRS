# World Climate Controller

Shared climate and biome placement library for MarryBye's Minecraft 1.7.10 mods.

WorldClimateController (WCC) owns one canonical temperature/humidity map for every Overworld seed, declares biome
placement roles and priorities, selects biomes through a deterministic engine, exposes authoritative snow/freezing
checks, and provides the shared `/wcc_preview` interactive world preview. RWG, Aqua Acrobatics, Snowfall and Neorism
depend on WCC and register their biomes/climate modifiers through its API; terrain mods can also register optional
preview data providers through the same public API.

## Requirements

WCC runs on Minecraft 1.7.10 with Forge 10.13.4.1614, the GT New Horizons runtime stack, and MBUI. Every entry below is
mandatory.

| Dependency | Minimum version | Manual download |
| --- | --- | --- |
| Minecraft Forge | 10.13.4.1614 | [Forge 1.7.10 downloads](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.7.10.html) |
| lwjgl3ify | 3.1.1 | [Modrinth](https://modrinth.com/mod/lwjgl3ify) |
| UniMixins | 0.3.2-all | [Modrinth](https://modrinth.com/mod/unimixins) |
| GTNHLib | 0.12.17 | [Modrinth](https://modrinth.com/mod/gtnhlib) |
| Hodgepodge | 2.8.23 | [Modrinth](https://modrinth.com/mod/hodgepodge) |
| Angelica | 2.2.52 | [Modrinth](https://modrinth.com/mod/angelica) |
| MBUI | 2.1.0 | [GitHub releases](https://github.com/MarryBye/MBUI-1.7.10-GMRS/releases) |

## Installation

### From a release

WCC is a library mod and also changes vanilla overworld temperature, snow/ice rules and biome placement when installed.

1. Download `WorldClimateController-<version>-1.7.10-GMRS.jar` from
   [Releases](https://github.com/MarryBye/WorldClimateController-1.7.10-GMRS/releases). The plain jar is playable; `-dev`
   and `-sources` are not.
2. Put it in the `mods/` folder next to RWG, Aqua Acrobatics, Snowfall, Neorism and MBUI.
3. Add every dependency from the table above.

This update imports the refactored canonical stack from the desktop variant: pure-Java `core` (`ClimateMap`,
`ClimateParams`, `ClimateBands`, `ClimateRules`, `PlacementField`), `catalog` (immutable descriptors, catalog builder
chain, generator adapters, JSON overrides, selector), `common.gen.LayerBuilder`/`WccBaseLayer` base-layer wrapping,
per-world `WccWorldData`/`WccWorldRuntime`, audit/autotest helpers, and the legacy `api` compatibility facade is
mirrored into the canonical catalog for sibling mods. MBUI remains the only preview/config UI path.

### From source

1. Install JDK 25. The build pins it in `.java-version` and `gradle/gradle-daemon-jvm.properties`.
2. Run `./gradlew build`; the jars are written to `build/libs/`. Do not put dependency jars in `libs/`.
3. `./gradlew runClient` starts a development client.

Mods depending on WCC resolve it from JitPack as
`com.github.MarryBye:WorldClimateController-1.7.10-GMRS:<tag>`.

## Usage

### Climate API

```java
WorldClimate climate = WorldClimate.forSeed(worldSeed);
ClimateSample sample = climate.sample(blockX, blockZ);
float temp = WorldClimate.temperatureAt(world, blockX, blockY, blockZ);
boolean snow = WorldClimate.isSnowyAt(world, blockX, blockY, blockZ);
```

`WorldClimate` is the single temperature source for the modpack. Seasonal mods register a `TemperatureModifier`
(Snowfall does this for absolute winter) instead of computing their own temperature. WCC applies the same map and
modifiers to world snow/freezing checks and to its client weather renderer hook, while the `/wcc_preview` Temperature
mode shows the raw climate map. Height cooling follows the canonical `ClimateMap` altitude curve: cooling starts above
y=80 and falls at 0.05/40 per block, so Cold lowlands stay rain instead of turning snowy just above y=64.

The canonical map is `core.ClimateMap(seed, dimensionId, ClimateParams)`: double-precision, deterministic across JVMs,
16-block interpolation grid with a bounded per-instance tile cache released on close. `WorldClimate.forSeed(seed)`
and the legacy `ClimateModel` facade delegate temperature/humidity/sampling to that map, while static
`WorldClimate.temperatureAt`/`humidityAt`/`isSnowyAt`/`isFreezingAt` use the saved per-world runtime map in
WRAP/NATIVE overworlds, smoothed vanilla biome metadata in PASSIVE overworlds, and vanilla values/thresholds in
unsupported dimensions. New-world defaults and mode/parameter persistence live in `Config` and
`data/worldclimatecontroller.dat` (`WccWorldData`), so existing worlds keep their saved values.

### World generation and modes

`common.gen.LayerBuilder` listens to Forge `WorldTypeEvent.InitBiomeGens`, finds `GenLayerHills` by typed field
traversal and wraps only its parent (the `WorldType.getBiomeLayer` result) with `WccBaseLayer`; downstream vanilla
layers (hills, rare biomes, shore, river mix, zooms, Voronoi) stay untouched. `WccBaseLayer` receives the real base cell
size (64 blocks default/amplified, 256 blocks large biomes) and consults `catalog.BiomeSelector` over the world's
`ClimateMap`. A foreign layer-stack replacement is detected element-wise and falls back to `PASSIVE`.

- New supported vanilla worlds (`default`, `largeBiomes`, `amplified`) start in `WRAP`.
- Existing worlds without WCC data start in `PASSIVE` with a log/chat notice; `/wcc_mode wrap confirm` followed by a
  reload explicitly enables WRAP for new chunks and warns about the seam.
- Native generators with a registered adapter prefer `NATIVE`; unknown stacks/world types remain `PASSIVE`.
- `WccWorldData` saves mode, reason, algorithm version, climate variation, biome region size, catalog hash and
  explicit-wrap state via `MapStorage`; `ServerWorldPreparation` reads it before the first world constructor builds
  `GenLayer`s, and `PacketWorldSync` syncs the snapshot to clients on login.

The old `MixinGenLayer` whole-array replacement was removed because it conflicted with the refactored event/reflection
base-layer wrapper; `MixinWorld` and client weather/color mixins remain in the destination build.

### Declarative biomes

```java
BiomeRegistry.register(
    new BiomeDescriptor(myBiome, MyMod.MODID)
        .roles(BiomeRole.LAND)
        .temperatureBand(ClimateBands.BAND_COLD)
        .weight(0.5F)
        .placementScale(1.0F) // optional coherent patch size multiplier
        .grassColor(0x7DA64B) // optional declarative tint overrides (0xRRGGBB)
        .foliageColor(0x5E9B3C)
        .waterColor(0x3F76E4)
        .worldTypes("my_world_type")); // omit for all overworld world types
```

World types pass a `PlacementContext` to `BiomeSelectionEngine.select(...)`; roles cover `LAND`, `COAST`, `RIVER`,
`OCEAN` and `DEEP_OCEAN`. Legacy `api.BiomeRegistry.register(...)` declarations keep their original descriptor
instances for RWG/Aqua/Neorism and are mirrored into `catalog.BiomeRegistry`, preserving legacy `profileKey`, terrain
height and color fields. The canonical catalog builder applies the source chain JSON overrides
(`config/worldclimatecontroller-biomes.json`) > explicit `catalog.BiomeRegistry`/`WccApi`/IMC declarations >
built-in vanilla and compat bridges > best-effort `AutoDescriptorSource` descriptors, all lazily per world. Roles,
temperature bands, optional raw temperature ranges (hard sub-band borders such as the cold-snowy edge), humidity,
terrain class/height, weight, placement scale, rarity, world types, priority and colors are filtered by the canonical
`BiomeSelector` (with soft climate/height borders, terrain class transition costs, separate rare pass and stable-key
tie breaks); the legacy `BiomeSelectionEngine` is kept for sibling callers. Positive priority marks an exclusive
owner tier: Aqua uses priority 100 for all 12 ocean/deep-ocean/frozen/river water biomes, RWG water descriptors use
priority 50/40 as fallback, and vanilla water descriptors remain standalone fallback. A context may anchor selection
to a deterministic cell. Vanilla biomes, Aqua, RWG, Neorism and auto descriptors for third-party `BiomeManager` entries
all flow through the registry; explicit descriptors replace auto descriptors for the same biome. WCC also ships
built-in default-world BRIDGE descriptors for Biomes O' Plenty 1.7.10 (every overworld main, sub, ocean and river
biome, respecting BOP's disabled-biome settings) and Thaumcraft 4 (Magical Forest and Tainted Land); both are soft
reflection integrations with no hard dependency, and RWG keeps its separate profile descriptors for its world type.

### Declarative block tints

A descriptor can declare `grassColor`, `foliageColor` and `waterColor` (`0xRRGGBB`) declaratively; an undeclared channel
keeps the biome's native color (vanilla overrides, RWG water colors, Aqua and modded biome colors). WCC applies the
declared colors through the biome color getters, so renderers and smooth-color caches such as Angelica/Celeritas read
them directly without competing block-level color hooks; smooth border blending is owned by Angelica's Biome Blend
when installed, and otherwise falls back to vanilla's local biome color sampling. Snowfall frost tints remain on top
for snowy foliage. The **Block tints** category in the MBUI config screen toggles color overrides; the **Climate**
category exposes the climate variation default (0..100) and the base biome region size used by the placement engine
(default 1600, 100..4000). The MBUI config provider/screen/factory (`ClimateConfigProvider`, `ClimateConfigScreen`,
`ClimateConfigScreenFactory`) remains the mod's `guiFactory`; legacy `climate`/`placement`/`tints` config keys migrate
into the `world`/`client` categories on load. World parameters saved in a world are not overwritten by global config.

### Commands and preview

Operator-only commands (permission level 2; `/wcc_preview` hides the world seed from non-operators):

- `/wcc_preview` opens the shared MBUI world preview centered on your current position.
- `/wcc_preview <blockX> <blockZ>` opens it centered on that block position.
- `/wcc_mode [status|wrap confirm|passive confirm]` shows effective mode/reason or changes the saved world mode for a
  reload (existing chunks keep old biomes, so a seam is expected).
- `/wcc_audit [areaChunks] [file]` reports catalog/role/border selection metrics for the loaded world; optional file
  writes the same report lines to disk.
- `/wcc_pregen [radiusChunks]` forces spawn-area chunk pre-generation for diagnostics (0..16, default 2).

The responsive MBUI map has four modes: **Relief** (shaded hypsometric terrain and ocean floor), **Temperatures** (WCC
raw climate gradient), **Heights** (banded elevation map) and **Biomes** (biome and water-depth colors). It has two
separate views built from world-anchored rasters generated asynchronously by a background worker, so terrain quality
does not depend on zoom. `GuiWccPreview` is MBUI-based (`UiChunkMap`, `UiPanel`, `UiScrollList`, etc.) and receives the
server-synchronized `WorldSyncInfo`; standalone/create-world previews synthesize the new-world WCC parameters. The
fallback source (`WccPreviewSource`) now renders the real `LayerBuilder` WRAP/PASSIVE biome stack rather than legacy
per-column descriptor selection, uses an adaptive 128-block tile cache (dense rows fill a tile; sparse zoom-out samples
single blocks), and the engine caches sampled columns in a bounded LRU while capping rasters at 32,768 samples. The
temperature palette is a continuous 10-stop gradient over the full `[-1, 1]` range, with distinct frozen/snow/cold
biome colors so winter regions are visible:

- **World map** shows the normal terrain raster without structure markers. Zoom only changes the view scale and what
  region is under the cursor; cells are always 8x8-chunk regions. A single click selects a region and shows concise info
  in the left panel (chunk bounds, type, biome shares, average temperature/humidity/height with compact ranges when the
  cell spans values, ocean depth, and the structures present when structure scanning is enabled). Double-clicking a
  region opens its region map. WASD/arrows pan, the mouse wheel or Zoom out/in buttons zoom, and Center player returns
  to you.
- **Region map** opens one 8x8-chunk region fitted to the map area, draws the chunk grid, overlays colored structure
  markers and lets you click chunks to select them and view their concise info. The **Structures** switch enables or
  disables structure scanning/markers/info entirely; while enabled, check rows choose which structure types are shown.
  Back, the clickable **World map** breadcrumb segment, or Escape returns to the world map.

Hover tooltips are disabled on the map component via its tooltip flag; info is shown only for the selected cell, which is
highlighted with a square. Right-click opens the context menu with **Copy coordinates** and **Teleport**, or click
outside to close it. Create-world mode adds seed text/random/generate controls and an Apply & Back button.

### Preview data providers

Terrain mods can register a `PreviewDataProvider` with `PreviewRegistry` from the public `api` package. Providers map a
seed to a `PreviewDataSource` that samples columns (`BiomeGenBase`, surface height and region kind) and supplies the sea
level; WCC combines those columns with its own climate temperature/humidity samples. A source may also implement
`PreviewStructureSource` to return `PreviewStructure` entries for a chunk range; WCC scans the selected region on a
cancellable background thread, lists its structures in region info and overlays colored markers in the region map. The
registry also selects a provider by world type name and passes an opaque server context token for `/wcc_preview`. RWG
registers its provider this way (including Aqua shipwrecks/ruins/monuments and RWG villages/temples) and opens the same
screen from its create-world **Preview** button. The `PreviewRequest` also carries the synchronized `WorldSyncInfo` for
providers that need WCC mode/parameters. When no provider handles a world type, WCC uses `WccPreviewSource`, which
builds the real wrapped/passive `LayerBuilder` stack through `RuntimeFactory`/the canonical catalog and never generates
chunks.

## License

MIT. See `LICENSE`.
