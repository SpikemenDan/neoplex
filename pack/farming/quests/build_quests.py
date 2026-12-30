#!/usr/bin/env python3
"""Writes the FTB Quests files from paths.py, the collections and milestones.py, laid out as pages.py says.

    python3 build_quests.py <quest folder, normally config/ftbquests/quests> <picture folder, normally pack/names/quests>
"""
import functools
import hashlib
import itertools
import json
import math
import random
import sys
from pathlib import Path

import art
from food_collections import COLLECTIONS
from milestones import GOALS, ICONS, MILESTONES
from more_collections import MORE_COLLECTIONS
from pages import BULK, DECOR, GROUPS, ICONS as QUEST_ICONS, ONE_TREE, PATH_PAGES, SET_PAGES
from paths import BRIEF, MOVED, PATHS

COLUMNS = 6  # items in a row
CELL = 1.6  # space for one item in a set
GAP = 2.4  # between panels
MARGIN = 7.0  # background around the outermost panels
STRETCH = 7 / 6  # FTB Quests leaves space between quests but doesn't scale pictures to match
ART = "neoplexnames:textures/quests/"  # the players' jar, see pack/names
# Frame colors that suit each background, in the order they're used
COLORS = {"farm": ["green", "coral", "blue", "gold"], "table": ["coral", "teal", "gold", "blue"], "sea": ["teal", "coral", "gold", "purple"],
          "workshop": ["gold", "blue", "coral", "teal", "purple", "green"], "sky": ["blue", "coral", "gold", "green"],
          "nether": ["red", "gold", "purple"], "night": ["purple", "gold", "pink", "teal"]}
ABOUT = {(title, item): (line, *whole) for title, item, line, *whole in  # what each collection item does or how to get it, from describe.py
         (line.split("\t") for line in Path(__file__).with_name("descriptions.tsv").read_text(encoding="utf-8").splitlines())}
SHORT = 45  # characters: a longer text shows its first sentence under the title and the rest when the quest is open
XP = {1: 10, 2: 25, 3: 60, 4: 150, 5: 400}
PLEX = {1: 1, 2: 2, 3: 5, 4: 12, 5: 40}
SINGLE = {"aquaculture:minnow", "create:chocolate_bucket", "create:honey_bucket", "ubesdelight:ube_cake"}  # don't stack, so one is enough
# difficulty.py writes this file
DIFFICULTY = {tuple(line.split("\t")[:2]): int(line.split("\t")[2])
              for line in Path(__file__).with_name("difficulty.tsv").read_text(encoding="utf-8").splitlines()}


def uid(*parts):
    """Stable IDs, so players keep their progress when the book is rebuilt."""
    parts = (MOVED.get(parts[0], parts[0]), *parts[1:])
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


class Page:
    """Pictures of one page. Sizes are in units, x and y are a picture's middle."""

    def __init__(self, name, lang):
        self.name, self.lang = name, lang
        self.pictures, self.files, self.boxes = [], {}, []

    def add(self, image, x, y, w, h, order, angle=0.0, text=None):
        key = f"{self.name}/{len(self.pictures)}"
        i = {"height": round(h * STRETCH, 4), "id": uid("picture", key), "image": image, "order": order, "position_locked": True,
             "rotation": float(angle), "width": round(w * STRETCH, 4), "x": round(x, 4), "y": round(y, 4)}
        if text:
            i |= {"text_h_align": "left", "text_inset": 0, "text_on_image": True, "text_shadow": True, "text_v_align": "center"}
            self.lang[f"image.{i['id']}.title"] = text
        self.pictures.append(i)

    def draw(self, drawing):
        """Saves a drawing and returns its texture."""
        name = f"{slug(self.name)}_{len(self.files)}.png"
        self.files[name] = drawing
        return ART + name

    def box(self, x, y, w, h, angle=0.0):
        """Remembers where a panel is and returns a function that turns its inside coordinates into the page's."""
        cx, cy, a = x + w / 2, y + h / 2, math.radians(angle)
        self.boxes.append((x, y, w, h))

        def at(dx, dy):
            dx, dy = dx - w / 2, dy - h / 2
            return cx + dx * math.cos(a) - dy * math.sin(a), cy + dx * math.sin(a) + dy * math.cos(a)
        return at

    def label(self, text, at, left, middle, room, angle=0.0):
        w = min(len(text) * 0.4, room)
        x, y = at(left + w / 2, middle)
        self.add("color:#00FFFFFF", x, y, w, 0.75, 4, angle, text)

    def finish(self, kind, items):
        """Puts the painted background and some big items around the panels."""
        left, top = min(b[0] for b in self.boxes) - MARGIN, min(b[1] for b in self.boxes) - MARGIN
        right, bottom = max(b[0] + b[2] for b in self.boxes) + MARGIN, max(b[1] + b[3] for b in self.boxes) + MARGIN
        wide, tall = max(0, 34 - right + left) / 2, max(0, 22 - bottom + top) / 2  # fill the screen on small pages
        left, right, top, bottom = left - wide, right + wide, top - tall, bottom + tall
        w, h = right - left, bottom - top
        self.add(self.draw(art.scene(kind, w, h, self.name)), (left + right) / 2, (top + bottom) / 2, w, h, 0)
        rng, taken = random.Random(self.name), []
        size = 4.2

        def room(x, y):
            """Distance to the nearest panel or big item."""
            near = [math.hypot(max(bx - x, x - bx - bw, 0), max(by - y, y - by - bh, 0)) - size * 0.42 for bx, by, bw, bh in self.boxes]
            return min(near + [(math.hypot(x - tx, y - ty) - size) * 0.7 for tx, ty in taken])

        spots = [(left + 2.2 + i * 0.7, top + 2.2 + j * 0.7) for i in range(int((w - 4.4) / 0.7) + 1) for j in range(int((h - 4.4) / 0.7) + 1)]
        middle = (left + right) / 2, (top + bottom) / 2
        for item in items:
            free = [s for s in spots if room(*s) >= 0]
            if not free:
                break
            x, y = min(free, key=lambda s: math.dist(s, middle) - min(room(*s), 1.5) * 2 + rng.random() * 3)
            taken.append((x, y))
            self.add(f"item:{item}", x, y, size, size, 1, rng.choice([-1, 1]) * rng.uniform(6, 16))


def slug(text):
    name = "".join(c if c.isalnum() else "_" for c in text.lower()).strip("_")
    while "__" in name:
        name = name.replace("__", "_")
    return name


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
    if len(subtitle) > SHORT:
        first, more, rest = subtitle.partition(". ")
        subtitle, text = first + more.strip(), " ".join(filter(None, (rest, text)))
    lang[f"quest.{qid}.quest_subtitle"] = subtitle
    if text:
        lang[f"quest.{qid}.quest_desc"] = [text]


def item_set(title, icon, text, mod, items, trophy):
    """Text, trophy and goals of a collection. Goal: (key, task, difficulty, Plex, title and texts)."""
    names = [i if ":" in i else f"{mod}:{i}" for i in items.split()]
    level = {i: DIFFICULTY[title, i] for i in names}
    bulk, goals = BULK.get(title, {}), []
    for short, item in sorted(zip(items.split(), names), key=lambda i: level[i[1]]):  # easiest first
        n = level[item]
        count, plex = (1, PLEX[n]) if item in SINGLE else bulk.get(n, (1, PLEX[n]))
        key = f"{title}/{short}"
        goals.append((key, task(key, item, count), n, plex, dict(zip(("about", "text"), ABOUT[title, item]))))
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
        extra = {"title": name, "about": GOALS[what.split(":")[1]]}
        if kind == "stat":
            extra["icon"] = "minecraft:" + ICONS[what.split(":")[1]]
        if what.endswith("_one_cm"):
            extra["text"] = "The game counts in centimeters: 100 for each block."
        made.append((key, task(key, f"{kind}:{what}", count), level, PLEX[level], extra))
    return text, trophy, made


def main(out, art_out):
    check_paths()
    out, art_out = Path(out), Path(art_out)
    art_out.mkdir(parents=True, exist_ok=True)
    for old in art_out.glob("*.png"):
        old.unlink()
    shapes = art_out / "shapes"
    for name, (picture, solid) in art.shapes().items():
        (shapes / name).mkdir(parents=True, exist_ok=True)
        picture.save(shapes / name / "outline.png")  # the layer the game colors by progress
        solid.save(shapes / name / "shape.png")  # where it can be clicked
    (out / "chapters").mkdir(parents=True, exist_ok=True)
    (out / "lang").mkdir(exist_ok=True)
    lang = {"file.0000000000000001.title": "Neoplex Quests"}
    group_ids = {g: uid("group", g) for g in GROUPS}
    for g, i in group_ids.items():
        lang[f"chapter_group.{i}.title"] = g
    pages, ticks = itertools.count(), []

    def write(group, title, icon, quests, page):
        cid = uid("page", title)
        lang[f"chapter.{cid}.title"] = "  " + title  # indented under its group
        name = slug(title)
        for file, drawing in page.files.items():
            drawing.save(art_out / file)
        # Without a picture of its own, a read-and-tick step shows a checkmark before it's done, and a second one after.
        for q in quests:
            for t in q["tasks"]:
                if t["type"] == "checkmark":
                    t["icon"] = q["icon"]
                    ticks.extend((i, q["icon"]["id"]) for i in (t["id"], q["id"]))
        # Open the page at its top, not in the middle: the book centers on this invisible picture.
        # 3.5 below the top keeps the first title in view down to 270 GUI pixels (1080p at GUI scale 4).
        left, right = min(b[0] for b in page.boxes), max(b[0] + b[2] for b in page.boxes)
        page.add("color:#00FFFFFF", (left + right) / 2, min(b[1] for b in page.boxes) + 3.5, 0.1, 0.1, 5)
        data = {"autofocus_id": page.pictures[-1]["id"], "default_hide_dependency_lines": False, "default_quest_shape": "circle", "filename": name,
                "group": group_ids[group], "icon": stack(icon), "id": cid, "images": page.pictures, "order_index": next(pages),
                "quest_links": [], "quests": quests}
        (out / "chapters" / f"{name}.snbt").write_text(snbt(data) + "\n", encoding="utf-8")

    chapters = {title: quests for _, title, _, quests in PATHS}
    page_of = {title: page for _, page, _, _, titles in PATH_PAGES for title in titles}
    for group, page, icon, scenery, titles in PATH_PAGES:
        made, top, book = [], 0.0, Page(page, lang)
        needs = {f"{t}/{q[0]}": [n if "/" in n else f"{t}/{n}" for n in filter(None, q[4].split("; "))]
                 for t in titles for q in chapters[t]}
        # Only lines inside a box place its quests. A need from another box is written in the text.
        inside = lambda box: {k: [n for n in ns if n.split("/")[0] in box] for k, ns in needs.items() if k.split("/")[0] in box}
        boxes = [(page, titles)] if page in ONE_TREE else [(t, [t]) for t in titles]
        column = {k: c for _, box in boxes for k, c in columns(inside(box)).items()}
        w = max(max(column.values()) * 2.25 + 4.0, 11)
        # One box for each chapter, or one big tree when the chapters are too entangled for that.
        for n, (name, box) in enumerate(boxes):
            near = inside(box)
            starts = sum(not ns for ns in near.values())
            spots = untangle(near, column) if page in ONE_TREE else tree(list(near), near, column)
            h = 3.0 + max(y for _, y in spots.values()) * 2.1 + 1.8
            at, color = book.box(0, top, w, h), COLORS[scenery][n % len(COLORS[scenery])]
            name = name.removeprefix("Create: ")
            length = len(name) * 0.4 + 1.0
            book.add(book.draw(art.title(length, color)), *at(0.9 + length / 2, 0.7), length + 20 / art.SHEET, 1.2 + 6 / art.SHEET, 3)
            book.label(name, at, 1.4, 0.62, length)
            for title, (name, what, count, level, _, text, *reward) in ((t, q) for t in box for q in chapters[t]):
                key = f"{title}/{name}"
                spot = 2.0 + spots[key][0] * 2.25, 3.0 + spots[key][1] * 2.1
                q = {"id": uid(key), "x": spot[0], "y": top + spot[1]}
                if name in QUEST_ICONS:
                    q["icon"] = stack(QUEST_ICONS[name])
                if needs[key]:
                    q["dependencies"] = [uid(n) for n in needs[key]]
                    if not near[key]:
                        q["hide_dependency_lines"] = True
                leads = sum(key in n for n in needs.values())
                if not any(n.startswith(title + "/") for n in needs[key]):  # a chapter's first quests
                    shape, size, icon_size = "hexagon", 2.45 if starts <= 2 else 1.75, 0.86
                elif level >= 4:
                    shape, size, icon_size = "gear", 1.75, 0.87
                else:
                    shape, size, icon_size = "circle", 1.8 if leads > 1 else 1.3, 0.96
                q |= {"icon_scale": icon_size, "shape": f"neoplex_{shape}_{level}", "size": size}
                q["rewards"] = [xp_reward(key, XP[level]), money_reward(key, PLEX[level], lang)]
                if reward:
                    q["rewards"].append(item_reward(key, *reward))
                q["tasks"] = [task(key, what, count)]
                describe(lang, q["id"], name, BRIEF.get(key, text), text if key in BRIEF else "")
                away = [n for n in needs[key] if n not in near]
                if away:  # lines stay inside a box (Neoplex Fixes skips those over 13 units), so say it
                    first = " and ".join(n.split("/")[1] + ("" if n in needs else f" ({page_of[n.split('/')[0]]})") for n in away)
                    lang.setdefault(f"quest.{q['id']}.quest_desc", []).append(f"First finish {first}.")
                made.append(q)
            book.add(book.draw(art.board(w, h, color)), *at(w / 2, h / 2), w, h, 2)
            top += h + 2.2
        book.finish(scenery, DECOR[page].split())
        write(group, page, icon, made, book)
    if missing := chapters.keys() - page_of.keys():
        raise ValueError(f"not on any page: {missing}")

    sets = {s[0]: item_set(*s) for s in itertools.chain(COLLECTIONS, *(s for _, s in MORE_COLLECTIONS))}
    sets |= {s[0]: milestone_set(*s) for s in MILESTONES}
    for group, page, icon, scenery, names in SET_PAGES:
        made, book = [], Page(page, lang)
        tops = [0.0] * min(len(names), 3 if len(names) > 4 else 2)
        width = COLUMNS * CELL + 2.0
        for number, (title, name) in enumerate(names):
            text, trophy, goals = sets.pop(title)
            column = tops.index(min(tops))
            left, top = column * (width + GAP), tops[column]
            h = 2.8 + -(-len(goals) // COLUMNS) * CELL + 1.2
            angle = (-1.6, 1.8, 1.3, -1.9)[number % 4]
            at, color = book.box(left, top, width, h, angle), COLORS[scenery][number % len(COLORS[scenery])]
            cells = [(1.0 + (n % COLUMNS + 0.5) * CELL, 2.8 + (n // COLUMNS + 0.5) * CELL) for n in range(len(goals))]
            medal = width - 1.6, 1.15
            drawing = art.sheet(width, h, color, medal[0])
            book.add(book.draw(drawing), *at(width / 2, h / 2), width, h, 2, angle)
            book.label(name, at, 1.1, 0.9, width - 4.6, angle)
            for n, (key, goal, level, plex, extra) in enumerate(goals):
                x, y = at(*cells[n])
                qid = uid(key)
                describe(lang, qid, extra.get("title"), extra["about"], extra.get("text"))
                made.append({"hide_dependent_lines": True, "icon_scale": 0.95, "id": qid, "rewards": [xp_reward(key, XP[level]), money_reward(key, plex, lang)], "tasks": [goal],
                             **({"icon": stack(extra["icon"])} if "icon" in extra else {}),
                             "shape": f"neoplex_slot_{level}", "size": 1.42, "x": round(x, 4), "y": round(y, 4)})
            key = f"{title}/trophy"
            x, y = (round(c, 4) for c in at(*medal))
            bonus = min(200, max(10, round(sum(g[3] for g in goals) / 25) * 5))  # a fifth of the set; Neoplex Core pays 200 at most
            made.append({"dependencies": [uid(g[0]) for g in goals], "hide_dependency_lines": True, "icon": stack(trophy),
                         "id": uid(key), "rewards": [xp_reward(key, 500), item_reward(key, trophy, 1), money_reward(key, bonus, lang)],
                         "shape": "neoplex_award", "size": 3.77, "icon_scale": 0.38, "tasks": [task(key, "check", 1)], "x": x, "y": y})
            describe(lang, uid(key), name, "The prize for finishing the whole set.", text)
            tops[column] += h + GAP
        book.finish(scenery, DECOR[page].split())
        write(group, page, icon, made, book)
    if sets:
        raise ValueError(f"not on any page: {[*sets]}")

    # FTB Quests draws these steps with two theme icons, so the theme gets the same pictures. See names/build.py.
    (art_out / "theme.txt").write_text("".join(
        f"[{i}]\ncheckmark_task_active: item:{item}\ncheckmark_task_inactive: item:{item}\n" for i, item in ticks), encoding="utf-8")
    (out / "chapter_groups.snbt").write_text(snbt({"chapter_groups": [{"id": i} for i in group_ids.values()]}) + "\n")
    (out / "data.snbt").write_text(snbt({
        "default_autoclaim_rewards": "disabled", "default_consume_items": False, "default_quest_disable_jei": False,
        "default_quest_shape": "circle", "default_reward_team": False, "detection_delay": 20, "disable_gui": False,
        "drop_book_on_death": False, "drop_loot_crates": False, "emergency_items_cooldown": 300,
        "fallback_locale": "en_us", "grid_scale": 0.5, "hide_excluded_quests": False, "icon": stack("farm_and_charm:corn"),
        "lock_message": "", "pause_game": False, "progression_mode": "flexible", "show_lock_icons": False, "version": 13,
    }) + "\n")
    (out / "lang" / "en_us.snbt").write_text(snbt({k: book_text(k, v) for k, v in sorted(lang.items())}) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
