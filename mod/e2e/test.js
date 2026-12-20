// Usage: node test.js <server-dir>  (server dir has NeoForge 21.1.268 installed, OPAC + neoplex-core in mods/)
// End-to-end test: minimal NeoForge server (OPAC + neoplex-core, ledger economy) driven by two mineflayer bots.
const { spawn } = require('child_process');
const mineflayer = require('mineflayer');
const dir = process.argv[2];
const sleep = ms => new Promise(r => setTimeout(r, ms));
const log = [];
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

(async () => {
  const up = await waitLog(/Done \(/) && await waitLog(/Neoplex Core loaded/, 20000);
  check('server boots', up);
  if (!up) return finish();
  check('mod loaded with ledger', log.some(l => /Economy backend: ledger/.test(l)));
  check('claim listener registered', log.some(l => /Registered claim action listener: neoplexcore:land/.test(l)));

  let A, B;
  try { A = await mkBot('Alice'); B = await mkBot('Bob'); check('vanilla clients can join', true); }
  catch (e) { check('vanilla clients can join', false, e.message); return finish(); }
  await sleep(1500);
  cmd('gamerule doImmediateRespawn false');
  cmd('tp Alice 8 -60 8'); cmd('tp Bob 9 -60 8');
  cmd('ppadmin pay Alice 1000'); cmd('ppadmin pay Bob 100');
  await sleep(1000);

  let m = await run(A, '/pp', /Bank:/);
  check('/pp shows info', m && /Bank: 1,000/.test(m), m);

  // Land
  m = await run(A, '/land price', /costs|not for sale/);
  check('/land price quotes base price', m && /128/.test(m), m);
  m = await run(A, '/oclaims claim', /Bought chunk|can't afford|not for sale/, 6000);
  check('claim charges the price', m && /Bought chunk .* 128/.test(m), m);
  m = await run(A, '/pp', /Bank:/);
  check('bank reduced after claim', m && /Bank: 872/.test(m), m);
  m = await run(B, '/pp', /Zone:/);
  check('claimed chunk is a safe zone', m && /Zone: safe/.test(m), m);

  // No PvP in safe zone
  await sleep(1000);
  let hp = A.health;
  for (let i = 0; i < 4; i++) { B.attack(A.entity); await sleep(600); }
  check('no PvP damage in safe zone', A.health >= hp, `health ${hp} -> ${A.health}`);

  // Wilderness, after grace
  cmd('tp Alice 200 -60 200'); cmd('tp Bob 201 -60 200');
  await sleep(7000);
  m = await run(A, '/pp', /Zone:/);
  check('wilderness is a plunder zone', m && /Zone: plunder/.test(m), m);
  hp = A.health;
  B.attack(A.entity); await sleep(800);
  check('PvP damage in plunder zone', A.health < hp, `health ${hp} -> ${A.health}`);
  m = await run(A, '/pp status protected', /fight|Protect/);
  check('no status switch mid-fight', m && /during a fight/.test(m), m);

  // Combat log
  B.chatLog.length = 0;
  A.quit(); await sleep(1500);
  check('combat logout = death', !!(await said(B, /logged out during a fight and died/)), B.chatLog.join(' | '));

  // Status switch with fee and delay
  await sleep(16000); // let Bob's combat tag expire
  m = await run(B, '/pp status protected', /Protection costs|become|now/);
  check('fee refused when too poor', m && /don't have enough/.test(m), m);
  cmd('ppadmin pay Bob 1000'); await sleep(500);
  m = await run(B, '/pp status protected', /become|now/);
  check('switch queued for 24 hours', m && /in 24 hours/.test(m) && /Paid 256/.test(m), m);
  m = await run(B, '/pp', /becoming/);
  check('pending switch shown', !!m, m);

  // Protected death keeps items and charges penalty
  cmd('ppadmin setstatus Bob protected');
  cmd('clear Bob'); cmd('give Bob minecraft:diamond 5'); await sleep(800);
  B.chatLog.length = 0;
  cmd('kill Bob');
  m = await said(B, /Death penalty/);
  check('penalty charged on death', m && /Death penalty: 106/.test(m), m); // 64 + 5% of 844
  await sleep(1000); B.respawn(); await sleep(2500);
  const dia = B.inventory.items().filter(i => i.name === 'diamond').reduce((s, i) => s + i.count, 0);
  check('Protected keeps items on death', dia === 5, `diamonds=${dia}`);
  const drops = Object.values(B.entities).filter(e => e.name === 'item').length;
  check('Protected drops nothing', drops === 0, `item entities nearby=${drops}`);

  // Debt
  cmd('ppadmin debt Bob 0');
  m = await run(B, '/pp', /Bank:/); const bank = +((m || '').match(/Bank: ([\d,]+)/) || [0, '0'])[1].replace(/,/g, '');
  cmd(`kill Bob`); await sleep(800); B.chatLog.length = 0; // bank still > penalty
  await sleep(800); B.respawn(); await sleep(1500);
  cmd(`ppadmin debt Bob 0`);

  // Bank menu (ledger backend here: no coin buttons, terminal range doesn't apply)
  cmd('ppadmin debt Bob 100'); await sleep(500);
  const bankBefore = +(((await run(B, '/pp', /Bank:/)) || '').match(/Bank: ([\d,]+)/) || [0, '0'])[1].replace(/,/g, '');
  const win = await new Promise(res => { B.once('windowOpen', res); B.chat('/bank'); setTimeout(() => res(null), 5000); });
  check('/bank opens a menu', !!win, win && win.title);
  if (win) {
    const label = i => { const it = win.slots[i]; return it ? JSON.stringify(it.customName || it.nbt || it.components || it.name) : ''; };
    check('menu shows debt', /Debt: 100/.test(label(3)), label(3));
    check('menu shows credit left', /Credit left: 924/.test(label(5)), label(5));
    await B.clickWindow(21, 0, 0); await sleep(1000);
    check('display items cannot be taken', !B.inventory.items().some(i => i.name === 'emerald_block') && !(win.selectedItem), '');
    B.closeWindow(win); await sleep(500);
    m = await run(B, '/pp', /Bank:/);
    check('pay-all button pays debt from bank', m && /Debt: 0/.test(m) && new RegExp('Bank: ' + (bankBefore - 100).toLocaleString('en-US')).test(m), m);
  }

  // Market
  cmd('give Bob minecraft:iron_ingot 10'); await sleep(800);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'iron_ingot').slot - 36);
  m = await run(B, '/market sell', /Sold|doesn't|Hold/);
  check('market buys iron', m && /Sold 10 minecraft:iron_ingot for 40/.test(m), m);
  cmd('clear Bob'); cmd('give Bob minecraft:bread 3'); await sleep(800);
  B.setQuickBarSlot(B.inventory.items().find(i => i.name === 'bread').slot - 36);
  m = await run(B, '/market sell', /Sold|doesn't|Hold/);
  check('market refuses food', m && /doesn't buy food/.test(m), m);

  // Bounty
  A = await mkBot('Alice'); await sleep(1500);
  if (!A.entity || A.health <= 0) { A.respawn(); await sleep(1500); }

  // Death into debt revokes protection (items are still kept for that death)
  cmd('ppadmin setstatus Alice protected'); cmd('clear Alice'); cmd('give Alice minecraft:emerald 3'); await sleep(800);
  { const mb = await run(A, '/pp', /Bank:/); const bal = +((mb || '').match(/Bank: ([\d,]+)/) || [0, '0'])[1].replace(/,/g, '');
    if (bal > 0) { cmd(`ppadmin debt Alice ${bal}`); await sleep(300); await run(A, `/pp debt pay ${bal}`, /Paid|don't/); } } // empty the bank
  A.chatLog.length = 0;
  cmd('kill Alice');
  m = await said(A, /Death penalty/);
  check('death into debt starts a 24h countdown', m && /Pay off your debt within 24 hours/.test(m), m);
  await sleep(1000); A.respawn(); await sleep(2000);
  const em = A.inventory.items().filter(i => i.name === 'emerald').reduce((s, i) => s + i.count, 0);
  check('items kept for the death that caused it', em === 3, `emeralds=${em}`);
  m = await run(A, '/pp', /Alice:/);
  check('status shows pending loss of protection', m && /Alice: Protected \(becoming Plunderer in 23h/.test(m), m);
  m = await run(A, '/pp status protected', /debt|already|switch/i);
  check('cannot cancel the countdown with /pp status', m && /over debt/.test(m), m);
  A.chatLog.length = 0;
  cmd('ppadmin pay Alice 1000'); // government pay goes to debt first
  check('paying the debt keeps protection', !!(await said(A, /Debt paid\. You stay Protected/, 5000)), A.chatLog.join(' | '));
  m = await run(A, '/pp', /Alice:/);
  check('status back to plain Protected', m && /Alice: Protected\n/.test(m), m);
  cmd('ppadmin debt Alice 0'); cmd('clear Alice');
  cmd('tp Alice 400 -60 400'); cmd('tp Bob 401 -60 400');
  cmd('effect give Bob minecraft:strength 120 20');
  await sleep(7000);
  B.chatLog.length = 0;
  cmd('ppadmin bounty start Alice');
  check('bounty announced', !!(await said(B, /Daily bounty: Alice/)), B.chatLog.join(' | '));
  for (let i = 0; i < 6 && A.health > 0; i++) { B.attack(A.entity); await sleep(700); }
  check('bounty kill pays killer', !!(await said(B, /Bob claimed the bounty on Alice for 512/, 5000)), B.chatLog.slice(-4).join(' | '));

  // Unclaim refund
  A.respawn(); await sleep(1500);
  cmd('tp Alice 8 -60 8'); await sleep(1500);
  m = await run(A, '/oclaims unclaim', /Refund|returned/, 6000);
  check('unclaim refunds 50%', m && /Refund: 64/.test(m), m);

  // Warrant dimension refusal (uniform message)
  cmd('execute in minecraft:the_nether run tp Alice 0 70 0'); await sleep(4000);
  m = await run(A, '/oclaims claim', /not for sale|Bought|claim/i, 6000);
  check('Nether claim needs a warrant (uniform message)', m && /not for sale/.test(m), m);
  cmd('ppadmin warrant Alice minecraft:the_nether 1'); cmd('ppadmin pay Alice 5000'); await sleep(500);
  m = await run(A, '/oclaims claim', /Bought|not for sale|afford/, 6000);
  check('warrant allows a Nether claim', m && /Bought/.test(m), m);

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
