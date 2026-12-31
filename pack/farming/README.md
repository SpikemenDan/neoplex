# Farming

What ties the farming mods together. Everything here runs on the server; players need nothing extra.

* `build.py`: writes `neoplex-farming-<version>.jar`, a datapack in a jar.
  `python3 -I build.py <folder with the pack's mod jars> <output jar>`
  * Farmer's Delight's cooking pot and cutting board cook and cut everything. The other pots and boards can't be crafted.
  * Duplicate ingredients (tomato, onion, dough, butter and so on) become one item, through One Enough Item.
  * Crops from Let's Do and Desi Delight get their seasons, and every seed and crop shows its seasons when you hover over it.
  * One reload runs a second after every server start, because One Enough Item doesn't apply its list on a start.
* `quests/paths.py` (step-by-step chapters), `quests/food_collections.py`, `quests/more_collections.py` and `quests/milestones.py`: the text of the quest book. Every quest has a difficulty from 1 (easy) to 5 (legendary), which sets its XP. For collection items, `quests/difficulty.py` works it out and writes `quests/difficulty.tsv`; run it again after changing a collection. `quests/pages.py` says which chapters and sets share a page, their names on it, and how many of each item to bring for how much Plex. Keep the titles in the other files as they are, because quest IDs and players' progress depend on them. `quests/build_quests.py` turns it all into FTB Quests files:
  `python3 build_quests.py ../../server-config/ftbquests/quests ../../names/quests`
  The second folder gets the pictures behind the quests, drawn by `quests/art.py` (needs Pillow). They reach players in the neoplex-names jar, so run `names/build.py` after it and ship both together.
  Sets in `GATHERED` (`pages.py`) count what players harvest, catch or kill and what machines gather on their land. Neoplex Core does that from the `neoplex_gather` tag on their steps; without it they count items held.
* `quests/descriptions.tsv`: the line under every collection item. `quests/describe.py` writes it from `quests/descriptions.py` (our own lines), the seasons, and the mods' tooltips, recipes and loot. Run it again after changing a collection or updating a mod; it lists items it has no line for.

Run `build.py` again after updating Farmer's Delight or a Let's Do mod.

Settings are in `server-config/`: Spice of Life Onion runs on its own default settings (different foods give bonuses; repeats fill as much as ever but slowly lower the score),
`sereneseasons/seasons.toml` (3 real days per season), trophy banners without effects, and fish that stack.
Quest files go in the server's `config/ftbquests/quests/`.
