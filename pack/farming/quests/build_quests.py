#!/usr/bin/env python3
"""Writes the FTB Quests files from paths.py, the collections and milestones.py, laid out as pages.py says.

    python3 build_quests.py <output folder, normally config/ftbquests/quests>
"""
import functools
import hashlib
import itertools
import json
import math
import random
import sys
from pathlib import Path

from food_collections import COLLECTIONS
from milestones import ICONS, MILESTONES
from more_collections import MORE_COLLECTIONS
from pages import BULK, GROUPS, ICONS as QUEST_ICONS, ONE_TREE, PATH_PAGES, SET_PAGES
from paths import PATHS

COLUMNS = 8  # items in a row
CELL = 1.3  # space for one item in a set
GAP = 1.2  # between panels
STRETCH = 7 / 6  # FTB Quests leaves space between quests but doesn't scale pictures to match
PANEL, FRAME, LABEL = 0x1E2126, 0x4A505A, 0x343942
LEVELS = {1: "Easy", 2: "Medium", 3: "Hard", 4: "Very hard", 5: "Legendary"}
XP = {1: 10, 2: 25, 3: 60, 4: 150, 5: 400}
PLEX = {1: 1, 2: 2, 3: 5, 4: 12, 5: 40}
SINGLE = {"aquaculture:minnow", "create:chocolate_bucket", "create:honey_bucket", "ubesdelight:ube_cake"}  # don't stack, so one is enough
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


def picture(key, lang, x, y, w, h, color, order, text=None):
    """A colored rectangle behind the quests. x and y are its top left corner, text is written on it."""
    i = {"color": color, "height": round(h * STRETCH, 4), "id": uid("picture", key), "image": "color:#FFFFFF", "order": order,
         "position_locked": True, "rotation": 0.0, "width": round(w * STRETCH, 4), "x": x + w / 2, "y": y + h / 2}
    if text:
        i |= {"text_h_align": "left", "text_inset": 0, "text_on_image": True, "text_shadow": True, "text_v_align": "center"}
        lang[f"image.{i['id']}.title"] = text
    return i


def panel(key, name, lang, x, y, w, h):
    """A framed box with the name of the set or chapter on top."""
    return [picture(f"{key}/frame", lang, x - 0.08, y - 0.08, w + 0.16, h + 0.16, FRAME, 0),
            picture(f"{key}/panel", lang, x, y, w, h, PANEL, 1),
            picture(f"{key}/bar", lang, x, y, w, 1.3, LABEL, 2),
            picture(f"{key}/name", lang, x + 0.5, y + 0.25, min(len(name) * 0.43, w - 2.6), 0.8, LABEL, 3, name)]


def columns(needs):
    """How many quests on this page lead to each one, so that every line runs from left to right."""
    @functools.cache
    def column(key):
        return max((column(n) + 1 for n in needs[key] if n in needs), default=0)

    return {key: column(key) for key in needs}


def tree(keys, needs, column):
    """Where each quest of a box goes. Every branch gets its own rows."""
    parent = {key: next((n for n in needs[key] if n in keys), None) for key in keys}
    children = {key: [k for k in keys if parent[k] == key] for key in keys}
    spots, row = {}, 0

    def place(key):
        nonlocal row
        rows = [place(c) for c in children[key]]
        if not rows:
            rows = [row]
            row += 1
        spots[key] = (column[key], (rows[0] + rows[-1]) / 2)
        return spots[key][1]

    for key in keys:
        if not parent[key]:
            place(key)
    if len(set(spots.values())) != len(keys):
        raise ValueError(f"two quests share a spot near {keys[0]}")
    return spots


def untangle(needs, column, rows=9):
    """Rows for one big tree: tries many small moves and keeps those that leave shorter lines and fewer crossings."""
    rng = random.Random(1)
    keys = list(needs)
    lines = [(a, b) for b in keys for a in needs[b] if a in needs]
    row, taken = {}, {}
    for key in keys:
        row[key] = next(r for r in sorted(range(rows), key=lambda r: abs(r - rows // 2)) if (column[key], r) not in taken)
        taken[column[key], row[key]] = key

    def cost(moved):
        total = 0.0
        for a, b in lines:
            if a not in moved and b not in moved:
                continue
            x1, y1, x2, y2 = column[a], row[a], column[b], row[b]
            total += abs(y1 - y2) + (x2 - x1 - 1) * 0.5
            for x in range(x1 + 1, x2):  # a line through another quest
                y = y1 + (y2 - y1) * (x - x1) / (x2 - x1)
                total += 6 * sum(abs(r - y) < 0.6 for r in range(rows) if (x, r) in taken)
            for c, d in lines:
                if len({a, b, c, d}) == 4:
                    left, right = max(x1, column[c]), min(x2, column[d])
                    if left < right:
                        def gap(x):
                            return (y1 + (y2 - y1) * (x - x1) / (x2 - x1)
                                    - row[c] - (row[d] - row[c]) * (x - column[c]) / (column[d] - column[c]))
                        total += 5 * (gap(left) * gap(right) <= 0)
        return total

    steps = 30000
    for step in range(steps):
        key = rng.choice(keys)
        old, new = (column[key], row[key]), (column[key], rng.randrange(rows))
        if old == new:
            continue
        other = taken.get(new)
        moved = {key, other} - {None}
        # Lines beside the moved quests can start or stop running through them, so they count too.
        near = moved | {b for a, b in lines if column[a] < column[key] < column[b]}
        before = cost(near)

        def swap(here, there):
            taken.pop(here), taken.pop(there, None)
            taken[there], row[key] = key, there[1]
            if other:
                taken[here], row[other] = other, here[1]

        swap(old, new)
        change = cost(near) - before
        if change > 0 and rng.random() >= math.exp(-change / (4 * (1 - step / steps) + 0.05)):
            taken.pop(new), taken.pop(old, None)
            taken[old], row[key] = key, old[1]
            if other:
                taken[new], row[other] = other, new[1]
    first = min(row.values())
    return {key: (column[key], row[key] - first) for key in keys}


def check_paths():
    known = {f"{chapter}/{q[0]}" for _, chapter, _, quests in PATHS for q in quests}
    for _, chapter, _, quests in PATHS:
        for q in quests:
            for need in filter(None, q[4].split("; ")):
                if (need if "/" in need else f"{chapter}/{need}") not in known:
                    raise ValueError(f"{chapter}/{q[0]} needs a quest that doesn't exist: {need}")


def describe(lang, qid, title, subtitle, text):
    if title:
        lang[f"quest.{qid}.title"] = title
    lang[f"quest.{qid}.quest_subtitle"] = subtitle
    if text:
        lang[f"quest.{qid}.quest_desc"] = [text]


def item_set(title, icon, text, mod, items, trophy):
    """Text, trophy and goals of a collection. Goal: (key, task, difficulty, Plex, title and text)."""
    names = [i if ":" in i else f"{mod}:{i}" for i in items.split()]
    level = {i: DIFFICULTY[title, i] for i in names}
    bulk, goals = BULK.get(title, {}), []
    for short, item in sorted(zip(items.split(), names), key=lambda i: level[i[1]]):  # easiest first
        n = level[item]
        count, plex = (1, PLEX[n]) if item in SINGLE else bulk.get(n, (1, PLEX[n]))
        key = f"{title}/{short}"
        goals.append((key, task(key, item, count), n, plex, {}))
    if any(goal[1].get("count", 1) > 1 for goal in goals):
        text += " Bring the amount shown. You keep the items."
    return text + " The trophy is yours when the set is done.", trophy, goals


def milestone_set(title, icon, text, kind, entries, trophy):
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
    for name, what, count, level in goals:
        key = f"{title}/{what}/{count}"
        extra = {"title": name}
        if kind == "stat":
            extra["icon"] = "minecraft:" + ICONS[what.split(":")[1]]
        if what.endswith("_one_cm"):
            extra["text"] = "The game counts in centimeters: 100 for each block."
        made.append((key, task(key, f"{kind}:{what}", count), level, PLEX[level], extra))
    return text, trophy, made


def main(out):
    check_paths()
    out = Path(out)
    (out / "chapters").mkdir(parents=True, exist_ok=True)
    (out / "lang").mkdir(exist_ok=True)
    lang = {"file.0000000000000001.title": "Neoplex Quests"}
    group_ids = {g: uid("group", g) for g in GROUPS}
    for g, i in group_ids.items():
        lang[f"chapter_group.{i}.title"] = g
    pages = itertools.count()

    def write(group, title, icon, quests, pictures):
        cid = uid("page", title)
        lang[f"chapter.{cid}.title"] = "  " + title  # indented under its group
        name = "".join(c if c.isalnum() else "_" for c in title.lower()).strip("_")
        while "__" in name:
            name = name.replace("__", "_")
        data = {"default_hide_dependency_lines": False, "default_quest_shape": "rsquare", "filename": name,
                "group": group_ids[group], "icon": stack(icon), "id": cid, "images": pictures, "order_index": next(pages),
                "quest_links": [], "quests": quests}
        (out / "chapters" / f"{name}.snbt").write_text(snbt(data) + "\n", encoding="utf-8")

    chapters = {title: quests for _, title, _, quests in PATHS}
    page_of = {title: page for _, page, _, titles in PATH_PAGES for title in titles}
    for group, page, icon, titles in PATH_PAGES:
        made, pictures, top = [], [], 0.0
        needs = {f"{t}/{q[0]}": [n if "/" in n else f"{t}/{n}" for n in filter(None, q[4].split("; "))]
                 for t in titles for q in chapters[t]}
        column = columns(needs)
        w = max(max(column.values()) * 1.9 + 2.2, 9)
        # One box for each chapter, or one big tree when the chapters are too entangled for that.
        for name, box in [(page, titles)] if page in ONE_TREE else [(t, [t]) for t in titles]:
            spots = (untangle(needs, column) if page in ONE_TREE else
                     tree([key for key in needs if key.split("/")[0] == name], needs, column))
            h = 1.3 + 1.0 + max(y for _, y in spots.values()) * 1.4 + 1.0
            pictures += panel(f"path/{name}", name, lang, 0, top, w, h)
            for title, (name, what, count, level, _, text, *reward) in ((t, q) for t in box for q in chapters[t]):
                key = f"{title}/{name}"
                q = {"id": uid(key), "x": 1.1 + spots[key][0] * 1.9, "y": top + 2.3 + spots[key][1] * 1.4}
                if name in QUEST_ICONS:
                    q["icon"] = stack(QUEST_ICONS[name])
                if needs[key]:
                    q["dependencies"] = [uid(n) for n in needs[key]]
                if not any(n.startswith(title + "/") for n in needs[key]):  # a chapter's first quests
                    q |= {"shape": "hexagon", "size": 1.25}
                elif level >= 4:
                    q |= {"shape": "gear", "size": 1.25}
                q["rewards"] = [xp_reward(key, XP[level]), money_reward(key, PLEX[level], lang)]
                if reward:
                    q["rewards"].append(item_reward(key, *reward))
                q["tasks"] = [task(key, what, count)]
                describe(lang, q["id"], name, LEVELS[level], text)
                away = [n for n in needs[key] if n not in column]
                if away:  # lines can't cross pages, so say it
                    first = " and ".join(f"{n.split('/')[1]} ({page_of[n.split('/')[0]]})" for n in away)
                    lang[f"quest.{q['id']}.quest_desc"] += ["", f"First finish {first}."]
                made.append(q)
            top += h + 0.5
        write(group, page, icon, made, pictures)
    if missing := chapters.keys() - page_of.keys():
        raise ValueError(f"not on any page: {missing}")

    sets = {s[0]: item_set(*s) for s in itertools.chain(COLLECTIONS, *(s for _, s in MORE_COLLECTIONS))}
    sets |= {s[0]: milestone_set(*s) for s in MILESTONES}
    for group, page, icon, names in SET_PAGES:
        made, pictures = [], []
        tops = [0.0] * min(len(names), 3 if len(names) > 4 else 2)
        width = COLUMNS * CELL + 0.7
        for title, name in names:
            text, trophy, goals = sets.pop(title)
            column = tops.index(min(tops))
            left, top = column * (width + GAP), tops[column]
            h = 1.3 + 0.35 + -(-len(goals) // COLUMNS) * CELL + 0.35
            pictures += panel(f"set/{title}", name, lang, left, top, width, h)
            for n, (key, goal, level, plex, extra) in enumerate(goals):
                row, col = divmod(n, COLUMNS)
                qid = uid(key)
                describe(lang, qid, extra.get("title"), LEVELS[level], extra.get("text"))
                made.append({"id": qid, "rewards": [xp_reward(key, XP[level]), money_reward(key, plex, lang)], "tasks": [goal],
                             **({"icon": stack(extra["icon"])} if "icon" in extra else {}),
                             "x": left + 0.35 + (col + 0.5) * CELL, "y": top + 1.65 + (row + 0.5) * CELL})
            key = f"{title}/trophy"
            bonus = min(200, max(10, round(sum(g[3] for g in goals) / 25) * 5))  # a fifth of the set; Neoplex Core pays 200 at most
            made.append({"dependencies": [uid(g[0]) for g in goals], "hide_dependency_lines": True, "icon": stack(trophy),
                         "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1), money_reward(key, bonus, lang)],
                         "shape": "gear", "size": 1.5, "tasks": [task(key, "check", 1)], "x": left + width - 1.0, "y": top + 0.65})
            describe(lang, uid(key), name, "Finish the whole set", text)
            tops[column] += h + GAP
        write(group, page, icon, made, pictures)
    if sets:
        raise ValueError(f"not on any page: {[*sets]}")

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
