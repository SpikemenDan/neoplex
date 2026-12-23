{
  const $ = id => document.getElementById(id), fmt = n => n.toLocaleString("en-US");

  // Show the update time in the visitor's own time zone
  for (const t of document.querySelectorAll("time")) t.textContent = new Date(t.dateTime).toLocaleString("en-US", { dateStyle: "long", timeStyle: "short" });

  // Same maths as LandMath.price in Neoplex Core, with the starting values
  const price = () => {
    const own = +$("own").value;
    $("ownv").textContent = own;
    let p = 128 * 1.05 ** own;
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
    if (paid.has(i)) { said = `Returned for ${fmt(Math.round(paid.get(i) / 2))} Plex, half of what you paid.`; paid.delete(i); }
    else { const p = next(i); paid.set(i, p); said = `Claimed for ${fmt(p)} Plex${VILLAGE.includes(i) ? ", triple because of the village's loot" : ""}.`; }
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

  const phone = matchMedia("(max-width: 640px)"), still = matchMedia("(prefers-reduced-motion: reduce)").matches;

  // Mod list: closed groups on phones, and searching opens the ones that match
  const groups = [...document.querySelectorAll(".mods details")];
  if (phone.matches) groups.forEach((g, i) => { g.open = i === 0; });
  $("q")?.addEventListener("input", () => {
    const q = $("q").value.trim().toLowerCase();
    let any = false;
    groups.forEach((g, i) => {
      const whole = g.querySelector("h2").textContent.toLowerCase().includes(q);
      let hit = false;
      for (const li of g.querySelectorAll("li")) {
        li.hidden = !(whole || li.textContent.toLowerCase().includes(q));
        hit ||= !li.hidden;
      }
      g.hidden = !hit; any ||= hit;
      g.open = q ? hit : !phone.matches || i === 0;
    });
    $("none").hidden = any;
  });

  // Two-way switches (Windows or Mac, Protected or Rogue). Phones show one side, wider screens show both
  for (const s of document.querySelectorAll(".switch")) {
    const buttons = [...s.children];
    const show = id => buttons.forEach(b => {
      b.setAttribute("aria-pressed", b.dataset.show === id);
      $(b.dataset.show).classList.toggle("off", b.dataset.show !== id);
    });
    s.hidden = false;
    s.addEventListener("click", e => { if (e.target.dataset.show) show(e.target.dataset.show); });
    show(buttons.some(b => b.dataset.show === "mac") && /Mac|iPhone|iPad/.test(navigator.userAgent) ? "mac" : buttons[0].dataset.show);
  }

  // The tab bar lies on the picture at the top, and turns white once you scroll past it
  const bar = document.querySelector(".over"), top = document.querySelector(".hero, .banner");
  if (bar && top) {
    const paint = () => bar.classList.toggle("solid", top.getBoundingClientRect().bottom < bar.offsetHeight + 8);
    addEventListener("scroll", paint, { passive: true }); addEventListener("resize", paint); paint();
  }

  // How long ago the pack changed
  if ($("ago")) {
    const h = Math.round((Date.now() - new Date(document.querySelector("time").dateTime)) / 36e5), d = Math.round(h / 24);
    const say = (n, unit) => new Intl.RelativeTimeFormat("en", { numeric: "auto" }).format(-n, unit);
    $("ago").textContent = `(${h < 1 ? "just now" : h < 36 ? say(h, "hour") : say(d, "day")})`;
  }

  if (!still) {
    // Fade things in as they scroll into view, and count the big numbers up
    const seen = new IntersectionObserver(es => es.forEach(e => {
      if (!e.isIntersecting) return;
      seen.unobserve(e.target); e.target.classList.add("in");
      const b = e.target.querySelector(".nums b"), m = b?.textContent.match(/^(\D*)([\d,]+)(.*)$/);
      if (m) for (const n of e.target.querySelectorAll(".nums b")) count(n);
    }), { rootMargin: "0px 0px -8% 0px" });
    const count = b => {
      const [, pre, num, post] = b.textContent.match(/^(\D*)([\d,]+)(.*)$/), to = +num.replace(/,/g, ""), t0 = performance.now();
      const step = t => {
        const k = Math.min(1, Math.max(0, (t - t0) / 900));
        b.textContent = pre + fmt(Math.round(to * (1 - (1 - k) ** 3))) + post;
        if (k < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    };
    for (const el of document.querySelectorAll(".numbox, .cols > div, .os article, .sides article, .roles li, .cmds section, .land > *, .credits section")) {
      el.classList.add("rise"); el.style.setProperty("--d", [...el.parentNode.children].indexOf(el) % 6 * 70 + "ms"); seen.observe(el);
    }

    // Embers drifting over the main picture
    const c = $("embers");
    if (c) {
      const g = c.getContext("2d"), dots = Array.from({ length: phone.matches ? 26 : 60 }, () => ({ x: Math.random(), y: Math.random(), s: 2 + Math.random() * 4, v: .02 + Math.random() * .05, p: Math.random() * 7 }));
      let on = false, last = 0;
      const draw = t => {
        if (!on) return;
        const dt = Math.min(.05, (t - last) / 1000), W = c.clientWidth, H = c.clientHeight; last = t;
        if (c.width !== W || c.height !== H) { c.width = W; c.height = H; }
        g.clearRect(0, 0, W, H);
        for (const d of dots) {
          d.y -= d.v * dt; if (d.y < -.02) { d.y = 1.02; d.x = Math.random(); }
          g.globalAlpha = Math.min(1, d.y * 2.2) * (.55 + .35 * Math.sin(t / 500 + d.p));
          g.fillStyle = d.p > 3.5 ? "#ff8559" : "#ffd0bd";
          g.fillRect(d.x * W + Math.sin(t / 1600 + d.p) * 18, d.y * H, d.s, d.s);
        }
        requestAnimationFrame(draw);
      };
      new IntersectionObserver(([e]) => { const was = on; on = e.isIntersecting; if (on && !was) { last = performance.now(); requestAnimationFrame(draw); } }).observe(c);
    }
  }
}
