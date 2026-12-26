// Real-browser journeys (Chromium via Playwright) against a running server.
//   node journeys.mjs http://127.0.0.1:8093/galaxian/ [--out dir] [--busy]
// --busy expects the server to run with GRS_MAX_AGENT_RUNS=1 and checks the busy state.
// Exits non-zero if any check fails; prints one line per check.
import { chromium, devices } from 'playwright';
import { mkdirSync } from 'node:fs';

const args = process.argv.slice(2);
const BASE = args.find(a => a.startsWith('http')) || 'http://127.0.0.1:8093/galaxian/';
const OUT = args.includes('--out') ? args[args.indexOf('--out') + 1] : 'test-results';
const BUSY = args.includes('--busy');
mkdirSync(OUT, { recursive: true });

const results = [];
async function check(name, fn) {
  const t0 = Date.now();
  try {
    const detail = await fn();
    results.push({ name, ok: true });
    console.log(`PASS ${name}${detail ? ' (' + detail + ')' : ''} [${Date.now() - t0} ms]`);
  } catch (e) {
    results.push({ name, ok: false });
    console.log(`FAIL ${name}: ${e.message.split('\n')[0]}`);
  }
}
const assert = (c, m) => { if (!c) throw new Error(m); };
const num = async (p, sel) => Number((await p.textContent(sel)).replace(/[^0-9]/g, ''));
const stats = async () => (await fetch(new URL('api/stats', BASE))).json();

const browser = await chromium.launch();

async function page(ctxOpts) {
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 900 }, ...ctxOpts });
  const p = await ctx.newPage();
  p.errors = [];
  p.on('pageerror', e => p.errors.push(e.message));
  p.on('console', m => { if (m.type() === 'error') p.errors.push(m.text()); });
  await p.goto(BASE);
  await p.waitForSelector('#conn.ok', { timeout: 10000 });
  await p.waitForFunction(() => document.querySelector('#w-policy option')?.value !== 'Loading…' && document.querySelectorAll('#w-policy option').length >= 4);
  return p;
}

// ---------------------------------------------------------------- HTTP-level checks (not a browser walkthrough)
await check('http: prefix redirect, static assets, downloads, API', async () => {
  const u = new URL(BASE);
  const bare = u.origin + u.pathname.replace(/\/$/, '');
  const r1 = await fetch(bare, { redirect: 'manual' });
  assert(r1.status === 301 && r1.headers.get('location').endsWith(u.pathname), 'bare prefix should 301 to ' + u.pathname + ', got ' + r1.status);
  for (const path of ['js/main.js', 'css/app.css', 'assets/images/BlueEnemy0.png', 'assets/audio/playerFire.wav', 'downloads/results.json', 'downloads/policy.json', 'downloads/SHA256SUMS', 'api/health', 'api/info', 'api/results']) {
    const r = await fetch(new URL(path, BASE));
    assert(r.ok, path + ' -> ' + r.status);
  }
  const csp = (await fetch(BASE)).headers.get('content-security-policy');
  assert(csp && csp.includes("script-src 'self'"), 'CSP header missing');
  // Encoded dot segments survive client-side URL normalisation and reach the server.
  for (const t of ['assets/%2e%2e/%2e%2e/%2e%2e/%2e%2e/etc/passwd', 'assets/..%2f..%2f..%2fetc%2fpasswd', '%2e%2e/data/policy.json']) {
    const r = await fetch(BASE + t);
    const body = await r.text();
    assert(!body.includes('root:') && !body.includes('"layers"'), 'path traversal leaked a file: ' + t);
  }
  return 'redirect 301, 10 resources';
});

// ---------------------------------------------------------------- desktop
const d = await page();
await check('desktop: start screen and play with keyboard', async () => {
  await d.screenshot({ path: `${OUT}/desktop-start.png` });
  await d.click('#overlay-card button:has-text("Start game")');
  await d.waitForFunction(() => document.querySelector('#p-lives').textContent === '3');
  await d.keyboard.down('ArrowRight');
  await d.waitForTimeout(400);
  await d.keyboard.up('ArrowRight');
  for (let i = 0; i < 12; i++) { await d.keyboard.press('Space'); await d.waitForTimeout(250); }
  await d.waitForTimeout(800);
  const score = await num(d, '#p-score');
  await d.screenshot({ path: `${OUT}/desktop-play.png` });
  return 'score ' + score;
});
await check('desktop: pause, resume, restart', async () => {
  await d.keyboard.press('KeyP');
  await d.waitForFunction(() => document.querySelector('#p-pause').textContent === 'Resume');
  const before = await d.textContent('#p-status');
  assert(/Paused/.test(before), 'status should say paused');
  await d.click('#p-pause');
  await d.waitForFunction(() => document.querySelector('#p-pause').textContent === 'Pause');
  await d.click('#p-restart');
  await d.waitForFunction(() => /Restarted/.test(document.querySelector('#p-status').textContent));
  await d.waitForFunction(() => document.querySelector('#p-score').textContent === '0');
});
await check('desktop: sound off by default, toggles on and off', async () => {
  assert((await d.getAttribute('#sound', 'aria-pressed')) === 'false', 'sound must start off');
  await d.click('#sound');
  await d.waitForFunction(() => document.querySelector('#sound').getAttribute('aria-pressed') === 'true', null, { timeout: 15000 });
  await d.keyboard.press('KeyM');
  await d.waitForFunction(() => document.querySelector('#sound').getAttribute('aria-pressed') === 'false');
});
for (const pol of ['scripted', 'random', 'noop', 'ppo']) {
  await check(`desktop: watch new episode (${pol})`, async () => {
    await d.click('#tab-watch');
    await d.selectOption('#w-policy', pol);
    await d.fill('#w-seed', '12345');
    await d.selectOption('#w-speed', '8');
    await d.click('#w-run');
    await d.waitForFunction(p => { const b = document.querySelector('#mode-banner'); return !b.hidden && /NEW EPISODE/.test(b.textContent) && window.grsDebug().snap && document.querySelector('#w-cur-policy').textContent === document.querySelector(`#w-policy option[value="${p}"]`).textContent.split('  [')[0]; }, pol);
    const banner = await d.textContent('#mode-banner');
    assert(banner.includes('seed 12345'), 'banner shows seed');
    assert(pol === 'ppo' ? banner.includes('(trained RL)') : banner.includes('(not trained)'), 'trained label: ' + banner);
    await d.waitForTimeout(1500);
    if (pol === 'ppo') {
      assert(!(await d.isHidden('#insight')), 'insight panel visible');
      await d.screenshot({ path: `${OUT}/desktop-watch-ppo.png` });
    }
    await d.click('#w-stop');
    await d.waitForFunction(() => document.querySelector('#w-state').textContent === 'idle');
    return banner;
  });
}

await check('desktop: a trained-policy episode runs to completion and matches the batch evaluator', async () => {
  const res = await (await fetch(new URL('api/results', BASE))).json();
  const per = res.policies.ppo.per_episode;
  const seed = per.seed[0], expected = per.score[0];
  await d.selectOption('#w-policy', 'ppo');
  await d.fill('#w-seed', String(seed));
  await d.selectOption('#w-speed', '8');
  await d.click('#w-run');
  await d.waitForSelector('#overlay:not([hidden]) .big', { timeout: 120000 });
  const score = await num(d, '#overlay-card .big');
  await d.screenshot({ path: `${OUT}/desktop-ppo-ended.png` });
  assert(score === expected, `browser episode score ${score} != recorded held-out score ${expected} for seed ${seed}`);
  await d.click('#overlay-card button:has-text("Close")');
  return `seed ${seed} score ${score}`;
});

await check('desktop: saved replay with pause and speed', async () => {
  const btn = d.locator('#w-replays button').first();
  await btn.click();
  await d.waitForFunction(() => /SAVED REPLAY/.test(document.querySelector('#mode-banner').textContent));
  await d.click('#w-pause');
  await d.waitForFunction(() => document.querySelector('#w-state').textContent === 'paused');
  const f1 = await d.textContent('#w-time');
  await d.waitForTimeout(700);
  assert(f1 === await d.textContent('#w-time'), 'time frozen while paused');
  await d.click('#w-pause');
  await d.selectOption('#w-speed', '8');
  await d.waitForSelector('#overlay:not([hidden]) .big', { timeout: 120000 });
  const card = await d.textContent('#overlay-card');
  assert(card.includes('reproduced'), 'replay score reproduced: ' + card.slice(0, 200));
  await d.screenshot({ path: `${OUT}/desktop-replay-ended.png` });
  await d.click('#overlay-card button:has-text("Close")');
});

await check('desktop: invalid seed is rejected in the page', async () => {
  await d.fill('#w-seed', '-5');
  await d.click('#w-run');
  const err = await d.textContent('#w-seed-error');
  assert(/whole number/.test(err), 'seed error shown');
  await d.fill('#w-seed', '99999999999');
  await d.click('#w-run');
  assert(/whole number/.test(await d.textContent('#w-seed-error')), 'large seed rejected');
  await d.fill('#w-seed', '');
});

await check('desktop: compare view renders results and charts', async () => {
  await d.click('#tab-compare');
  await d.waitForSelector('#cmp-strip svg circle');
  const dots = await d.locator('#cmp-strip svg circle').count();
  const rows = await d.locator('#compare table').first().locator('tbody tr').count();
  await d.screenshot({ path: `${OUT}/desktop-compare.png`, fullPage: true });
  assert(rows === 4 && dots >= 800, `rows ${rows} dots ${dots}`);
  return `${rows} policies, ${dots} episode dots`;
});

await check('desktop: no page errors', async () => { assert(d.errors.length === 0, d.errors.join(' | ')); });

// ---------------------------------------------------------------- disconnect cleanup
await check('disconnect: closing the page frees the server session', async () => {
  const before = (await stats()).sessions;
  await d.context().close();
  for (let i = 0; i < 20; i++) {
    if ((await stats()).sessions < before) return `sessions ${before} -> ${(await stats()).sessions}`;
    await new Promise(r => setTimeout(r, 250));
  }
  throw new Error('session count did not drop');
});

// ---------------------------------------------------------------- mobile (touch)
const m = await page({ ...devices['Pixel 7'] });
await check('mobile: touch controls play the game', async () => {
  assert(await m.isVisible('#touch'), 'touch buttons visible');
  await m.locator('#overlay-card button:has-text("Start game")').tap();
  await m.waitForFunction(() => document.querySelector('#p-lives').textContent === '3');
  const shipX = () => m.evaluate(() => window.grsDebug().snap?.p?.[0]);
  const x0 = await shipX();
  // Hold "right" with a real touch pointer (pointerdown ... pointerup).
  const right = m.locator('.tbtn[data-k="right"]');
  await right.dispatchEvent('pointerdown', { pointerId: 7, pointerType: 'touch', isPrimary: true });
  await m.waitForTimeout(500);
  await right.dispatchEvent('pointerup', { pointerId: 7, pointerType: 'touch', isPrimary: true });
  const x1 = await shipX();
  assert(x1 > x0 + 20, `ship should move right while held: ${x0} -> ${x1}`);
  await m.locator('.tbtn.fire').tap();
  await m.waitForFunction(() => !!window.grsDebug().snap?.b, null, { timeout: 3000 });
  await m.screenshot({ path: `${OUT}/mobile-play.png` });
  return `ship x ${x0} -> ${x1}, shot fired by tap`;
});
await check('mobile: watch and compare are usable', async () => {
  await m.locator('#tab-watch').tap();
  await m.selectOption('#w-policy', 'ppo');
  await m.locator('#w-run').tap();
  await m.waitForFunction(() => /NEW EPISODE/.test(document.querySelector('#mode-banner').textContent));
  await m.waitForTimeout(1000);
  await m.screenshot({ path: `${OUT}/mobile-watch.png` });
  await m.locator('#tab-compare').tap();
  await m.waitForSelector('#cmp-strip svg');
  await m.screenshot({ path: `${OUT}/mobile-compare.png`, fullPage: true });
  const overflow = await m.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
  assert(!overflow, 'no horizontal page overflow');
});
await check('mobile: no page errors', async () => { assert(m.errors.length === 0, m.errors.join(' | ')); });
await m.context().close();

// ---------------------------------------------------------------- busy state
if (BUSY) {
  await check('busy: second agent run is refused with a clear message (GRS_MAX_AGENT_RUNS=1)', async () => {
    const a = await page(), b = await page();
    for (const p of [a, b]) { await p.click('#tab-watch'); await p.selectOption('#w-speed', '0.5'); }
    await a.click('#w-run');
    await a.waitForFunction(() => /NEW EPISODE/.test(document.querySelector('#mode-banner').textContent));
    await b.click('#w-run');
    await b.waitForFunction(() => /Busy/.test(document.querySelector('#w-status').textContent));
    await b.screenshot({ path: `${OUT}/busy.png` });
    const msg = await b.textContent('#w-status');
    await a.click('#w-stop');
    await b.waitForTimeout(300);
    await b.click('#w-run');
    await b.waitForFunction(() => /NEW EPISODE/.test(document.querySelector('#mode-banner').textContent));
    await a.context().close(); await b.context().close();
    return msg;
  });
}

await browser.close();
const failed = results.filter(r => !r.ok).length;
console.log(`\n${results.length - failed}/${results.length} checks passed`);
process.exit(failed ? 1 : 0);
