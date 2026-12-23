# Custom Mod: Architecture Plan

Neoplex Core (mod ID `neoplexcore`) enforces the Neoplex rules that no existing mod covers. Its code is in `mod/`.

Older notes below say "Plunderer" and "plunder zone". Players see "Rogue" and "Rogue Zone".

## Ground rules

* **Server-side only.** It adds no items, blocks, packets, sounds or language files. Vanilla and modded clients
  join without it (tested with vanilla bot clients), and a fix is one jar swap plus a restart. If a client part
  is ever needed (coin textures, a HUD), it goes in a separate client mod shipped through an auto-updating pack.
* **Builds on existing mods.** Open Parties and Claims (OPAC) handles the claims and parties, Numismatics
  handles money, and Ragdoll Corpse handles corpses. This mod adds the rules around them.
* **Every number is a config option.** Values that are still undecided ship as placeholders in
  `config/neoplexcore-server.toml`. Money is shown as Plex (`currencyName`); 1 Plex = 1 spur, Numismatics' smallest coin.
* **Chat text is plain English.** Clients don't have the mod's language files, so it can't use translation keys.

## Modules

| Package | Job |
|---|---|
| `economy` | The `Economy` interface: bank balance, carried coins, withdraw and deposit. `NumismaticsEconomy` uses Numismatics accounts and coin items. `LedgerEconomy` is a fallback with balances stored in the mod's own data. Switching to custom coins later means writing one new class. `Payments` holds the shared rules: charge from the bank first, then carried coins, with any shortfall becoming debt, and pay debt first. |
| `data` | `PPData`, one saved-data file (`world/data/neoplexcore.dat`) holding player status, pending switches, debt, items kept from a Protected death, what was paid for each chunk, warrants and bounty state. |
| `rules/StatusService` | Protected or Plunderer. Going Protected costs a fee, every switch takes 24 real hours, and nothing switches during a fight. |
| `rules/CombatTracker` | Remembers PvP hits for 15 s. Used for combat logging, for blocking a switch mid-fight, and for kill credit. |
| `rules/ZoneService`, `rules/Owners` | Claimed chunks are safe zones and the rest is a plunder zone. Blocks PvP damage when either player is in a safe zone. Anything a player owns (Villager Recruits recruits, tamed wolves) counts as that player: their hits on another player's side are blocked in safe zones, allowed in plunder zones, and put both owners in combat. Owners are found through vanilla's `OwnableEntity` or a `getOwnerUUID()` method, so there's no compile-time link to Recruits. `/ppadmin owner` shows who owns the nearest mob. Gives a 5 s grace period after stepping out, which ends early if you attack someone. Shows "Safe zone" or "Plunder zone" above the hotbar. |
| `rules/DeathService` | Protected deaths cost `deathCarriedPercent` (10%) of what the player carries (items at base value plus coins), from the bank first, never touching the next day's protection fee; the rest becomes debt. Dying into debt never makes anyone a Rogue (`debtRevokesProtection` false). A non-teammate Rogue killer gets half of what was paid. The inventory and XP are set aside before Ragdoll Corpse sees them, then given back on respawn. Rogue deaths are left to Ragdoll Corpse, and their bank is never touched. |
| `land` | An OPAC claim-action listener runs on every claim (map screen, commands and area claims). Before a claim, it refuses warrant dimensions without a warrant, stronghold chunks plus a buffer around them, seeded decoy chunks, and claims the player can't afford. All of these refusals use the same message. After a claim, it charges the price, records it and uses up a warrant chunk. When a chunk is unclaimed, it refunds the donation share. The price is the base price, 5% higher for each chunk the buyer already owns (compounding), × a multiplier while unopened loot chests remain, + the warrant fee. Teams don't change it. |
| `rules/BountyService` | One bounty a day on a random online player, with no repeats until everyone online has had one. The target's timer only runs while they're online. A non-teammate kill pays the killer, and surviving pays the target. |
| `bank` | Money is Numismatics coins in your hand, or virtual money in your Numismatics bank account. Coins go in and out at a certified bank book on a lectern, or at a player's ATM (see ATMs and robbery below). There is no `/bank` command. The bank is a vanilla chest menu, so players need no client mod. It shows the balance, debt, credit left and interest, and has buttons to deposit, withdraw and pay off debt. **Credit cards:** a server-side mixin into Numismatics lets a card purchase at a vendor, salepoint or depositor go through when the balance is short. It empties the account and puts the rest on the owner's debt, up to the credit limit. Death-penalty debt counts toward the limit, so it can block card spending. Taking coins out at a terminal never uses credit. Interest is added to debt once a real day. Money in the bank pays off debt every minute. `/ppadmin selftest credit` checks the mixin against whatever Numismatics version is installed. |
| `economy/Treasury` | The government's own money. It starts at 50,000 (`startingTreasury`) and only pays out what it holds, so money is never created except by a voted `printMoney`. Penalties, fees, land, warrants, farm tax, fines and government sales flow in. Wages, bounties, refunds, purchases from players and card credit flow out. Every flow is totalled per day by category. **Coins in circulation** = money issued − treasury − bank balances, so a negative number means money appeared from nowhere and is flagged. `/ppadmin treasury` (or `/gov treasury` for the Treasurer) shows it all, and `/chart money` charts the treasury, banks, coins and debt. |
| `market/Warehouse`, `market/CounterMenu`, `market/PriceBook` | The government market, for **raw materials only** (config `rawGoods`: no crafted goods or cooked food; metals trade as ingots only, so changing an item's form can't earn a profit). Any item can have its own target price and target supply (`itemTargets`, changed by a `targetPrice` or `targetSupply` vote). The **warehouse** is any set of registered containers (Create Item Vaults in practice), force-loaded and counted every 5 s. The **price** of an item comes from stock alone: price = 2 × base × T ÷ (T + stock), where T is a normal stock worth 4,096 spurs. An empty warehouse pays twice base, a normal stock pays base, and there is no floor. Buying and selling use the same price, unit by unit, so flipping or splitting a sale gains nothing. Food sold by the government carries a 20% surcharge. There are no buy or sell commands: players use a **certified market book** on a lectern. `/gov counter book <name>` turns a held Book and Quill into the book; its pages show the counter's status and shelf prices and rewrite themselves every minute. Right-clicking the lectern opens a chest menu instead of the book, so nobody can take it. Copies and books from an older certification are ordinary books. Shift-click a stack to sell it into the counter's intake chest, or buy from the shelf chest. A full warehouse pauses all sales to the government, and it's announced. If the treasury runs dry, the government stops buying. The government buys only stackable, undamaged, plain items, never containers or coins. An **audit** each hour compares the counted stock with what the market's own trades say it should be, and flags a gap that lasts 3 checks (theft or untracked moves). Every sale, purchase and trade is in `neoplexcore-court.log`. `/price` shows the held item's price, stock and base value. |
| `gov/Government`, `gov/Role` | Elected roles: President, Economist, Treasurer, Infrastructure Minister, Sheriff and three Supreme Court justices. Elections happen outside the game, and an admin assigns winners with `/ppadmin role set`. Only Protected players can hold a role, one each. Becoming a Plunderer loses it and a special election is announced. The President, Treasurer, Infrastructure Minister and Sheriff hire **employees** with `/gov hire`. Employees earn `wageBase` (48) per active (not AFK) hour, up to 8 hours a day, scaled by the pay factor and paid from the treasury. |
| `gov/Policy` | `/handle`: the Economist proposes a new value for any number or on/off setting (`/handle settings` lists them), or `stopBuying`/`resumeBuying <item>` or `printMoney <amount>`. Everyone is told. Players who were Protected when it was proposed vote with `/handle vote <id> yes\|no` for 24 hours. It passes with a yes majority and a quorum of a quarter of Protected players active in the last 7 days, never fewer than 3. The President breaks ties. The President (`/gov override`) or an admin (`/ppadmin handle`) can force or veto a proposal. Every step is logged. |
| `gov/PriceIndex` | A daily **price index**: the government price of a basket (logs, iron, coal, redstone, wheat, cobblestone, copper, string, beef, leather) against base value, counting only items in stock. Its 7-day average moves the **pay factor** by at most 5% a day. The pay factor scales government wages and Villager Recruits' hire and upkeep costs, which are set live by reflection. |
| `gov/FarmTax` | Production on player claims is taxed: harvested crops 5% and mob drops 10% of base value, and shearing or milking 5%. It's charged to the claim owner, billed once a day, and anything unpaid becomes debt. Plunder zones and server claims aren't taxed. `/gov tax` shows what you owe so far today. |
| `gov/Services` | Government **service areas** are exact boxes (a station, a road, a building), set with `/gov service add <name> train\|road\|service <from> <to>`. Each has a rule per status: free, pay or banned. The default is Protected free and Plunderers pay. Fees only apply inside safe zones. **Train**: the fare (16) is charged once per ride while seated; if banned or broke you're dismounted. **Road**: a 1-hour pass (32); if banned or broke you're pushed back and dismounted. **Service**: a fee per entry (32); if banned or broke you're pushed back. |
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
- Recruits don't load chunks.
- The update check is off.

The licence is All Rights Reserved, so it's treated like Essential: players get it from Modrinth instead of a bundled zip.

## Decisions made in the skeleton (easy to change)

* **New players start as Plunderers**, because Protected is the paid option.
* **Penalty money goes to the treasury**, and the treasury pays for market purchases, wages and bounties.
  Money is only created by a voted `printMoney`.
* **Plunderers pay for government services, but aren't banned** by default. Each service area can be set to
  `banned` for Plunderers with `/gov service rule`.
* **Counters and banks are certified books on lecterns** (user's choice, 2026-12-21), not special blocks.
* **The bank is physical.** There is no /bank command: a certified bank book on a lectern opens the bank menu (deposit, withdraw, pay debt, payment order). Placed terminals work as ATMs.
* **Net worth is bank money only** (`penaltyCountsCash = false`). Penalties are a percent of the bank balance, paid bank first then cash, or cash first if the player chose that at a bank.
* **0.8.0 (user 2026-12-22):**
  * Names: players see "Rogue" and "Rogue Zone" (internally still Status.PLUNDERER, saved data and config keys unchanged; `/pp status rogue` and `plunderer` both work).
  * Handmade food (off by default since 0.11.5, `handmadeFood`): a capability provider registered ahead of the mods' own gives machines (any side-specified query that isn't a vanilla hopper) an empty inventory for cooking stations (`handmadeStations`: FD pot, board, skillet, stove, End stove, Miner's copper pot, Nether stove, blazier, Ube's baking mat, smoker). Hoppers allowed (`allowHoppers`). Create deployers (fake players) can't use stations. Create machine recipes that make food are removed (`machineFoodRecipeTypes`, 136 in the pack), and encased fans can't smoke or blast food (mixin). Hoppers alone can still run a pot unattended (ingredients and bowls in, meals out), so this slows automation rather than ending it.
  * Disabled items (`disabledItems`, empty by default): removed from inventories, item frames and drops; adding minecraft:elytra also stops gliding. Off because the user picked Aileron.
  * Land names: `/land name <name>` renames the land you stand in (OPAC claims name of its sub-config), `/land section <name>` moves the chunk into a separately named section. Entering a different land shows a title: its name and "Safe zone · owner, party/nation"; all wilderness shows "Rogue Zone", so strongholds and decoys look the same.
  * Rogue kills: a Rogue (not a teammate) killing a Protected player replaces the normal penalty with 10% of the victim's carried value (items at base value, coins at face, `rogueKillPercent`), charged bank first; the killer gets 50% of what was actually paid (`rogueKillKillerShare`), the treasury keeps the rest.
  * Airships: AeroClaims protection (player breaking and using, explosions, Create tools, Big Cannons) is skipped for ships over Rogue Zones (`rogueShipsUnprotected`). Not covered: Create drills and saws on claimed ships (AeroClaims' kineticBlockProtection).
  * Warrants (0.10.0, user 2026-12-22): the Sheriff's only permissions. A Supreme Court justice runs `/warrant issue <player> <move,search,seize,break|all> [hours] <reason>` (default 24h, max 168h); `/warrant revoke <player>`, `/warrant list`. move = use controls and fuel parts of the player's claimed ships (not storage); search = look-only view of their containers on their land and ships; seize = click to take items; break = break blocks on their land and ships (mixins on OPAC CommonEvents and AeroClaims). Countdown boss bar per warrant on the Sheriff. Everything goes to the court log. Without a warrant nobody but the owner's team can touch things in safe zones.
  * 0.11.0 (audit fixes + settings, user 2026-12-22). Every value below is a setting in neoplexcore-server.toml and can be changed in game with `/ppadmin config list|get|set` (lists use `;`). `handleLocked` lists the settings /handle votes can't change.
    * Currency `currencyName`/`currencySingular` = Plex.
    * Protection: `protectionDailyFee` 36 a day (charged only on days you log in, `protectionChargeLoginDaysOnly`), joining fee = `protectionJoinDays` 7 days = 252. Can't pay → Rogue. Auto-repay leaves `protectionReserveDays` 1 day's fee in the bank.
    * Death: every Protected death costs `deathCarriedPercent` 10% of what you carry (items at base value + coins), bank first. A non-teammate Rogue killer gets `rogueKillKillerShare` 0.5, the rest goes to the treasury. Death debt no longer makes you a Rogue (`debtRevokesProtection` false). Unpaid court fines and farm tax start a `finesGraceHours` 24h countdown to Rogue (`finesRevokeProtection`). XP level and bar are restored exactly.
    * Court: only justices fine. `/gov offenses`, `/gov charge <player> <offense>` from `offenses` (Theft 128 + return the items, Griefing 256 + repairs, Trap kill in a safe zone 512), repeats multiply by `repeatOffenseMultiplier` 2. `/gov reverse <id>` undoes an override; overrides can't print money. `voteMajority` 0.5.
    * Government: officials paid automatically per active hour (`roleWages`), employees accrue hours and their hirer pays with `/gov payroll`. `/gov pay` capped by `govPayDailyLimit` 2048 a day, not to yourself, announced. Jobs are Protected-only and lost on turning Rogue. Terms: `termDaysDefault` 14, `termDays` JUSTICE=28, `firstMonthTermDays` 7; ended terms are announced and admins reminded (`vacateOnTermEnd` false). `roleSeats`, `hiringRoles`.
    * Custom roles: `/ppadmin role create <id> <seats> <termDays> <wage> <powers> <name>` (powers joined with + or comma, e.g. enforce+hire; court and enforce together trigger a warning: hire, treasury, pay, warehouse, services, bank, landwarrants, court, enforce, propose; never override/printing), `/ppadmin role edit|delete|list`, `/gov roles`.
    * Land: claim only the chunk you stand in (`claimOnlyWhereStanding`), refused with "Stand in this chunk to claim it." before any other check. Decoys come in `decoyGroupSize` 3x3 groups. Officials and employees can build and open things on government land (`govLandAccess`).
    * Bounty: timer counts only in Rogue Zones; `bountiesPerDay` 1. ATM robbery: alarm on opening, bounty 25% of coins actually taken (breaking the drawer = all of it). Death clears a robber's fight tag. Road passes survive restarts. `atmFeeSteps`.
    * Warrants/impound: the search/seize view re-checks warrant, distance (8 blocks) and block on every click and pages through big vaults; `/warrant` is for court/enforce roles only; impound lots only on government land; unclaimed ships in a lot are locked for all but the Sheriff; `/impound pay` charges `impoundFee` per impounded ship and unlocks each for `impoundUnlockMinutes` 30 (saved); boss bar shows each power's time.
  * 0.11.1–0.11.2: a death leaves one day's protection fee in the bank (the rest becomes debt), and a fee missed right after a death becomes debt once; robbery bounty limits `robberyBountiesPerDay` 1 and `robberyBountyMax` 512; `/impound pay` only counts ships seen in a lot in the last 15 minutes.
  * 0.11.3: the daily random bounty is a permanent rule (user 2026-12-23): `bountyEnabled` and `bountiesPerDay` can never be changed by a `/handle` vote (hard-coded, and also in the `handleLocked` default). The Sheriff can pause it with `/gov bounty pause <hours>` (up to `bountyPauseMaxHours`, default 72) and restart it with `/gov bounty resume`. Players in spectator, such as MixAuth's offline-mode login screen, don't count as having played that day for the protection fee and don't run the bounty timer. Existing servers keep their old `handleLocked` list until `config/neoplexcore-server.toml` is deleted, but the bounty lock works either way.
  * 0.11.4: Desi Delight's Tandoor (`zenadesidelight:tandoor_be`) joins `handmadeStations`, so Create machines can't feed it (hoppers still can). Its Handi is a plain block with nothing to automate.
  * 0.11.5: the Create food-automation block is OFF by default (user 2026-12-23: too harsh). `handmadeFood` now defaults to false, so Create funnels, chutes, arms and deployers can use cooking stations, Create's food recipes stay, and fans can cook food. Set `handmadeFood true` with `/ppadmin config set` to bring all of it back; the station list (incl. the Desi Delight tandoor) is kept. Villagers and traders still never sell food (`noFoodTrades`).
  * Impound (0.10.0): `/gov service add <name> impound <from> <to>` marks an impound lot (no entry fee). A claimed ship parked there is locked for everyone but the Sheriff until its owner pays `impoundFee` (256) with `/impound pay`, which unlocks it for 30 minutes.
  * No team discount (0.9.1, user 2026-12-22): land price depends only on the buyer's own chunk count; teams are cosmetic for price. Settings teamDiscountPerMember/teamDiscountMax removed.
  * Look (0.8.2): Theme.java holds the palette. Orange #F26B1D accent, white text, gray detail; chat lines start with an orange marker; green and red stay only for safe vs Rogue and good vs bad.
  * No food trades (0.8.1, `noFoodTrades`): villager and wandering trader listings that roll a food result are skipped, and food offers a merchant already has are removed when a player opens it.
  * /trade: a one-sided offer shows "Accept gift" and is logged as [gift].
* **0.13.0, no taking government money (user 2026-12-23):**
  * Officials can never take money out of the treasury: `/gov pay` is gone. Automatic official wages and `/gov payroll` (hours worked) stay. Anyone can `/gov donate <amount>` from their bank; donations can't be taken back.
  * Shipping pays by document. A delivery at a dock creates no money: it leaves a **shipping receipt** (paper with a unique number and a fixed value) in the dock. Whoever right-clicks the government bank book holding it cashes it: they get the commission (10-20% by distance), the government gets the rest as new money up to its savings limit. Each receipt pays once; copies are worthless. Receipts never expire and can be stolen.
  * The Mainland pays a fixed price: count x the item's base value (its target price if it has one) x `mainlandPriceMultiplier` (default 1.0). It never moves with stock or the treasury. Unhauled goods still auto-ship at 50% of that. `mainlandRateDailyChange` and `mainlandRateMax` are removed.
  * `/handle` needs a court document: a justice runs `/handle issue <player> <setting> <value>`, and that player runs `/handle use <id>` once. Both are announced and court-logged; `/handle revoke <id>` cancels one. In-game proposals, votes, quorum and `/gov override` are removed (elections and votes happen outside the game). `handleLocked` and the permanent daily bounty stay.
  * The government bank is the mint: depositing turns coins into bank money (into the vault, or melted if it's full), withdrawing turns bank money into coins (from the vault, minted if it runs short). The treasury is never involved, so deposits always work.
  * Sheriff: `/warrant unclaim` while looking at a claimed ship removes its AeroClaims claim, only with an active move warrant on the ship's owner and only in a Safe Zone. The Sheriff then breaks the claim block and places their own until the owner pays. Court-logged; the owner is told. Untested with real Aeronautics ships.
  * Cut (players handle these): treasury-paid ATM robbery bounty (the alarm and fight tag stay), term timers and reminders, entry fees for plain service areas (train and road fares stay), `/land section`, the handmade-food code and `disabledItems`.
  * Fixes: goods taken from the vaults for a shipment aren't flagged by the theft audit or shipped twice by auto-ship; active players count Drifters too.
* **0.12.0, economy redesign (user 2026-12-23, design doc "Next version: money and shipping"):**
  * Names players see: Settlers (insured, internal PROTECTED), Drifters (internal PLUNDERER), Safe Zones, Rogue Lands, insurance. `/pp status settler|drifter` (old words still work). Saved data and setting keys are unchanged.
  * Money: the treasury is conserved and pays for market purchases, wages, robbery bounties and `/gov pay` (no daily limit now, `govPayDailyLimit 0`). New money only from shipping to the Mainland and the daily bounty (plus land refunds and a Drifter killer's half). Land price, Drifter land fees, insurance and death costs disappear. Fines, fares, warrant fees and ATM tax go to the treasury. `/ppadmin treasury` checks money in circulation against created minus removed. `/handle printMoney` is gone.
  * Insurance and land are paid from the bank only, with a warning when the bank can't cover tomorrow. Other bills: bank first, then coins. A bill you can't pay becomes debt; debt never grows (`interestPercentPerDay 0`) and there's no buying on credit (`creditLimit 0`, cards spend what's in the bank). Debt from death costs or insurance disappears when repaid; the rest goes to the treasury. Drifter land repossession: `landRepossessDebt` (1,024).
  * Death: "Your insurance kicked in: the government recovered your items and shipped them back to you. Recovery fee: X (10% of what you carried)."
  * Market: prices depend only on base value and stock (no price level, no daily sales limit). Normal stock scales with active players: `normalStockPlayers` 20, `normalStockMin` 0.4, `normalStockMax` 5. Active = 3 hours played in the last 7 days (`activeMinHours`).
  * Farm tax is taken as goods from the drops into the market vaults (`taxCrops` 5%, `taxMobs` 10%), fractions carried over; nothing is taken when the vaults are full. `/gov tax` shows today's count.
  * Shipping: each day 10% of each item's stock is the shipment (`dailyShipmentShare`). Admins mark trade ports (`/ppadmin port add|retire|remove|list`, `portRadius` 16, `portRetireDays` 7). The President or Infrastructure Minister registers a container at a port as a player's dock (`/gov dock add <player> <pos>`, `remove`, `list`). Shipment goods unloaded there ship once a minute: value = market sell value × Mainland rate; the dock owner gets the commission (`haulPayMin` 10% at `launchBorder` 8,000, rising with distance to `haulPayMax` 20%), the government the rest, up to the savings limit (`savingsPerPlayer` 1,000 × active players, at least `savingsMinPlayers` 8). What isn't delivered ships by itself at day change at `autoShipShare` 50%, all to the government. Mainland rate moves up to `mainlandRateDailyChange` 10% a day toward √(savings limit ÷ treasury), 1 to `mainlandRateMax` 3. `/ship`, `/ship ports`, `/ship docks`; `/ppadmin shipday`, `/ppadmin shipdocks`, `/ppadmin econday` run things now. `mainlandName` "the Mainland".
  * Government: everyone can vote and hold office, Drifters included; voting needs `activeMinHours` in the 7 days before the proposal, quorum a quarter of those (min 3). The President or Infrastructure Minister can also grant Nether and End warrants (`/gov warrant <player> <dimension> <chunks>`). Sheriff warrants are unchanged.
  * Removed: impound lots and `/impound` (players use AeroClaims claims; old saved lots are ignored), the fixed fine list and repeat multiplier (`/gov fine <player> <amount> <reason>`), ATM fee caps (`atmFeeMax`/`atmFeeMaxSafe` 1 = no cap; Safe Zone ATM tax stays).
* **Performance (0.7.1):** `/ppadmin perf` shows Neoplex Core's own cost per part (`/ppadmin perf reset` to start over). Bot test measured 0.035 ms per tick on average. Market books and menus reuse the stock count instead of re-counting every vault, books only update when their pages change, and the damage hook skips the owner lookup when the attacker isn't a player or owned mob.
* **Plunderer land (0.7.0):** Plunderers need a land warrant (`/gov warrant <player> land <chunks>`, President or Infrastructure Minister; `/ppadmin warrant <player> land <chunks>`) to buy a chunk, and pay 256 extra per chunk on top of the normal price. Land owned by a Plunderer stays a safe zone but pays a daily fee of 32 per chunk (scaled by the pay factor), charged bank first, the rest as debt. A Protected player who becomes a Plunderer keeps their land and starts paying. While a Plunderer's debt is over the credit limit, each daily bill takes back one chunk with no refund. Land prices now compound: each chunk costs 5% more than the last (`compoundPrice`). `/ppadmin landfee bill` bills now.
* **ATMs and robbery (0.6.0):** bank terminals can't be crafted (`removedRecipes`), only bought from the government (base value 2,048). A placed terminal is its placer's ATM; the container under it is the cash drawer (a vault under several terminals makes a player bank). Withdrawals take drawer coins and move account money from customer to owner plus a fee; deposits do the reverse minus the fee. Plunder-zone ATMs: fee cap 10%, no tax, and they can be robbed (opening or breaking the drawer: alarm to owner and Sheriff, 60 s fight tag, bounty of 25% of the drawer paid by the treasury, court log). Safe-zone ATMs: cap 3%, 10% of fees taxed, never robbable. The government bank's vault (`bank vault`) and government ATMs can't be opened or broken by non-government players. No government bank raids (user's choice). Details in the economy design doc.
* **Net worth leaderboard**: the scoreboard objective `networth` holds every player's bank balance. A Create Display Link on a command block, set to Scoreboard / networth, shows it on a Display Board.
* **The bounty issuer is the government (automatic).** Admins can start one on a chosen player with
  `/ppadmin bounty start <player>`.
* **A Plunderer's carried coins drop with their items**, since they're physical Numismatics coins.
* **Plots stay with their owner when they leave a team.** OPAC already stores claims per player, so this
  needs no code.
* **Nether and End warrants are granted by admins** (`/ppadmin warrant`). Rogue land warrants also come from the President or Infrastructure Minister (`/gov warrant`). They're counted in chunks per dimension, and each
  claim made under one also costs the warrant fee.

## Placeholder defaults (decide later)

| Setting | Default |
|---|---|
| Protection fee | 252 to join (7 days), then 36 per day played |
| Death cost | 10% of what you carry (items at base value + coins), bank first; flat, bank % and cap are 0 |
| Rogue kill | same death cost; half goes to the Rogue |
| Rogue land | 256 extra per chunk, then 32 per chunk per day |
| Land | 128 base, +5% per chunk owned (compounding; only the buyer's own land counts, no team discount), ×3 if loot remains, 50% refund |
| Warrant fee | 1,024 per chunk |
| Bounty | 60 online minutes; 512 for the kill, 256 for surviving |
| Market | Price = 2 × base × T ÷ (T + stock), T = 4,096 spurs' worth (1 to 16,384 items). No floor. Food +20% when the government sells |
| Treasury | Starts at 50,000 |
| Government | Wage 48 per active hour (8 h a day max, AFK after 5 min). Votes last 24 h, quorum ¼ of active Protected (min 3, active = 7 days) |
| Price index | 10-item basket, 7-day average, pay moves at most 5% a day |
| Farm tax | Crops 5%, mob drops 10%, animal products 5% of base value, billed daily |
| Services | Train fare 16, road pass 32 for 60 min, other services 32 per entry |
| Base values | Raw materials in `baseValues` (e.g. log 0.5, cobblestone 0.1, iron ingot 4, gold ingot 8, diamond 64, netherite scrap via ancient debris 256). Crafted items cost their ingredients plus 5% |
| Trading | Within 16 blocks, requests last 60 s |
| Credit limit | 1,024 |
| Interest | 1% of debt per day, compounding |

## Tested

* 21 unit tests (0.11.x): penalty and land price maths, stock-based prices (no floor, flipping and splitting gain nothing), vote rules, the pay factor, base values from recipes, price history and chart drawing.
* The full v0.1.14 server (80 jars plus this mod) boots cleanly. It picks the Numismatics backend and registers
  with OPAC.
* `/ppadmin selftest credit` passes 7 of 7 on the full v0.1.14 server with Numismatics 1.1.0. It checks card credit, the limit, and that terminal withdrawals don't use credit.
* Villager Recruits 1.15.2 boots with the full pack, and recruit owners are detected.
* On the full pack, base values come out for 2,000 items from 6,700 recipes in about 0.2 s.
* v0.5.0 boots with the full pack (Recruits 1.15.2 included), the credit self-test passes 7 of 7, and Recruits' 7 cost settings follow the pay factor.
* A bot test with two players passes all 156 checks (0.11.1) on a minimal server (OPAC plus this mod, ledger economy):
  claim pricing and refunds, safe-zone PvP, the grace period, combat logging, the fee and 24 h switch,
  Protected deaths, the bank menu, the government market (counter, sell, buy from the shelf, stock price, stopped items, money conservation, audit), roles, `/handle` proposals, votes and overrides, employees, the price index, farm tax, service fees, bans and train fares, the bounty, Nether warrants, the sidebar, `/trade` (window,
  values, money, accepts, swap, cancel), `/price`, base values, `/chart`, `/economy` and owned mobs in safe and plunder zones.

## Not yet tested or built

* **Charts over real time.** The hourly and daily history has unit tests, but no test has run for a real day.
* **New default config values only reach a fresh config file.** Delete `neoplexcore-server.toml` before
  launch so the server writes the current defaults.
* **Daily interest** has only been checked in code review. A real day hasn't passed in a test.
* **Numismatics in game.** It needs Create on the client, so bots can't join. Test bank and carried-coin
  penalties with a real player.
* **Stronghold refusal.** Not tested on a real stronghold yet. The bot world was flat.
* **Curios slots** (the backpack back slot) are kept on a Protected death through Curios' drop rules (0.7.1). Accessories slots aren't handled (not in the pack).
* **Nothing tracks the time for a protection renewal yet.** The renewal period is still undecided.
* **Wages over a real hour, daily tax bills, the daily pay factor and proposal expiry** need real time to pass.
  The bot test uses the admin commands that run them early.
* **Create funnels or hoppers** can drain a plunder-zone ATM drawer without an alarm.
* **Create machines.** Harvesters and drills may not fire the drop events farm tax relies on, so Create farms may
  go untaxed. Test on the real server.
* **Recruits costs** change live, but Recruits may keep an old value until it next reads its config.
* **Recruits takes coins when you hire**, and those coins leave the money supply. The conservation check can't
  see coins, so this doesn't show as a gap.
* **Remote counters** work, since a counter's intake and shelf can be anywhere. But items moved by players
  between counters and vaults outside the market show up in the audit.
