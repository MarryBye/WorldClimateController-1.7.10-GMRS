# WCC port autotest state

- Date: 2026-12-20
- Branch: `autotest/2026-12-20` (destination `WorldClimateController-1.7.10-GMRS`)
- Source refactor ported: `core`, `catalog`, `common.gen`, `common.world`, `common.audit`, `common.autotest`,
  `common.preview`, commands, packets, compatibility bridges, tests.
- Destination features kept: MBUI preview/config, legacy public API compatibility, client color/weather mixins and
  `MixinWorld`. Required mod dependencies were reduced to MBUI 2.1.0 or newer and UniMixins 0.3.2 or newer; the
  configuration screen now exposes every config option in MBUI categories and debug logging is config-gated.
- Verified: `./gradlew build` (Spotless, Checkstyle, 33 tests, jars), standalone and modern dev client launches to
  the main menu, and the missing required dependency screen; evidence in `journal.md` and `run-test/server/`.
- Needs human / not verified: visual MBUI preview/config screens, in-game winter/snow appearance, mouse/keyboard
  preview interactions, graceful restart/manual world persistence, sibling mod runtime compatibility matrix.
- Thresholds: none weakened; source 28 JUnit tests unchanged, 5 focused regression tests added across 2 new classes.
