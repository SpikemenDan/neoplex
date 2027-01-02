# Neoplex Patch Notes

The newest update is at the top. The launcher installs each one by itself the next time you open it.

## 0.1.65 (January 2, 2027)

- **Government staff can break, open, and move boxes/packages on government land:** Fixed `LandAccess.noBuilding` / `noOpening` overriding government employees & officials inside government buildings, and added entity attack/interact bypasses in `OpacBreakMixin` so staff can pick up, break, and move Create Cardboard Package boxes.

## 0.1.64 (January 2, 2027)

- **60-minute hold restored on market shelves (including Create Storage):** Restored the default `stockHoldMinutes` to **60 real minutes** (automatically migrated from `0` on existing worlds) and applied the hold filter to Create-linked **Buy** shelves and orders too, so newly sold items cannot be shown or purchased until they have been in the market for 60 minutes.

## 0.1.63 (January 2, 2027)

- **Buy page reads directly from Create Storage:** Market and Farmer's Market buildings linked to a Create **Stock Ticker** or **Stock Link** now list items on the **Buy** page directly from `LogisticsManager.getSummaryOfNetwork(...)`, so everything in **Storage** shows up for sale immediately even when the **Stock** intake chest is completely empty. Selling continues to go into **Stock**, and buying strictly orders packages from **Storage**.

## 0.1.62 (January 2, 2027)

- **Strict Create Storage mode for all market buildings:** Any Market or Farmer's Market building/counter with a Create **Stock Ticker** or **Stock Link** within 2 blocks of the lectern or its marked Stock containers now fulfills buys **only** from **Storage** via Cardboard Packages on that network frequency — never pulling from the **Stock** intake chest. If Storage doesn't have enough or can't send the package, the purchase is refused with an error and nothing is charged. No custom tags needed, so items players sell stay clean and stack normally.

## 0.1.61 (January 2, 2027)

- **Create Stock Ticker / Stock Link market logistics:** Market lecterns now auto-link to a Create **Stock Ticker** or **Stock Link** within 2 blocks (`marketCreateLogistics`, default `true` in `J → Admin → Trade and Bounties`) to fulfill buys as **Cardboard Packages** addressed to the buyer, falling back cleanly to the counter's Stock chest when unavailable.
- **Ready for Pickup overflow:** When a buyer's inventory is full at a market lectern (regular buys or Mainland imports), overflow items now queue safely in **Ready for Pickup** instead of dropping on the floor.
- **Create vaults & silos in Open Chests:** Added `create:item_vault` and `create_connected:item_silo` to OPAC's `Mod_Storage` permission group across all pack configs.

## 0.1.60 (January 2, 2027)

- **Patch 1.6 foundations (Create Economy, Land Access, Bounties & Mobs):**
  - **Use Portals (Land Access):** Added **Use Portals** to `J → Land → Land Access` and `Government Land`, with a one-time switch to **Team** on existing and new player claims. Blocked players stay blocked even if set to Everyone.
  - **Friends & Allies:** **Friends** now automatically includes your **Team + your Team's Allies + your personal Friends**, labeled **Friends & Allies**. Adding Friends or blocking players now uses a clickable, searchable whitelist picker.
  - **Whitelist Bounties:** Player and Sheriff placed bounties can now target **any whitelisted player** (online or offline, including players who have never joined yet). The automatic Daily Bounty picks from **active whitelisted players** (logged in within 7 days) and auto-rerolls after 24 continuous hours offline.
  - **Safe Zone Hostile Mobs & Surface Balance:** Hostile mobs now spawn normally in Safe Zones for all claims (admin-only override in `J → Admin → Tools → Mobs & Safe Zones`; creeper/enderman block griefing stays blocked). Added an Overworld deep-cave spawn cap balance that ignores persistent mobs and keeps underground players' own caps intact so deep Tectonic/YUNG caverns cannot steal 100% of spawns from the surface.
  - **Free `Keep Loaded` turned off:** `maxPlayerClaimForceloads` is now `0` (synced across `server-config`, `packwiz`, and `packwiz-server`) and the free Land-menu shortcut is hidden in preparation for **Create: Power Loader**.
  - **Packaged Shipping & Mainland Industrial Contracts:** Trade Port Docks now safely unpack **Create Cardboard Packages** (both full and partial packages) for daily shipments and fulfill rotating **Mainland Industrial Contracts** (bulk Create-manufactured goods shown on `J → Prices → Shipping` and `/ship`). Contracts keep processing even after today's daily manifest finishes.
  - **Create Pricing Rebalance:** Set proper base values for Create intermediates previously falling back to 1 Plex (`brass_ingot`, `rose_quartz`, `electron_tube`, `precision_mechanism`, `sturdy_sheet`, `blaze_burner`, `blaze_cake`, `steel_ingot`, `cast_iron_ingot`, Diesel fuels, `levitite`) and raised normal supply targets on infinitely washable/farmable raw goods (preserving existing admin overrides).
- **Government land placement fix:** Government staff can now place and scoop water/lava buckets and place multi-block structures (beds, doors, multiple Create Item Vaults / Item Silos) on government land.
- **Smaller market bundles & Farmer's Market overhaul:** Both markets now trade in power-of-2 bundles (`1, 2, 4, 8, 16, 32, or 64`, targeting 2 Plex instead of 4) — meats, fish, meals, cakes, tarts, wines, and cheeses trade `1` at a time, crops and logs trade in `2`s, berries/eggs/sugar cane trade in `4`s, plants/forage/saplings trade in `8`s, and Mainland seeds trade `16` at a time (3 Plex). Farmer's Market raw farm values are roughly doubled, cooked dishes and drinks gain a `+25%` cooking bonus (`cookingMarkup` 0.20 + `craftMarkup` 0.05) with 2× deeper normal dish stock (`dishStockShare` 0.10), and the food buy surcharge drops from `20%` to `10%`. Existing worlds migrate automatically on restart.
- **Instant market stock:** Goods players sell to the Government Market or Farmer's Market now go on sale immediately by default (`stockHoldMinutes` defaults to `0`, server-side; servers can still configure a hold window if desired).
- **Server update restarts:** Operators on dedicated servers can schedule, run, or cancel a clean update restart from `J → Admin → Tools → Server Update` (or `/update`), letting `Neoplex Server` automatically download the latest pack update and restart.
- **Trade menu theme:** Player-to-player trading now uses the Neoplex coral-folder and cream-paper theme (matching the J Menu and market lectern).
- **Higher max Vintage values:** Wine and cheese market age bonuses now keep growing up to **Vintage 20 (+200% / 3× base price)** at 10% per Vintage (40 hours of server uptime; market buy surcharge is 210% so buy-and-hold arbitrage stays impossible), while potion effect caps remain at Vintage 5 (20 minutes).

## 0.1.59 (January 1, 2027)

- **One bank balance:** debt is now your bank below zero, like -47. Anything you put in brings it back up, so there's no Pay Debt button.
- **Below zero:** you can't buy land, place bounties, take money out or buy from the government market until it's back to 0. The farmer's market stays open, and what you sell is paid in coins.
- **Insurance:** if your bank can't cover the day, you have 30 minutes of play to put it in before you become a Drifter.
- **Money Log:** Status (J) shows what you earned, spent and lost, and how much went to debt.
- **Corner display:** the big one is back, tidied up with a minted gold Plex coin medallion beside your balance. Pick Compact or Big, and which corner it sits in, at the top of the Status page (J). It moves out of the way of the map, chat, hotbar and boss bars. Your balance no longer shows .00.
- **Menu pages:** team chat and allied teams on Status, chunks that stay loaded on Land, shipping and the economy on Prices.
- **Officials:** the Government tab has pages for your role, like hiring and pay, the treasury, fines, warrants, government land and docks.
- **Farmer's market:** each food sells in one form, the one that stacks. Most sell whole, not as slices or cuts (including melons, fish fillets, ube cake, magma cake, chorus fruit pie, and dragon meat), and tarts, pudding and bread loaves join them. Cake, ube cake and leche flan feast now stack to 64 and sell whole too, and chocolate, linzer and glowberry tarts and pudding are worth 3 Plex each. Wool, mushrooms, Nether fungi, straw, flax, vines, glow lichen, sea pickles, worms, powdery blocks, mangrove roots, duck eggs, jellyfish and goldfish now trade, and Mainland import seeds (including mangrove propagules, corn kernels, and Vinery biome grape seeds) are priced fairly at 0.05 base value while torchflower seeds stay sniffer-only.
- **Government market:** strictly raw goods only — crafted blocks and alloys (andesite alloy, brass, rose quartz, cast iron, bronze, steel, nethersteel, niter, bricks, packed mud, mud bricks, nether brick, dark prismarine, sea lanterns) and unobtainable Starshell Turtles left; raw blocks, minerals and drops (sponge, shroomlight, cobweb, sculk, nylium, Meadow cobbled limestone & alpine salt, YUNG's ancient sand/sandstone & rare ice, Supplementaries ash, guano, echo shard, dragon breath, dragon tooth, wither rose, heavy core) joined.
- **Pooled market groups & OEI filtering:** interchangeable items (Eggs, Mushrooms, Red Grapes, White Grapes, and rarity-tiered Aquaculture fish: Common, Medium, Shrooma, and Trophy Fish) now share one stock, one price, and a JEI-style cycling slot in Prices (J) and All Items, while Shop Buy still lists every in-stock variation individually so buyers can pick the exact item. Items replaced by OneEnoughItem or hidden from recipe viewers are automatically excluded from both markets and Mainland Imports.
- **Anvils:** prices no longer ramp up with prior uses and "Too Expensive" is gone on both vanilla and backpack anvils. Repairs cost 2 levels per material, merging two worn items costs 2, renaming costs 2, and enchanting scales with enchantment rarity and level.
- **Plex symbol:** balances show the custom barred-P Plex glyph (`U+E9B1`) tight after the number (corner display, Status, bank balance, purse, price lists and compact rows), while the bank lectern book and coin tooltips pair it with "Plex" so players learn the symbol. Logs, unmodded clients and Discord stay plain "Plex".
- **Counter books:** re-making or replacing a counter book on an existing building is now hardened against crashes (32-character title cap, null/stale guards, minimal fallback if page filling fails).
- **Government buildings:** buildings are now marked by two 3D corners (`Government → New Building`, right-click two opposite corners, left-click to cancel) with a glowing Government Blue selection overlay instead of reserving whole chunks, so multiple buildings can share a chunk or floor.
- **Purse & J-menu:** click/drag coins onto the purse pouch/card or shift-click inventory coins in; remaining admin tools and unlinked counters are now in the J menu (`Admin → Tools`, `Government`).
- **Treasurer:** the Economist and Treasurer are one role now. The Treasurer also makes the price and setting changes a justice approves.
- **New recipes:** craft saddles, name tags, quivers and bells. Look them up in the recipe list.
- **Gathering quests:** crops, flowers, saplings, fish and mob drops count what you harvest, catch and kill, and what farms on your land make, instead of what you're holding. Finished quests stay finished.
- **Nether portals:** the frame can be obsidian, crying obsidian or any mix of both, in any closed shape, like a heart or a circle.
- **Vintages:** wine and cheese gain one every 2 hours the server runs, instead of 4. Hover over one for its Vintage and the time to the next, and open its page on Prices for clearly labeled `Vintage 1, 2, 3...` prices. The Vintage of what you already have about doubles.
- **Teams:** you can't hurt your own team with swords, sweeps, arrows or guns anymore, and neither can your recruits or pets. Explosions, cannons, fire and splash potions still hurt.
- **Safe Zones:** cannons can't hurt players, recruits or pets in Safe Zones, and lava shells can't light fires there or in the Outskirts.
- **Server stability:** fixed an infinite-recursion crash in AMBUSH airship crew navigation (`PathNavigation.moveTo`).

## 0.1.58 (December 31, 2026)

- **Selling:** every item in the market book has two buttons, one bundle and Sell All. Part stacks count together.
- **Farmer's market:** rice, kelp, seagrass, poppies, leather, feathers and rabbit hide sell there now, for the same prices.
- **Low Stock:** a market building's page lists everything that's low, by market and category, with what's missing the most first.
- **Your Team:** it's on the Status tab now, with a name and a color you can change. Click a member to change their rank, and choose if your team can see where you are.
- **Less typing:** trading, bounties, debt and your land have pages in the Neoplex menu (J). On Status, ask someone to trade or pay part of a debt. On Bounties, place one or cancel your own. On Land, name your land, split it, give it to someone or give it up. The commands still work.
- **Backpacks:** only your team can open the backpack you're wearing.
- **Hoes:** breaking a natural leaf, wild grass, a vine or seagrass with a hoe clears the same kind around it. From iron up, right-clicking a ripe crop picks and replants the ripe ones around it too. Better hoes reach further, leaves you placed stay, and sneaking does just one.
- **Quests:** a step you mark as done yourself is a gray check that turns green.
- **Corner display:** only the compact view is left, and the period key or F1 hides it. Your balance shows .00, with debt behind it in red.
- **Purse:** its card is centered above the inventory.
- **Fixed:** a chest never opens as the market anymore, and removing someone from your team works.

## 0.1.57 (December 30, 2026)

- **Market lists:** in the market book and on the Prices tab, an item shows how many trade at once, like a stack: bread has a 64 on it, and the price next to it is for all 64. Each category runs from the highest price to the lowest.
- **Stock:** amounts read as stacks and units, like 5 Stacks and 5 Units.

## 0.1.56 (December 30, 2026)

- **Market and bank books:** they open as a clean two-page book in the middle of the screen, with buttons that say what they do, like Sell 8. Hover over one to see the money. The All Items tab shows everything both markets trade, with a search and 7-day graphs.
- **Bundles:** goods trade 1, 8, 16 or 64 at a time, so a sale never pays nothing. Foods that don't stack trade one at a time. The price of one item shows 2 decimals at most.
- **What the markets trade:** wood and bamboo moved to the farmer's market. Mob drops from the whole pack and pufferfish can be sold too.
- **Stock:** market buildings need one kind of chest now. Players sell into Stock and buy from it, and what a player sells goes on sale after an hour. Shops that are already set up keep their chests.
- **Neoplex menu (J):** simpler pages with a few boxes each, in smooth text. Prices shows what each market trades in slots, like a chest. The land map shows all the land you've explored, your face where you are, and thick borders on the chunks you pick.
- **Teams:** there's one kind of team now. Make one on the Your Team page of the Land tab to share your land and see each other on the map. Parties you already have are your team. Old quest teams are closed, and everyone in one keeps its finished quests.
- **Land Access:** on the Land tab, choose who can build, open chests and doors, pick crops and use animals: only you, your team, friends or everyone. You can also block players. The President and Infrastructure Minister have the same page for government land.
- **Quests are your own:** every quest pays each player for their own progress, and one checkmark means done.
- **Outskirts and borders:** the name under the minimap says whose Outskirts you're in, and if you can't buy land there, the message says who to ask. The yellow line is gone. Land borders are one connected line with a soft light. The 5 second countdown shows right away when you leave a Safe Zone.
- **Map:** only your team shows on the minimap and the M map. The cave view only shows caves you've been near, so caves from before this update come back when you walk through them again. The map no longer flickers when you jump in a cave or goes black inside a house.
- **Sorting:** sort a chest, backpack or your inventory with the button next to it or a middle click, and hold Shift and drag to move many stacks. This is off in market, bank, trade and warrant screens.

## 0.1.55 (December 30, 2026)

- **Food variety gives bonuses now.** The more different foods you have eaten lately, the higher your food score. At 3 you get an extra heart, then Strength at 5, Regeneration at 7, Speed at 10, extra toughness at 13, Strength II at 18, and another heart at 25 and at 31. Eating the same food again fills you just as much, but your score slowly drops if you don't mix it up. Drinks count too. Your score starts over when you die.
- Open the Food Book, or press the SOL button next to the purse in your inventory, to see your score and bonuses. Lunchbags and lunchboxes let you eat straight from them.
- Food History Books, baskets and wicker baskets are gone. The Eat Different Foods quests now ask for the Food Book, Lunchbag and Lunchbox, and quests you already finished stay finished.

## 0.1.54 (December 30, 2026)

- Everyone has their own quest book now, and nobody can make a quest team. Quest teams that already exist keep sharing and keep their members but can't invite anyone new, and every member is paid when the team claims a quest. Land parties aren't affected.

## 0.1.53 (December 30, 2026)

- Only players leave a body when they die. Animals and monsters die the normal way again, with no ragdoll.

## 0.1.52 (December 30, 2026)

- **The Outskirts:** the open land 1 chunk around a Settler's land and 2 chunks around government land. Explosions, cannons, fire and lava can't damage blocks there, but PvP stays on and explosions still hurt. Only the owner and their party can build, break or buy there. The owner can let a neighbour buy on the Outskirts page of the Land tab. A very light yellow line marks it, and the top right says Outskirts.
- If you built on open land next to someone's claim, you need their yes to change it or buy it.
- **Government buildings:** storage is marked by two corners, like Create's glue. On the building's page, press Mark Intake, Shelf, Storage, Coin Vault or Dock, then click two corners. A market can have several intake and shelf chests. Chests outside a marked area don't link by themselves anymore, and chests already linked keep their jobs.

## 0.1.51 (December 29, 2026)

- **Land borders:** a thin, clean line on the ground with a soft glow above it. F1 hides them, and you can switch them off with Show Borders on the Land page of the Neoplex menu (J). That only changes your own screen.

## 0.1.50 (December 29, 2026)

- **Quieter chat:** small confirmations like land bought or quest money show as one line above your hotbar. Dock receipts, building alerts and port closings wait under Notices on the Status page, and when you log in you see how many are new. Robberies, bounties, warrants and debt still show in chat.
- Advancement messages are off, and backup messages only go to the host.

## 0.1.49 (December 29, 2026)

- **Land name:** under the minimap, one small centered line shows the land you're on, by its name or as "X's Claim". It's green for players' land and blue for government land.
- **Top right display:** the time comes first, then the season and day.

## 0.1.48 (December 29, 2026)

- **Purse:** coins you pick up go into your purse. Open it from the pouch next to the recipe book, or with /purse.
- **Cash payments:** markets, shops, recruits and /trade pay in cash, and market sales pay into your purse. Bank cards are off.
- **Settler death cost:** 35% of the cash you carry plus 10% of your items.
- **Prices tab:** see what things sell for in the Neoplex menu.
- **More market items:** Create alloys and stones, gun and cannon metals, platinum, neptunium and hoglin hide.
- **Top right display:** a new look.
- **Land edges:** the borders also show underground. On the land map, left-click picks a chunk and right-click unpicks it.
- **Salepoints are off:** they can't be crafted anymore, and their quest is gone.
- **Andesite depositor:** it only takes a coin held in your hand, so take coins out with /purse out first.

## 0.1.47 (December 29, 2026)

- **Quest book:** it opens centered and fitted to your window, wide pages fit beside the page list, and the page backgrounds are repainted.

## 0.1.46 (December 29, 2026)

- **Discord chat:** the server's chat can be linked to our Discord, so you can talk between the game and Discord. Nothing to update on your side.
- **Server restarts:** the server now closes properly when it's stopped after players have been on, so restarts are quicker.

## 0.1.45 (December 29, 2026)

- **Hoe harvest:** right-click a grown crop with a hoe to harvest it, and it replants itself. One plant at a time, and only with a hoe. Crops picked this way pay the same farm tax as breaking them.
- **Fights:** a fight that starts outside carries on onto someone else's land (never your own) until 15 seconds pass without a hit, and pets or bystanders aren't dragged in. A death ends the fight.

## 0.1.44.1 (December 29, 2026)

- **Joining fixed:** players could be sent back with "Invalid player data" when joining the server. That's fixed. Nothing changes in your game, so there's nothing to update.

## 0.1.44 (December 29, 2026)

- **Carry chests:** sneak and right-click a chest, trapped chest or barrel with empty hands to pick it up with everything inside. Only those three blocks, never mobs, animals or players, and never on someone else's land. If you die while carrying one, it's put down where you fell. It doesn't count toward a Settler's death cost.
- **Dynamic lights:** held torches and other lights now light up the area around you, also on Create machines and airships.
- **Quest book:** a search box (spyglass) finds quests by name, item or page, and a What's Next list (compass) shows what you're working on and what you can start.
- **Cooking stations:** the extra pots and cutting boards from the Let's Do mods turn into Farmer's Delight's cooking pot and cutting board when you place or use them, because those are the ones all recipes use. Anything inside pops out.
- **Start as a Settler:** everyone starts as a Settler, with the first 3 days of insurance free.
- **Quieter land rules:** when something is blocked on someone else's land, you get one short line above your hotbar instead of chat messages.
- **Land edges glow:** a faint glow shows the edges of Safe Zones and government land.
- The server shows the Neoplex logo in your multiplayer list.

## 0.1.43 (December 29, 2026)

- **Smaller oceans:** about half the world is now sea instead of two thirds. The seas are long and connected, with deep water kept for monuments and ships. This applies to the new world.

## 0.1.42 (December 29, 2026)

- **New quest book:** cleaner pages, centered icons, short descriptions, connected quest paths for Create and other big mods, and right-click on an item to see its recipe.
- **Crops follow the seasons:** each seed and crop shows the seasons it grows in.
- **Push to talk on X** for voice chat.
- **Fewer clashing keys:** 12 default keys nobody needs are cleared, including voice chat's mute on M. M opens the map with land claims.
- **Calmer corner display** in the top right.
- A fix for a rare crash when saving the world with airships around.
