# Neoplex Core

Neoplex Core (mod ID `neoplexcore`) runs the Neoplex rules that no existing mod covers: Safe Zones and Rogue Lands, insurance, land, the government, the court and the economy. Its code is in `mod/`. It only enforces those things; everything else is left to players.

Players see Settlers (insured) and Drifters, Safe Zones and Rogue Lands. In the code and settings these are still `PROTECTED`, `PLUNDERER`, safe zone and plunder zone.

## Ground rules

* **Server rules, also in the player pack.** No items, blocks, sounds or language files. Its one packet, for the status display, is optional, so clients join with or without it. On a dedicated server the rules always run. In a single-player, LAN or Essential world they are off until the host runs `/neoplex on` (it takes effect at once and leaves a `neoplexcore-enabled` file in the world folder). `/neoplex off` removes the file, and the rules stop when the world is next opened, so nothing is left half done. While off, Core does nothing in that world: no commands, rules or mod hooks. `mod/e2e/builtin_test.py` checks this on the test server with `-Dneoplexcore.testBuiltIn=true`. Admin commands there still need cheats on (op).
* **Status display.** Players with Core on their game see a small display in the top right corner, as plain shadowed text with no box. Compact (the default) is one line: the season's painted badge, the time, a dot that is green in a Safe Zone and red in the Rogue Lands, and the bank balance, which counts to its new value. While the 5 second grace runs after leaving a Safe Zone, a countdown shows in brackets, like (5) (4) (3). The full view adds the season's name and day, a large clock and the place's name. The server sends it about once a second; players without Core keep the sidebar. . (period) cycles compact, full and hidden; the corner and offsets are in `config/neoplexcore-client.toml`. Season and time show in the Overworld of every world.
* **Border glow.** Players with Core see a faint glow on the ground along the edge of claimed land within about 20 blocks (also in caves and tunnels), fading as they walk away: green for a player's Safe Zone, blue for government land. It has a soft pixel pattern with a bright line at the ground, so it shows on grass, sand, snow and dark forest floor.
* **Land refusals.** When Open Parties and Claims refuses a hit, a placed block or an opened chest on someone else's land, the player sees one short line above the hotbar, at most every 4 seconds, instead of a chat message each time.
* **Neoplex menu.** Players with Core press J (rebindable) for a menu over the game with Status, Land, Bounties, Prices and Government tabs (plus Admin for admins, where settings such as the death cost are changed), drawn in Minecraft's font with item icons. The server builds what's in it each time it opens, from the same rules as the chat commands, so its contents change without a client update. Big decisions (buying or giving up land, switching status, changing a setting) ask for confirmation first. Buttons run the matching command (switch status, pay debt, buy land, open the price board), and the server's reply shows at the menu's foot, since chat is behind it. It only opens where the Neoplex rules are on, and the chat commands all still work.
* **Recruits menus.** When Villager Recruits is installed, Core redraws its screens on the player's side in the Neoplex menu's style: orders sorted under headings, one panel for a recruit, hiring as village-style trades on brighter panels (`OpenField`), current orders in coral, and the Plex value beside every price. Coin tooltips show their Plex value everywhere (`client/CoinValues`). The code is in `client/recruits` and `mixin/recruits`, and `mod/tools/recruits_textures.py` draws all the pictures. Recruits is All Rights Reserved, so never copy its files. The mixins are optional: if a Recruits update changes a screen, that screen falls back to the mod's own look.
* **Ship bounties.** With AMBUSH installed, cartographers sell Ship Bounty Notices for coins (`shipBounties.shipBountyNoticePrice`, 16 Plex) and the Mainland pays the reward as new money into the hunter's bank: AMBUSH's difficulty rating (14 to 64) times `shipBountyPlexPerPoint` (4), so 56 to 256 Plex. Each player can start `shipBountiesPerDay` (3) a day; a patrol that never shows up gives the notice back and doesn't count. `/ppadmin treasury` lists it as ship bounties. AMBUSH's camps are never built within 32 blocks of claimed land. AMBUSH is optional, and it keeps its emeralds while the Neoplex rules are off.
* **Quest money.** A quest in the FTB Quests book can carry a custom reward tagged `neoplex_plex_<amount>`. When a player claims it, the Mainland pays that amount into their bank as new money (shown in `/ppadmin treasury` as quests), once per player per reward, even after a team change or a progress reset. A second claim gets a message saying it was already paid. Settings `quests.questMoney` (on) and `quests.questMaxReward` (200). FTB Quests is optional, and nothing is paid while the Neoplex rules are off in a world.
* **Builds on existing mods.** Open Parties and Claims (OPAC) handles claims and parties, Numismatics handles coins and bank accounts, Ragdoll Corpse handles corpses and AeroClaims handles ship claims.
* **Every number is a setting** in `config/neoplexcore-server.toml`, changeable in game with `/ppadmin config list|get|set` (lists use `;`). Money is Plex (`currencyName`); 1 Plex = 1 spur, Numismatics' smallest coin. Before opening day, delete the config file after an upgrade so it gets the current defaults. After opening day, keep it: deleting it wipes settings changed in game.
* **Chat text is plain English** (no translation keys), themed orange and white in `Theme.java`; green and red only mean safe vs Rogue and good vs bad.

## Rules

### Settlers and Drifters
* New players start as Settlers, with no joining fee and their first 3 days played insured for free (`newSettlerFreeDays`); on the last free day they're reminded to put coins in a bank. Becoming a Settler later costs 252 to join (`protectionJoinDays` 7 × `protectionDailyFee` 36), then 36 a day, only on days you log in. Insurance is paid from the bank only, with a warning when the bank can't cover tomorrow; can't pay and you become a Drifter. Switching takes 24 real hours and can't start during a fight. Running the same `/pp status` again, or asking to switch back, cancels a waiting switch and refunds the joining fee.
* No fight can start when either player is in a Safe Zone. A fight that started outside follows the two players onto land that belongs to neither of them or their parties, government land included, until 15 s pass without a hit; their own or their party's land protects them at once, and everyone else stays protected. Leaving a Safe Zone gives a 5 s grace period. Logging out within 15 s of a hit counts as a death. Owned mobs (recruits, tamed animals) follow their owner's rules.
* **Settler death:** the government recovers your items and ships them back. The recovery fee is 10% of what you carried (items at base value plus coins, `deathCarriedPercent`), from the bank first, never taking the next day's insurance; the rest becomes debt. Debt from dying never makes anyone a Drifter. If a Drifter who isn't a teammate made the kill, they get half of what was paid (`rogueKillKillerShare`); the rest disappears.
* **Drifter death:** items and carried coins drop into a lootable corpse. The bank is never touched.
* Unpaid court fines and farm tax start a 24 h countdown to becoming a Drifter (`finesRevokeProtection`, `finesGraceHours`).

### Land
* Land is bought per chunk. On the Land tab of the Neoplex menu a player paints chunks on a map of the land they've explored with a brush (1×1 to 4×4; left-click picks, right-click takes off), sees the total and confirms; `/land buy <x,z ...>` and `/land sell <x,z ...>` do the same in chat, and claiming the chunk you stand in still works. Picked chunks must touch the chunk you stand in or land you own, as one connected group (`buyNearbyOnly`), up to `chunksPerPurchase` (64) at once. Price: 32 base (`basePrice`), each chunk 3.56% more than the last (`percentPerOwnedChunk`, compounding), counting only the buyer's own land. Teams don't change it. Unopened loot raises the price. Giving land up refunds 50%.
* Some chunks can't be claimed.
* The Nether and End need a warrant from an admin, the President or the Infrastructure Minister (`/gov warrant <player> <dimension> <chunks>`), plus 256 per chunk.
* Drifters need a land warrant per chunk (`/gov warrant <player> land <chunks>`) and pay 64 extra per chunk. Their land stays a Safe Zone but pays 8 per chunk a day. A Settler who becomes a Drifter keeps their land and starts paying. While their debt is over 1,024 (`landRepossessDebt`), each daily bill takes back a chunk with no refund.
* **Government land.** The admin sets up the first government land before opening day for free (Open Parties and Claims server claims). After that, the President or Infrastructure Minister buys it with `/gov land buy` in the chunk they stand in (`/gov land price` shows the price). The treasury pays `govLandPrice` (128) per chunk, rising `govLandPercentPerChunk` (0%) for each chunk already bought (`govLandCountFree` false: free land doesn't count), with the same loot markup, refused chunks and Nether and End extra (`warrantPricePerChunk`) as players; it needs no warrant. The money leaves the economy. `/gov land sell` gives a chunk up: bought land refunds half to the treasury; free land refunds nothing and only an admin can give it up. A chunk holding, or next to, a government vault, counter, bank, dock or trade port can't be given up. `govLandDailyPerPlayer` caps daily land spending (0, off). Every purchase and sale is announced and logged.
* `/land name <name>` names the land you stand in. Walking into a different land shows its name, owner and party; all wilderness reads "Rogue Lands".
* Ships claimed with AeroClaims can be broken, shot and looted in the Rogue Lands (`rogueShipsUnprotected`). In Safe Zones only the owner's team, or the Sheriff with a warrant, can touch them.

### Money
* Money is Numismatics coins or a bank balance. Coins turn into bank money and back at the **government bank** (a certified bank book on a lectern) or at a player's ATM. The government bank is the mint: deposits go into its vault (or are melted if it's full) and withdrawals come from the vault or are minted, so it always works and the treasury is never involved.
* **New money** comes only from shipping to the Mainland and the daily bounty. **Money disappears** when spent on land, Drifter land fees, insurance and recovery fees. Fines, warrant fees and ATM tax go to the treasury. Placed bounties are held apart until claimed or refunded.
* Bills: insurance and land from the bank only; everything else from the bank first, then coins. An unpaid bill becomes debt. Debt never grows and there's no buying on credit; cards only spend what's in the bank. Money in the bank pays debt every minute, leaving one day's insurance untouched.
* `/ppadmin treasury` shows the treasury, banks, debt and coins in circulation, which must equal everything created minus everything removed.
* The `networth` scoreboard objective holds each player's bank balance, for a Create Display Link leaderboard. Each player's sidebar shows only their own status, bank, carried coins and debt.

### The government market
* The government buys and sells **raw materials only** (`rawGoods`; metals as ingots only), never food or crops, which go to the farmer's market. Players use a **certified market book** on a lectern (`/gov counter book <name>` turns a held Book and Quill into one): shift-click to sell into the intake chest or buy from the shelf. There are no buy or sell commands.
* Price comes from stock alone: 2 × base × T ÷ (T + stock), where T is the normal stock, so an empty market pays twice base and there's no floor. Buying and selling use the same unit-by-unit price, so flipping gains nothing. Normal stock grows with active players (`normalStockPlayers` 20, between ×0.4 and ×5; active = 3 hours in the last 7 days). Any item can have its own target price and supply (`itemTargets`).
* The warehouse is a set of registered vaults, counted every 5 s. When it's full, sales to the government pause. An hourly audit compares counted stock with the books and flags gaps (theft); goods loaded for shipping aren't flagged.
* Every item has a base value: about 180 set in `baseValues`, about 2,000 worked out from recipes (ingredients plus 5%), the rest by rarity. `/price` shows the held item; `/ppadmin values export` writes them all to a CSV.
* Farm tax on player land is taken as goods into the market vaults: crops 5%, mob drops 10%. `/gov tax` shows today's count.
* Villagers never sell food, crops (`c:crops`), or anything a data pack puts in the item tag `neoplexcore:no_villager_sales` (`noFoodTrades`). Each such offer becomes another item at the same emerald price and uses, from `tradeReplacements` (for example bread becomes 8 bone meal, cooked cod 8 worms, anything unlisted 4 paper); villagers that already had food offers get them swapped when a player opens their trades. Wandering traders, which are rare, may still sell food. The red merchant's presents never hold gunpowder or TNT.

### The farmer's market
* A second kind of counter, made with `/gov counter farmbook <name>`, works the same way but trades **crops, food and drinks** (anything with a food component, the `c:crops` tag, or `farmGoods`; rotten flesh, spider eyes, poisonous potatoes, pufferfish, plated display copies and creative items are refused). The government market doesn't take food.
* **Government buildings.** On the Government tab (or `/gov building new`), an official marks out a building (market, farmer's market, bank, warehouse or dock) on government land. Chests, barrels and vaults placed inside link themselves; a checklist shows what's still missing, then alerts warn about empty shelves, full intakes and missing stock, and a low-stock list tells workers what to haul. The President or a minister can name a hired employee its manager, who can run it but never touch government money. Every change and sale is in the building's activity log. The book and lectern commands still work.
* Prices follow the same stock formula, item by item. A dish or drink is priced from its recipe (ingredients plus 5%, plus `cookingMarkup`, 0 by default); a bucket or bottle the recipe gives back doesn't count, and ingredients a recipe doesn't list (Vinery's juice) are added per recipe type (`recipeTypeCosts`). A dish with no recipe price isn't bought. Modded crops get a starting value from their tags (`tagBaseValues`).
* Each dish or drink has a smaller normal stock than a raw good (`dishStockShare` 0.05, so 1/20); crops keep the full amount. The treasury pays, players can buy food back at the shelf price plus 20%, and leftovers ship to the Mainland with everything else.
* It also sells seeds, saplings, bone meal and fertilizer imported from the Mainland (`farmImports`), which never run out. They cost `importPriceMultiplier` (3) × base value, always more than the market would ever pay for them, and that money leaves the server.

* **Vintage.** Wine (Vinery's year) and Meadow cheese gain a Vintage every `vintageDays` (12) Minecraft days, counted on the game clock (sleeping doesn't skip it). Cheese is stamped with the Vintage it was made in and shows a "Vintage N" line; slices keep the wheel's age, whether crafted or cut from a placed wheel. The farmer's market pays `vintageBonus` (10%) more per Vintage, at most `vintageMaxBonus` (50%), on that sale only: the item's price and stock ignore it, and Mainland shipping pays the normal price. Wines in `vintageNoBonus` get nothing.
* Wine and cheese bought from the market come out fresh and cost `vintageBuySurcharge` (60%) extra, always kept above the biggest age bonus, so buying, aging and reselling never pays.
* Admins can age held cheese for testing with `/ppadmin vintage age <days>`.
* Eating an aged cheese slice gives a level I effect (`vintageCheeseEffects`) for `vintageEffectMinutes` (4) minutes per Vintage, at most `vintageEffectMaxMinutes` (20).

### Shipping to the Mainland
* Each day, 10% of each item's market stock is the shipment (`/ship`). Admins mark trade ports (`/ppadmin port add|retire|remove|list`). The President or Infrastructure Minister registers a container at a port as a player's dock (`/gov dock add <player> <pos>`).
* Players move the goods themselves, by train, silo or however they like. Shipment goods unloaded into a dock ship once a minute and leave a **shipping receipt** in the dock: paper with a unique number and a fixed value. No money exists yet.
* The Mainland takes extra stock off the market, so it pays `mainlandPriceShare` 0.75 of the current market price, falling step by step like a sale. Cargo on its way counts as stock, so loading a train doesn't raise the price. It never depends on the treasury.
* Whoever right-clicks the government bank book holding the receipt cashes it: they get the commission, 20% at the launch border (8,000) rising to 30% further out (`haulPayMin`, `haulPayMax`), and the government gets the rest as new money, up to its savings limit (1,000 × active players, at least 8). Each receipt pays once, copies are worthless, and receipts never expire, so they can be stolen.
* Whatever isn't delivered by the day change ships by itself at half that value, all to the government.

### ATMs
* Bank terminals can't be crafted; the government sells them. A placed terminal is its placer's ATM, and the container under it is the cash drawer. The owner sets a fee (sneak-click); in Safe Zones 10% of fees go to the treasury.
* ATMs in the Rogue Lands can be robbed: opening or breaking the drawer alerts the owner and the Sheriff, tags the robber as in a fight for 60 s and is logged. Coins leaving the drawer any other way also alert the owner and the Sheriff. There's no treasury bounty. Safe Zone ATMs, government ATMs and the government bank can't be robbed.

### Government and court
* Roles: President, Economist, Treasurer, Infrastructure Minister, Sheriff and three Supreme Court justices, plus any custom roles an admin makes (`/ppadmin role create|edit|delete|list`). Elections and votes happen outside the game; an admin assigns winners (`/ppadmin role set`). Anyone can hold a role, Drifters included, one each.
* Officials are paid automatically from the treasury per active hour (`roleWages`). Hiring roles take on employees (`/gov hire`), whose hours are paid by their hirer with `/gov payroll`. Nobody can take money out of the treasury any other way. Anyone can `/gov donate <amount>`, which can't be undone.
* **Settings changes need a court document:** a justice runs `/handle issue <player> <setting> <value>`, and that player runs `/handle use <id>` once. Both are announced and logged; `/handle revoke <id>` cancels one. `handleLocked` lists settings no warrant can change. The daily bounty is permanent.
* Justices fine with `/gov fine <player> <amount> <reason>`; amounts come from the Neoplex Constitution, not the mod.
* **Sheriff warrants** are the Sheriff's only powers. A justice runs `/warrant issue <player> <move,search,seize,break|all> [hours] <reason>` (24 h by default, up to 168 h). Move = use the controls and fuel parts of that player's ships; search = look into their containers; seize = take items; break = break their blocks. With a move warrant, `/warrant unclaim` while looking at that player's ship in a Safe Zone removes its AeroClaims claim, so the Sheriff can claim it until the owner pays. A boss bar counts down each warrant, and everything goes to the court log (`neoplexcore-court.log`).
* **Daily bounty:** one a day on a random online player, with no repeats until everyone has had one. The timer only runs in the Rogue Lands. A non-teammate kill pays 512, surviving pays 256. The Sheriff can pause it for up to 72 hours (`/gov bounty pause`, `resume`). The daily bounty is the only one paid in new money (from the Mainland).
* **Placed bounties** are paid up front and held until claimed: a player uses `/bounty place <player> <amount>` (from the bank only), the Sheriff `/gov bounty <player> <amount>` (from the treasury, at most `govDailyMax` 512 a day, announced and logged). Smallest 16 (`placedMin`). A kill claims everything placed on the target, except by the placer, the placer's party or the target's party. Unclaimed after `placedHours` (72), the money goes back to whoever paid; placers can cancel their own (`/bounty cancel`, `/gov bounty cancel`), but not while the target is in a fight. `/bounty` lists them.

### Trading and charts
* `/trade <player>` opens a shared chest window with both offers, bank money buttons and each side's market value. Both must accept, and any change clears the accepts. A one-sided offer reads "Accept gift". Trades are logged.
* `/economy` opens a menu with the economy index, money traded and every item's value and 24 h change; `/chart [24h|7d|all]` draws the held item's price on a map item, and clicking an item in `/economy` charts it.

## Villager Recruits (pack mod, both sides)

Players hire recruits with coins. The overrides are in `pack/server-config/recruits-server.toml`: Recruits' own claims and sieges are off, hiring costs 8 to 40 sprockets, upkeep is 1 sprocket per recruit per hour, each player can have 20, and recruits don't load chunks. The licence is All Rights Reserved, so players download it from Modrinth.

## Code map

| Package | Job |
|---|---|
| `economy` | The `Economy` interface (bank, carried coins), with `NumismaticsEconomy` and a `LedgerEconomy` fallback. `Payments` holds the billing order. `Treasury` holds the government's money and the ledger of every flow. |
| `data` | `PPData`, one saved-data file (`world/data/neoplexcore.dat`). |
| `rules` | Status, combat, zones, owned mobs, deaths, bounty, insurance fees, and pure maths classes with unit tests. |
| `land` | The OPAC claim listener (pricing, refusals, warrants), Drifter land fees and land names. |
| `bank` | The bank menu, ATMs and the Numismatics card mixin. |
| `market` | Warehouse, counters, base values, price history, charts, the economy menu, the daily economy and shipping. |
| `gov` | Roles, government, economy warrants (`Policy`), Sheriff warrants (`Law`), farm tax and the price index. |
| `trade`, `hud` | `/trade` and the sidebar. |
| `AeroCompat` and mixins | AeroClaims, OPAC and Numismatics hooks. |

## Tested

* 27 unit tests: land price maths, stock-based prices (flipping and splitting gain nothing), shipping pay, base values from recipes, price history and chart drawing.
* A two-player bot test passes 181 of 181 checks on a minimal server (OPAC plus this mod, ledger economy): claims and prices, Safe Zone PvP, grace period, combat logging, insurance and the 24 h switch, deaths and recovery fees, the bank, the market and the farmer's market (counters, stock prices, imports, money conservation, audit), shipping docks and receipts, economy warrants, donations, roles and employees, farm tax, placed bounties, ATMs and robbery alarms, the bounty, warrants, Drifter land, the sidebar, `/trade`, `/price`, `/chart` and `/economy`.
* The full server pack boots with it, and `/ppadmin selftest credit` passes against the installed Numismatics.
* On the full pack, base values come out for about 2,000 items from 6,700 recipes in about 0.2 s.

## Not yet tested

* **Numismatics coins in game.** Bots can't join with Create on the client. Test the bank, ATMs and coin costs with a real player.
* **Real ships.** Sheriff warrants and `/warrant unclaim` on Aeronautics ships, and ship looting in the Rogue Lands.
* **Real time.** Wages over an hour, daily bills, day-change shipping and charts over days. The bot test runs these early with admin commands.
* **Create machines** harvesting crops on claimed land, and machines emptying an ATM drawer, with real Create blocks.
* **Recruits costs** change live, but Recruits may keep an old value until it next reads its config. Coins paid to Recruits leave the money supply without showing in the conservation check.
* **Curios slots** (the backpack back slot) are kept on a Settler death through Curios' drop rules.
* **Carry On:** a chest or barrel someone is carrying is put down where they die, the moment they die, for Settlers and Drifters alike. It is not part of the death cost.
