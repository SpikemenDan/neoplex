# Neoplex Fixes

Small fixes for other mods in the pack. It goes in the server pack and the player pack (single-player and Essential worlds run their own server), but nobody needs it to join.

Build: `mod/gradlew -p fixes build`. The jar lands in `fixes/build/libs/`.

| Mod | Fix |
| --- | --- |
| Sable 2.0.7 | A physics object whose last block just broke (a ragdoll in an explosion, for example) crashed the server with "Body has been removed" if the world saved or its chunk unloaded in the same moment. |
| FTB Quests 2101.1.37 | A collection's prize drew an arrow from every item when hovered. Quests with `hide_dependency_lines` now stay without lines. |
| FTB Quests 2101.1.37 | A finished quest showed a checkmark on each reward. Claimed rewards fade instead, so only the task has one. |
| FTB Quests 2101.1.37 | Right-clicking a quest, task or reward opens the item's recipe in JEI. In editing mode, right-click still opens the editor's menu. |
| FTB Quests 2101.1.37 | Two buttons on the right of the book open a finder: a search box, and a What's Next list while the box is empty. The book's search key opens it too, except in editing mode. |
| FTB Quests 2101.1.37 | The book opened off center and never adapted its zoom. Every page now starts centered and fitted to the window, also after switching pages or resizing. Space brings that start back. |
| FTB Quests 2101.1.37 | Quest money was one reward per team and is one per player now. Claims that people who play alone made before that count as their own, so finished quests don't offer their money again. |
| Mouse Tweaks 2.26.1, ClientSort 3.89.2 | They click through a chest screen on their own, and Neoplex Core's markets, banks, trades and warrants are chest screens where a click buys, pays or accepts. Both mods are off in those, going by the screen's title (`ButtonMenus`). |
| Let's Do mods | Their cooking pots and Farm & Charm's cutting board have no recipes in this pack. Placing or right-clicking one turns it into Farmer's Delight's, and anything inside pops out. They're hidden from the creative menu. |

Remove a fix once the mod it's for has its own.

## Settings

| Biome modifier | What it does |
| --- | --- |
| `neoplexfixes:creature_spawn_chance` | Multiplies how often passive animals are placed when new land generates (`multiplier`, capped at `max`, default 0.35). Biomes without passive animal spawns, such as oceans, are left alone. The pack uses it in `moonlight-global-datapacks/neoplex-animals`. |
