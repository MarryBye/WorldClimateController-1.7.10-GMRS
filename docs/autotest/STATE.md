# WCC port autotest state

- Date: 2026-12-20
- Branch: `autotest/2026-12-20` (destination `WorldClimateController-1.7.10-GMRS`)
- Source refactor ported: `core`, `catalog`, `common.gen`, `common.world`, `common.audit`, `common.autotest`,
  `common.preview`, commands, packets, compatibility bridges, tests.
- Destination features kept: MBUI preview/config, GTNH/UniMixins/Hodgepodge/lwjgl3ify build/runtime requirements,
  legacy public API compatibility, client color/weather mixins and `MixinWorld`.
- Verified: `./gradlew build` (Spotless, Checkstyle, 33 tests, jars) and dedicated fresh-world smoke via
  `runServer25` with WCC WRAP/new-world injection; evidence in `journal.md` and `run-test/server/`.
- Needs human / not verified: visual MBUI preview/config screens, in-game winter/snow appearance, mouse/keyboard
  preview interactions, graceful restart/manual world persistence, sibling mod runtime compatibility matrix.
- Thresholds: none weakened; source 28 JUnit tests unchanged, 5 focused regression tests added across 2 new classes.
