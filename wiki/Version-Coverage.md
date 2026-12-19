![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.webp)

# Version Coverage

Supported Minecraft versions and server software for DZEconomy v2.4.0.

---

## Server Software Support

| Server Software | Supported Versions | API Version | Status |
|----------------|-------------------|-------------|--------|
| **Bukkit** | 1.20.4 - 26.4.1 | `1.20` | Supported |
| **Spigot** | 1.20.4 - 26.4.1 | `1.20` | Supported |
| **Paper** | 1.20.4 - 26.4.1 | `1.20` | Recommended |
| **Folia** | 1.20.4 - 26.4.1 | `1.20` | Supported |
| **Purpur** | 1.20.4 - 26.4.1 | `1.20` | Supported |

Paper gives the best performance and compatibility, but every listed platform works.
DZEconomy 2.4.0 is built against the Paper 26.4.1 API, so it is ready for all
year-based 26.x releases as well as older 1.20.4+ servers.

---

## Java Requirements

| Java Version | Status | Notes |
|--------------|--------|-------|
| **Java 17** | Supported | Minimum runtime. The jar is Java 17 bytecode (major version 61) |
| **Java 21** | Recommended | Required by Minecraft 1.20.5 – 1.21.x |
| **Java 25** | Required for 26.1+ | Paper 26.1 and newer require Java 25 |

The jar targets Java 17 bytecode (major version 61). Compiling the project itself
requires JDK 25 because the Paper 26.4.1 API is a Java 25 artifact, but the published
jar does not require Java 25 on servers that do not need it. On a 1.20.4 server
running Java 17, DZEconomy 2.4.0 loads and runs normally.

### Check Your Java Version

```
java -version
```

---

## Feature Adapters

DZEconomy handles version differences through a FeatureAdapter layer, selected at
startup from the server version string. Since 2.2.0, version detection understands
both the legacy `1.x` scheme and the new year-based `26.x` scheme.

| Feature | Legacy behavior | Modern behavior |
|---------|-----------------|-----------------|
| `getOnlinePlayers()` | Reflection, for very old servers | Direct `Collection` call |
| `isBungeeCord()` | Reflection on `org.spigotmc.SpigotConfig#bungee` | Same, reflection-safe |
| Hex colors `&#RRGGBB` | Nearest legacy color fallback | Full `§x§R§R§G§G§B§B` support |

The legacy code paths are retained for safety, but the supported floor is
Minecraft 1.20.4. All supported versions use the modern adapter.

---

## Version Support by Platform

### Bukkit

| Version Range | Support Level | Notes |
|---------------|--------------|-------|
| 1.20.4 – 1.20.6 | Supported | Java 17 (1.20.4) or Java 21 (1.20.5+) |
| 1.21.x | Supported | Java 21 |
| 26.x (26.1 - 26.4.1) | Supported | Java 25 |

### Spigot

Same coverage as Bukkit, from 1.20.4 through 26.4.1. Paper or Purpur is recommended
for performance and async support.

### Paper

Same coverage as Bukkit, from 1.20.4 through 26.4.1. Best performance of any
platform and the primary test target.

### Folia

| Version Range | Support Level | Notes |
|---------------|--------------|-------|
| Below 1.20.4 | Not supported | Below the plugin's API baseline |
| 1.20.4 - 26.4.1 | Supported | Folia adapter handles region-based scheduling |

Folia support uses region-based schedulers and is detected automatically at
startup. See [Folia Support](Folia-Support.md).

### Purpur

Same coverage as Bukkit, from 1.20.4 through 26.4.1.

---

## API Version Requirements

DZEconomy declares `api-version: '1.20'` in `plugin.yml`:

- Loads on Minecraft 1.20 and newer servers, including 26.x
- Newer server versions keep backward compatibility with this API version
- `api-version` is intentionally not set to `26.4.1`; doing so would prevent the
  same jar from loading on 1.20.4 – 1.21.x servers

| Feature | Details |
|---------|---------|
| Legacy color codes | Supported |
| Hex color codes | Supported (1.16+ via FeatureAdapter) |
| Action bar messages | Supported |
| Persistent data container | Supported (1.14+) |

---

## Tested Configurations

| Software | Version | Java | Storage | Status |
|----------|---------|------|---------|--------|
| Paper API (compile) | 26.4.1 build 74 (alpha) | 25 | - | Pass |
| Paper (runtime, E2E) | 26.4.1 build 74 | 25 | SQLite | Pass (55/55 checks, clean logs) |
| Paper (runtime, E2E) | 26.4 build 71 | 25 | SQLite | Pass (55/55 checks, clean logs) |
| Folia (runtime, E2E) | 26.3 build 31 (latest published) | 25 | SQLite | Pass (55/55 checks, clean logs) |
| Paper (runtime, smoke) | 1.20.4 build 499 | 21 | SQLite | Pass (2.4.0 smoke) |
| Automated test suite | MockBukkit 1.20 | 21 | SQLite | Pass (205/205) |
| Paper | 1.20.4 | 21 | SQLite | Pass |
| Paper | 1.20.4 | 21 | MySQL | Pass |
| Paper | 1.21.4 | 21 | SQLite | Pass |
| Paper | 1.21.4 | 21 | MySQL | Pass |
| Folia | 1.20.4 | 21 | SQLite | Pass |
| Folia | 1.21.4 | 21 | MySQL | Pass |
| Spigot | 1.20.4 | 21 | SQLite | Pass |
| Purpur | 1.20.4 | 21 | SQLite | Pass |
| Purpur | 1.21.1 | 21 | SQLite | Pass (E2E) |

The Java 17 bytecode target is verified during the build. CI compiles against the
Paper 26.4.1 API and runs the automated test suite on a Java 21 launcher.

---

## Version Support Policy

| Category | Support Level |
|----------|--------------|
| **Latest release** (26.x) | Full support. All features, bug fixes, testing |
| **Previous release** (1.21.x) | Full support. All features and critical bug fixes |
| **Baseline** (1.20.4 – 1.20.6) | Maintenance support |
| **Older releases** (1.9 – 1.19) | Not supported. Use DZEconomy 2.0.x or older if needed |

DZEconomy may drop support for a Minecraft version when:

- The version is no longer supported by Paper or Spigot
- A critical security vulnerability affects only that version
- Maintaining compatibility requires unreasonable code complexity

Minimum version bumps are announced in advance.

---

## Bundled Dependencies

| Dependency | Version | Where |
|------------|---------|-------|
| PlaceholderAPI | 2.11.6 | Optional. Not bundled |
| LuckPerms | 5.4 | Optional. Not bundled |
| VaultAPI | 1.7.1 | Optional. Not bundled |
| HikariCP | 5.1.0 | Shaded into the jar |
| SQLite JDBC | 3.45.3.0 | Shaded into the jar |
| Gson | 2.10.1 | Shaded into the jar |
| Caffeine | 3.1.8 | Shaded into the jar |
| bStats | 3.2.1 | Shaded into the jar |
| SLF4J NOP | 2.0.13 | Shaded into the jar |

HikariCP, SQLite JDBC, Gson, Caffeine, bStats, and SLF4J NOP ship inside the jar. No extra
downloads.

---

## Frequently Asked Questions

**Will DZEconomy work on Minecraft 26.x / 27.x+?**

Yes, as long as the Bukkit API keeps backward compatibility. The
`api-version: 1.20` declaration is accepted by every newer server, and the version
parser understands year-based version numbers.

**Can I use DZEconomy on a 1.19 or 1.9 server?**

No. DZEconomy 2.4.0 targets Minecraft 1.20.4 and newer. Older 2.0.x releases may
still load on older servers, but they are no longer maintained.

**Does DZEconomy work with Fabric or Forge?**

No. DZEconomy is a Bukkit plugin and needs Bukkit-compatible server software.

**What about CatServer, Mohist, or ArcLight?**

Those hybrid servers might run it, but they are not officially supported. Use at
your own risk.

---

<p align="center">
  See <a href="Folia-Support.md">Folia Support</a> for Folia details and <a href="Installation.md">Installation</a> for setup.
</p>

---
### Quick Links
[**DZEconomy GitHub**](https://github.com/DemonZ-Development/DZEconomy) • [**Discord Support**](https://discord.com/invite/GYsTt96ypf) • [**Wiki Home**](https://github.com/DemonZ-Development/DZEconomy/wiki/Home)

*Developed by **[DemonZ Development](https://github.com/DemonZ-Development)***
