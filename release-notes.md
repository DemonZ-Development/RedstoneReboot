## RedstoneReboot 1.6.8

Holiday release with seasonal events, smarter update checks, and one consistent version across every platform.

### Highlights

• **Seasonal Events**: Valentine's Day, April Fools' Day, Minecraft Anniversary, Summer Solstice, Halloween, Christmas, and New Year now run every year automatically on Bukkit/Folia, Fabric, Forge, NeoForge, modern 26.x ports, and Pumpkin.
• **Christmas**: Daily console countdown, admin greetings on December 25, and an additive bell sound on countdown alerts. Your custom alert sounds and formats are unchanged.
• **New Year**: Ten-second countdown, midnight celebration, fireworks for admins, and a year-in-review summary in console.
• **Festival Restart Grace**: On December 25 and January 1, the first scheduled restart is postponed by 5 hours with a holiday announcement instead of executing. Manual and emergency restarts are never postponed.
• **Dual Update Sources**: Java builds now check demonz.org for their exact platform alongside Modrinth. The Pumpkin-only 1.6.7 release is no longer reported as a Java update.
• **Minecraft 26.4**: New Fabric, Forge, and NeoForge builds using data format 129. NeoForge 26.4 is currently a beta loader.
• **Version Sync**: Gradle, modern ports, Java, and Pumpkin now read one release version, with CI verification.
• **Config Migration**: Bukkit config v5, mod config v4, and Pumpkin config v5 with automatic backups.

### Requirements

• Bukkit, Paper, Spigot, and Purpur: Java 17+
• Folia: Java 17+
• Fabric 1.20.1: Java 17+ (Fabric 26.x: Java 25)
• Forge 1.20.4: Java 17+ (Forge 26.x: Java 25)
• NeoForge 1.21.1: Java 21+ (NeoForge 26.x: Java 25)
• Pumpkin MC: 0.3.0+ (WASI Component Model runtime, Minecraft 26.4 plugin API)
