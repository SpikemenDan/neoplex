# Custom Mod: Architecture Plan

Neoplex Core (mod ID `neoplexcore`) enforces the Plunder & Protect rules that no existing mod covers. Its code is in `mod/`.

## Ground rules

* **Server-side only.** It adds no items, blocks, packets, sounds or language files. Vanilla and modded clients
  join without it (tested with vanilla bot clients), and a fix is one jar swap plus a restart. If a client part
  is ever needed (coin textures, a HUD), it goes in a separate client mod shipped through an auto-updating pack.
* **Builds on existing mods.** Open Parties and Claims (OPAC) handles the claims and parties, Numismatics
  handles money, and Ragdoll Corpse handles corpses. This mod adds the rules around them.
* **Every number is a config option.** Values that are still undecided ship as placeholders in
  `world/serverconfig/neoplexcore-server.toml`. Money is counted in spurs, Numismatics' smallest coin.
* **Chat text is plain English.** Clients don't have the mod's language files, so it can't use translation keys.

## Modules

| Package | Job |
|---|---|
| `economy` | The `Economy` interface: bank balance, carried coins, withdraw and deposit. `NumismaticsEconomy` uses Numismatics accounts and coin items. `LedgerEconomy` is a fallback with balances stored in the mod's own data. Switching to custom coins later means writing one new class. `Payments` holds the shared rules: charge from the bank first, then carried coins, with any shortfall becoming debt, and pay debt first. |
| `data` | `PPData`, one saved-data file (`world/data/neoplexcore.dat`) holding player status, pending switches, debt, items kept from a Protected death, what was paid for each chunk, warrants and bounty state. |
| `rules/StatusService` | Protected or Plunderer. Going Protected costs a fee, every switch takes 24 real hours, and nothing switches during a fight. |
| `rules/CombatTracker` | Remembers PvP hits for 15 s. Used for combat logging, for blocking a switch mid-fight, and for kill credit. |
| `rules/ZoneService`, `rules/Owners` | Claimed chunks are safe zones and the rest is a plunder zone. Blocks PvP damage when either player is in a safe zone. Anything a player owns (Villager Recruits recruits, tamed wolves) counts as that player: their hits on another player's side are blocked in safe zones, allowed in plunder zones, and put both owners in combat. Owners are found through vanilla's `OwnableEntity` or a `getOwnerUUID()` method, so there's no compile-time link to Recruits. `/ppadmin owner` shows who owns the nearest mob. Gives a 5 s grace period after stepping out, which ends early if you attack someone. Shows "Safe zone" or "Plunder zone" above the hotbar. |
| `rules/DeathService` | Protected deaths: the penalty is a flat amount plus a percent of net worth, capped. It comes from the bank first, then carried coins, and any shortfall becomes debt. The inventory and XP are set aside before Ragdoll Corpse sees them, then given back on respawn. If a death leaves a Protected player in debt, they keep that death's items and have 24 hours to pay the debt off. If they don't, they become a Plunderer, and they can't cancel this with `/pp status` (`debtRevokesProtection`, `debtGraceHours`, `debtRevokeThreshold`). Plunderer deaths are left to Ragdoll Corpse, and their bank is never touched. |
| `land` | An OPAC claim-action listener runs on every claim (map screen, commands and area claims). Before a claim, it refuses warrant dimensions without a warrant, stronghold chunks plus a buffer around them, seeded decoy chunks, and claims the player can't afford. All of these refusals use the same message. After a claim, it charges the price, records it and uses up a warrant chunk. When a chunk is unclaimed, it refunds the donation share. The price is the base price + a % per chunk already owned − a team discount, × a multiplier while unopened loot chests remain, + the warrant fee. |
| `rules/BountyService` | One bounty a day on a random online player, with no repeats until everyone online has had one. The target's timer only runs while they're online. A non-teammate kill pays the killer, and surviving pays the target. |
| `bank` | Money is Numismatics coins in your hand, or virtual money in your Numismatics bank account. Coins go in and out at Numismatics bank terminals, or through `/bank` within 8 blocks of one. Only the government places terminals, so coins can't be banked at home and carried coins stay worth plundering. `/bank` is a vanilla chest menu, so players need no client mod. It shows the balance, debt, credit left and interest, and has buttons to deposit, withdraw and pay off debt. **Credit cards:** a server-side mixin into Numismatics lets a card purchase at a vendor, salepoint or depositor go through when the balance is short. It empties the account and puts the rest on the owner's debt, up to the credit limit. Death-penalty debt counts toward the limit, so it can block card spending. Taking coins out at a terminal never uses credit. Interest is added to debt once a real day. Money in the bank pays off debt every minute. `/ppadmin selftest credit` checks the mixin against whatever Numismatics version is installed. |
| `rules/MarketService`, `market/PriceBook` | The government buys items at listed prices that fall as an item is sold to it (halving after `elasticityUnits` sales) and recover with a 24 h half-life, never below 25%. It never buys food. Income pays off debt first. An item's **market value** is an average of what players recently paid for it in `/trade` (only trades of one kind of item for money count). Until players have traded it, the value is the government's current price, else the item's base value. `/price` shows it for the held item. |
| `market/BaseValues` | Every item starts with a **base value**. About 180 raw materials are set in the config (`baseValues`, `*` patterns allowed). About 2,000 more are worked out at server start from every recipe in the pack: the cheapest way to make it, plus 5% for the work. Recipe types with random or hidden costs (Create washing, crushing, sequenced assembly and similar) are left out (`ignoredRecipeTypes`). The other ~2,600 items, mostly decorative or mob-only, get a value by rarity (1, 16, 64 or 256). `/ppadmin values export` writes all of them to `neoplexcore-base-values.csv` for tuning. |
| `trade` | `/trade <player>` sends a request with clickable Accept/Deny. Both players get a shared 6-row chest window: your offer on the left, theirs on the right, coin buttons to add bank money, and the market value of each side in the bottom corners. Both must accept, and any change clears both accepts. The trade checks balances again at the end, then swaps items and money. Fighting, logging out, dying or moving apart cancels it and returns the items. |
| `market/PriceHistory`, `market/ChartMap`, `market/EconomyMenu` | Each traded item's value is kept hourly for 7 days and daily forever, plus an **economy index** (average traded price against base value, 100 = at base) and **money traded** per hour and day. `/economy` opens a chest menu with the index, the money traded in 24 h, and every traded or government-listed item with its value, base value and 24 h change. Clicking any of them draws its chart. `/chart [24h\|7d\|all]` charts the held item, and `/chart item <item>`, `/chart economy` and `/chart volume` chart anything. Charts are drawn on a vanilla map item (one per player, redrawn each time), so no client mod is needed. |
| `hud/BalanceSidebar` | Each player's scoreboard sidebar shows their own status, bank balance, carried coins and debt. It's sent to that player only. |
| `Commands`, `Events` | The player and admin commands, and the event hooks that connect it all. |

## Villager Recruits (pack mod, both sides)

Players hire recruits with Numismatics coins. The overrides are in `pack/server-config/recruits-server.toml`:
- Recruits' own claims and sieges are off (`AllowClaiming = false`), so Open Parties and Claims is the only land system.
- Hiring is paid in sprockets (16 each): recruit 8, bowman 12, crossbowman 16, shieldman 20, horseman 40, nomad 38. That's 128 to 640 spurs.
- Upkeep is 1 sprocket per recruit per hour. Unpaid recruits lose morale.
- Each player can have at most 20 recruits.
- Recruits load the chunks they're in, so they can patrol and fight in unloaded areas. Up to 20 per player keeps the load in check.
- The update check is off.

The licence is All Rights Reserved, so it's treated like Essential: players get it from Modrinth instead of a bundled zip.

## Decisions made in the skeleton (easy to change)

* **New players start as Plunderers**, because Protected is the paid option.
* **Penalty money vanishes**, and the government mints money for market sales and bounty rewards. There's no
  treasury account yet.
* **The bounty issuer is the government (automatic).** Admins can start one on a chosen player with
  `/ppadmin bounty start <player>`.
* **A Plunderer's carried coins drop with their items**, since they're physical Numismatics coins.
* **Plots stay with their owner when they leave a team.** OPAC already stores claims per player, so this
  needs no code.
* **Warrants are granted by admins** (`/ppadmin warrant`). They're counted in chunks per dimension, and each
  claim made under one also costs the warrant fee.

## Placeholder defaults (decide later)

| Setting | Default |
|---|---|
| Protection fee | 256 |
| Death penalty | 64 + 5% of net worth, capped at 4,096 |
| Land | 128 base, +5% per chunk owned, −2% per teammate (at most −30%), ×3 if loot remains, 50% refund |
| Warrant fee | 1,024 per chunk |
| Bounty | 60 online minutes; 512 for the kill, 256 for surviving |
| Market | iron 4, gold 8, diamond 64, coal 1, brass 6, andesite alloy 1. Prices halve after 512 sales, recover over 24 h, floor 25% |
| Base values | Raw materials in `baseValues` (e.g. log 0.5, cobblestone 0.1, iron ingot 4, gold ingot 8, diamond 64, netherite scrap via ancient debris 256). Crafted items cost their ingredients plus 5% |
| Trading | Within 16 blocks, requests last 60 s |
| Credit limit | 1,024 |
| Interest | 1% of debt per day, compounding |
| Terminal range for `/bank` | 8 blocks |

## Tested

* 14 unit tests: penalty and land price maths, government price curves, base values from recipes, price history and chart drawing.
* The full v0.1.14 server (80 jars plus this mod) boots cleanly. It picks the Numismatics backend and registers
  with OPAC.
* `/ppadmin selftest credit` passes 7 of 7 on the full v0.1.14 server with Numismatics 1.1.0. It checks card credit, the limit, and that terminal withdrawals don't use credit.
* Villager Recruits 1.15.2 boots with the full pack, and recruit owners are detected.
* On the full pack, base values come out for 2,000 items from 6,700 recipes in about 0.2 s.
* A bot test with two players passes all 61 checks on a minimal server (OPAC plus this mod, ledger economy):
  claim pricing and refunds, safe-zone PvP, the grace period, combat logging, the fee and 24 h switch,
  Protected deaths, the `/bank` menu, the market, the bounty, Nether warrants, the sidebar, `/trade` (window,
  values, money, accepts, swap, cancel), `/price`, base values, `/chart`, `/economy` and owned mobs in safe and plunder zones.

## Not yet tested or built

* **Charts over real time.** The hourly and daily history has unit tests, but no test has run for a real day.
* **New default config values only reach a fresh config file.** Delete `neoplexcore-server.toml` before
  launch so the server writes the current defaults.
* **Daily interest** has only been checked in code review. A real day hasn't passed in a test.
* **Numismatics in game.** It needs Create on the client, so bots can't join. Test bank and carried-coin
  penalties with a real player.
* **Stronghold refusal.** Not tested on a real stronghold yet. The bot world was flat.
* **Curios and Accessories slots** are not kept on a Protected death (the pack doesn't use them yet).
* **Nothing tracks the time for a protection renewal yet.** The renewal period is still undecided.
* **The court, fines and government roles** are still to design. Admin commands are op level 2, which LuckPerms
  can grant to a "government" group.
