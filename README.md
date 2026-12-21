# World Climate Controller

Shared climate and biome placement library for MarryBye's Minecraft 1.7.10 mods.

WorldClimateController provides one canonical temperature and humidity map for every Overworld seed, declarative biome
placement roles and priorities, deterministic biome selection, authoritative snow and freezing checks, declarative biome
color overrides, and the shared `/wcc_preview` world preview. Other mods register biomes and temperature modifiers
through the public API. Terrain mods can register optional preview data providers through the same API.

## Requirements

WorldClimateController runs on Minecraft 1.7.10 with Forge 10.13.4.1614. Every entry below is mandatory.

| Dependency | Minimum version | Download |
| --- | --- | --- |
| Minecraft | 1.7.10 | [Minecraft 1.7.10](https://minecraft.wiki/w/Java_Edition_1.7.10) |
| Minecraft Forge | 10.13.4.1614 | [Forge 1.7.10 downloads](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.7.10.html) |
| MBUI | 2.1.0 | [GitHub releases](https://github.com/MarryBye/MBUI-1.7.10-GMRS/releases) |
| UniMixins | 0.3.2 | [GitHub releases](https://github.com/LegacyModdingMC/UniMixins/releases) |

The mod metadata requires UniMixins 0.3.2 or newer and MBUI 2.1.0 or newer. MBUI is the only UI library used by the
mod, including the configuration screen and the pre-generation preview screen.

## Compatible mods

- [Realistic World Gen](https://github.com/MarryBye/RealisticWorldGen-1.7.10-GMRS)
- [Aqua Acrobatics](https://github.com/MarryBye/AquaAcrobatics-1.7.10-GMRS)
- [Snowfall](https://github.com/MarryBye/Snowfall-1.7.10-GMRS)
- [Neorism](https://github.com/MarryBye/Neorism-1.7.10-GMRS)
- Biomes O' Plenty 1.7.10
- Thaumcraft 4

Biomes O' Plenty and Thaumcraft descriptors are soft reflection integrations with no hard dependency. Other modded
Overworld biomes are discovered through Forge's `BiomeManager` and `BiomeDictionary` data.

## Installation

### From a release

1. Download `WorldClimateController-<version>-1.7.10-GMRS.jar` from
   [Releases](https://github.com/MarryBye/WorldClimateController-1.7.10-GMRS/releases). The plain jar is playable.
   The `-dev` and `-sources` jars are not playable.
2. Put the jar in the `mods/` folder.
3. Install every dependency from the requirements table.

### From source

1. Install JDK 25. The build pins it in `.java-version` and `gradle/gradle-daemon-jvm.properties`.
2. Run `./gradlew build`. The jars are written to `build/libs/`. Dependency jars are resolved from remote Maven
   repositories and do not belong in `libs/`.
3. Run `./gradlew spotlessApply` before submitting changes.
4. Run `./gradlew runClient` to start a development client.

Mods depending on WorldClimateController resolve it from JitPack as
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
through `WccApi.registerTemperatureModifier` instead of computing their own temperature. WCC applies the same climate
map and modifiers to world snow and freezing checks and to its client weather renderer hook. The `/wcc_preview`
Temperature mode shows the raw climate map. Height cooling follows the canonical `ClimateMap` curve: cooling starts
above y=80 and falls at 0.05/40 per block, so cold lowlands stay rain instead of turning snowy just above y=64.

The canonical map is `core.ClimateMap`, using double-precision deterministic arithmetic, a 16-block interpolation grid,
and a bounded per-instance tile cache released on close. `WorldClimate.forSeed` and the `ClimateModel` facade delegate
temperature and humidity queries to that map. Static `WorldClimate.temperatureAt`, `humidityAt`, `isSnowyAt` and
`isFreezingAt` use the saved per-world runtime map in WRAP and NATIVE overworlds, smoothed vanilla biome metadata in
PASSIVE overworlds, and vanilla values and thresholds in unsupported dimensions. World parameters and mode persistence
live in `Config` and `data/worldclimatecontroller.dat` through `WccWorldData`.

### World generation and modes

`common.gen.LayerBuilder` listens to Forge `WorldTypeEvent.InitBiomeGens`, finds `GenLayerHills` by typed field
traversal and wraps only its parent with `WccBaseLayer`. Downstream vanilla layers remain untouched. `WccBaseLayer`
receives the real base cell size and consults `catalog.BiomeSelector` over the world climate map. A foreign layer stack
replacement is detected and falls back to PASSIVE mode.

- New supported vanilla worlds start in WRAP mode.
- Existing worlds without WCC data start in PASSIVE mode with a log and chat notice. `/wcc_mode wrap confirm` followed
  by a reload enables WRAP for new chunks and warns about the seam.
- Native generators with a registered adapter prefer NATIVE mode. Unknown world types remain in PASSIVE mode.
- `WccWorldData` saves mode, reason, algorithm version, climate variation, biome region size, catalog hash and
  explicit-wrap state through `MapStorage`. `ServerWorldPreparation` reads it before world construction, and
  `PacketWorldSync` syncs the snapshot to clients on login.

### Declarative biomes

```java
BiomeRegistry.register(
    new BiomeDescriptor(myBiome, MyMod.MODID)
        .roles(BiomeRole.LAND)
        .temperatureBand(ClimateBands.BAND_COLD)
        .weight(0.5F)
        .placementScale(1.0F)
        .grassColor(0x7DA64B)
        .foliageColor(0x5E9B3C)
        .waterColor(0x3F76E4)
        .worldTypes("my_world_type"));
```

World types pass a `PlacementContext` to `BiomeSelectionEngine.select`, and the canonical `catalog.BiomeSelector`
handles selection for generated layers. Roles cover `LAND`, `COAST`, `RIVER`, `OCEAN` and `DEEP_OCEAN`. Legacy
`api.BiomeRegistry.register` declarations keep their descriptor instances for consuming mods and are mirrored into
`catalog.BiomeRegistry`. The catalog builder applies sources in this order: JSON overrides in
`config/worldclimatecontroller-biomes.json`, explicit `catalog.BiomeRegistry` or `WccApi` declarations, built-in
vanilla and compat bridges, then best-effort `AutoDescriptorSource` descriptors.

Descriptors support roles, temperature bands, optional raw temperature ranges for sub-band borders, humidity, terrain
classes, terrain heights, weights, placement scales, rarity, world types, priorities and colors. Positive priority marks
an exclusive owner tier for water biomes. A placement context may anchor selection to a deterministic cell. Explicit
descriptors replace auto descriptors for the same biome.

### Declarative block tints

A descriptor can declare `grassColor`, `foliageColor` and `waterColor` as `0xRRGGBB`. An undeclared channel keeps the
biome native color. WCC applies declared colors through the biome color getters, so renderers and smooth color caches
read them directly. Smooth border blending uses the game biome color sampling; Snowfall frost tints remain on top for
snowy foliage.

The MBUI configuration screen exposes every mod option:

- **Climate**: `climateVariation` from 0 to 100 and `biomeRegionSize` from 100 to 4000 blocks.
- **Block tints**: `biomeTintsEnabled`.
- **Diagnostics**: `debugLogging`, disabled by default. When disabled, debug-level diagnostic messages and catalog
  warnings are not written to the log. When enabled, they are written through the mod logger.

Changes are staged by MBUI, marked with an asterisk and italics until applied, and saved through `Config.save` when
Apply is pressed. World generation parameters saved in a world are not overwritten by global config.

### Commands and preview

Operator-only commands require permission level 2. `/wcc_preview` hides the world seed from non-operators.

- `/wcc_preview` opens the shared MBUI world preview centered on your current position.
- `/wcc_preview <blockX> <blockZ>` opens it centered on that block position.
- `/wcc_mode [status|wrap confirm|passive confirm]` shows the effective mode and reason or changes the saved world
  mode for a reload. Existing chunks keep old biomes, so a seam is expected.
- `/wcc_audit [areaChunks] [file]` reports catalog, role and border selection metrics for the loaded world. The
  optional file path writes the same report lines to disk.
- `/wcc_pregen [radiusChunks]` forces spawn-area chunk pre-generation for diagnostics, 0 to 16, default 2.

The preview screen is built from MBUI components. It has four modes: **Relief**, **Temperatures**, **Heights** and
**Biomes**. It has two views built from world-anchored rasters generated asynchronously by a background worker, so
terrain quality does not depend on zoom. `GuiWccPreview` is an MBUI screen using `UiChunkMap`, `UiPanel`, `UiScrollList`
and `UiRect` elements, and receives the server-synchronized `WorldSyncInfo`. Standalone create-world previews
synthesize new-world WCC parameters.

The fallback source builds the real `LayerBuilder` WRAP or PASSIVE biome stack, uses an adaptive 128-block tile cache,
and caches sampled columns in a bounded LRU while capping rasters at 32,768 samples. The temperature palette is a
continuous 10-stop gradient over the full `[-1, 1]` range with distinct frozen, snow and cold biome colors.

- **World map** shows the normal terrain raster without structure markers. Zoom changes the view scale and what region
  is under the cursor; cells are always 8x8-chunk regions. A single click selects and highlights a region and shows
  concise info in the left panel: chunk bounds, type, biome shares, average temperature, humidity and height with
  ranges when values span, ocean depth, and structures present when scanning is enabled. Double-clicking a region
  opens its region map. WASD and arrows pan, the mouse wheel and Zoom out and Zoom in buttons scale the map, and Center
  player returns to the player.
- **Region map** opens one 8x8-chunk region fitted to the map area, draws the chunk grid, overlays colored structure
  markers and lets you click chunks to select them and view concise info. The **Structures** switch enables or
  disables structure scanning, markers and info. When enabled, check rows choose which structure types are shown.
  Back, the clickable **World map** breadcrumb segment, or Escape returns to the world map.

Hover tooltips are disabled on the map component through `UiChunkMap.setDrawTooltip(false)`. The selected cell is shown
with a square highlight. Right-click opens a context menu with **Copy coordinates** and **Teleport**; clicking outside
closes it. Create-world mode adds seed text, random, generate controls and an Apply & Back button.

### Preview data providers

Terrain mods can register a `PreviewDataProvider` with `PreviewRegistry` from the public `api` package. Providers map
a seed to a `PreviewDataSource` that samples columns with biome, surface height and region kind, and supplies the sea
level. WCC combines those columns with its own climate samples. A source may also implement `PreviewStructureSource` to
return `PreviewStructure` entries for a chunk range. WCC scans the selected region on a cancellable background thread,
lists structures in region info and overlays colored markers in the region map.

The registry selects a provider by world type name and passes an opaque server context token for `/wcc_preview`.
`PreviewRequest` carries the synchronized `WorldSyncInfo` for providers that need WCC mode or parameters. When no
provider handles a world type, WCC uses `common.preview.WccPreviewSource`, which builds the real wrapped or passive
`LayerBuilder` stack through `RuntimeFactory` and the canonical catalog and never generates chunks.

## License

MIT License. See [LICENSE](LICENSE).
