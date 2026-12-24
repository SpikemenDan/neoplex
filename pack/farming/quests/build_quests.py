#!/usr/bin/env python3
"""Writes the FTB Quests files from paths.py, the collections and milestones.py.

    python3 build_quests.py <output folder, normally config/ftbquests/quests>
"""
import hashlib
import json
import sys
from pathlib import Path

from food_collections import COLLECTIONS, GROUPS
from milestones import MILESTONES
from more_collections import MORE_COLLECTIONS
from paths import PATHS

COLUMNS = 8
LEVELS = {1: "Easy", 2: "Medium", 3: "Hard", 4: "Very hard", 5: "Legendary"}
XP = {1: 10, 2: 25, 3: 60, 4: 150, 5: 400}
PLEX = {1: 1, 2: 2, 3: 5, 4: 12, 5: 40}
# difficulty.py writes this file
DIFFICULTY = {tuple(line.split("\t")[:2]): int(line.split("\t")[2])
              for line in Path(__file__).with_name("difficulty.tsv").read_text(encoding="utf-8").splitlines()}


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


def book_text(key, value):
    """FTB Quests reads & and { as formatting codes, and shows an error instead of the text when they are wrong."""
    if isinstance(value, list):
        return [book_text(key, v) for v in value]
    if any(c in value for c in "{}\u00a7\\") or value.strip()[:1] == "[":
        raise ValueError(f"{key}: FTB Quests can't show this text: {value}")
    return value.replace("&", "\\&")


def stack(item):
    return {"count": 1, "id": item}


def task(key, what, count):
    t = {"id": uid(key, "task")}
    if what == "check":
        return {**t, "type": "checkmark"}
    for kind in ("structure", "dimension"):
        if what.startswith(kind + ":"):
            return {**t, "type": kind, kind: what.split(":", 1)[1]}
    if what.startswith("stat:"):
        return {**t, "stat": what[5:], "type": "stat", "value": count}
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


def money_reward(key, plex, lang):
    """Neoplex Core pays this into the bank, reading the amount from the tag. A party claims it once."""
    r = {"icon": stack("numismatics:cog"), "id": uid(key, "plex"), "tags": [f"neoplex_plex_{plex}"], "team_reward": True, "type": "custom"}
    lang[f"reward.{r['id']}.title"] = f"{plex} Plex"
    return r


def set_bonus(levels):
    """A finished set pays a fifth of what its quests paid, in steps of 5."""
    return max(10, round(sum(PLEX[n] for n in levels) / 25) * 5)


def tree(title, quests):
    """Where each quest goes: its column is how many quests lead to it here, and every branch gets its own rows."""
    parents = {q[0]: [n for n in q[4].split("; ") if n and "/" not in n] for q in quests}
    children = {name: [n for n, p in parents.items() if p[:1] == [name]] for name in parents}
    spots, row = {}, 0

    def column(name):
        return max((column(p) + 1 for p in parents[name]), default=0)

    def place(name):
        nonlocal row
        rows = [place(c) for c in children[name]]
        if not rows:
            rows = [row]
            row += 1
        spots[name] = (column(name), (rows[0] + rows[-1]) / 2)
        return spots[name][1]

    for name in parents:
        if not parents[name]:
            place(name)
    if len(set(spots.values())) != len(quests):
        raise ValueError(f"{title}: two quests share a spot")
    return spots


def check_paths():
    known = {f"{chapter}/{q[0]}" for _, chapter, _, quests in PATHS for q in quests}
    for _, chapter, _, quests in PATHS:
        for q in quests:
            for need in filter(None, q[4].split("; ")):
                if (need if "/" in need else f"{chapter}/{need}") not in known:
                    raise ValueError(f"{chapter}/{q[0]} needs a quest that doesn't exist: {need}")


def main(out):
    check_paths()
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
    for group, title, icon, quests in PATHS:
        made = []
        spots = tree(title, quests)
        for name, what, count, level, needs, text, *reward in quests:
            key = f"{title}/{name}"
            q = {"id": uid(key), "x": spots[name][0] * 2.5, "y": spots[name][1] * 1.75}
            if needs:
                q["dependencies"] = [uid(n if "/" in n else f"{title}/{n}") for n in needs.split("; ")]
            q["rewards"] = [xp_reward(key, XP[level]), money_reward(key, PLEX[level], lang)] + ([item_reward(key, *reward)] if reward else [])
            q["tasks"] = [task(key, what, count)]
            lang[f"quest.{q['id']}.title"] = name
            lang[f"quest.{q['id']}.quest_subtitle"] = LEVELS[level]
            lang[f"quest.{q['id']}.quest_desc"] = [text]
            made.append(q)
        write(index, group, title, icon, made)
        index += 1

    for group, sets in [("Food Collections", COLLECTIONS), *MORE_COLLECTIONS]:
        for title, icon, text, mod, items, trophy in sets:
            made = []
            level = {i: DIFFICULTY[title, i if ":" in i else f"{mod}:{i}"] for i in items.split()}
            for n, item in enumerate(sorted(level, key=level.get)):  # easiest first
                key = f"{title}/{item}"
                row, col = divmod(n, COLUMNS)
                lang[f"quest.{uid(key)}.quest_subtitle"] = LEVELS[level[item]]
                made.append({"id": uid(key), "rewards": [xp_reward(key, XP[level[item]]), money_reward(key, PLEX[level[item]], lang)],
                             "tasks": [task(key, item if ":" in item else f"{mod}:{item}", 1)], "x": col * 1.5, "y": (row + 2) * 1.5})
            key = f"{title}/trophy"
            final = {"dependencies": [q["id"] for q in made], "hide_dependency_lines": True, "icon": stack(trophy),
                     "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1),
                                 money_reward(key, set_bonus(level.values()), lang)],
                     "shape": "gear", "size": 2.0, "tasks": [task(key, "check", 1)],
                     "x": (COLUMNS - 1) * 0.75, "y": 0.5}
            lang[f"quest.{final['id']}.title"] = title
            lang[f"quest.{final['id']}.quest_desc"] = [text + " Having one in your inventory counts. The trophy is yours when the set is done."]
            write(index, group, title, icon, made + [final])
            index += 1

    for title, icon, text, kind, entries, trophy in MILESTONES:
        goals = []  # (name, what, count, difficulty)
        if kind == "stat":
            for name, stat, amounts in entries:
                scale = 100 if stat.endswith("_one_cm") else 1
                hardest = {2: 3, 7: 5}.get(len(amounts), 4)
                goals += [(name.format(f"{n:,}"), f"minecraft:{stat}", n * scale,
                           1 + round(i * (hardest - 1) / (len(amounts) - 1))) for i, n in enumerate(amounts)]
        else:
            for entry in entries.split():
                entry, _, level = entry.partition("@")
                what, _, count = entry.partition("*")
                name = what.split(":")[1].replace("_", " ").title()
                goals.append((f"{name} x{count}" if count else name, what, int(count or 1), int(level or 2)))
        made = []
        for n, (name, what, count, level) in enumerate(goals):
            key = f"{title}/{what}/{count}"
            row, col = divmod(n, COLUMNS)
            q = {"id": uid(key), "rewards": [xp_reward(key, XP[level]), money_reward(key, PLEX[level], lang)],
                 "tasks": [task(key, f"{kind}:{what}", count)],
                 "x": col * 1.5, "y": (row + 2) * 1.5}
            lang[f"quest.{q['id']}.title"] = name
            lang[f"quest.{q['id']}.quest_subtitle"] = LEVELS[level]
            if what.endswith("_one_cm"):
                lang[f"quest.{q['id']}.quest_desc"] = ["The game counts in centimeters: 100 for each block."]
            made.append(q)
        key = f"{title}/trophy"
        final = {"dependencies": [q["id"] for q in made], "hide_dependency_lines": True, "icon": stack(trophy),
                 "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1),
                             money_reward(key, set_bonus([g[3] for g in goals]), lang)],
                 "shape": "gear", "size": 2.0, "tasks": [task(key, "check", 1)],
                 "x": (COLUMNS - 1) * 0.75, "y": 0.5}
        lang[f"quest.{final['id']}.title"] = title
        lang[f"quest.{final['id']}.quest_desc"] = [text]
        write(index, "Milestones and Fighting", title, icon, made + [final])
        index += 1

    (out / "chapter_groups.snbt").write_text(snbt({"chapter_groups": [{"id": i} for i in group_ids.values()]}) + "\n")
    (out / "data.snbt").write_text(snbt({
        "default_autoclaim_rewards": "disabled", "default_consume_items": False, "default_quest_disable_jei": False,
        "default_quest_shape": "circle", "default_reward_team": False, "detection_delay": 20, "disable_gui": False,
        "drop_book_on_death": False, "drop_loot_crates": False, "emergency_items_cooldown": 300,
        "fallback_locale": "en_us", "grid_scale": 0.5, "hide_excluded_quests": False, "icon": stack("farm_and_charm:corn"),
        "lock_message": "", "pause_game": False, "progression_mode": "flexible", "show_lock_icons": True, "version": 13,
    }) + "\n")
    (out / "lang" / "en_us.snbt").write_text(snbt({k: book_text(k, v) for k, v in sorted(lang.items())}) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1])
