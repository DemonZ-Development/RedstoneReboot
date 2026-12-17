# Accessibility Statement

## Commitment

DemonZ Development is committed to keeping RedstoneReboot accessible to server administrators, moderators, and players who rely on assistive technologies, high-contrast displays, screen readers, and text-only environments.

## Accessible Design in RedstoneReboot

- **Text-first commands and console output**: Every server management action, status view, diagnostic check (`/reboot doctor`, `/reboot dump`, `/reboot status`, `/reboot info`, `/reboot history`), and countdown alert supports plain, readable text formatting without requiring custom client resource packs or graphical overlays.
- **Customizable colors and notification channels**: Server administrators can customize or disable color codes, switch between chat messages, titles, action bars, and bossbars/sounds independently in `messages.properties` and platform config files (`config.yml`, `redstonereboot.properties`), and opt out of audio chimes (`pumpkin`, `bukkit`, `folia`, `fabric`, `forge`, `neoforge`).
- **Standard Markdown documentation**: Project documentation, wiki guides, configuration references, and issue templates are authored in plain structured Markdown with descriptive link text, clear headings, and plain tables for compatibility with screen readers and keyboard navigation.

## Supported Environments

- **Server Software**: Paper, Purpur, Spigot, Bukkit, Folia, Fabric, Quilt (1.20.1 and 26.1–26.3), Forge, NeoForge, and Pumpkin MC (`0.3.0+`).
- **Interfaces**: Minecraft server console, in-game chat and command tab completion (`/reboot`), and web documentation on GitHub and `demonz.org`.

## Known Limitations

- Countdown titles, action bars, and note-block audio alerts depend on Vanilla/Minecraft client accessibility settings (such as Subtitle/Closed Captions, Text Background Opacity, Chat Text Size, and Sound Volume sliders).
- GitHub issue forms and marketplace download pages depend on third-party web platform accessibility controls.

## Reporting Accessibility Barriers

If you encounter an accessibility barrier in RedstoneReboot, its messages, command output, or documentation, please let us know so we can fix it:

- **Email**: [demonzdevelopment@gmail.com](mailto:demonzdevelopment@gmail.com)
- **GitHub Issues**: [Open an Accessibility Report](https://github.com/DemonZ-Development/RedstoneReboot/issues/new/choose)
- **Discord**: [DemonZ Development Discord](https://discord.gg/GYsTt96ypf)

Please include your server platform, RedstoneReboot version, assistive tool or environment where relevant, and a description of the barrier. We aim to respond to accessibility feedback within 72 hours.
