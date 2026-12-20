# Needs human / not verified by headless autotest

1. **MBUI visual screens** `[НЕ ПРОВЕРЕНО]`: no client/GUI automation was allowed. Verify the MBUI config screen
   (`ClimateConfigScreen`/`ClimateConfigProvider`) displays the updated `biomeRegionSize` default 1600 and range
   100..4000, saves through `Config.save()`, and that the MBUI preview layout/readability is unchanged.
2. **In-game preview behavior** `[НЕ ПРОВЕРЕНО]`: verify `/wcc_preview` opens the MBUI map for a new WRAP world and an
   existing PASSIVE world, world/region maps render smoothly after panning/zooming and switching all four modes, and
   winter/frozen biomes are visibly present and clearly colored. Timings recorded in tests are headless
   (`PreviewQualityTest`): sparse 128x128 over 8192x8192 blocks ~2023 ms; dense 256x256 over 512x512 ~84 ms;
   default-zoom relief 256x160 over 4096x3200 ~467 ms.
3. **Snowfall/winter gameplay** `[НЕ ПРОВЕРЕНО]`: verify snowy/frozen biomes and snow/ice placement match the
   palette and that Snowfall's absolute-winter modifier still applies through the hybrid `WorldClimate` facade.
4. **Sibling mod runtime compatibility** `[НЕ ПРОВЕРЕНО]`: RWG/Aqua/Snowfall/Neorism public API signatures were
   preserved and reviewed from source, but their jars were not launched together with the updated WCC jar in this
   headless smoke (only WCC + mandatory stack + MBUI loaded).
5. **Usage note:** `./gradlew runServer` (legacy Java 8 launcher) fails before mods because mandatory lwjgl3ify's
   relauncher rejects Java 8 server launches; use `runServer25` (or the normal modern-Java lwjgl3ify server launch)
   for a dedicated server. Fresh-world smoke passed; graceful stop/restart persistence is left for manual/console
   verification because stdin is not interactive in this harness.
