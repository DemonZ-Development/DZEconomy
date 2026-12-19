# Accessibility Statement

DZEconomy aims to stay readable, configurable, and usable across Minecraft clients, server platforms, and assistive workflows.

## Commitment

Plugin output, menus, and documentation follow clear contrast, plain wording, and configurable formatting so server owners can adapt them to their players.

## Supported Environments

- **Minecraft Java Edition**: `1.20.4` through `26.4.1` on Bukkit, Spigot, Paper, Purpur, and Folia.
- **Bedrock Clients (via Geyser)**: Set `bedrock.strip-hex: true` in `config.yml` to remove `&#RRGGBB`, `<#RRGGBB>`, and `§x` hex codes that render poorly on Bedrock.
- **Text & Color Customization**: Every player-facing string in `messages.yml` supports edits, language overlays (`messages_<code>.yml`, with `messages_es.yml` bundled), legacy `&` codes, hex colors, and MiniMessage tags. Server admins can swap low-contrast colors or remove symbols as needed.
- **Console Readability**: Console startup and update notices use plain ASCII text alongside standard color formatting and avoid ASCII art banners.
- **Command-First Workflows**: Every balance, transfer, payment request, history lookup, leaderboard, and bank action works directly via typed chat or console commands with tab completion. Players never have to rely solely on inventory GUIs.

## Known Limitations

- The optional `/wallet` and bank menus use standard Minecraft inventory screens and item tooltips, which depend on each player's client font, GUI scale, and narrator support.
- Currency symbols such as `⛃` and `◆` may display differently depending on the client's font pack; change them under `currencies.<id>.symbol` in `config.yml` (for example to plain ASCII text) if needed.
- Combat-tag countdowns use the Minecraft action bar; adjust `combat-tag` settings or message formatting in `messages.yml` if players need a different channel.

## Reporting Accessibility Barriers

If a message, menu, command, or documentation page creates a barrier for you or your players, let us know:

- **Email**: [demonzdevelopment@gmail.com](mailto:demonzdevelopment@gmail.com)
- **GitHub Issues**: [github.com/DemonZ-Development/DZEconomy/issues](https://github.com/DemonZ-Development/DZEconomy/issues)
- **Discord**: [discord.gg/GYsTt96ypf](https://discord.gg/GYsTt96ypf)

Include your Minecraft version, client type (Java or Bedrock), server software, and the affected command or screen so we can reproduce and fix the issue.
