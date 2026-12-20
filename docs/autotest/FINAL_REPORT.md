# WCC refactor port — final report

Branch: `autotest/2026-12-20`. Scope: port the desktop refactored WCC variant into the old source layout while
keeping destination MBUI integration, GTNH/runtime requirements, legacy public API consumers and MixinWorld/client
mixins; fix preview lag, missing winter biomes and narrow color gradation; verify headlessly.

## Results

- `./gradlew build`: **BUILD SUCCESSFUL** — Spotless, Checkstyle, 33 unit tests (28 copied source tests + 5
  regression tests), jars assembled (`0.3.0-autotest-2026-12-20+...-dirty-1.7.10-GMRS{,-dev,-sources,-api}.jar`).
- Fresh dedicated server smoke (`runServer25`, run `20261220-164545-runServer25-first-world`): **PASS** — 18 mods
  loaded, WCC `WRAP` injected for new world, catalog accepted 58 descriptors (28 land spawn candidates), world ready,
  `Done (6.283s)!`, no WCC exception/injection warning. Log: `run-test/server/20261220-164545-runServer25-first-world.log`.
- Preview metrics (unit, `PreviewQualityTest` stdout in full build): default-zoom relief 256x160 over 4096x3200
  blocks 467 ms; dense 256x256 over 512x512 blocks 84 ms; sparse 128x128 over 8192x8192 blocks 2023 ms. Before the
  128-block tile cache + base-cell cache, the analogous default-zoom case measured 1799 ms; old fallback did not use
  the real layer stack and selected descriptors per column.
- Palette test: continuous 10-stop `[-1,1]` ramp across 201 samples (no adjacent step jump > 24, >= 120 unique
  colors, frozen vs hot distance > 200). Winter scan test: frozen/hot climate columns present and frozen/winter
  biomes visible in `WccPreviewSource`; multiple biome types seen.
- Legacy compatibility test: old `BiomeDescriptor` registration mirrors into canonical catalog (profileKey, colors,
  weights), `WorldClimate.forSeed` matches `ClimateMap` temperature/humidity/bands and `ClimateModel` delegates.

## Not verified (`[НЕ ПРОВЕРЕНО]`)

See `docs/autotest/NEEDS_HUMAN.md`: MBUI visual rendering and interactions, in-game snow/winter appearance, sibling
mod runtime matrix, graceful restart persistence, and visual client behavior. Headless-only verification was used.

## Files

- `docs/autotest/journal.md` — decisions, evidence, residual risks.
- `docs/autotest/STATE.md`, `docs/autotest/NEEDS_HUMAN.md` — state and human checklist.
- `README.md` — usage/architecture/preview/config updates.
