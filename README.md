# World Climate Controller

Shared climate and biome placement library for MarryBye's Minecraft 1.7.10 mods.

WorldClimateController (WCC) owns one canonical temperature/humidity map for every Overworld seed, declares biome
placement roles and priorities, selects biomes through a deterministic engine, exposes authoritative snow/freezing
checks, and provides the `/wcc_climate` interactive temperature map. RWG, Aqua Acrobatics, Snowfall and Neorism depend
on WCC and register their biomes/climate modifiers through its API.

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
| MBUI | 2.0.0 | [GitHub releases](https://github.com/MarryBye/MBUI-1.7.10-GMRS/releases) |

## Installation

### From a release

WCC is a library mod and also changes vanilla overworld temperature, snow/ice rules and biome placement when installed.

1. Download `WorldClimateController-<version>-1.7.10-GMRS.jar` from
   [Releases](https://github.com/MarryBye/WorldClimateController-1.7.10-GMRS/releases). The plain jar is playable; `-dev`
   and `-sources` are not.
2. Put it in the `mods/` folder next to RWG, Aqua Acrobatics, Snowfall, Neorism and MBUI.
3. Add every dependency from the table above.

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
modifiers to world snow/freezing checks and to its client weather renderer hook, while `/wcc_climate` shows the raw
climate map. Height cooling follows 26.4 `Biome.getHeightAdjustedTemperature`: it begins above sea level + 17 (y=80)
with the fixed temperature noise and 0.05/40 per block, so Cold lowlands stay rain instead of turning snowy just above
y=64.

### Declarative biomes

```java
BiomeRegistry.register(
    new BiomeDescriptor(myBiome, MyMod.MODID)
        .roles(BiomeRole.LAND)
        .temperatureBand(ClimateBands.BAND_COLD)
        .weight(0.5F)
        .worldTypes("my_world_type")); // omit for all overworld world types
```

World types pass a `PlacementContext` to `BiomeSelectionEngine.select(...)`; roles cover `LAND`, `COAST`, `RIVER`,
`OCEAN` and `DEEP_OCEAN`. Descriptors filter by role, temperature band, optional raw temperature range (sub-band
borders), humidity and optional terrain height, then
weighted selection uses one coherent seed-based placement-variation field from `WorldClimate` so regions stay smooth;
a context may instead anchor selection to a deterministic cell (used by RWG island cells/sites). Positive priority marks
an exclusive owner tier: Aqua Acrobatics uses priority 100 for all 12 ocean/deep-ocean/frozen/river water biomes, so
WCC never selects lower-priority vanilla or RWG water descriptors for those roles when Aqua's ocean generation is
enabled. RWG water descriptors use priority 50 (rivers 40) only as the fallback when Aqua is absent, and vanilla water
descriptors remain the standalone WCC fallback. Vanilla biomes, Aqua, RWG, Neorism and best-effort auto-descriptors for
third-party `BiomeManager` entries are all queried from the same registry; explicit descriptors replace any auto
descriptor for the same biome.

### Command and map

- `/wcc_climate` opens the climate map centered on your current chunk.
- `/wcc_climate <blockX> <blockZ>` opens it centered on that block position.
- The right side is a zoomable map colored by WCC temperature. Hovering shows a chunk's center block, temperature, zone
  and humidity in a tooltip and the left details panel. Click selects; right-click opens the context menu with
  **Copy coordinates** and **Teleport**, or click outside the menu to close it; WASD/arrows pan; the mouse wheel and
  Zoom out/in buttons change the scale from individual chunk cells out to full temperature zones; Center player
  returns to you. The left panel shows the visible chunk area and current zoom.

## License

MIT. See `LICENSE`.
