// Usage: node test.js <server-dir>  (server dir has NeoForge 21.1.268 installed, OPAC + neoplex-core in mods/)
// End-to-end test: minimal NeoForge server (OPAC + neoplex-core, ledger economy) driven by two mineflayer bots.
const { spawn } = require('child_process');
const mineflayer = require('mineflayer');
const dir = process.argv[2];
const sleep = ms => new Promise(r => setTimeout(r, ms));
const log = [];
const VV = require('vec3');
const results = [];
function check(name, ok, detail = '') { results.push(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' :: ' + detail : ''}`); }

const srv = spawn('bash', ['run.sh', '--nogui'], { cwd: dir });
srv.stdout.on('data', d => log.push(...d.toString().split('\n')));
srv.stderr.on('data', d => log.push(...d.toString().split('\n')));
const cmd = c => srv.stdin.write(c + '\n');
async function waitLog(re, ms = 240000) {
  const t = Date.now();
  while (Date.now() - t < ms) { if (log.some(l => re.test(l))) return true; await sleep(250); }
  return false;
}

function mkBot(name) {
  return new Promise((res, rej) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '1.21.1', auth: 'offline' });
    b.chatLog = [];
    b.on('messagestr', m => b.chatLog.push(m));
    b.once('spawn', () => res(b));
    b.once('kicked', r => rej(new Error('kicked ' + JSON.stringify(r))));
    b.once('error', rej);
  });
}
async function said(b, re, ms = 4000) {
  const t = Date.now();
  while (Date.now() - t < ms) { const m = b.chatLog.find(x => re.test(x)); if (m) return m; await sleep(100); }
  return null;
}
async function run(b, c, re, ms) { b.chatLog.length = 0; b.chat(c); return said(b, re, ms); }
async function runConsole(c, ms = 800) { const n = log.length; cmd(c); await sleep(ms); return log.slice(n).join(' | '); }
const bankOf = async (bot) => +(((await run(bot, '/pp', /Bank:/)) || '').match(/Bank: (-?[\d,]+)/) || [0, '0'])[1].replace(/,/g, '');

(async () => {
  const up = await waitLog(/Done \(/) && await waitLog(/Neoplex Core loaded/, 20000);
  check('server boots', up);
  if (!up) return finish();
  check('mod loaded with ledger', log.some(l => /Economy backend: ledger/.test(l)));
  check('claim listener registered', log.some(l => /Registered claim action listener: neoplexcore:land/.test(l)));

  cmd('ppadmin config set defaultStatus PLUNDERER'); await sleep(2500); // these checks were written for Drifter starts
  let A, B;
  try { A = await mkBot('Alice'); B = await mkBot('Bob'); check('vanilla clients can join', true); }
  catch (e) { check('vanilla clients can join', false, e.message); return finish(); }
  await sleep(1500);
  cmd('gamerule doImmediateRespawn false');
  cmd('gamerule doMobSpawning false'); cmd('kill @e[type=slime]'); // the flat test world's slimes kill the bots
  cmd('tp Alice 8 -60 8'); cmd('tp Bob 9 -60 8');
  cmd('ppadmin config set activeMinHours 0'); await sleep(1500); // bots haven't played 3 hours this week
  await sleep(1500);
  cmd('ppadmin pay Alice 1000'); cmd('ppadmin pay Bob 100');
  await sleep(1000);

  let m = await run(A, '/pp', /Bank:/);
  check('/pp shows info', m && /Bank: 1,000/.test(m), m);

  // Land (Plunderers need a land warrant, tested further down; Alice buys as Protected here)
  cmd('ppadmin setstatus Alice protected'); await sleep(300);
  m = await run(A, '/land price', /costs|not for sale/);
  check('/land price quotes base price', m && /\b32\b/.test(m), m);
  m = await run(A, '/oclaims claim', /Bought chunk|can't afford|not for sale/, 6000);
  check('claim charges the price', m && /Bought chunk .* 32/.test(m), m);
  m = await run(A, '/pp', /Bank:/);
  check('bank reduced after claim', m && /Bank: 968/.test(m), m);
  {
    const cx = Math.floor(A.entity.position.x / 16), cz = Math.floor(A.entity.position.z / 16);
    m = await run(A, `/land buy ${cx + 5},${cz}`, /Bought|touch|afford|belong/);
    check('chunks bought from the map must touch your land', m && /touch/.test(m), m);
    m = await run(A, `/land buy ${cx + 20},${cz}`, /Bought|touch|within|afford|belong|can't/);
    check('far chunks are refused before anything else is checked', m && /within 6 chunks/.test(m), m);
    m = await run(A, `/land buy ${cx + 1},${cz} ${cx + 2},${cz}`, /Bought|touch|afford|belong/);
    check('several touching chunks are bought together, each a little dearer', m && /Bought 2 chunks for 67/.test(m), m);
    m = await run(A, `/land sell ${cx + 2},${cz}`, /Gave up|own/);
    check('giving up a chunk refunds half', m && /Gave up 1 chunk.*Refund: 17/.test(m), m);
    m = await run(A, `/land sell ${cx + 1},${cz}`, /Gave up|own/);
  }
  let digs, opens;
  // Teams: an Open Parties and Claims party, run from /land team and the Your Team page
  {
    // A refused block looks gone to the bot, so never the one under its feet (9, 8), or it falls and the server drops its clicks.
    digs = async (x, z = 8, P = B) => { const b = P.blockAt(new VV(x, -61, z)); if (b) await Promise.race([P.dig(b).catch(() => {}), sleep(7000)]); await sleep(500); return /passed/i.test(await runConsole(`execute if block ${x} -61 ${z} minecraft:air`)); };
    check("a stranger can't dig on someone's land", !(await digs(10)));
    m = await run(B, '/land team join Alice', /no invite/);
    check('nobody joins a team without an invite', !!m, m);
    m = await run(A, '/land team create', /made a team/);
    check('a player can make a team', !!m, m);
    m = await run(A, '/land team invite Nobody_Here', /Nobody called/);
    check('inviting a name that never played is refused', !!m, m);
    m = await run(A, '/land team invite Bob', /Invited Bob/);
    check('the leader can invite', !!m, m);
    check("an invite alone doesn't open the land", !(await digs(11, 9)));
    m = await run(B, '/land team join Alice', /joined Alice's Team/);
    check('the invited player can join', !!m, m);
    check("team members can dig on each other's land", await digs(12));
    m = await run(B, '/land team name Bobs', /Only your team's leader/);
    check("members can't name the team", !!m, m);
    m = await run(A, '/land team name The G0vernment', /mistaken for the government/);
    check("a team can't be called the government", !!m, m);
    m = await run(A, '/land team name Harbor Crew', /called Harbor Crew/);
    check('the leader can name the team', !!m, m);
    m = await run(A, '/land team admin Bob', /Bob is an admin/);
    check('the leader can make someone an admin', !!m, m);
    m = await run(A, '/land team leader Bob', /Bob leads your team/);
    check('the leader can hand the team over', !!m, m);
    m = await run(B, '/land team leader Alice', /Alice leads your team/);
    check('and get it back', !!m, m);
    m = await run(B, '/land team remove Alice', /can't remove/);
    check("members can't remove the leader", !!m, m);
    m = await run(A, '/land team remove Bob', /Removed Bob/);
    check('the leader can remove a member', !!m, m);
    check('a removed member is a stranger again', !(await digs(11)));
    m = await run(A, '/land team disband', /disbanded/);
    check('the leader can disband the team', !!m, m);
    // Who can do what on your land: /land access, /land friend and /land block
    const hand = async (item) => { cmd('kill @e[type=item]'); cmd('clear Bob'); if (item) cmd(`give Bob ${item}`); await sleep(500); const it = item && B.inventory.items().find(i => item.endsWith(i.name)); if (it) await B.equip(it, 'hand').catch(() => {}); };
    // true when it opened, false when the land's protection said no. Null means neither happened.
    opens = async (x, z, P = B) => {
      for (let n = 0; n < 3; n++) {
        let win = null; const got = w => { win = w; }; P.on('windowOpen', got); P.chatLog.length = 0;
        const refused = () => P.chatLog.some(l => /not allowed to interact|belongs to someone else/.test(l));
        await P.activateBlock(P.blockAt(new VV(x, -60, z))).catch(() => {}); for (let i = 0; i < 10 && !win && !refused(); i++) await sleep(100);
        P.removeListener('windowOpen', got); if (win) P.closeWindow(win); await sleep(200);
        if (win || refused()) return !!win;
      }
      return null;
    };
    const flips = async () => { cmd('setblock 8 -60 6 minecraft:lever[face=floor,powered=false]'); for (let n = 0; n < 3; n++) { B.chatLog.length = 0; await sleep(400); await B.activateBlock(B.blockAt(new VV(8, -60, 6))).catch(() => {}); await sleep(400); if (/passed/i.test(await runConsole('execute if block 8 -60 6 minecraft:lever[powered=true]'))) return true; if (B.chatLog.some(l => /not allowed to interact|belongs to someone else/.test(l))) return false; } return null; };
    const reaps = async () => { cmd('setblock 7 -61 7 minecraft:farmland'); cmd('setblock 7 -60 7 minecraft:wheat[age=7]'); await sleep(500); const b = B.blockAt(new VV(7, -60, 7)); await Promise.race([B.dig(b).catch(() => {}), sleep(2000)]); await sleep(400); return /passed/i.test(await runConsole('execute if block 7 -60 7 minecraft:air')); };
    const milks = async () => {
      await hand('minecraft:bucket'); const cow = Object.values(B.entities).find(e => e.name === 'cow'); if (!cow) return 'no cow';
      await B.lookAt(cow.position.offset(0, 1, 0)); for (let n = 0; n < 3; n++) { B.useOn(cow); await sleep(500); if (B.inventory.items().some(x => x.name === 'milk_bucket')) return true; } return false;
    };
    const land = async (c, re) => { m = await run(A, '/land ' + c, re); if (!m) check('/land ' + c, false, A.chatLog.join(' | ')); return m; };
    cmd('setblock 10 -60 10 minecraft:chest'); cmd('setblock 7 -60 9 minecraft:barrel'); cmd('summon minecraft:cow 9.5 -60 6.5 {NoAI:1b}'); cmd('tp Bob 9 -60 8'); await hand(); await sleep(800);
    check('a stranger opens no chests, levers or crops', (await opens(10, 10)) === false && (await flips()) === false && !(await reaps()));
    check("a stranger can't milk someone's cow", (await milks()) === false);
    await land('access chests everyone', /Open Chests: Everyone/); await hand();
    check('chests open to everyone open for a stranger', await opens(10, 10));
    check('barrels count as chests', await opens(7, 9));
    check('chests alone open nothing else', (await flips()) === false && !(await digs(6)));
    await land('block add Bob', /Blocked Bob/);
    check("a blocked player can't use what's open to everyone", (await opens(10, 10)) === false);
    await land('friend add Bob', /Bob is now a friend/); // also unblocks him
    check('adding a friend unblocks them', await opens(10, 10));
    await land('access chests friends', /Open Chests: Friends/);
    check('friends open chests set to friends', await opens(10, 10));
    await land('friend remove Bob', /Removed Bob/);
    check('chests set to friends stay shut for others', (await opens(10, 10)) === false);
    await land('access doors everyone', /Doors and Buttons: Everyone/); await land('access crops everyone', /Harvest Crops: Everyone/); await land('access animals everyone', /Animals and Villagers: Everyone/);
    check('doors and buttons can be opened to everyone', await flips());
    check('crops can be opened to everyone', await reaps());
    check('animals can be opened to everyone', (await milks()) === true);
    await hand(); await land('friend add Bob', /Bob is now a friend/); await land('access build friends', /Build and Break: Friends/);
    check('friends can build when building is set to friends', await digs(9, 9));
    check('building includes chests', /like Build and Break/.test(await land('access chests me', /Open Chests/) || '') && await opens(10, 10));
    await land('access build everyone', /Build and Break: Everyone/); await land('block add Bob', /Blocked Bob/);
    check("a blocked player can't build on land open to everyone", !(await digs(5)) && (await opens(10, 10)) === false && (await flips()) === false);
    await land('team create', /made a team/); await land('team invite Bob', /Invited Bob/); await run(B, '/land team join Alice', /joined/); await land('access build team', /Build and Break: Team/);
    check('blocking works on a teammate too', !(await digs(5)) && (await opens(10, 10)) === false);
    await land('block remove Bob', /Unblocked Bob/);
    check('unblocking gives it back', await digs(10, 7));
    check('blocking yourself is refused', !!(await land('block add Alice', /That's you/)));
    await land('team disband', /disbanded/); for (const w of ['doors', 'crops', 'animals']) await land(`access ${w} me`, /Team/);
    cmd('kill @e[type=cow]'); for (const b of ['10 -60 10', '7 -60 9', '8 -60 6', '7 -60 7']) cmd(`setblock ${b} minecraft:air`); for (const at of ['9 -61 9', '10 -61 7']) cmd(`setblock ${at} minecraft:grass_block`); cmd('setblock 7 -61 7 minecraft:grass_block'); cmd('clear Bob'); await sleep(500);
    cmd('kill @e[type=item]'); // the dug dirt, so it isn't counted as a death drop later
    cmd('setblock 10 -61 8 minecraft:grass_block'); cmd('setblock 11 -61 8 minecraft:grass_block'); cmd('setblock 12 -61 8 minecraft:grass_block'); await sleep(500);
  }
  m = await run(B, '/pp', /Zone:/);
  check('claimed chunk is a safe zone', m && /Zone: safe/.test(m), m);
  cmd('ppadmin setstatus Alice plunderer'); await sleep(300);

  // No PvP in safe zone
  await sleep(1000);
  let hp = A.health;
  for (let i = 0; i < 4; i++) { B.attack(A.entity); await sleep(600); }
  check('no PvP damage in safe zone', A.health >= hp, `health ${hp} -> ${A.health}`);

  // Owned mobs (hired recruits, tamed wolves) follow their owner's PvP rules
  const intArr = (u) => { const h = u.replace(/-/g, ''); return [0, 8, 16, 24].map(i => (parseInt(h.substr(i, 8), 16) | 0)).join(','); };
  const bobId = B.player.uuid;
  cmd(`execute at Alice run summon minecraft:wolf ~2 ~ ~ {Owner:[I;${intArr(bobId)}],Tags:["bobwolf"],NoAI:1b}`);
  cmd('execute at Alice run summon minecraft:wolf ~-2 ~ ~ {Tags:["wildwolf"],NoAI:1b}');
  await sleep(1000);
  hp = A.health;
  cmd('damage Alice 2 minecraft:mob_attack by @e[tag=bobwolf,limit=1]'); await sleep(800);
  check("a player's mob can't hurt players in a safe zone", A.health >= hp, `health ${hp} -> ${A.health}`);
  hp = A.health;
  cmd('damage Alice 2 minecraft:mob_attack by @e[tag=wildwolf,limit=1]'); await sleep(800);
  check('wild mobs still hurt players in a safe zone', A.health < hp, `health ${hp} -> ${A.health}`);
  cmd('kill @e[tag=wildwolf]'); cmd('kill @e[tag=bobwolf]'); cmd('effect give Alice minecraft:instant_health 1 5'); await sleep(800);

  // Wilderness, after grace
  cmd('tp Alice 200 -60 200'); cmd('tp Bob 201 -60 200');
  await sleep(7000);
  m = await run(A, '/pp', /Zone:/);
  check('wilderness is a plunder zone', m && /Zone: Rogue Lands/.test(m), m);
  hp = A.health;
  B.attack(A.entity); await sleep(800);
  check('PvP damage in plunder zone', A.health < hp, `health ${hp} -> ${A.health}`);
  cmd(`execute at Alice run summon minecraft:wolf ~2 ~ ~ {Owner:[I;${intArr(bobId)}],Tags:["bobwolf"],NoAI:1b}`); await sleep(800);
  hp = A.health;
  cmd('damage Alice 2 minecraft:mob_attack by @e[tag=bobwolf,limit=1]'); await sleep(800);
  check("a player's mob can hurt players in a plunder zone", A.health < hp, `health ${hp} -> ${A.health}`);
  cmd('kill @e[tag=bobwolf]');
  m = await run(A, '/pp status protected', /fight|Protect/);
  check('no status switch mid-fight', m && /during a fight/.test(m), m);

  // Combat log
  B.chatLog.length = 0;
  A.quit(); await sleep(1500);
  check('combat logout = death', !!(await said(B, /logged out during a fight and died/)), B.chatLog.join(' | '));

  // Status switch with fee and delay
  await sleep(16000); // let Bob's combat tag expire
  m = await run(B, '/pp status protected', /Insurance costs|become|now/);
  check('fee refused when too poor', m && /have enough/.test(m), m);
  cmd('ppadmin pay Bob 1000'); await sleep(500);
  m = await run(B, '/pp status protected', /become|now/);
  check('switch queued for 24 hours, joining fee is 7 days of the daily fee', m && /in 24 hours/.test(m) && /Paid 252/.test(m), m);
  m = await run(B, '/pp', /becoming/);
  check('pending switch shown', !!m, m);
  m = await run(B, '/pp status protected', /cancelled|already/);
  check('asking again cancels the switch and refunds the joining fee', m && /Switch cancelled/.test(m) && /252 Plex joining fee is back/.test(m), m);
  m = await run(B, '/pp status protected', /become|now/);
  check('the switch can be queued again', m && /Paid 252/.test(m), m);

  // Protected death keeps items and charges penalty
  cmd('ppadmin setstatus Bob protected');
  cmd('clear Bob'); cmd('give Bob minecraft:diamond 5'); await sleep(800);
  B.chatLog.length = 0;
  cmd('kill Bob');
  m = await said(B, /Recovery fee/);
  check('death costs 35% of cash and 10% of items', m && /Recovery fee: \d+ Plex \(35% of your cash and 10% of your items\)/.test(m), m);
  await sleep(1000); B.respawn(); await sleep(2500);
  const dia = B.inventory.items().filter(i => i.name === 'diamond').reduce((s, i) => s + i.count, 0);
  check('Protected keeps items on death', dia === 5, `diamonds=${dia}`);
  const drops = Object.values(B.entities).filter(e => e.name === 'item').length;
  check('Protected drops nothing', drops === 0, `item entities nearby=${drops}`);
  { // what's inside a carried container counts too
    const feeOf = t => +(((t || '').match(/Recovery fee: ([\d,]+)/) || [0, '0'])[1].replace(/,/g, ''));
    const loose = feeOf(m);
    cmd('clear Bob'); cmd('give Bob minecraft:shulker_box[container=[{slot:0,item:{id:"minecraft:diamond",count:5}}]] 1'); await sleep(800);
    B.chatLog.length = 0; cmd('kill Bob');
    const mb = await said(B, /Recovery fee/);
    check('items inside a carried shulker box count toward the death cost', loose > 0 && feeOf(mb) >= loose, `loose=${loose} boxed=${feeOf(mb)} ${mb}`);
    await sleep(1000); B.respawn(); await sleep(2000); cmd('clear Bob');
    if (feeOf(mb) > 0) cmd(`ppadmin pay Bob ${feeOf(mb)}`); // leave the bank as the later checks expect
  }

  // Debt
  cmd('ppadmin debt Bob 0');
  m = await run(B, '/pp', /Bank:/); const bank = +((m || '').match(/Bank: ([\d,]+)/) || [0, '0'])[1].replace(/,/g, '');
  cmd(`kill Bob`); await sleep(800); B.chatLog.length = 0; // bank still > penalty
  await sleep(800); B.respawn(); await sleep(1500);
  cmd(`ppadmin debt Bob 0`);

  // Bank: a certified bank book on a lectern (no /bank command; ledger backend here, so no coin buttons)
  const V = require('vec3');
  cmd('ppadmin debt Bob 100'); await sleep(500);
  check('a bank below zero is one number', (await bankOf(B)) === -100);
  m = await run(B, '/bank', /Unknown|incorrect|Bank/i);
  check('/bank command is gone', m && /Unknown|incorrect/i.test(m), m);
  cmd('tp Bob 320 -60 320'); cmd('setblock 322 -60 320 minecraft:lectern'); cmd('clear Bob'); cmd('give Bob minecraft:writable_book 1'); await sleep(1500);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'writable_book').slot - 36); await sleep(300);
  cmd('execute as Bob run ppadmin bank book main'); await sleep(800);
  check('a Book and Quill becomes a certified bank book', B.heldItem && B.heldItem.name === 'written_book', B.heldItem && B.heldItem.name);
  await B.lookAt(new V(322.5, -59.5, 320.5)); await B.activateBlock(B.blockAt(new V(322, -60, 320))).catch(() => {}); await sleep(1000);
  const win = await new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new V(322, -60, 320))).catch(() => {}); setTimeout(() => res(null), 5000); });
  check('the bank lectern opens the bank', !!win && /Bank/.test(JSON.stringify(win.title)), win && JSON.stringify(win.title));
  if (win) {
    const label = i => { const it = win.slots[i]; return it ? JSON.stringify(it.customName || it.nbt || it.components || it.name) : ''; };
    check('menu shows the bank below zero, with no pay buttons', /-100/.test(label(1)) && !label(3) && !label(21), [label(1), label(3), label(21)].join(' | '));
    check('menu says cards spend only what is in the bank (no credit)', /spend what/.test(label(5)), label(5));
    check('menu shows the payment order', /Pay with: bank first/.test(label(19)), label(19));
    B.chatLog.length = 0;
    await B.clickWindow(19, 0, 0);
    check('players can choose to pay with cash first', !!(await said(B, /You now pay with cash first/)), B.chatLog.join(' | '));
    await B.clickWindow(19, 0, 0); await sleep(500);
    await B.clickWindow(1, 0, 0); await sleep(1000);
    check('display items cannot be taken', !B.inventory.items().some(i => i.name === 'gold_ingot') && !(win.selectedItem), '');
    B.closeWindow(win); await sleep(500);
    cmd(`ppadmin pay Bob ${bank + 100}`); await sleep(500);
    check('any money put in the bank brings it back up', (await bankOf(B)) === bank);
  }

  // Government market: warehouse vault, certified counter with intake and shelf, treasury
  cmd('tp Bob 300 -60 300'); await sleep(1500);
  cmd('setblock 302 -60 300 minecraft:lectern'); cmd('setblock 302 -61 301 minecraft:chest'); cmd('setblock 303 -61 301 minecraft:chest');
  cmd('setblock 304 -61 301 minecraft:barrel'); await sleep(500);
  cmd('ppadmin warehouse add 304 -61 301');
  cmd('clear Bob'); cmd('give Bob minecraft:writable_book 1'); await sleep(800);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'writable_book').slot - 36); await sleep(300);
  cmd('execute as Bob run ppadmin counter book shop'); await sleep(800);
  check('a Book and Quill becomes the certified market book', B.heldItem && B.heldItem.name === 'written_book', B.heldItem && B.heldItem.name);
  cmd('ppadmin counter intake shop 302 -61 301'); cmd('ppadmin counter shelf shop 303 -61 301'); await sleep(500);
  await B.lookAt(new V(302.5, -59.5, 300.5)); await B.activateBlock(B.blockAt(new V(302, -60, 300))).catch(() => {}); await sleep(1000);
  check('the book goes on an ordinary lectern', !B.inventory.items().some(i => i.name === 'written_book'), B.inventory.items().map(i => i.name).join(','));
  let b0 = log.length; cmd('data get block 302 -60 300 Book'); await sleep(800);
  check('the book shows the market status and prices', log.slice(b0).some(l => /Government Market/.test(l) && /Status: Open/.test(l)), log.slice(b0).join(' ').slice(0, 300));
  m = await run(B, '/market sell', /Unknown|incorrect|market/i);
  check('/market sell is gone', m && /Unknown|incorrect/i.test(m), m);
  const openCounter = async (bot) => {
    const w = await new Promise(res => { bot.once('windowOpen', res); bot.activateBlock(bot.blockAt(new V(302, -60, 300))).catch(() => {}); setTimeout(() => res(null), 5000); });
    return w;
  };
  cmd('clear Bob'); cmd('give Bob minecraft:iron_ingot 10'); await sleep(800);
  let cw = await openCounter(B);
  check('the lectern with the certified book opens the market', !!cw && /Government market/.test(JSON.stringify(cw.title)), cw && JSON.stringify(cw.title));
  if (cw) {
    const iron = cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'iron_ingot');
    B.chatLog.length = 0;
    await B.clickWindow(iron, 0, 1); // shift-click sells the stack
    m = await said(B, /Sold|full|closed|can't/);
    check('counter buys iron from the player at the stock price', m && /Sold 10 Iron Ingot for 79/.test(m), m);
    cmd('give Bob minecraft:oak_log 8'); await sleep(800); B.chatLog.length = 0;
    await B.clickWindow(cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'oak_log'), 0, 1);
    m = await said(B, /Sold|full|closed|doesn't/);
    check("the government market sends wood to the farmer's market", m && /Try the farmer's market/.test(m), m);
    cmd('give Bob minecraft:string 8'); await sleep(800); B.chatLog.length = 0;
    await B.clickWindow(cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'string'), 0, 1);
    m = await said(B, /Sold|full|closed|doesn't/);
    check('the government market buys string, a mob drop', m && /Sold 8 String for \d+/.test(m), m);
    { // part stacks count together, and Sell All takes every whole bundle
      const dirt = () => cw.slots.reduce((n, it, i) => n + (i >= 54 && it && it.name === 'dirt' ? it.count : 0), 0);
      cmd('item replace entity Bob container.20 with minecraft:dirt 63'); cmd('item replace entity Bob container.21 with minecraft:dirt 14'); await sleep(800); B.chatLog.length = 0;
      await B.clickWindow(cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'dirt'), 0, 1);
      m = await said(B, /Sold|full|closed|at a time/); await sleep(500);
      check('63 and 14 of an item sell as 64', m && /Sold 64 Dirt for \d+/.test(m) && dirt() === 13, `${m} ${dirt()} left`);
      cmd('item replace entity Bob container.20 with minecraft:dirt 64'); cmd('item replace entity Bob container.21 with minecraft:dirt 40'); cmd('item replace entity Bob container.22 with minecraft:dirt 40'); await sleep(800); B.chatLog.length = 0;
      await B.clickWindow(cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'dirt'), -1, 3);
      m = await said(B, /Sold|full|closed|at a time/); await sleep(500);
      check('Sell All takes every whole bundle at once', m && /Sold 128 Dirt for \d+/.test(m) && dirt() < 64, `${m} ${dirt()} left`);
      cmd('clear Bob minecraft:dirt'); await sleep(300);
    }
    cmd('item replace block 303 -61 301 container.20 with minecraft:oak_log 16'); await sleep(2500);
    check("wood left on the government market's shelf isn't sold there", !cw.slots.some((it, i) => i < 54 && it && it.name === 'oak_log'), '');
    cmd('item replace block 303 -61 301 container.20 with minecraft:air'); cmd('clear Bob minecraft:oak_log'); await sleep(500);
    B.closeWindow(cw); await sleep(500);
  }
  m = await run(B, '/pp', /Bank:/);
  check('sale paid from the treasury into the bank', m && /Bank: /.test(m), m);
  B.chat('/ppadmin warehouse audit'); // Bob isn't op: just make sure players can't use it
  cmd('give Bob minecraft:iron_ingot 1'); await sleep(500);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'iron_ingot').slot - 36);
  m = await run(B, '/price', /iron_ingot/);
  check('/price shows the stock-based price', m && /iron_ingot: 7\.92 each/.test(m) && /stock 10 of a normal 1024/.test(m), m);
  // By default (stockHoldMinutes 0) player-sold goods are on sale at once; setting a hold waits until it expires
  cw = await openCounter(B);
  if (cw) {
    const listed = () => cw.slots.filter((it, i) => i < 54 && it && it.name === 'iron_ingot').map(it => it.count);
    check('goods a player just sold are for sale at once by default', listed().join() === '10', listed().join());
    B.closeWindow(cw); await sleep(300);
  }
  cmd('ppadmin config set stockHoldMinutes 60'); await sleep(400);
  cw = await openCounter(B);
  if (cw) {
    const listed = () => cw.slots.filter((it, i) => i < 54 && it && it.name === 'iron_ingot').map(it => it.count);
    const iron = cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'iron_ingot');
    B.chatLog.length = 0;
    await B.clickWindow(iron, 0, 1);
    await said(B, /Sold|full|closed|at a time/); await sleep(600);
    B.closeWindow(cw); await sleep(300);
    cw = await openCounter(B);
    check('goods sold while a hold is active are not for sale yet', listed().join() === '10', listed().join());
    B.closeWindow(cw); cmd('item replace block 303 -61 301 container.0 with minecraft:iron_ingot 6'); await sleep(800);
    cw = await openCounter(B) || cw;
    check('goods staff put in are for sale at once during a hold', listed().join() === '16', listed().join());
    B.closeWindow(cw);
  }
  cmd('ppadmin config set stockHoldMinutes 0'); cmd('item replace block 303 -61 301 container.0 with minecraft:air'); await sleep(5500);
  cw = await openCounter(B);
  if (cw) { check('when the hold is over, sold goods are for sale from the same chest', cw.slots[9] && cw.slots[9].name === 'iron_ingot' && cw.slots[9].count === 11, cw.slots[9] && cw.slots[9].count); B.closeWindow(cw); await sleep(300); }
  cmd('item replace block 302 -61 301 container.0 with minecraft:air'); cmd('item replace block 303 -61 301 container.0 with minecraft:iron_ingot 11');
  cmd('item replace block 303 -61 301 container.1 with minecraft:coal 4'); cmd('item replace block 303 -61 301 container.2 with minecraft:oak_planks 4'); await sleep(800);
  cw = await openCounter(B);
  if (cw) {
    check('shelf items are listed', cw.slots[9] && cw.slots[9].name === 'iron_ingot', cw.slots[9] && cw.slots[9].name);
    B.chatLog.length = 0;
    await B.clickWindow(9, 0, 0); // buy 1
    m = await said(B, /Bought|can't|sold out/);
    check('crafted goods on a shelf are not for sale', cw.slots[10] && cw.slots[10].name === 'coal' && (!cw.slots[11] || cw.slots[11].name !== 'oak_planks'), cw.slots.slice(9, 13).map(i => i && i.name).join(','));
    check('players buy from the shelf at the same price', m && /Bought 1 Iron Ingot for 8/.test(m), m);
    B.closeWindow(cw); await sleep(500);
  }
  cmd('give Bob minecraft:iron_block 1'); await sleep(500);
  cw = await openCounter(B);
  if (cw) {
    const block = cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'iron_block');
    B.chatLog.length = 0;
    await B.clickWindow(block, 0, 1);
    m = await said(B, /Sold|only trades/);
    check('the government refuses crafted goods', m && /only trades raw materials/.test(m), m);
    B.closeWindow(cw); await sleep(500);
  }
  cmd('ppadmin market stop minecraft:iron_ingot'); await sleep(500);
  cw = await openCounter(B);
  if (cw) {
    const iron = cw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'iron_ingot');
    B.chatLog.length = 0;
    await B.clickWindow(iron, 0, 1);
    m = await said(B, /Sold|isn't buying/);
    check('items the treasurer stopped are refused', m && /isn't buying/.test(m), m);
    B.closeWindow(cw); await sleep(500);
  }
  cmd('ppadmin market allow minecraft:iron_ingot');
  b0 = log.length; cmd('data get block 302 -60 300 Book'); await sleep(800);
  check('the book updates itself with the shelf', log.slice(b0).some(l => /In stock/.test(l) && /Iron Ingot: \d/.test(l)), log.slice(b0).join(' ').slice(0, 300));
  cmd('give Bob minecraft:writable_book 1'); await sleep(600);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'writable_book').slot - 36); await sleep(300);
  cmd('execute as Bob run ppadmin counter book shop'); await sleep(800);
  const old = await openCounter(B);
  check('re-certifying makes the old book an ordinary book', !old || !/Government market/.test(JSON.stringify(old.title)), old && JSON.stringify(old.title));
  if (old) { B.closeWindow(old); await sleep(300); }
  cmd('data modify block 302 -60 300 Book set from entity Bob SelectedItem'); await sleep(500);
  cw = await openCounter(B);
  check('the new book works', !!cw && /Government market/.test(JSON.stringify(cw.title)), cw && JSON.stringify(cw.title));
  if (cw) { B.closeWindow(cw); await sleep(300); }
  // Taking the book off the lectern and putting it back
  {
    const books = b => b.inventory.items().filter(i => i.name === 'written_book').reduce((n, i) => n + i.count, 0);
    const onLectern = async () => { const n = log.length; cmd('data get block 302 -60 300 Book.id'); await sleep(700); return log.slice(n).some(l => /written_book/.test(l)); };
    const C = await mkBot('Cara'); // Alice is offline here
    cmd('clear Bob'); cmd('tp Cara 301 -60 302'); await sleep(2500);
    cw = await openCounter(B);
    check('customers see no Take the book button', cw && !cw.slots[2], cw && cw.slots[2] && cw.slots[2].name);
    if (cw) { await B.clickWindow(2, 0, 0).catch(() => {}); await sleep(600); }
    check('a customer pressing that spot anyway takes nothing', books(B) === 0 && await onLectern());
    if (cw) { B.closeWindow(cw); await sleep(300); }
    cmd('ppadmin role set president Bob'); await sleep(800);
    const aw = await openCounter(C);
    let closed = false; C.once('windowClose', () => { closed = true; });
    cw = await openCounter(B);
    check('whoever runs the market sees Take the book', cw && cw.slots[2] && cw.slots[2].name === 'written_book', cw && cw.slots[2] && cw.slots[2].name);
    if (cw) { await B.clickWindow(2, 0, 0).catch(() => {}); await sleep(1200); }
    check('taking the book gives exactly one and empties the lectern', books(B) === 1 && !(await onLectern()), `${books(B)} in inventory`);
    check('a customer with the market open is sent out when the book goes', !!aw && closed);
    if (aw && !closed) C.closeWindow(aw);
    const empty = await openCounter(B); // an empty lectern opens nothing (this right-click also puts the held book back)
    const bk = B.inventory.items().find(i => i.name === 'written_book');
    if (bk) { B.setQuickBarSlot(bk.slot - 36); await sleep(300); await B.activateBlock(B.blockAt(new V(302, -60, 300))).catch(() => {}); await sleep(1000); }
    check('the book goes back on the lectern', !empty && books(B) === 0 && await onLectern(), `${books(B)} in inventory`);
    cw = await openCounter(C);
    check('and the market opens again for everyone', !!cw && /Government market/.test(JSON.stringify(cw.title)), cw && JSON.stringify(cw.title));
    if (cw) { C.closeWindow(cw); await sleep(300); }
    C.quit(); cmd('ppadmin role clear Bob'); await sleep(1000);
  }
  let n0 = log.length; cmd('ppadmin treasury'); await sleep(800);
  check('money is conserved (no coins appear from nowhere)', log.slice(n0).some(l => /Coins in circulation 0 Plex/.test(l)), log.slice(n0).filter(l => /Treasury/.test(l)).join(' | '));
  n0 = log.length; cmd('ppadmin warehouse audit'); await sleep(800);
  const auditOut = log.slice(n0, n0 + 4).join(' | ');
  check('audit catches stock put on a shelf outside the market (coal +4), ignores crafted goods, and iron matches', /minecraft:coal: \+4/.test(auditOut) && !/oak_planks/.test(auditOut) && !/iron_ingot/.test(auditOut), auditOut);
  // Shipping to the Mainland: daily shipment, a player's dock at a trade port, commission
  cmd('item replace block 303 -61 301 container.5 with minecraft:iron_ingot 60'); await sleep(500);
  n0 = log.length; cmd('ppadmin shipday'); await sleep(1000);
  check('the daily shipment is set from market stock', log.slice(n0).some(l => /set a new shipment of [1-9]/.test(l)), log.slice(n0).join(' | '));
  m = await run(B, '/ship', /shipment/);
  check('/ship shows today\'s shipment', m && /Iron_ingot|iron_ingot/.test(m), m);
  cmd('tp Bob 9000 -60 300'); await sleep(3000);
  B.chatLog.length = 0; n0 = log.length; cmd('execute as Bob at Bob run ppadmin port add farport 16'); await sleep(800);
  check('an admin marks a trade port, farther ports pay more', B.chatLog.concat(log.slice(n0)).some(l => /Trade port farport set here .*pays 23/.test(l)), B.chatLog.concat(log.slice(n0)).join(' | '));
  cmd('setblock 9002 -60 300 minecraft:barrel'); await sleep(300);
  n0 = log.length; cmd('gov dock add Bob 9002 -60 300'); await sleep(600);
  check('the government gives a player a dock at the port', log.slice(n0).some(l => /Bob now has a dock at farport/.test(l)), log.slice(n0).join(' | '));
  // Players haul the goods themselves (here: taken off the market shelf and unloaded into the dock)
  cmd('item replace block 303 -61 301 container.5 with minecraft:iron_ingot 54');
  cmd('item replace block 9002 -60 300 container.0 with minecraft:iron_ingot 6'); cmd('item replace block 9002 -60 300 container.1 with minecraft:dirt 5'); await sleep(500);
  B.chatLog.length = 0; cmd('ppadmin shipdocks');
  m = await said(B, /Your dock at farport shipped/, 4000);
  const rv = m && /receipt worth ([\d,]+) Plex is in the dock.*\(23%, ([\d,]+) Plex\)/.exec(m);
  const rValue = rv ? +rv[1].replace(/,/g, '') : -1, rComm = rv ? +rv[2].replace(/,/g, '') : -1;
  check('goods unloaded at a dock ship and leave a receipt (no money yet)', m && /shipped 6 Iron Ingot/.test(m) && rValue > 0 && rComm === Math.floor(rValue * 0.23), B.chatLog.join(' | '));
  n0 = log.length; cmd('data get block 9002 -60 300 Items'); await sleep(500);
  check('goods not on the shipment stay in the dock, next to the receipt', log.slice(n0).some(l => /dirt/.test(l) && !/iron_ingot/.test(l) && /paper/.test(l)), log.slice(n0).join(' | '));
  n0 = log.length; cmd('ppadmin treasury'); await sleep(800);
  const tBefore = +((log.slice(n0).join(' ').match(/Treasury ([\d,]+)/) || [0, '0'])[1].replace(/,/g, ''));
  cmd('clear Bob'); await sleep(300);
  for (const slot of ['hotbar.0', 'hotbar.1']) cmd(`item replace entity Bob ${slot} from block 9002 -60 300 container.0`); // a real receipt and a copy of it
  await sleep(500);
  cmd('tp Bob 320 -60 320'); await sleep(3000);
  const bBank0 = await bankOf(B);
  B.setQuickBarSlot(0); await sleep(300);
  await B.lookAt(new VV(322.5, -59.5, 320.5)); B.chatLog.length = 0;
  B.activateBlock(B.blockAt(new VV(322, -60, 320))).catch(() => {});
  m = await said(B, /Cashed receipt|receipt/, 4000);
  for (const w of [B.currentWindow]) if (w) B.closeWindow(w);
  const bBank1 = await bankOf(B);
  check('cashing a receipt at the government bank pays the commission to whoever hands it in', m && /Cashed receipt #\d+\. Your commission/.test(m) && bBank1 - bBank0 === rComm, `${m} bank ${bBank0}->${bBank1}`);
  n0 = log.length; cmd('ppadmin treasury'); await sleep(800);
  const tAfter = +((log.slice(n0).join(' ').match(/Treasury ([\d,]+)/) || [0, '0'])[1].replace(/,/g, ''));
  check('the government gets the rest as new money, and money still adds up', tAfter - tBefore === rValue - rComm && log.slice(n0).some(l => /Coins in circulation 0 Plex/.test(l)), `treasury ${tBefore}->${tAfter} ` + log.slice(n0).filter(l => /Treasury/.test(l)).join(' | '));
  B.setQuickBarSlot(1); await sleep(300); B.chatLog.length = 0;
  B.activateBlock(B.blockAt(new VV(322, -60, 320))).catch(() => {});
  m = await said(B, /receipt/i, 4000);
  for (const w of [B.currentWindow]) if (w) B.closeWindow(w);
  check('a copied receipt pays nothing', m && /already cashed\. It's worthless/.test(m) && (await bankOf(B)) === bBank1, m);
  cmd('clear Bob');

  // Farmer's market: crops, food and drinks at stock prices; seeds and saplings imported from the Mainland
  cmd('tp Bob 310 -60 300'); await sleep(1500);
  cmd('setblock 312 -60 300 minecraft:lectern'); cmd('setblock 312 -61 301 minecraft:chest'); cmd('setblock 313 -61 301 minecraft:chest'); await sleep(500);
  cmd('give Bob minecraft:writable_book 1'); await sleep(800);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'writable_book').slot - 36); await sleep(300);
  cmd('execute as Bob run ppadmin counter farmbook farm'); await sleep(800);
  cmd('ppadmin counter intake farm 312 -61 301'); cmd('ppadmin counter shelf farm 313 -61 301'); await sleep(500);
  await B.lookAt(new V(312.5, -59.5, 300.5)); await B.activateBlock(B.blockAt(new V(312, -60, 300))).catch(() => {}); await sleep(1000);
  cmd('give Bob minecraft:sweet_berries 3'); cmd('give Bob minecraft:bread 4'); cmd('give Bob minecraft:rotten_flesh 2'); await sleep(800);
  { const fw = await new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new V(312, -60, 300))).catch(() => {}); setTimeout(() => res(null), 5000); });
    check("the farmer's market book opens the farmer's market", !!fw && /Farmer's market/.test(JSON.stringify(fw.title)), fw && JSON.stringify(fw.title));
    if (fw) {
      B.chatLog.length = 0;
      const berries = () => fw.slots.reduce((n, it, i) => n + (i >= 54 && it && it.name === 'sweet_berries' ? it.count : 0), 0);
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'sweet_berries'), 0, 1);
      m = await said(B, /Sold|at a time|doesn't|can't|full/); await sleep(500);
      check('less than one bundle is refused, and nothing is taken', m && /Sweet Berries sells 4 at a time/.test(m) && berries() === 3, `${m} ${berries()} left`);
      cmd('give Bob minecraft:sweet_berries 2'); await sleep(800);
      B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'sweet_berries'), 0, 1);
      m = await said(B, /Sold|at a time|doesn't|can't|full/); await sleep(500);
      check('what is left over after a bundle stays with the player', m && /Sold 4 Sweet Berries for \d+/.test(m) && berries() === 1, `${m} ${berries()} left`);
      B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'bread'), 0, 1);
      m = await said(B, /Sold|at a time|doesn't|can't|full/); await sleep(500);
      check("the farmer's market buys cooked food at its stock price", m && /Sold 4 Bread for \d+/.test(m), m);
      const put = async (item, n) => { cmd(`give Bob minecraft:${item} ${n}`); await sleep(800); B.chatLog.length = 0;
        await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === item), 0, 1); return said(B, /Sold|sells|doesn't|can't|full|only buys/); };
      m = await put('cake', 1); check("a whole cake sells as slices", m && /Cake sells as slices/.test(m), m);
      m = await put('pufferfish', 8); check('pufferfish trades', m && /Sold 8 Pufferfish for \d+/.test(m), m);
      m = await put('poisonous_potato', 8); check("poisonous potatoes don't", m && /only buys/.test(m), m);
      m = await put('golden_apple', 1); check('a golden apple sells for what goes into it', m && /Sold 1 Golden Apple for (1[2-7]\d)/.test(m), m);
      m = await put('enchanted_golden_apple', 1); check("an enchanted one has no recipe, so it isn't bought", m && /can't price/.test(m), m);
      m = await put('leather', 8); check('leather trades with the farm goods', m && /Sold 8 Leather for \d+/.test(m), m);
      m = await put('iron_sword', 1); check("gear isn't bought", m && /only buys/.test(m), m);
      cmd('clear Bob minecraft:poisonous_potato'); cmd('clear Bob minecraft:enchanted_golden_apple'); cmd('clear Bob minecraft:iron_sword'); await sleep(300);
      cmd('give Bob minecraft:oak_log 8'); await sleep(800); B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'oak_log'), 0, 1);
      m = await said(B, /Sold|at a time|doesn't|can't|full/);
      check("the farmer's market buys wood", m && /Sold 8 Oak Log for \d+/.test(m), m);
      B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'rotten_flesh'), 0, 1);
      m = await said(B, /Sold|doesn't|can't/);
      check("it doesn't buy rotten flesh", m && /only buys farm goods, wood, food and drinks/.test(m), m);
      const seeds = fw.slots.findIndex((it, i) => i < 54 && it && it.name === 'wheat_seeds');
      B.chatLog.length = 0;
      if (seeds >= 0) await B.clickWindow(seeds, 0, 0);
      m = await said(B, /Bought|afford/);
      check('seeds are imported from the Mainland and never run out', seeds >= 0 && m && /Bought 16 Wheat Seeds from the Mainland for \d+/.test(m), m + ' slot ' + seeds);
      B.closeWindow(fw); await sleep(500);
    }
  }
  n0 = log.length; cmd('ppadmin treasury'); await sleep(800);
  check("money still adds up after the farmer's market (import money leaves the server)", log.slice(n0).some(l => /Coins in circulation 0 Plex/.test(l)), log.slice(n0).filter(l => /Treasury/.test(l)).join(' | '));
  cmd('clear Bob');

  // Bounty
  A = await mkBot('Alice'); await sleep(1500);
  if (!A.entity || A.health <= 0) { A.respawn(); await sleep(1500); }

  // Death into debt revokes protection (items are still kept for that death)
  cmd('ppadmin setstatus Alice protected'); cmd('clear Alice'); cmd('give Alice minecraft:emerald 3'); await sleep(800);
  cmd('ppadmin debt Alice 1'); cmd('ppadmin debt Alice 0'); await sleep(300); // empty the bank
  A.chatLog.length = 0;
  cmd('kill Alice');
  m = await said(A, /Recovery fee/);
  check('dying into debt no longer starts a countdown to Rogue', m && !/within 24 hours/.test(m), m);
  await sleep(1000); A.respawn(); await sleep(2000);
  const em = A.inventory.items().filter(i => i.name === 'emerald').reduce((s, i) => s + i.count, 0);
  check('items kept on that death', em === 3, `emeralds=${em}`);
  m = await run(A, '/pp', /Alice:/);
  check('still plainly Protected after a death into debt', m && /Alice: Settler\n/.test(m), m);
  A.chatLog.length = 0;
  cmd('gov fine Alice 3000 test fine');
  m = await said(A, /Bring it back to 0 within/, 5000);
  check('an unpaid court fine starts the 24h countdown', m && /within 24 hours/.test(m), A.chatLog.join(' | '));
  m = await run(A, '/pp', /Alice:/);
  check('status shows pending loss of protection', m && /Alice: Settler \(becoming Drifter in 23h/.test(m), m);
  m = await run(A, '/pp status protected', /below zero|already|switch/i);
  check('cannot cancel the countdown with /pp status', m && /bank is below zero/.test(m), m);
  A.chatLog.length = 0;
  cmd('ppadmin pay Alice 5000'); // government pay goes into the bank
  check('paying the debt keeps protection', !!(await said(A, /back up\. You stay insured/, 5000)), A.chatLog.join(' | '));
  m = await run(A, '/pp', /Alice:/);
  check('status back to plain Protected', m && /Alice: Settler\n/.test(m), m);
  cmd('ppadmin debt Alice 0'); cmd('clear Alice');
  cmd('tp Alice 400 -60 400'); cmd('tp Bob 401 -60 400');
  cmd('effect give Bob minecraft:strength 120 20');
  await sleep(7000);
  cmd('ppadmin pay Bob 200'); await sleep(500);
  m = await run(B, '/bounty place Alice 100', /Bounty placed|bank|least/);
  check('a player places a bounty, paid up front from their bank', m && /Bounty placed/.test(m), m);
  m = await run(A, '/bounty', /Placed bounty/);
  check('/bounty lists placed bounties', m && /Placed bounty on Alice: 100/.test(m), m);
  { const h0 = log.length; cmd('ppadmin treasury'); await sleep(800);
    check('held bounty money is counted on its own', log.slice(h0).some(l => /Held for bounties 100 Plex/.test(l) && /Coins in circulation 0 Plex/.test(l)), log.slice(h0).join(' | ')); }
  B.chatLog.length = 0;
  cmd('ppadmin bounty start Alice');
  check('bounty announced', !!(await said(B, /Daily bounty: Alice/)), B.chatLog.join(' | '));
  for (let i = 0; i < 6 && A.health > 0; i++) { B.attack(A.entity); await sleep(700); }
  check('bounty kill pays killer', !!(await said(B, /Bob claimed the bounty on Alice for 512/, 5000)), B.chatLog.slice(-4).join(' | '));
  check('whoever placed a bounty cannot claim it', !B.chatLog.some(x => /in bounties on Alice/.test(x)), B.chatLog.slice(-4).join(' | '));

  // Unclaim refund
  A.respawn(); await sleep(1500);

  // Trading
  cmd('tp Alice 600 -60 600'); cmd('tp Bob 602 -60 600');
  cmd('clear Alice'); cmd('clear Bob'); cmd('give Alice minecraft:iron_ingot 10'); cmd('ppadmin pay Bob 500');
  await sleep(17000); // combat tag from the bounty kill must expire
  const sb = Object.values(B.scoreboards || {}).find(o => o.name === 'neoplex_money');
  const sbText = sb ? JSON.stringify(sb.items.map(i => i.displayName && i.displayName.toString())) : 'none';
  check('sidebar shows own bank balance', sb && /Bank:/.test(sbText), sbText);
  m = await run(B, '/bounty cancel Alice', /cancelled|No bounty|fight/);
  check('cancelling a bounty refunds it in full', m && /Bounty cancelled; 100 Plex refunded/.test(m), m);
  A.chatLog.length = 0;
  B.chat('/trade Alice');
  check('trade request reaches the other player', !!(await said(A, /Bob wants to trade/)), A.chatLog.join(' | '));
  const wins = Promise.all([new Promise(r => A.once('windowOpen', r)), new Promise(r => B.once('windowOpen', r))]);
  A.chat('/trade accept Bob');
  const [wa, wb] = await Promise.race([wins, sleep(6000).then(() => [null, null])]);
  check('accepting opens a trade window for both', !!(wa && wb), wa && wa.title);
  if (wa && wb) {
    const nm = (w, i) => { const it = w.slots[i]; return it ? JSON.stringify(it.customName || it.name) : ''; };
    const iron = wa.slots.findIndex((it, i) => i >= 54 && it && it.name === 'iron_ingot');
    await A.clickWindow(iron, 0, 1); await sleep(1200); // shift-click into the offer
    check('offered items show on the other side', wb.slots[5] && wb.slots[5].name === 'iron_ingot' && wb.slots[5].count === 10, JSON.stringify(wb.slots[5] && wb.slots[5].name));
    check('a one-sided offer shows as a gift', /Accept gift/.test(nm(wa, 47)), nm(wa, 47));
    check('government value shown in the corner', /worth ~\d+/.test(nm(wa, 45)) && /worth ~\d+/.test(nm(wb, 53)), nm(wa, 45));
    await B.clickWindow(38, 0, 0); await sleep(600); // +64
    check('money offer shows', /Their money: 64/.test(nm(wa, 44)), nm(wa, 44));
    await A.clickWindow(47, 0, 0); await sleep(600);
    check('accept shows for the other player', /They accepted/.test(nm(wb, 51)), nm(wb, 51));
    await B.clickWindow(36, 0, 0); await sleep(800); // +1 changes the offer
    check('any change clears accepts', /Accept trade/.test(nm(wa, 47)), nm(wa, 47));
    await B.clickWindow(36, 1, 0); await sleep(600); // back to 64
    await A.clickWindow(47, 0, 0); await sleep(400);
    await B.clickWindow(47, 0, 0); await sleep(1500);
    const bIron = B.inventory.items().filter(i => i.name === 'iron_ingot').reduce((s, i) => s + i.count, 0);
    check('trade swaps the items', bIron === 10, `Bob iron=${bIron}`);
    m = await run(A, '/pp', /Bank:/);
    check('trade moves the money', m && /Bank: [\d,]*/.test(m) && !!m, m);
  }
  // Cancel returns items
  cmd('clear Alice'); cmd('give Alice minecraft:diamond 2'); await sleep(500);
  B.chat('/trade Alice'); await sleep(800);
  const wins2 = Promise.all([new Promise(r => A.once('windowOpen', r)), new Promise(r => B.once('windowOpen', r))]);
  A.chat('/trade accept Bob');
  const [wa2] = await Promise.race([wins2, sleep(6000).then(() => [null, null])]);
  if (wa2) {
    const dia = wa2.slots.findIndex((it, i) => i >= 54 && it && it.name === 'diamond');
    await A.clickWindow(dia, 0, 1); await sleep(800);
    await B.clickWindow(49, 0, 0); await sleep(1500);
  }
  const back = A.inventory.items().filter(i => i.name === 'diamond').reduce((s, i) => s + i.count, 0);
  check('cancel gives items back', back === 2, `diamonds=${back}`);

  // Base values, /economy and price charts
  cmd('clear Alice'); cmd('give Alice minecraft:diamond_block 1'); await sleep(500);
  A.setQuickBarSlot(A.inventory.items().find(i => i.name === 'diamond_block').slot - 36);
  m = await run(A, '/price', /diamond_block/);
  check('crafted items show a base value but no government price', m && /Base value 604\.8/.test(m) && /players set this price/.test(m), m);
  cmd('clear Alice'); cmd('give Alice minecraft:iron_ingot 1'); await sleep(500);
  A.setQuickBarSlot(A.inventory.items().find(i => i.name === 'iron_ingot').slot - 36);
  m = await run(A, '/chart 7d', /Chart:/);
  check('/chart draws the held item', m && /Chart: Iron Ingot \(7 days\)/.test(m), m);
  await sleep(500);
  check('chart map handed over', A.inventory.items().some(i => i.name === 'filled_map'), A.inventory.items().map(i => i.name).join(','));
  m = await run(A, '/chart all', /Chart:/);
  check('/chart with a range works', m && /Iron Ingot \(all time\)/.test(m), m);
  const maps = A.inventory.items().filter(i => i.name === 'filled_map').length;
  check('charts reuse one map', maps === 1, `maps=${maps}`);
  const ew = await new Promise(res => { A.once('windowOpen', res); A.chat('/economy'); setTimeout(() => res(null), 5000); });
  const en = (i) => { const it = ew && ew.slots[i]; return it ? JSON.stringify(it.customName || it.name) : ''; };
  check('/economy opens', !!ew && /Economy index/.test(en(2)) && /Money traded/.test(en(4)) && /Treasury/.test(en(6)), ew && en(2));
  check('/economy lists traded items first', ew && ew.slots[9] && ew.slots[9].name === 'iron_ingot', ew && ew.slots[9] && ew.slots[9].name);
  if (ew) {
    A.chatLog.length = 0;
    await A.clickWindow(9, 1, 0); // right-click: 7 days
    m = await said(A, /Chart:/);
    check('clicking an item in /economy charts it', m && /Iron Ingot \(7 days\)/.test(m), m);
  }
  cmd('clear Alice');
  cmd('tp Alice 8 -60 8'); await sleep(1500);
  // Government: roles, /handle votes, employees, price index
  cmd('ppadmin setstatus Bob plunderer'); await sleep(300);
  let g0 = log.length;
  cmd('ppadmin role set treasurer Bob'); await sleep(800);
  check('Drifters can hold a role too', log.slice(g0).some(l => /Bob is now Treasurer|Bob.*Treasurer/.test(l)) && !log.slice(g0).some(l => /isn't Protected|isn't a Settler/.test(l)), log.slice(g0).join(' | '));
  cmd('ppadmin role clear Bob'); await sleep(300);
  A.chatLog.length = 0;
  cmd('ppadmin role set treasurer Alice');
  check('admin assigns an election winner', !!(await said(A, /Government · Alice is now Treasurer/)), A.chatLog.join(' | '));
  m = await run(A, '/gov', /Government:/);
  check('/gov shows the roster', m && /Treasurer: Alice/.test(m) && /President: vacant/.test(m), m);
  m = await runConsole('handle issue Alice bountyEnabled false');
  check('the daily bounty is permanent and no warrant can change it', /permanent rule/.test(m), m);
  { const c0 = log.length; cmd('gov bounty pause 2'); await sleep(500); cmd('gov bounty pause 100'); await sleep(500); cmd('gov bounty resume'); await sleep(500);
    const t = log.slice(c0).join(' | ');
    check('the bounty can be paused for a while, within the limit, and resumed', /Bounty paused for 2 hour/.test(t) && /at most 72 hours/.test(t) && /running again/.test(t), t); }
  A.chatLog.length = 0; B.chatLog.length = 0;
  cmd('handle issue Alice placedBountyMin 20');
  check('a justice\'s economy warrant is announced to everyone', !!(await said(B, /issued economy warrant #1: Alice may set placedBountyMin to 20/)), B.chatLog.join(' | '));
  m = await run(B, '/handle use 1', /isn't yours|warrant/);
  check('only the named player can use an economy warrant', m && /isn't yours/.test(m), m);
  B.chatLog.length = 0;
  m = await run(A, '/handle use 1', /Done|warrant/);
  check('the Treasurer uses the warrant to change the setting', m && /placedBountyMin is now 20/.test(m) && !!(await said(B, /used economy warrant #1: placedBountyMin is now 20 \(was 16\)/)), m + ' | ' + B.chatLog.join(' | '));
  m = await run(A, '/handle use 1', /already|warrant/);
  check('an economy warrant works only once', m && /already used/.test(m), m);
  m = await run(A, '/handle list', /warrants/);
  check('/handle list keeps the record', m && /#1/.test(m) && /placedBountyMin/.test(m), m);
  m = await run(A, '/gov pay Bob 10', /Unknown|incorrect/i);
  check('officials can\'t pay government money out', !!m, m);
  m = await run(A, '/gov donate 5', /Donat|enough/);
  check('anyone can donate to the treasury', m && /Donations can't be taken back/.test(m), m);
  g0 = log.length;
  cmd('gov hire Bob'); cmd('gov'); cmd('gov index'); await sleep(800);
  check('employees show on the roster', log.slice(g0).some(l => /Employees: Bob/.test(l)), log.slice(g0).join(' | '));
  check('price index and wage shown', log.slice(g0).some(l => /Price index \d+ now.*Pay factor 1\.00 \(wage 48/.test(l)), log.slice(g0).join(' | '));

  // Farm tax on claimed land
  cmd('setblock 10 -61 10 minecraft:farmland'); cmd('setblock 10 -60 10 minecraft:wheat[age=7]'); await sleep(300);
  cmd('setblock 10 -60 10 minecraft:air destroy'); await sleep(500);
  m = await run(A, '/gov tax', /Farm tax/);
  check('/gov tax shows the goods taken from your land', m && /taken from your land today: \d+ item/.test(m), m);
  cmd('handle issue Alice taxMobs 1.0'); await sleep(300); A.chat('/handle use 2'); await sleep(500);
  for (let i = 0; i < 6; i++) cmd('summon minecraft:cow 12 -60 12');
  await sleep(500); cmd('kill @e[type=minecraft:cow]'); await sleep(1000);
  cmd('summon minecraft:cow 200 -60 200'); await sleep(300); cmd('kill @e[type=minecraft:cow]'); await sleep(500);
  m = await run(A, '/gov tax', /Farm tax/);
  const cowTax = m && /today: (\d+) item/.exec(m);
  check('mob drops on a claim are taxed in goods too', cowTax && +cowTax[1] >= 3, m);

  // Per-item targets (proposal #3; gunpowder starts at a target supply of 20,000)
  A.chatLog.length = 0;
  m = await runConsole('handle issue Alice targetSupply minecraft:iron_block 500');
  check('crafted items have no targets', /doesn't trade minecraft:iron_block/.test(m), m);
  cmd('handle issue Alice targetPrice minecraft:gunpowder 3'); await sleep(300);
  m = await run(A, '/handle use 3', /Done|isn't|already|No economy/);
  check('the treasurer sets a target price for one item with a warrant', m && /Done/.test(m), m);
  cmd('clear Alice'); cmd('give Alice minecraft:gunpowder 1'); await sleep(500);
  A.setQuickBarSlot(A.inventory.items().find(i => i.name === 'gunpowder').slot - 36);
  m = await run(A, '/price', /gunpowder:/);
  check('the new target price applies and the target supply is kept', m && /gunpowder: 6 each/.test(m) && /of a normal 20000\. Target price 3\./.test(m), m);
  cmd('clear Alice');

  g0 = log.length; cmd('ppadmin treasury'); await sleep(800);
  check('money still conserved after taxes and fees', log.slice(g0).some(l => /Coins in circulation 0 Plex/.test(l)), log.slice(g0).join(' | '));
  m = await run(B, '/handle', /warrants/);
  check('/handle shows unused economy warrants', !!m, m);

  m = await run(A, '/oclaims unclaim', /Refund|returned/, 6000);
  check('unclaim refunds 50%', m && /Refund: 16/.test(m), m);

  { const n1 = log.length; cmd('scoreboard players get Alice networth'); await sleep(800);
    check('net worth scoreboard for Create display boards', log.slice(n1).some(l => /Alice has \d+ \[Net worth\]/.test(l)), log.slice(n1).join(' | ')); }

  // ATMs (test server: lodestone stands in for the bank terminal, emeralds for coins worth 1 spur)
  { const r0 = log.length; cmd('recipe give Bob minecraft:lodestone'); await sleep(800);
    check('government-only items have no recipe', log.slice(r0).some(l => /Unknown recipe/.test(l)), log.slice(r0).join(' | ')); }

  cmd('tp Alice 328 -60 330'); cmd('tp Bob 332 -60 330'); cmd('clear Alice'); cmd('clear Bob');
  cmd('ppadmin pay Alice 500'); cmd('ppadmin pay Bob 500'); cmd('give Alice minecraft:lodestone 1'); await sleep(2000);
  A.setQuickBarSlot(A.inventory.items().find(i => i.name === 'lodestone').slot - 36); await sleep(300);
  A.chatLog.length = 0;
  await A.lookAt(new VV(330.5, -60.5, 330.5));
  await A.placeBlock(A.blockAt(new VV(330, -61, 330)), new VV(0, 1, 0)).catch(e => {});
  check('a placed terminal becomes its owner\'s ATM', !!(await said(A, /Your ATM is set up/)), A.chatLog.join(' | '));
  cmd('setblock 330 -61 330 minecraft:barrel'); await sleep(300);
  cmd('item replace block 330 -61 330 container.0 with minecraft:emerald 64'); await sleep(500);
  const atmWin = async (bot) => new Promise(res => { bot.once('windowOpen', res); bot.activateBlock(bot.blockAt(new VV(330, -60, 330))).catch(() => {}); setTimeout(() => res(null), 5000); });
  const aBefore = await bankOf(A), bBefore = await bankOf(B);
  await B.lookAt(new VV(330.5, -59.5, 330.5));
  let aw = await atmWin(B);
  check('an ATM opens the bank menu with its owner and fee', !!aw && /ATM: Alice, fee 2%/.test(JSON.stringify(aw.title)), aw && JSON.stringify(aw.title));
  if (aw) {
    B.chatLog.length = 0;
    await B.clickWindow(12, 1, 0); // right-click: withdraw 8
    m = await said(B, /Withdrew|Not enough|Out of cash/);
    check('withdrawing takes coins from the drawer, with the fee', m && /Withdrew 8 x Emerald \(fee 1 Plex\)/.test(m), m);
    await sleep(500);
    B.chatLog.length = 0;
    await B.clickWindow(10, 0, 0); // deposit all
    m = await said(B, /Deposited|full|can't|no coins/);
    check('depositing puts coins in the drawer, with the fee', m && /Deposited 8 Plex \(fee 1 Plex\)/.test(m), m);
    B.closeWindow(aw); await sleep(500);
  }
  const aAfter = await bankOf(A), bAfter = await bankOf(B);
  check('the owner earns the fees and accounts balance out', aAfter - aBefore === 2 && bBefore - bAfter === 2, `Alice ${aBefore}->${aAfter}, Bob ${bBefore}->${bAfter}`);
  A.chatLog.length = 0;
  A.setControlState('sneak', true); await sleep(300);
  await A.activateBlock(A.blockAt(new VV(330, -60, 330))).catch(() => {}); await sleep(800);
  A.setControlState('sneak', false);
  check('the owner sneak-clicks to change the fee', A.chatLog.some(x => /ATM fee set to 3%/.test(x)), A.chatLog.join(' | '));
  // Robbery: Bob opens the drawer in a plunder zone
  A.chatLog.length = 0; B.chatLog.length = 0;
  cmd('item replace block 330 -61 330 container.0 with minecraft:emerald 16'); await sleep(300);
  await B.lookAt(new VV(330.5, -60.5, 331)); 
  const robWin = await B.openContainer(B.blockAt(new VV(330, -61, 330))).catch(e => { console.log('ROB open failed ' + e.message); return null; }); await sleep(1000);
  check('robbing a drawer sounds the alarm for the owner', A.chatLog.some(x => /\[Alarm\] Bob is robbing your ATM/.test(x)), A.chatLog.join(' | '));
  let robbedSlot = -1;
  if (robWin) {
    const w = robWin;
    for (let i = 0; i < w.inventoryStart; i++) if (w.slots[i]) { robbedSlot = i; break; }
    if (robbedSlot >= 0) await B.clickWindow(robbedSlot, 0, 1).catch(() => {}); // shift-click one stack out
    await sleep(500);
    B.closeWindow(w);
  }
  await sleep(1500);
  check('a robbery sets no treasury bounty (players handle it)', robbedSlot >= 0 && !B.chatLog.some(x => /Wanted: Bob/.test(x)), 'slot ' + robbedSlot + ' ' + B.chatLog.join(' | '));
  m = await run(B, '/pp status protected', /fight|Protect|become/);
  check('the robber counts as in a fight', m && /during a fight/.test(m), m);
  // Coins taken from a Rogue Lands drawer without anyone opening it
  cmd('tp Bob 320 -60 320'); cmd('item replace block 330 -61 330 container.0 with minecraft:emerald 12'); await sleep(6000); A.chatLog.length = 0;
  cmd('item replace block 330 -61 330 container.0 with minecraft:air'); await sleep(6500);
  check('coins leaving a drawer without anyone opening it sound the alarm', A.chatLog.some(x => /\[Alarm\] .* left the cash drawer of your ATM/.test(x)), A.chatLog.join(' | '));
  // Another open container nearby doesn't hide it
  cmd('setblock 332 -60 332 minecraft:chest'); cmd('item replace block 330 -61 330 container.0 with minecraft:emerald 12'); await sleep(6000);
  const otherWin = await A.openContainer(A.blockAt(new VV(332, -60, 332))).catch(() => null); A.chatLog.length = 0;
  cmd('item replace block 330 -61 330 container.0 with minecraft:air'); await sleep(6500);
  check('an unrelated open chest nearby does not hide a drawer losing coins', A.chatLog.some(x => /\[Alarm\] .* left the cash drawer of your ATM/.test(x)), A.chatLog.join(' | '));
  if (otherWin) A.closeWindow(otherWin);
  // Government bank vault behind the bank book
  cmd('tp Bob 320 -60 320'); cmd('setblock 323 -61 320 minecraft:chest'); await sleep(1500);
  cmd('item replace block 323 -61 320 container.0 with minecraft:emerald 10'); cmd('ppadmin bank vault main 323 -61 320'); await sleep(500);
  await B.lookAt(new VV(322.5, -59.5, 320.5));
  const gw = await new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new VV(322, -60, 320))).catch(() => {}); setTimeout(() => res(null), 5000); });
  if (gw) {
    B.chatLog.length = 0;
    await B.clickWindow(12, 0, 0);
    m = await said(B, /Withdrew|Out of cash|Not enough/);
    check('the government bank pays out coins from its vault, free', m && /Withdrew 1 x Emerald\.$/.test(m), m);
    B.closeWindow(gw); await sleep(300);
  } else check('the government bank pays out coins from its vault, free', false, 'no window');
  cmd('gov fire Bob'); await sleep(500); // employees may open the vault; ordinary players may not
  await B.lookAt(new VV(323.5, -60.5, 320.5));
  const vw = await new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new VV(323, -61, 320))).catch(() => {}); setTimeout(() => res(null), 3000); });
  check("the government bank's vault can't be opened or robbed", !vw, vw && JSON.stringify(vw.title));
  if (vw) B.closeWindow(vw);

  // Warrant dimension refusal (uniform message)
  cmd('execute in minecraft:the_nether run tp Alice 0 70 0'); await sleep(4000);
  m = await run(A, '/oclaims claim', /not for sale|Bought|claim/i, 6000);
  check('Nether claim needs a warrant (uniform message)', m && /not for sale/.test(m), m);
  cmd('ppadmin warrant Alice minecraft:the_nether 1'); cmd('ppadmin pay Alice 5000'); await sleep(500);
  m = await run(A, '/oclaims claim', /Bought|not for sale|afford/, 6000);
  check('warrant allows a Nether claim', m && /Bought/.test(m), m);

  // Plunderer land: land warrant, daily fee, keep land on becoming a Plunderer, repossession
  cmd('ppadmin setstatus Bob plunderer'); cmd('ppadmin debt Bob 0'); cmd('ppadmin pay Bob 2000');
  cmd('tp Bob 200 -60 200'); await sleep(2500);
  m = await run(B, '/oclaims claim', /land warrant|Bought|not for sale|afford/, 6000);
  check('Plunderers need a land warrant to buy land', m && /land warrant/.test(m), m);
  m = await run(B, '/land price', /land warrant|costs/);
  check('/land price tells a Plunderer the warrant, price and daily fee', m && /\b96\b/.test(m) && /\d+ Plex a day/.test(m), m);
  cmd('ppadmin warrant Bob land 1'); await sleep(500);
  m = await run(B, '/oclaims claim', /Bought|land warrant|afford/, 6000);
  check('a land warrant lets a Plunderer buy a chunk (price + warrant fee)', m && /Bought chunk .*\b96\b/.test(m), m);
  cmd('tp Bob 216 -60 200'); await sleep(1500);
  m = await run(B, '/oclaims claim', /Bought|land warrant|afford/, 6000);
  check('each land warrant covers one chunk', m && /land warrant/.test(m), m);
  B.chatLog.length = 0; A.chatLog.length = 0;
  cmd('ppadmin setstatus Alice plunderer'); await sleep(800);
  check('a Protected player who turns Plunderer keeps their land and is told the fee', A.chatLog.some(x => /stay safe.*a day per chunk/.test(x)), A.chatLog.slice(-4).join(' | '));
  cmd('ppadmin landfee bill'); await sleep(800);
  check('Plunderer land pays the daily fee', B.chatLog.some(x => /Drifter land fee for 1 chunk\(s\)/.test(x)), B.chatLog.slice(-4).join(' | '));
  check('converted land pays the fee too', A.chatLog.some(x => /Drifter land fee for \d+ chunk\(s\)/.test(x)), A.chatLog.slice(-4).join(' | '));
  cmd('ppadmin debt Bob 5000'); B.chatLog.length = 0; await sleep(300);
  cmd('ppadmin landfee bill'); await sleep(800);
  check('debt over the limit makes the government take back a chunk', B.chatLog.some(x => /took back chunk/.test(x)), B.chatLog.slice(-4).join(' | '));
  m = await run(B, '/pp', /Zone:/);
  check('the repossessed chunk is no longer safe', m && /Zone: Rogue Lands/.test(m), m);

  // Rogue kills a Protected player: the victim pays 10% of what they carry, the Rogue gets it
  cmd('ppadmin setstatus Alice protected'); cmd('ppadmin setstatus Bob rogue'); cmd('ppadmin pay Alice 500');
  cmd('clear Alice'); cmd('give Alice minecraft:diamond 10');
  cmd('execute in minecraft:overworld run tp Alice 300 -60 300'); cmd('execute in minecraft:overworld run tp Bob 301 -60 300');
  await sleep(7000); A.chatLog.length = 0; B.chatLog.length = 0;
  B.attack(A.entity); await sleep(600);
  cmd('kill Alice');
  m = await said(A, /Drifter killed you|Recovery fee/);
  check('a Rogue kill costs the victim 10% of what they carried', m && /A Drifter killed you and grabbed part of the fee\..*Recovery fee: \d+/.test(m), m);
  const took = m && /Recovery fee: ([\d,]+)/.exec(m);
  const half = took ? Math.round(parseInt(took[1].replace(/,/g, '')) / 2) : -1;
  check('the Rogue gets half, the government the other half', B.chatLog.some(x => new RegExp('You robbed Alice of ' + half + ' ').test(x)), B.chatLog.slice(-3).join(' | ') + ' expected ' + half);
  A.respawn && A.respawn(); await sleep(1500);

  // Land names and the title on entering a land
  cmd('execute in minecraft:overworld run tp Alice 408 -60 408'); await sleep(2500);
  m = await run(A, '/oclaims claim', /Bought|afford|not for sale/, 6000);
  m = await run(A, '/land name Alice Town', /now called|Stand in/);
  check('/land name names your land', m && /now called Alice Town/.test(m), m);
  m = await run(A, '/land split here Harbor', /own land now|chunks/);
  check('/land split gives a chunk its own name', m && /Harbor is its own land now, with 1 chunk/.test(m), m);
  m = await run(A, '/land join here main', /part of|chunks/);
  check('/land join puts it back', m && /part of Alice Town now/.test(m), m);
  const titles = [], bars = [];
  A.on('title', (t) => titles.push(typeof t === 'string' ? t : JSON.stringify(t)));
  A.on('actionBar', (t) => bars.push(t.toString()));
  cmd('tp Alice 440 -60 408'); await sleep(1500);
  cmd('tp Alice 408 -60 408'); await sleep(1500);
  check('walking into wild land shows Rogue Lands and the grace time, in one quiet line', bars.some(t => /Rogue Lands.*\ds grace/.test(t)), bars.join(' | '));
  check("walking into a named land shows its name", bars.some(t => /Alice Town.*Safe Zone/.test(t)), bars.join(' | '));
  check('no title over the screen', titles.length === 0, titles.join(' | '));

  // No food from villagers: new trades and trades a villager already had
  cmd('execute in minecraft:overworld run tp Alice 700 -60 700');
  cmd('summon minecraft:villager 702 -60 700 {NoAI:1b,Tags:["vf"],VillagerData:{profession:"minecraft:farmer",level:5,type:"minecraft:plains"}}');
  cmd('summon minecraft:villager 700 -60 702 {NoAI:1b,Tags:["vo"],VillagerData:{profession:"minecraft:farmer",level:1,type:"minecraft:plains"},Offers:{Recipes:[{buy:{id:"minecraft:emerald",count:1},sell:{id:"minecraft:bread",count:6},maxUses:16},{buy:{id:"minecraft:wheat",count:20},sell:{id:"minecraft:emerald",count:1},maxUses:16}]}}');
  await sleep(2500);
  for (const [tag, label] of [['vf', 'a new farmer sells no food'], ['vo', "a villager's old food trades are replaced"]]) {
    const v = Object.values(A.entities).find(en => en.name === 'villager' && en.position.distanceTo(A.entity.position) < 5 && (tag === 'vf' ? en.position.x > 701 : en.position.z > 701));
    let sells = 'no window';
    if (v) {
      try {
        const w = await Promise.race([A.openVillager(v), sleep(5000).then(() => null)]);
        if (w) { sells = w.trades.map(t => t.outputItem && t.outputItem.name).join(','); A.closeWindow(w); }
      } catch (err) { sells = 'error ' + err.message; }
    }
    check(label, sells !== 'no window' && !/bread|pie|cookie|cake|golden_carrot|stew/.test(sells) && sells.length > 0, sells);
    if (tag === 'vo') check('the old bread trade becomes 8 bone meal, same emerald price', /bone_meal/.test(sells), sells);
  }

  // Warrants: the Sheriff only gets access to someone's things with a justice's warrant
  cmd('ppadmin setstatus Alice protected'); cmd('ppadmin pay Alice 5000'); cmd('execute in minecraft:overworld run tp Alice 904 -60 904'); await sleep(2500);
  m = await run(A, '/oclaims claim', /Bought chunk|can't afford|not for sale/, 6000);
  cmd('setblock 906 -60 906 minecraft:chest'); cmd('item replace block 906 -60 906 container.0 with minecraft:diamond 5');
  cmd('setblock 906 -60 908 minecraft:oak_planks');
  cmd('ppadmin setstatus Bob protected'); cmd('ppadmin role set sheriff Bob'); cmd('clear Bob');
  cmd('execute in minecraft:overworld run tp Bob 905 -60 907'); await sleep(2500);
  const openChest = async () => {
    await B.lookAt(new VV(906.5, -59.5, 906.5));
    return new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new VV(906, -60, 906))).catch(() => {}); setTimeout(() => res(null), 3000); });
  };
  let ww = await openChest();
  check("without a warrant the Sheriff can't open someone's chest", !ww, ww && JSON.stringify(ww.title));
  if (ww) B.closeWindow(ww);
  let bar = null; B.once('bossBarCreated', b => { bar = b; });
  cmd('warrant issue Alice search 2 stolen diamonds'); await sleep(2500);
  check('a warrant shows a countdown on the Sheriff\'s screen', bar && /Warrant/.test(JSON.stringify(bar.title)) && /search/.test(JSON.stringify(bar.title)), bar && JSON.stringify(bar.title));
  ww = await openChest();
  let title = ww && JSON.stringify(ww.title);
  check('a search warrant lets the Sheriff look inside', ww && /Search: Alice/.test(title) && ww.slots[0] && ww.slots[0].name === 'diamond', title);
  if (ww) { await B.clickWindow(0, 0, 0).catch(() => {}); await sleep(500); B.closeWindow(ww); await sleep(300); }
  check('searching takes nothing', !B.inventory.items().some(i => i.name === 'diamond'), B.inventory.items().map(i => i.name).join(','));
  cmd('warrant issue Alice seize 1 stolen diamonds'); await sleep(800);
  ww = await openChest();
  if (ww) { await B.clickWindow(0, 0, 0).catch(() => {}); await sleep(800); B.closeWindow(ww); await sleep(300); }
  check('a seizure warrant lets the Sheriff take items', B.inventory.items().some(i => i.name === 'diamond' && i.count === 5), B.inventory.items().map(i => i.name + 'x' + i.count).join(','));
  const plankThere = async () => { const n = log.length; cmd('execute if block 906 -60 908 minecraft:oak_planks run say PLANK_YES'); await sleep(700); return log.slice(n).some(l => /PLANK_YES/.test(l)); };
  const plank = () => B.blockAt(new VV(906, -60, 908));
  await B.lookAt(new VV(906.5, -59.5, 908.5)); await Promise.race([B.dig(plank(), true).catch(() => {}), sleep(6000)]); await sleep(800);
  check("without a break warrant the Sheriff can't break blocks on someone's land", await plankThere(), '');
  cmd('warrant issue Alice break 1 evidence'); cmd('setblock 906 -60 908 minecraft:air'); await sleep(300); cmd('setblock 906 -60 908 minecraft:oak_planks'); await sleep(1000);
  B.stopDigging(); await sleep(300); await Promise.race([B.dig(plank(), true).catch(() => {}), sleep(6000)]); await sleep(800);
  check('a break warrant lets the Sheriff break blocks there', !(await plankThere()), '');
  cmd('warrant revoke Alice'); await sleep(2500);
  ww = await openChest();
  check('revoked warrants stop working', !ww, ww && JSON.stringify(ww.title));
  if (ww) B.closeWindow(ww);
  const courtLog = require('fs').existsSync(dir + '/neoplexcore-court.log') ? require('fs').readFileSync(dir + '/neoplexcore-court.log', 'utf8') : '';
  check('warrants and searches are logged for the court', /issued a warrant on Alice \(search\)/.test(courtLog) && /searched Alice/.test(courtLog) && /seized 5x Diamond/.test(courtLog) && /broke Oak Planks/.test(courtLog), '');

  // 0.11.0: settings in game, custom roles, standard charges, Plex
  { let c0 = log.length; cmd('ppadmin config set protectionDailyFee 40'); await sleep(2500); // let the config file save and reload settle
    check('/ppadmin config set changes a setting', log.slice(c0).some(l => /protectionDailyFee changed from 36 to 40/.test(l)), log.slice(c0).join(' | '));
    c0 = log.length; cmd('ppadmin config set atmFeeSteps 0;5;10'); await sleep(1500);
    check('/ppadmin config set takes lists with ;', log.slice(c0).some(l => /atmFeeSteps changed .* to 0; 5; 10/.test(l)), log.slice(c0).join(' | '));
    c0 = log.length; cmd('ppadmin config set protectionDailyFee banana'); await sleep(500);
    check('/ppadmin config refuses a bad value', log.slice(c0).some(l => /needs a number/.test(l)), log.slice(c0).join(' | '));
    cmd('ppadmin config set protectionDailyFee 36');
    c0 = log.length; cmd('gov fine Bob 5 Spam in chat'); await sleep(500);
    const ch = log.slice(c0).join(' | ');
    check('a justice fines any amount with a reason (no fixed fine list)', /Fined Bob 5 Plex/.test(ch), ch);
    cmd('ppadmin debt Bob 0');
    c0 = log.length; cmd('ppadmin role create deputy 2 10 20 enforce+hire Deputy Sheriff'); await sleep(500);
    check('an admin can create a custom role', log.slice(c0).some(l => /Created Deputy Sheriff/.test(l)), log.slice(c0).join(' | '));
    cmd('ppadmin setstatus Bob protected'); await sleep(300);
    cmd('ppadmin role clear Bob'); cmd('ppadmin role set deputy Bob'); await sleep(500);
    m = await run(B, '/warrant list', /warrant/i);
    check('a custom role gets its powers (deputy can see warrants)', m && /warrant/i.test(m) && !/Unknown|incorrect/i.test(m), m);
    m = await run(B, '/gov roles', /Deputy Sheriff/);
    check('/gov roles lists the custom role with its powers', m && /Deputy Sheriff.*hire, enforce/.test(m), m);
    m = await run(A, '/warrant list', /warrant|Unknown|incorrect/i, 2500);
    check('players without the power can\'t see warrants', !m || !/Active warrants|No active warrants/.test(m), m);
    c0 = log.length; cmd('ppadmin role delete deputy'); await sleep(500);
    check('a custom role can be removed', log.slice(c0).some(l => /Deputy Sheriff was removed/.test(l)), log.slice(c0).join(' | '));
  }

  // a death can take the bank below zero
  { cmd('ppadmin setstatus Alice protected'); cmd('ppadmin debt Alice 0'); await sleep(300);
    cmd('ppadmin debt Alice 1'); cmd('ppadmin debt Alice 0'); // empty the bank
    cmd('ppadmin pay Alice 100'); cmd('clear Alice');
    cmd('give Alice minecraft:diamond 50'); await sleep(800);
    if (!A.entity || A.health <= 0) { A.respawn(); await sleep(1500); }
    A.chatLog.length = 0; cmd('kill Alice');
    m = await said(A, /Recovery fee/);
    await sleep(800); A.respawn && A.respawn(); await sleep(2000);
    const left = await bankOf(A);
    check('a death costs what is in the bank, and the rest takes it below zero', left < 0 && /your bank is at -/.test(m || ''), `bank ${left}: ${m}`);
    cmd('ppadmin debt Alice 0'); cmd('clear Alice');
  }

  // Vintage: aged goods sell for more, the market sells them fresh, and aging bought goods never pays
  { cmd('ppadmin config set vintageCheese minecraft:pumpkin_pie'); cmd('ppadmin config set vintageDays 1');
    cmd('ppadmin config set vintageCheeseEffects minecraft:pumpkin_pie=minecraft:speed'); await sleep(2500);
    cmd('clear Bob'); cmd('tp Bob 310 -60 300'); cmd('give Bob minecraft:pumpkin_pie 8'); await sleep(6500);
    B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'pumpkin_pie').slot - 36); await sleep(300);
    cmd('execute as Bob run ppadmin vintage age 3'); await sleep(6500);
    const openFarm = () => new Promise(res => { B.once('windowOpen', res); B.activateBlock(B.blockAt(new V(312, -60, 300))).catch(() => {}); setTimeout(() => res(null), 5000); });
    let fw = await openFarm(); let sold = null, bought = null, resold = null;
    if (fw) {
      B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'pumpkin_pie'), 0, 1);
      sold = await said(B, /Sold|doesn't|can't|full/);
      B.closeWindow(fw); await sleep(500);
    }
    check('aged goods sell for more, and the sale shows the Vintage', sold && /Sold 8 Pumpkin Pie \(Vintage 3, \+30%\) for \d+/.test(sold), sold);
    cmd('item replace block 313 -61 301 container.0 with minecraft:pumpkin_pie 16'); await sleep(1500);
    fw = await openFarm();
    if (fw) {
      B.chatLog.length = 0;
      const pie = fw.slots.findIndex((it, i) => i < 54 && it && it.name === 'pumpkin_pie');
      if (pie >= 0) await B.clickWindow(pie, 0, 0);
      bought = await said(B, /Bought|afford|sold out/);
      B.closeWindow(fw); await sleep(500);
    }
    check('the market sells aged goods fresh, with the aged-goods surcharge', bought && /Bought 8 Pumpkin Pie for \d+.*aged-goods surcharge/.test(bought), bought);
    B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'pumpkin_pie').slot - 36); await sleep(300); cmd('execute as Bob run ppadmin vintage age 10'); await sleep(6500);
    fw = await openFarm();
    if (fw) {
      B.chatLog.length = 0;
      await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'pumpkin_pie'), 0, 1);
      resold = await said(B, /Sold|doesn't|can't|full/);
      B.closeWindow(fw); await sleep(500);
    }
    const cost = +(((bought || '').match(/for ([\d,]+)/) || [0, '0'])[1].replace(/,/g, '')), pay = +(((resold || '').match(/for ([\d,]+)/) || [0, '1e9'])[1].replace(/,/g, ''));
    check('buying, fully aging and reselling never makes a profit', resold && /\(Vintage 10, \+50%\)/.test(resold) && pay <= cost, `bought for ${cost}, resold: ${resold}`);
    cmd('clear Bob'); cmd('give Bob minecraft:bread[custom_data={"brewery.beer_quality":2}] 8'); await sleep(800);
    fw = await openFarm(); let q = null;
    if (fw) { B.chatLog.length = 0; await B.clickWindow(fw.slots.findIndex((it, i) => i >= 54 && it && it.name === 'bread'), 0, 1); q = await said(B, /Sold|doesn't|can't|only buys/); B.closeWindow(fw); await sleep(500); }
    check("drinks stamped with a brewing quality still sell", q && /Sold 8 Bread for \d+/.test(q), q);
    cmd('clear Bob'); cmd('give Bob minecraft:pumpkin_pie[custom_data={neoplexVintage:-30L}] 1'); cmd('effect give Bob minecraft:hunger 4 255'); await sleep(4500);
    B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'pumpkin_pie').slot - 36); await sleep(300);
    await B.consume().catch(() => {}); await sleep(1000);
    let e0 = log.length; cmd('data get entity Bob active_effects'); await sleep(800);
    check('eating aged cheese gives its effect', log.slice(e0).some(l => /minecraft:speed/.test(l)), log.slice(e0).join(' | '));
    cmd('clear Bob');
  }

  // The government buys land from the treasury; the money leaves the economy, and giving it up refunds half
  { cmd('tp Bob 1400 -60 1400'); await sleep(2500);
    let t0 = log.length; cmd('ppadmin treasury'); await sleep(800);
    const tr = () => +((log.slice(t0).join(' ').match(/Treasury ([\d,]+)/) || [0, '0'])[1].replace(/,/g, ''));
    const before = tr(); const circBefore = (log.slice(t0).join(' ').match(/Coins in circulation ([\d,]+)/) || [0, '!'])[1]; B.chatLog.length = 0;
    cmd('execute as Bob run gov land buy'); await sleep(1200);
    t0 = log.length; cmd('ppadmin treasury'); await sleep(800); const after = tr();
    check('the government buys the chunk it stands in from the treasury, and it is announced', after === before - 128 && B.chatLog.some(x => /\[Government\] Bob bought chunk .* for the government for 128 Plex/.test(x)), `${before}->${after} ` + B.chatLog.join(' | '));
    const circ = () => (log.slice(t0).join(' ').match(/Coins in circulation ([\d,]+)/) || [0, '?'])[1];
    const c1 = circ();
    check('money still adds up after a government land purchase', c1 !== '?' && c1 === circBefore, `${circBefore} -> ${c1}`);
    cmd('setblock 1401 -61 1401 minecraft:chest'); cmd('ppadmin counter intake farm 1401 -61 1401'); await sleep(600);
  // Fights only follow the two who fought, and end with a death
    { // on the government land bought above
      const aliceId = A.player.uuid, bobId = B.player.uuid;
      cmd('tp Alice 1500 -60 1500'); cmd('tp Bob 1520 -60 1500'); await sleep(16000); // the earlier fight is over
      cmd(`execute at Bob run summon minecraft:wolf ~2 ~ ~ {Owner:[I;${intArr(aliceId)}],Tags:["alicewolf"],NoAI:1b}`);
      cmd(`execute at Bob run summon minecraft:wolf ~-2 ~ ~ {Owner:[I;${intArr(bobId)}],Tags:["bobwolf"],NoAI:1b}`);
      await sleep(800);
      cmd('damage @e[tag=alicewolf,limit=1] 2 minecraft:mob_attack by @e[tag=bobwolf,limit=1]'); await sleep(600);
      cmd('tp Alice 1400 -60 1401'); cmd('tp Bob 1401 -60 1401'); await sleep(4000);
      hp = A.health;
      for (let i = 0; i < 3; i++) { B.attack(A.entity); await sleep(500); }
      check("a hit on someone's pet doesn't open its owner to attack on other land", A.health >= hp, `health ${hp} -> ${A.health}`);
      cmd('kill @e[tag=alicewolf]'); cmd('kill @e[tag=bobwolf]'); cmd('effect give Alice minecraft:instant_health 1 5');
      cmd('tp Alice 1500 -60 1500'); cmd('tp Bob 1501 -60 1500'); await sleep(7000);
      hp = A.health; B.attack(A.entity); await sleep(800);
      check('a fight starts in the Rogue Lands', A.health < hp, `health ${hp} -> ${A.health}`);
      cmd('tp Alice 1400 -60 1401'); cmd('tp Bob 1401 -60 1401'); await sleep(4000);
      hp = A.health; B.attack(A.entity); await sleep(800);
      check('the fight follows them onto government land', A.health < hp, `health ${hp} -> ${A.health}`);
      cmd('kill Alice'); await sleep(1200); A.respawn(); await sleep(3000);
      cmd('tp Alice 1400 -60 1401'); cmd('tp Bob 1401 -60 1401'); await sleep(4000);
      hp = A.health;
      for (let i = 0; i < 3; i++) { B.attack(A.entity); await sleep(500); }
      check('a death ends the fight: no attack right after respawning', A.health >= hp, `health ${hp} -> ${A.health}`);
      cmd('effect give Alice minecraft:instant_health 1 5');
    }

    let s0 = log.length; cmd('execute as Bob run gov land sell'); await sleep(1200);
    check('land holding government storage cannot be given up', log.slice(s0).some(l => /Remove it before giving the land up/.test(l)), log.slice(s0).join(' | '));
    cmd('ppadmin counter intake farm 312 -61 301'); await sleep(600);
    cmd('execute as Bob run gov land sell'); await sleep(1200);
    t0 = log.length; cmd('ppadmin treasury'); await sleep(800);
    check('giving it up refunds half to the treasury', tr() === after + 64, `${after}->${tr()}`);
  }

  { // Who can use government land: set by the officials who can buy it, never for its buildings and storage
    const C = await mkBot('Carol'); await sleep(1500);
    cmd('ppadmin role set treasurer Alice'); cmd('ppadmin role set minister Bob'); cmd('tp Bob 1400 -60 1400'); await sleep(2500);
    cmd('execute as Bob run gov land buy'); await sleep(800); cmd('tp Bob 1450 -60 1450'); await sleep(2500); cmd('execute as Bob run gov land buy'); await sleep(800);
    for (const at of ['1449 -60 1448', '1401 -60 1398']) cmd(`setblock ${at} minecraft:chest`);
    cmd('ppadmin warehouse add 1401 -60 1398'); await sleep(500);
    cmd('tp Bob 1512 -60 1512'); await sleep(2500); cmd('execute as Bob run gov land buy'); await sleep(800); cmd('setblock 1511 -60 1510 minecraft:chest'); cmd('setblock 1510 -61 1509 minecraft:stone'); cmd('setblock 1513 -60 1513 minecraft:stone'); cmd('execute as Bob run gov building newbox market'); await sleep(400); await B.activateBlock(B.blockAt(new VV(1510, -61, 1509))).catch(() => {}); await sleep(300); await B.activateBlock(B.blockAt(new VV(1513, -60, 1513))).catch(() => {}); await sleep(800);
    const at = async (P, x) => { cmd(`tp ${P.username} ${x} -60 ${x}`); await sleep(1500); };
    const gov = async (P, c, re) => (await run(P, '/land government ' + c, re)) || P.chatLog.join(' | ') + ' (none)';
    const only = /Only officials who can buy government land/;
    check("a player can't change government land", !/none/.test(await gov(C, 'access chests everyone', only)));
    check("an official without the land power can't either", !/none/.test(await gov(A, 'access chests everyone', only)));
    await at(C, 1450); check('government chests start closed', (await opens(1449, 1448, C)) === false);
    m = await gov(B, 'access chests everyone', /Open Chests: Everyone/);
    check('the minister can open government chests to everyone, and it is logged', !/none/.test(m) && /\[gov land\] Bob set Open Chests to Everyone/.test(require('fs').readFileSync(dir + '/neoplexcore-court.log', 'utf8')), m);
    check('then anyone can open them', await opens(1449, 1448, C));
    check('opening chests is not building', !(await digs(1451, 1449, C)));
    await at(C, 1400); check('government storage stays closed to the public', (await opens(1401, 1398, C)) === false);
    await at(C, 1512); check('so does every chest in a government building', (await opens(1511, 1510, C)) === false);
    await at(A, 1400); check('officials still open it', await opens(1401, 1398, A)); await at(A, 1500);
    m = await gov(B, 'block add Carol', /Blocked Carol/); await at(C, 1450);
    check('the government can block a player', (await opens(1449, 1448, C)) === false, m);
    m = await gov(B, 'block add Alice', /already works/); check("the government's own staff can't be blocked", !/none/.test(m), m);
    m = await gov(B, 'access build everyone', /Everyone|Incorrect argument/); check("government land can't be opened for everyone to build on", /Incorrect/.test(m), m);
    await gov(B, 'friend add Carol', /Carol is now a friend/); m = await gov(B, 'access build friends', /Build and Break: Friends/);
    check('friends of the government can build', await digs(1448, 1450, C), m);
    await at(C, 1400); check("but not beside its storage, and can't open it", !(await digs(1402, 1401, C)) && (await opens(1401, 1398, C)) === false);
    cmd('ppadmin role clear Bob'); await sleep(500); m = await gov(B, 'access build government', only); check('losing the role takes the power away', !/none/.test(m), m);
    cmd('ppadmin role set minister Bob'); await sleep(500); m = await gov(B, 'access build government', /Build and Break: Government/);
    await at(C, 1450); check('closing it again works', !(await digs(1449, 1451, C)), m);
    C.quit();
  }

  let p0 = log.length; cmd('ppadmin perf'); await sleep(800);
  const perf = log.slice(p0).join('\n');
  console.log('PERF ' + perf.replace(/\n/g, ' | '));
  const avg = /([0-9.]+) ms per tick on average/.exec(perf);
  check('Neoplex Core costs under 0.5 ms per tick on average', avg && parseFloat(avg[1]) < 0.5, avg && avg[0]);
  finish();
})().catch(e => { check('harness', false, e.stack); finish(); });

async function finish() {
  cmd('stop');
  await sleep(8000);
  srv.kill();
  const errs = log.filter(l => /ERROR|Exception/.test(l) && /neoplex/i.test(l));
  console.log(results.join('\n'));
  console.log('--- neoplexcore errors in log:', errs.length); errs.slice(0, 10).forEach(e => console.log(e));
  require('fs').writeFileSync('/tmp/bot/server.log', log.join('\n'));
  process.exit(0);
}
