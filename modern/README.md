# Minecraft 26.1, 26.2, 26.3, and 26.4 ports

These are the Minecraft 26.1, 26.2, 26.3, and 26.4 mod builds of RedstoneReboot. Install only the jar matching your loader and exact Minecraft version. All ports require Java 25.

| Minecraft | Fabric Loader / Fabric API | Forge | NeoForge |
| --- | --- | --- | --- |
| 26.1 | 0.19.3+ / 0.145.1+26.1 | 62.0.9 | 26.1.0.19-beta |
| 26.2 | 0.19.3+ / 0.159.0+26.2 | 65.1.3 | 26.2.0.76 |
| 26.3 | 0.19.5+ / 0.160.6+26.3 | 66.0.2 | 26.3.0.7-beta |
| 26.4 | 0.20.1+ / 0.169.3+26.4 | 67.0.2 | 26.4.0.16-beta |

Dependency version ranges support patch releases (e.g. 26.1.x, 26.2.x, 26.3.x, 26.4.x). NeoForge's 26.1, 26.3, and 26.4 targets use beta loaders. Fabric 26.4 builds use Loom 1.19.7 with Gradle 9.8.0.

## Build

Use Gradle 9.8.0 with Java 25. From the repository root:

```powershell
gradle -p modern :common:test :fabric:build :forge:build :neoforge:build '-PminecraftVersion=26.1'
gradle -p modern :common:test :fabric:build :forge:build :neoforge:build '-PminecraftVersion=26.2'
gradle -p modern :common:test :fabric:build :forge:build :neoforge:build '-PminecraftVersion=26.3'
gradle -p modern :common:test :fabric:build :forge:build :neoforge:build '-PminecraftVersion=26.4'
```

Artifacts are output to `modern/<loader>/build/<minecraft-version>/libs/`. The shared engine comes from `common/`; the stable modules keep their existing toolchains and Minecraft targets.
