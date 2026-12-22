{
  const $ = id => document.getElementById(id), fmt = n => n.toLocaleString("en-US");

  // Show the update time in the visitor's own time zone
  for (const t of document.querySelectorAll("time")) t.textContent = new Date(t.dateTime).toLocaleString("en-US", { dateStyle: "long", timeStyle: "short" });

  // Same maths as LandMath.price in Neoplex Core, with the starting values
  const price = () => {
    const own = +$("own").value, mates = +$("mates").value;
    $("ownv").textContent = own; $("matesv").textContent = mates;
    let p = 128 * 1.05 ** own * (1 - Math.min(2 * mates, 30) / 100);
    if ($("loot").checked) p *= 3;
    const total = Math.round(p) + ($("rogue").checked ? 256 : 0);
    $("price").textContent = fmt(total);
    $("note").textContent = $("rogue").checked
      ? `Plus ${fmt(32 * (own + 1))} a day in fees for ${own + 1} chunk${own ? "s" : ""}.`
      : `You'd get ${fmt(Math.round(total / 2))} back if you returned it.`;
  };
  if ($("calc")) {
    $("calc").addEventListener("input", price);
    $("calc").addEventListener("submit", e => e.preventDefault());
    price();
  }

  if ($("map")) {
  // The example map: claim chunks and watch the price climb
  const W = 12, H = 9, YOU = [40, 41, 42, 52, 53, 54, 65];
  const LANDS = { Ironport: [8, 9, 10, 20, 21, 22, 33], Millbrook: [73, 74, 84, 85, 86, 97] }, VILLAGE = [81, 82, 93, 94];
  const paid = new Map(), next = i => Math.round(128 * 1.05 ** paid.size * (VILLAGE.includes(i) ? 3 : 1));
  for (const i of YOU) paid.set(i, next(i));
  const owner = i => Object.keys(LANDS).find(n => LANDS[n].includes(i));
  const map = $("map");
  map.innerHTML = Array.from({ length: W * H }, (_, i) => `<button type="button" tabindex="${i === 40 ? 0 : -1}" data-i="${i}"></button>`).join("")
    + `<span style="--x:4;--y:2">You</span><span style="--x:8;--y:-.05">Ironport</span><span style="--x:0;--y:5">Millbrook</span><span style="--x:9;--y:5">Village</span>`;
  const cells = [...map.querySelectorAll("button")];
  const paint = () => cells.forEach((c, i) => {
    c.className = paid.has(i) ? "mine" : owner(i) ? "theirs" : VILLAGE.includes(i) ? "loot" : "";
    c.setAttribute("aria-label", `Chunk ${i % W + 1}, ${Math.floor(i / W) + 1}: ${paid.has(i) ? "yours" : owner(i) || (VILLAGE.includes(i) ? "village, unclaimed" : "Rogue Zone")}`);
  });
  paint();
  map.addEventListener("click", e => {
    const c = e.target.closest("button"); if (!c) return;
    const i = +c.dataset.i, o = owner(i);
    if (o) return void ($("told").textContent = `${o} already owns that chunk.`);
    let said;
    if (paid.has(i)) { said = `Returned for ${fmt(Math.round(paid.get(i) / 2))} spurs, half of what you paid.`; paid.delete(i); }
    else { const p = next(i); paid.set(i, p); said = `Claimed for ${fmt(p)} spurs${VILLAGE.includes(i) ? ", triple because of the village's loot" : ""}.`; }
    $("told").textContent = `${said} Your next one costs ${fmt(next(-1))}.`;
    paint();
  });
  map.addEventListener("keydown", e => {
    const d = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -W, ArrowDown: W }[e.key]; if (!d) return;
    const i = +e.target.dataset.i, to = i + d;
    if (to < 0 || to >= W * H || (Math.abs(d) === 1 && Math.floor(i / W) !== Math.floor(to / W))) return;
    e.preventDefault(); e.target.tabIndex = -1; cells[to].tabIndex = 0; cells[to].focus();
  });

  }

  $("q")?.addEventListener("input", () => {
    const q = $("q").value.trim().toLowerCase();
    let any = false;
    for (const s of document.querySelectorAll(".mods section")) {
      const whole = s.querySelector("h3").textContent.toLowerCase().includes(q);
      let hit = false;
      for (const li of s.querySelectorAll("li")) {
        li.hidden = !(whole || li.textContent.toLowerCase().includes(q));
        hit ||= !li.hidden;
      }
      s.hidden = !hit; any ||= hit;
    }
    $("none").hidden = any;
  });
}
