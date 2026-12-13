# DZEconomy 2.4.0 Test Plan

Release under test: **2.4.0** (combined release folding in the staged 2.2.0/2.3.0 work).
Last public release (upgrade source): **2.1.3**.

This plan covers automated suites, runtime smoke tests, and the manual staging
scenarios that automated tests cannot reach (real clients, Folia regions,
MySQL, Redis, Discord webhooks, LuckPerms group changes). Execution results
for the automated and smoke layers are recorded below; manual scenarios must
be executed on staging before tagging `v2.4.0`.

---

## 1. Build under test

| Item | Value |
|---|---|
| Artifact | `build/libs/DZEconomy-2.4.0.jar` (shadow jar) |
| Compile | JDK 25 toolchain, Paper API `26.4.build.+` (resolved `26.4.build.67-alpha`) |
| Bytecode | Java 17 (class major 61), `api-version: '1.20'` |
| Test runtime | Java 21 launcher, MockBukkit 1.20, JUnit 5, Mockito, AssertJ |
| Config schema | `config-version: 4` (migrates v1/v2/v3 with backup) |

Entry gate: `./gradlew clean test shadowJar` succeeds with zero failures.

---

## 2. Automated test suites (executed)

Command: `./gradlew clean test shadowJar` on JDK 25.
**Result 2026-12-14: BUILD SUCCESSFUL, 188 tests, 0 failures, 0 errors.**

| Suite | Area | Key coverage |
|---|---|---|
| `DZEconomyTest` | Plugin lifecycle | Enable/disable, managers wired, default config present |
| `IntegrationTest` | End-to-end flows | Join starting balances, admin add/remove/set, transfers with tax, conversion, PvP loot, mob rewards |
| `CurrencyManagerTest` | Core economy | Balances, transfers, tax, conversion rates, limits, cooldowns, requests, concurrency, storage-failure guards, max-balance caps |
| `PlayerDataTest` | Data model | Balance ops, daily counts, sent/received totals, unmodifiable views |
| `RankTest` | Ranks | Perks (bypass/cooldown/daily/interest), permissions list, multi-group priority sort, stacking math (`highest`/`multiply`/`add`), mode normalisation, 100x clamp |
| `SQLiteStorageProviderTest` | Persistence | Schema creation (incl. `dze_banks`/`dze_bank_members`), WAL mode, save/load round-trips, deletes, foreign keys, bank round-trip and clear-on-empty-save |
| `ConfigMigratorTest` | Config migration | v1 to current migration, key preservation, backup creation, no-op at current version, `CURRENT_CONFIG_VERSION = 4` |
| `bank/BankTest` | Bank model | Owner membership, balance clamping, member add/remove rules |
| `transaction/TransactionRecordTest` | Ledger model | Record creation and field integrity |
| `gui/GuiNavigationTest` | GUIs | History pagination actions (single/middle page), bank list routing, bank detail actions, transfer-confirm fields and actions |
| `update/UpdateCheckerTest` | Update checker | Dual-source (DemonZ + Modrinth) candidate selection, SemVer ordering incl. prereleases, channel filtering, DemonZ and Modrinth JSON parsing |
| `SemanticVersionTest` | Version compare | Parsing, prerelease ordering, comparable contract |
| `util/MinecraftVersionTest` | MC version parsing | Legacy `1.x` and year-based `26.x` schemes, comparison, invalid input |
| `util/MoneyUtilTest` | Money math | BigDecimal precision, rounding, comparison |
| `util/FoliaAdapterTest` | Scheduling | `isFolia` detection, task/timer delegation on the Bukkit fallback path |
| `adapter/ServerAdapterProviderTest` | Adapters | Adapter selection by Java/server version |

Deprecation warnings (`-Xlint:deprecation/removal`) are reviewed, not gated:
only the documented cross-version surface (`ChatColor`, legacy item-meta
setters, String-title inventory creation, `getDescription()`, Vault API,
`AsyncPlayerChatEvent`, test-fixture event constructors) may warn.

### New-in-2.4.0 automated coverage checklist

- [x] Rank multi-group sort + stacking math + clamp (`RankTest`)
- [x] Config v4 defaults added by migrator (`ConfigMigratorTest`, version assertion)
- [x] Bank persistence round-trip and clear semantics on SQLite (`SQLiteStorageProviderTest`)
- [x] GUI holder routing and pagination bounds (`GuiNavigationTest`)
- [x] Update candidate selection, channel matrix, both JSON parsers (`UpdateCheckerTest`)

Not covered automatically (manual section below): LuckPerms API behaviour,
MySQL/FlatFile bank SQL/YAML paths beyond compilation, Folia region
scheduling, Redis transport, webhook delivery, real-client GUI clicks,
chat-prompt input handling.

---

## 3. Runtime smoke tests (executed 2026-12-14)

Headless servers, offline mode, fresh worlds, default SQLite backend, plugin
jar plus delayed console commands (`economy version`, `economy status`,
`economy baltop`, `stop`).

| Server | Java | Result |
|---|---|---|
| Paper 26.4-67 (`26.4.build.67-alpha`) | 25 | **Pass.** Plugin enabled, config v4 detected, SQLite initialized, `/economy version` reports Minecraft 26.4 (year-based), `/economy status` reports running/sqlite/v2.4.0, clean disable. |
| Paper 1.20.4-499 (`1.20.4-R0.1-SNAPSHOT`) | 21 | **Pass.** Same jar enabled, version reported 1.20.4, clean disable. |

Findings from the first 26.4 run, fixed and re-verified:

1. Update-check failures logged after plugin disable when a check completed
   during shutdown (plugin classloader closed). Fixed: per-source failures are
   silenced once the plugin is disabled. Re-run logged no update warnings.
2. Stale startup log line claimed "26.3-compatible code paths" on 26.4.
   Fixed wording to the generic year-based line.

Update-checker live behaviour on both smokes: no errors, and no update notice
(correct: installed 2.4.0 is newer than the latest public 2.1.3 on both the
DemonZ and Modrinth feeds). The positive notice path (newer public version
exists) is covered by `UpdateCheckerTest` parsing/selection tests and must be
re-checked after publishing 2.4.0 (see section 6).

---

## 4. Manual staging scenarios (required before tagging)

Run on staging with a copy of a production-like database. Record pass/fail
and log excerpts against each item; attach failures to the release checklist
in `docs/26.4-READINESS.md`.

### 4.1 Upgrade path 2.1.3 to 2.4.0

1. Install public 2.1.3 jar; create players, balances, and (if enabled) banks
   in `banks.yml`; note balances and bank totals.
2. Stop server, replace jar with 2.4.0, start.
3. Verify: `config-version` migrated to 4, backup exists under `backups/`,
   balances unchanged, banks imported (check `dze_banks` rows or `bank list`),
   `banks.yml.imported.bak` present, no errors in log.
4. Rollback drill: restore 2.1.3 jar + backed-up config; confirm server boots.

### 4.2 Storage backends

1. SQLite: fresh install smoke (done in section 3); `/economy backup` zip
   contains snapshot JSON with `banks` section.
2. MySQL: fresh install; verify `dze_players`, `dze_transactions`,
   `dze_banks`, `dze_bank_members` created; ledger row written after a send.
3. `/economy migrate sqlite mysql` and back: players, ledger history, and
   banks/members/balances identical after round-trip. Repeat FlatFile in the
   matrix (players + `transactions.yml` + `banks.yml`).
4. Kill server mid-migration (optional): safety backup exists; re-run completes.

### 4.3 Ranks and LuckPerms

1. Player in two LuckPerms groups matching two ranks of different priority:
   with `multiplier-stacking: highest`, mob-reward payout uses top rank only.
2. Same player with `multiply`: payout equals product (rewards rounded by
   currency scale); with `add`: equals 1 + sum of bonuses. Remove one group;
   confirm recalculation within the cache/event window.
3. `auto-attach-permissions: false` (default): rank `permissions` not granted.
   Set `true`, reload: nodes granted (`luckperms` check via a test command or
   gated feature), removed on quit and on rank demotion. Reload plugin: no
   duplicate attachments or errors.
4. No LuckPerms installed: default rank applies; no exceptions.

### 4.4 Banks, wallet, history GUIs (real client)

1. `/wallet`: currency tiles show correct balances; history button opens the
   GUI history (newest first, prev/next bounds, back to wallet).
2. `/bank create`, then wallet bank button: list shows the bank; detail shows
   owner/balance/members; Deposit prompts in chat: valid amount, `all`,
   invalid text, `cancel`, and 30s expiry each behave; balances and ledger
   (`/money history`) agree afterwards. Withdraw over bank balance and over
   wallet `max-balance` are rejected with the right messages.
3. Vault: a Vault-using plugin (or Vault test harness) reads bank balances and
   deposits/withdraws through the Vault bank API on the DB-backed banks.
4. Drag/shift-click items inside every GUI: nothing can be extracted.

### 4.5 Transfers and confirmation

1. `transfer.confirm-threshold: -1`: sends execute immediately (regression).
2. Threshold set (e.g. `1000`): send below threshold executes immediately;
   send at/above opens the confirmation GUI showing recipient/amount/balance.
   Cancel sends nothing and shows the cancelled message. Confirm executes
   through normal checks (cooldown, combat tag, daily limit, insufficient
   funds each still block with their usual messages).
3. Offline payments enabled + disabled; request/accept/deny flows unchanged.

### 4.6 Folia

1. Folia 26.4 (or latest Folia build): enable, join, earn mob reward, open
   wallet/history/bank GUIs, deposit/withdraw via GUI prompt, send money,
   combat-tag block, auto-save on schedule, recurring payout tick, clean
   disable. No region-scheduler exceptions in log.

### 4.7 Multi-server (shared MySQL + Redis)

1. Two servers, shared MySQL, `sync.enabled: true` with distinct `server-id`s.
2. Send money on server A; balance updates on server B for a cached player
   without double-applying; bank created/deposited on A is visible on B.
3. Stop Redis mid-run: reconnect warnings only, economy keeps working;
   restart Redis: sync resumes.

### 4.8 Webhooks and reports

1. Test Discord webhook receives transaction embeds honoring `min-amount`
   and `types` filters; server stays responsive with webhook down.
2. `/economy supply`, `tax`, `audit`: totals match ledger sums.
   `/economy purge <days> confirm` removes only old rows.
   `/economy restore` with a pre-2.4.0 snapshot (no `banks` section) restores
   players and leaves banks untouched; with a 2.4.0 snapshot, banks restore.

### 4.9 Update checker (live feeds)

1. `updates.source: auto`: startup/join notice appears only when a newer
   public version exists on either feed (post-publish check, section 6).
2. `source: demonZ` and `source: modrinth` (any case) query only the chosen feed
   (verify by downtime/blocking one host in staging DNS/firewall if feasible).
3. `channel: beta` against a beta-published build of a later version:
   prerelease offered; back to `stable`: not offered.
4. Offline server (feeds unreachable): concise warnings, startup unaffected.

---

## 5. Exit criteria

- [x] `./gradlew clean test shadowJar` green; 188 tests, 0 failures.
- [x] Jar bytecode is major 61; `plugin.yml` expands version `2.4.0`, keeps
  `api-version: '1.20'`.
- [x] Paper 26.4-67 (Java 25) and Paper 1.20.4-499 (Java 21) smokes pass.
- [ ] Manual scenarios 4.1-4.9 executed on staging and recorded.
- [ ] No new deprecation/removal warnings beyond the documented list.
- [ ] Version sweep clean: no stray `2.3.0` references outside historical
  changelog entries and this plan's upgrade notes.
- [ ] Rollback drill (4.1 step 4) passes.

## 6. Post-publish verification

1. `v2.4.0` tag + GitHub release assets present; jar SHA-256 published.
2. Modrinth version lists loaders (bukkit/folia/paper/purpur/spigot) and game
   versions through 26.4; DemonZ project sync shows 2.4.0 as latest stable.
3. A server on 2.1.3 with `updates.source: auto` logs/offers 2.4.0 exactly
   once (no downgrade loop on repeated checks).
4. JitPack builds `com.github.DemonZ-Development:DZEconomy:2.4.0`.
5. First-days issue watch: any P1 (data loss, enable failure, economy
   duplication) triggers a 2.4.x hotfix; features wait for 2.5.x.
