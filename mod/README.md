# Neoplex Core (`neoplexcore`)

Server-side NeoForge 1.21.1 mod that enforces the server's rules. Players never install it: a fix is one jar
swap on the host and a restart. Design: [`../docs/custom-mod.md`](../docs/custom-mod.md).

## Build

```
./gradlew build          # jar in build/libs/, runs unit tests
```

Needs Java 21. Open Parties and Claims and Numismatics are compile-only dependencies fetched from Modrinth.

## Install

Copy `build/libs/neoplex-core-<version>.jar` into the server's `mods/` folder. Settings are created on first
start in `world/serverconfig/neoplexcore-server.toml` and reload when the file is saved.

## Commands

| Command | Who | What |
|---|---|---|
| `/pp` | everyone | Status, bank, carried coins, debt, zone |
| `/pp status protected` / `plunderer` | everyone | Queue a switch (24 h delay, fee to go Protected, not mid-fight). Repeat your current status to cancel |
| `/pp debt pay <amount>` | everyone | Pay off debt |
| `/bank` | everyone | Bank menu: balance, debt, credit left, interest. Deposit and withdraw coins (near a bank terminal), pay off debt |
| `/trade <player>`, `/trade accept\|deny <player>` | everyone | Trade window: items plus bank money, market value shown, both must accept |
| `/price` | everyone | Market value and base value of the held item |
| `/economy` | everyone | Economy menu: index, money traded, every traded item's value and 24 h change. Click for a chart |
| `/chart [24h\|7d\|all]`, `/chart item <item> [range]`, `/chart economy\|volume [range]` | everyone | Price chart on a map item |
| `/land price` | everyone | Price of the chunk you stand in (only that chunk) |
| `/bounty` | everyone | Current bounty |
| `/market prices`, `/market sell [all]` | everyone | Sell held items to the government market (never food) |
| `/ppadmin setstatus <player> protected\|plunderer` | op 2 | Set status now |
| `/ppadmin warrant <player> <dimension> <chunks>` | op 2 | Allow claims in the Nether/End |
| `/ppadmin pay <player> <amount>`, `/ppadmin debt <player> <amount>` | op 2 | Government payment, set debt |
| `/ppadmin bounty start [player]`, `/ppadmin bounty clear` | op 2 | Manage the bounty |
| `/ppadmin info <player>` | op 2 | Same as `/pp` for someone else |
| `/ppadmin owner` | op 2 | Who owns the nearest mob (checks hired recruits are linked to their player) |
| `/ppadmin values export`, `/ppadmin values recompute` | op 2 | Write every item's base value to `neoplexcore-base-values.csv`, or work them out again after a config change |
| `/ppadmin selftest credit` | op 2 | Checks card credit still works with the installed Numismatics. Run it after updating Numismatics |

Claiming itself still uses Open Parties and Claims (`/oclaims claim` or its map screen); this mod prices it.

## Tests

* Unit tests: `./gradlew test` (14: penalty, land, market price curves, base values, history, charts).
* Bot test: `e2e/test.js` starts a minimal server (NeoForge + Open Parties and Claims + this jar, ledger
  economy) and drives two bot players through 61 checks: claims and refunds, safe-zone PvP, grace period,
  combat logging, status switching, Protected deaths, the bank menu, market, bounty, Nether warrants,
  sidebar, trading, prices, charts and the economy menu.
  `cd e2e && npm install && node test.js /path/to/test-server`.
