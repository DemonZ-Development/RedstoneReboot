# Changelog

All notable changes to RedstoneReboot are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/).

---

## [1.6.8] - 2026-12-17

### Added
- Minecraft 26.4 mod builds for Fabric, Forge, and NeoForge.
- Pumpkin plugin ported to the async 0.3.0 plugin API for Pumpkin 0.3 / Minecraft 26.4, with demonz.org update checks.
- Yearly seasonal events for Valentine's Day, April Fools' Day, Minecraft Anniversary, Summer Solstice, Halloween, Christmas, and New Year across Bukkit/Folia, Fabric, Forge, NeoForge, modern 26.x ports, and Pumpkin.
- Christmas console countdown, festival-day admin greetings on every join, and an additive bell sound during Christmas countdown alerts.
- New Year countdown, midnight celebration, fireworks for admins, and a year-in-review console summary.
- Festival restart grace: the first scheduled restart on December 25 or January 1 is postponed by 5 hours instead of executing.
- `/reboot holiday` and `/reboot checkupdate` commands.
- Rust formatting, host/WASI Clippy, integration tests, and `wasm32-wasip3` release build checks in CI workflows.

### Changed
- Plugin support now starts at Minecraft 1.17.1 (previously documented from 1.9; 1.17.0 requires Java 16, which cannot load the plugin jar); the plugin jar requires a Java 17+ runtime.
- Java update checks query demonz.org (`current_version=`, following HTTPS redirects) for the running platform alongside loader-filtered Modrinth releases and report the newer stable version; Pumpkin update checks query demonz.org directly.
- Release versions are read from `version.txt` across Gradle, modern ports, and Pumpkin.
- Config versions bumped with automatic migration: Bukkit v5, mod platforms v4, Pumpkin v5.

### Fixed
- Java update checks no longer treat the Pumpkin-only 1.6.7 release as a Java platform update and no longer fall back across unrelated Modrinth loaders.
- Fixed WASI preview3 HTTP request trailer handling in Pumpkin so outbound `demonz.org` update checks and server shutdown never deadlock.
- Resolved relative Pumpkin `history-file` paths inside the sandboxed plugin data directory so `restarts.log` persists across server restarts and reloads.
- Routed player sound alerts and seasonal checks on Folia through per-player region schedulers and added missing `redstonereboot.dump`, `redstonereboot.holiday`, and `redstonereboot.checkupdate` permissions to `folia/plugin.yml`.
- Recorded `CANCELLED` and `EXECUTED` restart history entries consistently in Pumpkin for year-in-review summaries, clamped festival postponement minutes to `1..1440`, and released global locks before async command awaits.

## [1.6.7] — 2026-10-11

### Added
- Pumpkin update checking from demonz.org.
- Pumpkin config migration to schema v4.

## [1.6.6] — 2026-10-11

### Added
- Native Pumpkin MC WebAssembly plugin.
- Dedicated restart history under `logs/redstonereboot/restarts.log`.

## [1.6.5] — 2026-10-06

### Fixed
- Clarified host-managed restart messaging and doctor advice.

### Changed
- Refreshed marketplace documentation, backend guides, and release notes.

## [1.6.4] — 2026-10-05

### Added
- A secret Halloween Easter egg was added.
- Bundled dedicated 26.x mod builds for all loaders and versions directly into release packages.

### Fixed
- Allow minor point and patch versions (e.g. 26.1.x) in modern Minecraft dependency version ranges.

## [1.6.3] — 2026-09-20

### Added
- 26.3 mod builds for fabric, forge, and neoforge (still requires java 25)

### Changed
- finally updated all the old demonzdevelopment.online links to demonz.org

### Fixed
- Ignore countdown ticks queued before cancellation, replacement, or engine shutdown.
- Declare Fabric API as a required dependency in the stable Fabric artifact.
- Run the Paper and Folia CI checks on their actual server distributions and fail when startup or restart evidence is missing.
- Correct Java requirements and separate stable mod compatibility from the 26.x development ports.

## [1.6.2] — 2026-09-04

### Fixed
- Read live TPS through each mod loader's mapped Minecraft API so Fabric, Forge, and NeoForge health monitoring no longer falls back permanently to 20 TPS.
- Compare update versions numerically so an older loader-specific Modrinth build is not announced as an update.
- Build Forge against the recommended 49.2.0 release with the correct Java 17 toolchain.
- Package NeoForge with the required 1.21.1 metadata and complete development runtime classpath.
- Restrict mod metadata and documentation to the Minecraft and loader generations actually built and tested.

### Verified
- Rebuilt Fabric, Forge, and NeoForge artifacts from a clean workspace.
- Passed the complete shared unit and integration suite and loader-specific server smoke tests.

## [1.6.1] — 2026-08-30

### Fixed
- Scoped platform Maven repositories so Fabric dependencies no longer fall through to Forge infrastructure while ForgeGradle retains access to its own MCP tool artifacts.
- Verified the source tree and release history contain no development-tool protocol references outside the ForgeGradle repository configuration above.
- Provisioned both Java 17 and Java 21 explicitly in CI and release jobs, removing reliance on an unreliable automatic toolchain download during Forge builds.
- Serialized cross-loader Gradle execution to prevent Forge and NeoForge generated-workspace contention.
- Applied `MessageAdapter` alert and postponed-message filters during API dispatch.
- Kept API and Discord webhook delivery active on Bukkit-compatible servers even when no players are online.
- Suppressed duplicate countdown chat messages in the Discord webhook adapter and retained exception stack traces in diagnostics.

### Changed
- Centralized the Discord webhook user agent on `RedstoneRebootCore.VERSION`.
- Hardened releases with tag/version validation, exact platform artifact selection, and SHA-256 checksums.
- Updated GitHub Actions dependencies and completed a source/configuration quality pass while preserving API documentation, license headers, and administrator guidance.

## [1.6.0] — 2026-08-29

### Added
- **`/reboot dump`**: Creates `dump-YYYYMMdd-HHmmss.txt` in data folder with sanitized config, backend state, env detection, history, and adapters — `redstonereboot.dump` permission, works on Bukkit/Folia/Fabric/Forge/NeoForge.
- **Dev API**: `RedstoneRebootAPI` singleton (`getInstance()`), `RestartListener` (scheduled/cancelled/executing/failed/lockout/emergency), `MessageAdapter`/`MessageContext` (`toPlainText()`), `DiscordWebhookAdapter` (embed POST without JDA), `DumpGenerator.generate()` — all in `common/api/` and platform-agnostic.
- **Discord config**: `integrations.discord.enabled/webhook-url/username` in `config.yml` and `discord-enabled/webhook-url/username` in `redstonereboot.properties` auto-wire webhook via `RedstoneRebootCore.syncDiscordAdapter()`, persists across `/reboot reload`.
- **Backend/mod config versioning**: `restart-backends.properties:config-version:2` and `redstonereboot.properties:config-version:2` with `v1.backup` migration (handles `SHUTDOWN_ONLY`→`DEPEND_ON_HOST`, missing keys).

### Fixed
- **Docker/Pterodactyl mismatch false positive**: `RedstoneRebootCore` and `CommandProcessor` doctor now suppress `PTERODACTYL` on `DOCKER` without `PTERODACTYL` env and handle `SHUTDOWNONLY`/`DEPENDONHOST` aliases.
- **UpdateChecker**: platform-aware `findLatestForLoader()` (Paper gets `1.6.0-bukkit` not `neoforge`), base-version compare `1.6.0` vs `1.6.0-bukkit`, bumped loaders mapping, synchronized `start/stopPeriodicChecks`.
- **RestartManager**: stored `controllerSafetyTask` cancelled on `cancelRestart`/`cleanup`, `PlatformLoadMonitor`/`ServerLoadMonitor` latch fix for `emergencyMemoryTriggered` never resetting when TPS triggered, `BackendConfig` env placeholder now returns `""` not raw `${env...}`.
- **Permissions**: `redstonereboot.dump` added, `fabric/forge/neoforge` `hasPermission` now treats `.dump` as admin (level 4).

### Changed
- **Docs**: `wiki/Developer-API.md` rewritten for new API, `README`/`MODRINTH`/`Placeholders` version examples bumped to `1.6.0`.
- **Version**: `build.gradle:1.6.0`, `RedstoneRebootCore.VERSION:1.6.0`, `config.yml:v1.6.0`.

## [1.5.0] — 2026-07-25 (Stable Release)

### Added
- **`DEPEND_ON_HOST` Backend State**: Renamed `SHUTDOWN_ONLY` state to `DEPEND_ON_HOST` in `/reboot doctor` and backend diagnostics to clearly state host environment dependency (Pterodactyl, systemd, Docker, panel scripts).
- **Dedicated Mod Config Directory**: Fabric, Forge, and NeoForge mod loaders now automatically create and use `config/redstonereboot/` for `redstonereboot.properties` and `restart-backends.properties` with legacy migration support.
- **Apache 2.0 License Headers**: Added standard DemonZ Development Apache License headers across all Java source and test files.
- **Headless Live E2E Workflows**: Added `.github/workflows/e2e-live-servers.yml` for real headless Paper, Folia, and Fabric server E2E integration testing.
- **`/reboot history` command**: Shows the last 10 restart lifecycle events (scheduled, executed, cancelled, postponed, lockout) with timestamp, reason, and initiator. Events are also appended to `restarts.log` in the data folder.

### Fixed
- Fixed missing config directory generation issue on modded platforms.
- Fixed doctor command output to display active status and host-managed restart modes.

---

## [1.4.2] — 2026-05-27

### Added
- **Automated MockBukkit Test Suite**: Implemented high-level sandbox unit/integration tests covering commands, permissions, 40-tick scheduler countdowns, cancellation, and PlaceholderAPI.
- Minecraft 26.x compatibility: JDK 25 toolchain (compiles Java 17 bytecode — runs on all JVMs ≥17)
- `MinecraftTPSUtil`: `double[]` fallback for 26.x where the `tickTimes` field type may change

### Fixed
- **Folia 0-Tick Scheduler Exception**: Clamped task delays to `1L` minimum to bypass strict Paper/Folia exceptions.
- **Modular Classloading Security (Java 9+)**: Swapped concrete package reflection targets for public interfaces (`org.bukkit.Server` and `net.luckperms.api.LuckPerms`), resolving Java modularity warnings.
- **YAML Config Reload Wipe Protection**: Guarded configuration reload state with a trial YAML load, preventing syntax errors from overriding active settings.
- **PlaceholderAPI CPU Load Optimization**: Implemented volatile cached metrics updated sequentially on a background thread, halting repeated high-CPU reflection calls.
- **Fabric Yarn Remapping Crash**: Converted yarn reflection mappings into direct NMS class instantiation.
- **Metaspace Memory Leaks**: Registered mod shutdown hooks to class fields and systematically cleaned them up during `stopCore()` execution.
- **bStats metrics not reporting** — `MetricsBase.checkRelocation()` threw `IllegalStateException` because manual `zipTree` shading left classes in `org.bstats` package. Migrated to Gradle Shadow plugin with proper package relocation (`org.bstats` → `dev.demonz.redstonereboot.libs.bstats`)
- bStats initialization failure now logged at `WARNING` level instead of invisible `FINE`
- Forge mod metadata: version range locked from `[1.20.4,)` to `[1.20.4,1.20.5]` — prevents false 26.x compatibility claim on Modrinth
- NeoForge mod metadata: version range locked from `[1.21.1,)` to `[1.21.1,1.21.2]` — same fix

### Changed
- Build: JDK 25 toolchain, `sourceCompatibility`/`targetCompatibility` kept at `VERSION_17` (backward compatible — runs on Java 17+ servers)
- Folia build also migrated to Gradle Shadow plugin with same relocations
- Bukkit config version bumped to 3

## [1.4.1] — 2026-05-26

### Security
- LocalScriptBackend: shell-escape all startup command args for both Linux (single-quote wrapping) and Windows (caret escaping) — prevents command injection via `sun.java.command`, JVM args, or `REDSTONEREBOOT_LOCALSCRIPT_COMMAND`
- LocalScriptBackend: filter sensitive JVM args (`-Dpassword`, `-Dsecret`, `-Dtoken`, `-Dkey`, `-Ddb.`, etc.) from generated restart scripts — prevents credential leakage to disk

### Fixed
- Folia async scheduler methods (`runRepeatingAsync`/`runLaterAsync`) now use `getAsyncScheduler()` instead of delegating to the global region scheduler — blocking operations no longer run on the server tick thread
- `isRestartInProgress()` now returns `true` during active backend execution — prevents race where new `scheduleRestart()` or health monitors could fire while a backend call is in-flight
- Fabric title broadcasting now uses reflection to handle both 1.20.1 (separate packet classes) and 1.20.2+ (consolidated `TitleS2CPacket$Action`) — no more crash on modern Fabric versions
- Pterodactyl `serverId` is now URL-encoded — special characters in server IDs no longer break API requests
- Bukkit `getTPS()` reflection handles are now cached after first successful lookup — repeated `getMethod`/`getField` calls eliminated
- `cleanup()` now logs at INFO level when cancelling in-progress restarts or stopping scheduled checks — admins can see it in console regardless of alert settings

## [1.4.0] — 2026-05-26

### Added
- Periodic update checker (re-checks Modrinth every 6 hours instead of once on startup)
- Re-entrant execution guard in executeRestart() preventing duplicate backend calls from GC upsets
- Config validation for default-permission-level (must be 0-4)
- Migration guide in default config.yml header with wiki references
- Supported timezones documentation in wiki
- Cache for Folia environment detection to avoid repeated class lookups

### Changed
- Default timezone from `Asia/Kolkata` to `Europe/London` (more neutral default)
- ReloadPluginState(): wrapped in try-catch with automatic state restoration on failure
- cleanup() now sends cancelled alert to players (was silent during reload)
- PterodactylBackend timeout/connection errors now return FAILED instead of UNKNOWN (avoids lockout on transient errors)
- Update checker log levels: failures now log at WARNING instead of FINE
- Forge build.gradle migrated from deprecated buildscript block to modern plugins DSL
- Init order in onEnable(): metrics + monitoring now start after core.onEnable()

### Removed
- Unused config keys: permissions.luckperms.default-permission, permissions.luckperms.admin-permission, advanced.async-operations, advanced.thread-pool-size

### Changed
- `ServerLoadMonitor` changed from `runRepeatingAsync` to `runRepeating` to avoid calling Bukkit/Adventure APIs off the main thread
- `RestartManager.executeRestart()` now runs blocking backend calls (`prepare`/`execute`) async, dispatching result handling back to the main thread — prevents blocking the tick thread on Pterodactyl HTTP calls
- `UpdateChecker` periodic task handle is now stored and cancelled on `onDisable()` — no longer leaks repeating tasks across `/reboot reload`
- `ConfigManager.reloadConfig()` validates the new config before swapping the reference — on validation failure, the old config remains active
- `BackendConfig` default `localscript-file` changed from `"start.sh"` to `""` so `LocalScriptBackend` uses its OS-based default (`.bat` on Windows, `.sh` on Linux)
- Mod-platform `.properties` config values now clamped: `tpsThreshold`/`emergencyTpsThreshold` 0–20, `memoryThreshold`/`emergencyMemoryThreshold` 0–100, `checkInterval`/`consecutiveChecks` min 1, `emergencyDelay`/`shutdownDelayTicks` min 0, `defaultPermissionLevel` 0–4
- `triggerEmergencyRestart(String)` now delegates to new overload `triggerEmergencyRestart(String, RestartReason)` for correct restart reason propagation

### Fixed
- bStats json-simple dependency missing from Bukkit JAR shading filter (caused NoClassDefFoundError at runtime)
- lockoutEndTime missing volatile modifier (visibility issue across threads)
- HttpURLConnection resource leak in UpdateChecker.java — connection now always disconnected in finally block
- LocalScriptBackend catching `Throwable` (incl. OutOfMemoryError) instead of `Exception`
- AlertManager `translateAlternateColorCodes` returning null causing NPE in `LEGACY_SERIALIZER.deserialize()`
- MinecraftTPSUtil static fields race condition — `tickTimesField`/`reflectionFailed` now synchronized
- PterodactylBackend API failures logged at invisible `FINE` level — changed to `WARNING`
- PterodactylBackend HttpClient connection pool leaked on `/reboot reload` — added `cleanup()` lifecycle
- ServerEventListener TOCTOU race on `getNextScheduledRestart()` — result now cached locally
- RedstoneRebootPlugin recovery catch blocks silently swallowed exceptions — now logged at WARNING
- RedstoneRebootPlugin `taskScheduler` field not volatile — could be observed as null from async thread
- RedstoneRebootPlugin `getPlatformName()` misleading `(Scheduler Adapter)` suffix — removed
- CommandProcessor `processNow`/`processSchedule` misleading error messages — lockout/controller-pending now reported
- Added `isControllerRestartPending()` to RestartManager for transparent lockout diagnostics
- `String.format` calls across 10 files now use `Locale.ROOT` to avoid comma decimal separators in EU locales
- Config.yml examples cleaned up to reflect current state
- Scheduled restart re-triggers after cancellation — `checkScheduledRestarts()` now recalculates from `triggeredTime.plusSeconds(1)` instead of `currentTime()`, so the same occurrence is skipped on cancel
- Periodic update check task leaks across `/reboot reload` — `UpdateChecker` now stores the `ScheduledTaskHandle` and `core.onDisable()` calls `stopPeriodicChecks()`

## [1.3.3] — 2026-04-15

### Fixed
- All wiki links throughout the project pointed to the GitHub Wiki tab (which was empty). Fixed to point to the actual `wiki/` folder in the repository (`/blob/main/wiki/Home.md`)
- Discord badge in README used a placeholder server ID (`1234567890`) — removed the broken badge
- `System.out.println` in `ServerPlatform.sendPostponedAlert()` replaced with proper `Logger.warning()`
- Added `.gitattributes` to enforce consistent LF line endings and prevent Git warnings on Windows

### Added
- bStats metrics integration (Bukkit, plugin ID `30751`) with custom charts for backend, scheduling, monitoring, platform
- PlaceholderAPI null-safety for MOTD compatibility — all 8 placeholders work in server-list pings
- `/reboot doctor` added to in-game help menu
- bStats status line in startup integration banner
- Dedicated wiki pages: [Permissions](wiki/Permissions.md), [Placeholders](wiki/Placeholders.md), [FAQ](wiki/FAQ.md)
- GitHub community files: PR template, Security policy, Code of Conduct, Funding links, Changelog

### Changed
- Full README rewrite with badges, quick start guide, PlaceholderAPI table, and backend system docs
- All marketplace docs rewritten (SpigotMC, Modrinth, Hangar, Bukkit) with PlaceholderAPI tables, bStats, backend docs
- Release copy refreshed for Discord and Instagram
- Comprehensive Javadoc coverage across all core interfaces and public classes
- `.gitignore` hardened with `*.env`, `out/`, `*.class`, `release-artifacts/` exclusions
- CI workflow updated with JUnit test summary reporting
- Wiki updated with correct mod config paths and integration links
- `BackendConfig` Javadoc corrected from `.yml` to `.properties`
