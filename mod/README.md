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
start in `config/neoplexcore-server.toml` and reload when the file is saved.

## Commands

| Command | Who | What |
|---|---|---|
| `/pp` | everyone | Status, bank, carried coins, debt, zone |
| `/pp status protected` / `rogue` | everyone | Queue a switch (24 h delay, fee to go Protected, not mid-fight). Repeat your current status to cancel |
| `/pp debt pay <amount>` | everyone | Pay off debt |
| right-click a certified bank book on a lectern | everyone | Bank menu: balance, debt, credit left, interest, deposit and withdraw coins, pay off debt, choose cash-first or bank-first payments. There is no /bank command |
| `/trade <player>`, `/trade accept\|deny <player>` | everyone | Trade window: items plus bank money, market value shown, both must accept |
| `/price` | everyone | Government price, stock and target price of the held item (crafted items: base value only) |
| place a bank terminal (bought, not craftable) with a chest or vault under it | everyone | Your ATM: others use their accounts there and pay your fee. Sneak-right-click to set the fee (up to 10% in Rogue Zones, 3% on claimed land) |
| right-click a certified market book on a lectern | everyone | Government market (raw materials only): shift-click a stack to sell, click shelf items to buy |
| `/gov`, `/gov index`, `/gov tax` | everyone | Government roster, price index and wage, your farm tax so far today |
| `/handle`, `/handle list`, `/handle settings`, `/handle vote <id> yes\|no` | everyone (votes: Protected) | Open proposals, history, settings, vote |
| `/handle propose <setting> <value>` | Economist | Propose a change; also `stopBuying`, `resumeBuying <item>`, `printMoney <amount>`, `targetPrice <item> <spurs\|auto>`, `targetSupply <item> <amount\|auto>` |
| `/gov hire\|fire <player>` | President, Treasurer, Infrastructure Minister, Sheriff | Government employees (paid per active hour) |
| `/gov pay <player> <amount> <reason>`, `/gov treasury` | Treasurer (report: President and Economist too) | Pay from the treasury, treasury report |
| `/gov fine <player> <amount> <reason>`, `/gov bounty <player>` | Sheriff (fines: justices too) | Fines go to the treasury, unpaid becomes debt |
| `/gov warehouse ...`, `/gov counter ...`, `/gov service ...` | Infrastructure Minister, President | Same as the admin tools below, plus service areas (`add <name> train\|road\|service <from> <to>`, `rule <name> protected\|plunderer free\|pay\|banned`, `fee`, `remove`, `list`) |
| `/gov override <id> true\|false` | President | Force or veto a proposal (logged) |
| `/economy` | everyone | Economy menu: index, money traded, every traded item's value and 24 h change. Click for a chart |
| `/chart [24h\|7d\|all]`, `/chart item <item> [range]`, `/chart economy\|volume [range]` | everyone | Price chart on a map item |
| `/gov warrant <player> land <chunks>` | President, Infrastructure Minister | Let a Rogue buy that many chunks |
| `/land name <name>`, `/land section <name>` | land owners | Name your land, or part of it |
| `/land price` | everyone | Price of the chunk you stand in (only that chunk) |
| `/bounty` | everyone | Current bounty |
| `/ppadmin setstatus <player> protected\|plunderer` | op 2 | Set status now |
| `/ppadmin warrant <player> <dimension> <chunks>` | op 2 | Allow claims in the Nether/End |
| `/ppadmin pay <player> <amount>`, `/ppadmin debt <player> <amount>` | op 2 | Government payment, set debt |
| `/ppadmin bounty start [player]`, `/ppadmin bounty clear` | op 2 | Manage the bounty |
| `/ppadmin info <player>` | op 2 | Same as `/pp` for someone else |
| `/ppadmin owner` | op 2 | Who owns the nearest mob (checks hired recruits are linked to their player) |
| `/ppadmin values export`, `/ppadmin values recompute` | op 2 | Write every item's base value to `neoplexcore-base-values.csv`, or work them out again after a config change |
| `/ppadmin warehouse add\|remove <pos>`, `list`, `audit`, `accept` | op 2 | Warehouse vaults and the stock audit |
| `/ppadmin counter book <name>` (hold a Book and Quill), `counter intake\|shelf <name> <pos>`, `remove`, `list` | op 2 | Certified market books and their chests. Re-certifying a name voids the old book |
| `/ppadmin bank book <name>` (hold a Book and Quill), `bank vault <name> <pos>`, `bank government` (look at an ATM) | op 2 | Certified bank book, the government bank's coin vault, make an ATM a government one (also `/gov bank ...` for the Treasurer, Minister or President) |
| `/ppadmin treasury`, `/ppadmin treasury print <amount>` | op 2 | Money positions and flows, emergency printing (logged) |
| `/ppadmin market stop\|allow <item>` | op 2 | Stop or resume government buying of an item |
| `/ppadmin role set <role> <player>`, `/ppadmin role clear <player>` | op 2 | Assign election winners (president, economist, treasurer, minister, sheriff, justice) |
| `/ppadmin handle <id> true\|false`, `/ppadmin tax bill`, `/ppadmin index` | op 2 | Override a vote, bill farm tax now, apply the index to Recruits now |
| `/ppadmin selftest credit` | op 2 | Checks card credit still works with the installed Numismatics. Run it after updating Numismatics |

Claiming itself still uses Open Parties and Claims (`/oclaims claim` or its map screen); this mod prices it.

## Tests

* Unit tests: `./gradlew test` (21: penalty, land, stock prices, votes and pay, base values, history, charts).
* Bot test: `e2e/test.js` starts a minimal server (NeoForge + Open Parties and Claims + this jar, ledger
  economy) and drives two bot players through 134 checks: claims and refunds, safe-zone PvP, grace period,
  combat logging, status switching, Protected deaths, the bank menu, the government market and treasury, roles and votes, farm tax, service fees, bounty, Nether warrants,
  sidebar, trading, prices, charts and the economy menu.
  `cd e2e && npm install && node test.js /path/to/test-server`.
