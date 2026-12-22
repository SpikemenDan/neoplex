{
  const $ = id => document.getElementById(id), fmt = n => n.toLocaleString("en-US");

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
  $("calc").addEventListener("input", price);
  $("calc").addEventListener("submit", e => e.preventDefault());
  price();

  $("q").addEventListener("input", () => {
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
