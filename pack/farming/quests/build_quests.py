#!/usr/bin/env python3
"""Writes the FTB Quests files from chapters.py.

    python3 build_quests.py <output folder, normally config/ftbquests/quests>
"""
import hashlib
import json
import sys
from pathlib import Path

from chapters import CHAPTERS, COLLECTIONS, GROUPS
from journeys import JOURNEYS
from more_collections import MORE_COLLECTIONS

COLUMNS = 8


def uid(*parts):
    """Stable IDs, so players keep their progress when the book is rebuilt."""
    n = int(hashlib.sha256("/".join(map(str, parts)).encode()).hexdigest()[:16], 16)
    return f"{n & 0x7FFFFFFFFFFFFFFF | 0x1000000000000000:016X}"


def snbt(v, depth=0):
    pad = "\t" * depth
    if isinstance(v, dict):
        body = "".join(f"{pad}\t{k if k.isidentifier() else json.dumps(k)}: {snbt(x, depth + 1)}\n" for k, x in v.items())
        return "{\n" + body + pad + "}"
    if isinstance(v, list):
        return "[" + "".join(f"\n{pad}\t{snbt(x, depth + 1)}" for x in v) + (f"\n{pad}" if v else "") + "]"
    if isinstance(v, bool):
        return "true" if v else "false"
    if isinstance(v, float):
        return f"{v}d"
    if isinstance(v, Long):
        return f"{int(v)}L"
    return json.dumps(v, ensure_ascii=False)


class Long(int):
    pass


def stack(item):
    return {"count": 1, "id": item}


def task(key, what, count):
    t = {"id": uid(key, "task")}
    if what == "check":
        return {**t, "type": "checkmark"}
    for kind in ("structure", "dimension"):
        if what.startswith(kind + ":"):
            return {**t, "type": kind, kind: what.split(":", 1)[1]}
    if what.startswith("biome:"):
        return {**t, "biome": what[6:], "type": "biome"}
    if what.startswith("kill:"):
        return {**t, "entity": what[5:], "type": "kill", "value": Long(count)}
    if count > 1:
        t["count"] = Long(count)
    return {**t, "item": stack(what), "type": "item"}


def item_reward(key, item, count):
    r = {"id": uid(key, "reward", item)}
    if count > 1:
        r["count"] = count
    return {**r, "item": stack(item), "type": "item"}


def xp_reward(key, xp):
    return {"id": uid(key, "xp"), "type": "xp", "xp": xp}


def main(out):
    out = Path(out)
    (out / "chapters").mkdir(parents=True, exist_ok=True)
    (out / "lang").mkdir(exist_ok=True)
    lang = {"file.0000000000000001.title": "Neoplex Quests"}
    group_ids = {g: uid("group", g) for g in GROUPS}
    for g, i in group_ids.items():
        lang[f"chapter_group.{i}.title"] = g

    def write(index, group, title, icon, quests):
        cid = uid("chapter", title)
        lang[f"chapter.{cid}.title"] = title
        name = "".join(c if c.isalnum() else "_" for c in title.lower()).strip("_")
        while "__" in name:
            name = name.replace("__", "_")
        data = {"default_hide_dependency_lines": False, "default_quest_shape": "", "filename": name,
                "group": group_ids[group], "icon": stack(icon), "id": cid, "order_index": index,
                "quest_links": [], "quests": quests}
        (out / "chapters" / f"{name}.snbt").write_text(snbt(data) + "\n", encoding="utf-8")

    index = 0
    for group, title, icon, quests in CHAPTERS:
        made, before = [], None
        for n, (name, what, count, text, *reward) in enumerate(quests):
            key = f"{title}/{name}"
            q = {"id": uid(key)}
            if before:
                q["dependencies"] = [before]
            q["rewards"] = [xp_reward(key, 25)] + ([item_reward(key, *reward)] if reward else [])
            q["tasks"] = [task(key, what, count)]
            row, col = divmod(n, 5)
            q["x"] = float((col if row % 2 == 0 else 4 - col) * 2)
            q["y"] = float(row * 2)
            lang[f"quest.{q['id']}.title"] = name
            lang[f"quest.{q['id']}.quest_desc"] = [text]
            before = q["id"]
            made.append(q)
        write(index, group, title, icon, made)
        index += 1

    for group, sets in [("Food Collections", COLLECTIONS), *MORE_COLLECTIONS]:
        for title, icon, text, mod, items, trophy in sets:
            made = []
            items = items.split()
            for n, item in enumerate(items):
                key = f"{title}/{item}"
                row, col = divmod(n, COLUMNS)
                made.append({"id": uid(key), "rewards": [xp_reward(key, 10)],
                             "tasks": [task(key, item if ":" in item else f"{mod}:{item}", 1)], "x": col * 1.5, "y": (row + 2) * 1.5})
            key = f"{title}/trophy"
            final = {"dependencies": [q["id"] for q in made], "hide_dependency_lines": True, "icon": stack(trophy),
                     "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1)],
                     "shape": "gear", "size": 2.0, "tasks": [task(key, "check", 1)],
                     "x": (COLUMNS - 1) * 0.75, "y": 0.5}
            lang[f"quest.{final['id']}.title"] = title
            lang[f"quest.{final['id']}.quest_desc"] = [text + " Having one in your inventory counts. The trophy is yours when the set is done."]
            write(index, group, title, icon, made + [final])
            index += 1

    for title, icon, text, kind, needed, entries, trophy in JOURNEYS:
        made = []
        for n, entry in enumerate(entries.split()):
            what, _, name = entry.partition("=")
            what, _, count = what.partition("*")
            name = (name or what.split(":")[1].split("/")[-1]).replace("_", " ").title()
            count = int(count or 1)
            key = f"{title}/{what}"
            row, col = divmod(n, COLUMNS)
            q = {"id": uid(key), "rewards": [xp_reward(key, 50)], "tasks": [task(key, f"{kind}:{what}", count)],
                 "x": col * 1.5, "y": (row + 2) * 1.5}
            lang[f"quest.{q['id']}.title"] = f"{name} x{count}" if count > 1 else name
            made.append(q)
        key = f"{title}/trophy"
        final = {"dependencies": [q["id"] for q in made], "hide_dependency_lines": True, "icon": stack(trophy),
                 "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1)],
                 "shape": "gear", "size": 2.0, "tasks": [task(key, "check", 1)],
                 "x": (COLUMNS - 1) * 0.75, "y": 0.5}
        if needed:
            final["min_required_dependencies"] = needed
            text += f" Find any {needed} of the {len(made)} for the trophy."
        lang[f"quest.{final['id']}.title"] = title
        lang[f"quest.{final['id']}.quest_desc"] = [text]
        write(index, "Exploring and Fighting", title, icon, made + [final])
        index += 1

    (out / "chapter_groups.snbt").write_text(snbt({"chapter_groups": [{"id": i} for i in group_ids.values()]}) + "\n")
    (out / "data.snbt").write_text(snbt({
        "default_autoclaim_rewards": "disabled", "default_consume_items": False, "default_quest_disable_jei": False,
        "default_quest_shape": "circle", "default_reward_team": False, "detection_delay": 20, "disable_gui": False,
        "drop_book_on_death": False, "drop_loot_crates": False, "emergency_items_cooldown": 300,
        "fallback_locale": "en_us", "grid_scale": 0.5, "hide_excluded_quests": False, "icon": stack("farm_and_charm:corn"),
        "lock_message": "", "pause_game": False, "progression_mode": "flexible", "show_lock_icons": True, "version": 13,
    }) + "\n")
    (out / "lang" / "en_us.snbt").write_text(snbt(dict(sorted(lang.items()))) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1])
