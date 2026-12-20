# WCC port autotest journal (2026-12-20)

Branch: `autotest/2026-12-20` in `WorldClimateController-1.7.10-GMRS`. Source variant: desktop
`WorldClimateController` refactor. Environment: Windows 11, Java 25 Gradle/toolchain, Azul Java 8 for legacy
`runServer`, headless only (no client/GUI automation).

## Decisions

1. **Keep destination integration, import source architecture.** Destination requirements (GTNH stack, UniMixins,
   Hodgepodge, lwjgl3ify, MBUI, `usesMixins = true`) stay in `dependencies.gradle`, `mcmod.info`, `@Mod` and build
   files. The refactored `core`, `catalog`, `common.gen`, `common.world`, `common.audit`, `common.autotest`,
   `common.preview`, commands, packets and tests were ported from the source variant.
2. **MBUI remains the only UI path.** Destination `ClimateConfigProvider`, `ClimateConfigScreen`,
   `ClimateConfigScreenFactory` and MBUI `GuiWccPreview` are kept; desktop vanilla `WccConfigGui`/`ConfigGuiFactory`
   are not ported. The MBUI config provider is updated to the new defaults/ranges (`biomeRegionSize` default 1600,
   100..4000 step 100). Preview opens with server-synced `WorldSyncInfo` and passes it to providers/engine.
3. **Legacy public API is a compatibility facade over the canonical stack.** `api.BiomeDescriptor` and
   `api.BiomeRegistry` keep their old signatures/instances for sibling mods, and registrations are mirrored into
   `catalog.BiomeRegistry` with legacy fields (`profileKey`, terrain height, colors, world types) preserved.
   `api.WorldClimate.forSeed`/`forWorld`/`getModel` now delegate temperature/humidity/sampling to the canonical
   `core.ClimateMap`; static methods follow the refactored WRAP/NATIVE vs PASSIVE vs unsupported-dimension rules.
   Old `ClimateBands` constants stay float for binary compatibility with double overloads.
4. **Layer injection is event/reflection based.** `MixinGenLayer`/old `WccGenLayer` were removed because they
   replaced the whole vanilla layer array and conflicted with `LayerBuilder`'s foreign-stack detection. `Mixins
   MixinWorld` and client color/weather mixins remain per destination requirements. The Forge `LayerBuilder` uses
   declared-field discovery of `GenLayer.parent` (no MCP/SRG name remap) and injects only `GenLayerHills.parent`.
5. **Preview lag fix uses the real refactored source plus caches.** The old fallback selected descriptors per column
   with the legacy model. Destination now falls back to `common.preview.WccPreviewSource` (real WRAP/PASSIVE
   `LayerBuilder` stack, adaptive 128-block tile cache, single-block cache for sparse zoom-out) and `PreviewEngine`
   uses `ClimateMap`, an LRU column cache, and 32,768-sample raster cap. `WccBaseLayer` caches deterministic base-cell
   selections in a bounded per-layer map (65,536 entries) so overlapping preview tiles and border queries stop
   recomputing the descriptor loop. `GuiWccPreview` uses the adaptive `buildRasterSpec`.
6. **Winter biome and color fixes.** Real WRAP/PASSIVE `WccPreviewSource` biomes replace the old land-only fallback;
   tests cover frozen/hot climate columns and frozen/winter biome appearances in a wide scan. `PreviewPalette` uses
   a continuous 10-stop full `[-1, 1]` temperature ramp (no band jumps) and distinct frozen/snow/cold biome colors;
   `BiomeDictionary` lookups are guarded.
7. **No thresholds or tests were weakened.** Source JUnit tests (28) were copied and pass; three focused regression
   tests were added (legacy API/catalog facade; palette continuity + winter biome scan; preview engine raster
   performance/contents), total 33 tests.
8. **Visual/GUI behavior is not claimed.** No client/GUI or screenshots were run. Visual MBUI preview/config
   rendering, in-game snow appearance and mouse/keyboard interactions stay `[НЕ ПРОВЕРЕНО]` and are listed in
   `NEEDS_HUMAN.md`.

## Evidence (run IDs)

- Unit tests: `./gradlew build` on 2026-12-20, 33/33 tests pass; reports under
  `build/test-results/test/`. `PreviewQualityTest` stdout in full build:
  sparse 128x128 over 8192x8192 blocks = 2023 ms; dense 256x256 over 512x512 = 84 ms; default-zoom relief 256x160
  over 4096x3200 = 467 ms (before tile=128/base-cache changes the same default-zoom case was 1799 ms; after base
  cache only it was 449 ms; final 467 ms run is the recorded build result).
- Dedicated server smoke: run ID `20261220-164545-runServer25-first-world` (`./gradlew --no-daemon
  -I run-test/runserver-init.gradle runServer25 --args nogui`, fresh `run-test/server`, log
  `run-test/server/20261220-164545-runServer25-first-world.log`): mods loaded 18, WCC prepared `plannedMode=WRAP,
  reason=new-world, algorithm=1, variation=25, regionSize=1600, catalogHash=a245e648df3615e6,
  catalogAccepted=58`; spawn list replaced with 28 land biomes; `WCC world data created: mode=WRAP, reason=new-world`;
  `WCC world ready: mode=WRAP, reason=new-world, ... adapter=vanilla`; `Done (6.283s)!`; no WCC exception or
  mixin/injection error. Legacy `runServer` (Java 8) failed before mods due lwjgl3ify relauncher rejecting server
  launch on Java 8; destination requires modern Java (`runServer25`) for the mandatory lwjgl3ify stack. The server
  process was stopped after the `Done` marker to avoid leaving a game process.
- Forge source verification: `build/rfg/minecraft-src/java/net/minecraft/world/gen/layer/GenLayer.java`,
  `GenLayerVoronoiZoom.java` and `WorldChunkManager.java` confirmed `layers[0]=riverMix`, `layers[1]=voronoiZoom`
  at block coordinates, supporting `WccPreviewSource` tile/single sampling and the 64/256-block base cell logic.

## Notes / residual risks

- Server smoke was a fresh world startup only; graceful stop/restart persistence was not run because the headless
  launcher does not expose interactive console input in this harness. `WccWorldDataTest` covers NBT round-trip
  and `ServerWorldPreparation` behaviors.
- Sibling mods were not rebuilt against the new jar in this harness; their public signatures were preserved by
  compatibility shims and reviewed against their source usages (`RWG`, `AquaAcrobatics`, `Snowfall`, `Neorism`).
- Old preview sources with a provider (RWG) still pay provider sampling cost on first uncached column; the engine's
  column LRU and 32k sample cap reduce repeated/mode-switch cost.
