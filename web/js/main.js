import { Renderer, threats } from './render.js';
import { Sound } from './audio.js';
import { Connection } from './net.js';
import { renderCompare } from './compare.js';

const $ = id => document.getElementById(id);
const ACTIONS = ['NOOP', 'LEFT', 'RIGHT', 'FIRE', 'LEFT+FIRE', 'RIGHT+FIRE'];
const BEST_KEY = 'grs.best.v1';

const state = {
  view: 'play',
  info: null,
  results: null,
  game: null,        // {mode, policy, trained, seed, replay, recorded, maxFrames}
  snap: null,
  paused: false,
  pausedReason: null,
  ended: false,
  probs: null,
  action: -1,
  keys: new Set(),
  touch: new Set(),
  mask: 0,
  seq: 0,
  pending: null,     // button awaiting a server reply
  connected: false,
};

const renderer = new Renderer($('game'));
const sound = new Sound();
const conn = new Connection(onMessage, onConn);

// ------------------------------------------------------------------ tabs

const VIEWS = ['play', 'watch', 'compare', 'about'];
function showView(v, focus) {
  state.view = v;
  for (const k of VIEWS) {
    const tab = $('tab-' + k);
    const on = k === v;
    tab.setAttribute('aria-selected', String(on));
    tab.tabIndex = on ? 0 : -1;
    $('view-' + k).hidden = !on;
    if (on && focus) tab.focus();
  }
  document.querySelector('main').classList.toggle('wide', v === 'compare' || v === 'about');
  if (v === 'compare') loadResults();
  if (history.replaceState) history.replaceState(null, '', '#' + v);
  // Leaving a mode stops its game, so a hidden game never keeps running.
  if (state.game && ((v === 'play' && state.game.mode !== 'play') || (v === 'watch' && state.game.mode === 'play'))) {
    stopGame();
  }
  if ((v === 'compare' || v === 'about') && state.game && !state.ended && !state.paused) send({ t: 'pause' });
  updateTouch();
  updateOverlay();
}
for (const k of VIEWS) {
  $('tab-' + k).addEventListener('click', () => showView(k));
  $('tab-' + k).addEventListener('keydown', e => {
    const i = VIEWS.indexOf(k);
    if (e.key === 'ArrowRight') showView(VIEWS[(i + 1) % VIEWS.length], true);
    if (e.key === 'ArrowLeft') showView(VIEWS[(i + VIEWS.length - 1) % VIEWS.length], true);
  });
}

// ------------------------------------------------------------------ connection

function onConn(st, detail, extra) {
  const el = $('conn');
  const txt = $('conn-text');
  el.classList.toggle('ok', st === 'open');
  el.classList.toggle('bad', st === 'closed' || st === 'failed' || st === 'retrying');
  state.connected = st === 'open';
  const old = el.querySelector('button');
  if (old) old.remove();
  if (st === 'open') txt.textContent = 'Connected';
  else if (st === 'connecting') txt.textContent = 'Connecting…';
  else if (st === 'retrying') txt.textContent = `Disconnected (${detail}); retrying in ${Math.round(extra / 1000)} s`;
  else {
    txt.textContent = `Disconnected: ${detail}`;
    const b = document.createElement('button');
    b.className = 'btn small';
    b.textContent = 'Reconnect';
    b.addEventListener('click', () => conn.connect());
    el.appendChild(b);
  }
  if (st !== 'open' && state.game) {
    // The server discards the game with the connection; say so instead of freezing silently.
    const was = state.game;
    clearGame();
    const msg = 'The connection dropped, so the game ended. Games are temporary and are not kept after a disconnect.';
    setStatus(was.mode === 'play' ? 'p' : 'w', msg, true);
    showCard(`<h2>Connection lost</h2><p>${msg}</p>`, []);
  }
  clearPending();
  refreshButtons();
}

function send(m) {
  if (!conn.send(m)) {
    setStatus(state.view === 'watch' ? 'w' : 'p', 'Not connected to the server. Waiting for the connection…', true);
    return false;
  }
  return true;
}

function onMessage(m) {
  switch (m.t) {
    case 'hello': break;
    case 'pong': break;
    case 'started': onStarted(m); break;
    case 'frame': onFrame(m); break;
    case 'status': onStatus(m); break;
    case 'ended': onEnded(m); break;
    case 'error': onError(m); break;
  }
}

// ------------------------------------------------------------------ game lifecycle

function onStarted(m) {
  clearPending();
  state.game = { mode: m.mode, policy: m.policy, trained: m.trained, seed: m.seed, replay: m.replay,
    recorded: m.recorded, recordedScore: m.recordedScore, maxFrames: m.maxFrames, frameSkip: m.frameSkip };
  state.snap = null;
  state.paused = false;
  state.ended = false;
  state.probs = null;
  state.action = -1;
  state.seq = 0;
  state.mask = -1;
  renderer.highScore = m.mode === 'play' ? best() : 0;
  hideCard();
  sound.gameStarted();
  if (m.mode === 'play') {
    setStatus('p', 'Playing. Good luck!');
    pushInput();
  } else {
    const p = policyInfo(m.policy);
    $('w-cur-policy').textContent = p ? p.label : m.policy;
    $('w-cur-seed').textContent = m.seed;
    $('w-speed').value = String(m.speed);
    setStatus('w', m.mode === 'replay'
      ? `Saved replay recorded ${m.recorded}. The simulation re-runs it from seed ${m.seed} and the recorded actions.`
      : `New episode: ${p ? p.label : m.policy} is choosing actions now, 15 decisions per game second.`);
  }
  updateBanner();
  refreshButtons();
}

function onFrame(m) {
  state.snap = m.s;
  if (m.pi) { state.probs = m.pi; state.action = m.a; }
  for (const c of m.cues) sound.cue(c);
  if (m.diverged && !state.game?.divergedShown) {
    state.game.divergedShown = true;
    setStatus('w', 'Warning: this replay no longer matches the current policy (the policy file changed since recording). The recorded actions are still replayed exactly.', true);
  }
  updateHud();
}

function onStatus(m) {
  clearPending();
  state.paused = m.paused;
  state.pausedReason = m.reason || null;
  let justRestarted = false;
  if (m.mode === 'none') {
    clearGame();
  } else if (!m.ended && (state.ended || state.restarting)) {
    justRestarted = true;
    state.ended = false; // restart
    state.restarting = false;
    hideCard();
    sound.gameStarted();
    setStatus(state.game?.mode === 'play' ? 'p' : 'w', 'Restarted with the same seed.');
    if (state.game?.mode === 'play') { state.mask = -1; pushInput(); }
  }
  if (state.game) {
    const k = state.game.mode === 'play' ? 'p' : 'w';
    if (m.paused) setStatus(k, m.reason === 'idle' ? 'Paused automatically after 60 s without input. Press any game key to continue.' : 'Paused.');
    else if (!state.ended && state.snap && !justRestarted) setStatus(k, state.game.mode === 'play' ? 'Playing.' : 'Running.');
  }
  if (m.speed && state.game && state.game.mode !== 'play') $('w-speed').value = String(m.speed);
  refreshButtons();
  updateOverlay();
}

function onEnded(m) {
  state.ended = true;
  sound.gameStopped();
  const met = m.metrics;
  const isPlay = m.mode === 'play';
  let bestNote = '';
  if (isPlay) {
    const prev = best();
    if (met.score > prev) {
      localStorage.setItem(BEST_KEY, String(met.score));
      bestNote = prev > 0 ? `<p class="hint">New best in this browser (previous ${prev}).</p>` : '<p class="hint">Saved as your best in this browser.</p>';
    } else {
      bestNote = `<p class="hint">Your best in this browser: ${prev}.</p>`;
    }
    updateBest();
  }
  const reason = { game_over: 'Game over', time_limit: 'Time limit reached', truncated: 'Episode limit reached (5 min of game time)' }[m.reason] || m.reason;
  const who = isPlay ? '' : `<p class="hint">${esc(policyInfo(m.policy)?.label || m.policy)} · seed ${m.seed}${m.replay ? ' · saved replay' : ' · new episode'}</p>`;
  const acc = met.shots_fired ? Math.round(100 * met.shots_hit / met.shots_fired) + '%' : '–';
  const recorded = state.game?.mode === 'replay' && state.game.recordedScore != null
    ? `<dt>Recorded score</dt><dd>${state.game.recordedScore}${state.game.recordedScore === met.score ? ' ✓ reproduced' : ' ✗ differs'}</dd>` : '';
  showCard(`
    <img class="title" src="assets/images/GalaxianArcTitle0.png" alt="">
    <h2>${esc(reason)}</h2>${who}
    <div class="big">${met.score}</div>
    <dl>
      <dt>Survived</dt><dd>${fmtTime(met.frames)}</dd>
      <dt>Lives lost</dt><dd>${met.lives_lost} of 3</dd>
      <dt>Levels cleared</dt><dd>${met.levels_cleared}</dd>
      <dt>Enemies destroyed</dt><dd>${met.kills}</dd>
      <dt>· blue / purple / red / flagship</dt><dd>${met.kills_blue} / ${met.kills_purple} / ${met.kills_red} / ${met.kills_flagship}</dd>
      <dt>Hit while diving</dt><dd>${met.diving_kills}</dd>
      <dt>Accuracy</dt><dd>${acc} (${met.shots_hit}/${met.shots_fired})</dd>
      ${recorded}
    </dl>${bestNote}`,
    [['Play again (same seed)', () => restartGame(), 'primary'], ['New seed', () => isPlay ? startPlay() : runAgain()], ['Close', hideCard]]);
  setStatus(isPlay ? 'p' : 'w', `${reason}. Score ${met.score}.`);
  refreshButtons();
}

function onError(m) {
  const k = state.view === 'watch' ? 'w' : 'p';
  clearPending();
  if (m.code === 'busy') setStatus(k, 'Busy: ' + m.message, true);
  else setStatus(k, m.message, true);
  refreshButtons();
}

function clearGame() {
  state.game = null;
  state.snap = null;
  state.ended = false;
  state.paused = false;
  state.probs = null;
  sound.gameStopped();
  updateBanner();
  updateHud();
  refreshButtons();
  updateOverlay();
}

function stopGame() {
  if (state.game) send({ t: 'stop' });
  clearGame();
}

function restartGame() {
  hideCard();
  if (state.game && send({ t: 'restart' })) state.restarting = true;
}

// ------------------------------------------------------------------ play

function startPlay() {
  hideCard();
  busy($('p-start'));
  if (!send({ t: 'start', mode: 'play' })) clearPending();
}
$('p-start').addEventListener('click', startPlay);
$('p-pause').addEventListener('click', togglePause);
$('p-restart').addEventListener('click', restartGame);

function togglePause() {
  if (!state.game || state.ended) return;
  send({ t: state.paused ? 'resume' : 'pause' });
}

const KEYMAP = { ArrowLeft: 1, KeyA: 1, ArrowRight: 2, KeyD: 2, Space: 4 };
function computeMask() {
  let m = 0;
  for (const k of state.keys) m |= KEYMAP[k] || 0;
  if (state.touch.has('left')) m |= 1;
  if (state.touch.has('right')) m |= 2;
  if (state.touch.has('fire')) m |= 4;
  return m;
}
function pushInput() {
  if (!state.game || state.game.mode !== 'play') return;
  const m = computeMask();
  if (m === state.mask) return;
  state.mask = m;
  send({ t: 'input', m, q: ++state.seq });
}
function typing(e) {
  const t = e.target;
  return t && (t.tagName === 'INPUT' || t.tagName === 'SELECT' || t.tagName === 'TEXTAREA');
}
window.addEventListener('keydown', e => {
  if (typing(e)) return;
  if (e.code === 'KeyM') { toggleSound(); return; }
  if (state.view !== 'play') {
    if (state.view === 'watch' && (e.code === 'KeyP' || e.code === 'Escape') && state.game) togglePause();
    return;
  }
  if (e.code in KEYMAP) {
    e.preventDefault();
    if (state.game && state.paused && state.pausedReason === 'idle') { state.keys.add(e.code); state.mask = -1; pushInput(); return; }
    state.keys.add(e.code);
    pushInput();
  } else if (e.code === 'KeyP' || e.code === 'Escape') {
    e.preventDefault();
    togglePause();
  } else if (e.code === 'Enter' || e.code === 'NumpadEnter') {
    if (document.activeElement && document.activeElement.tagName === 'BUTTON') return;
    e.preventDefault();
    if (!state.game) startPlay(); else if (state.ended) restartGame();
  }
});
window.addEventListener('keyup', e => {
  if (state.keys.delete(e.code)) pushInput();
});
window.addEventListener('blur', () => { state.keys.clear(); state.touch.clear(); pushInput(); markTouch(); });
document.addEventListener('visibilitychange', () => {
  if (document.hidden && state.game && !state.ended && !state.paused && state.game.mode === 'play') send({ t: 'pause' });
});

// Touch controls: pointer events, several fingers at once.
const pointers = new Map();
for (const b of document.querySelectorAll('.tbtn')) {
  b.addEventListener('pointerdown', e => {
    e.preventDefault();
    try { b.setPointerCapture(e.pointerId); } catch (err) { /* synthetic or already released pointer */ }
    pointers.set(e.pointerId, b.dataset.k);
    syncTouch();
  });
  const up = e => { pointers.delete(e.pointerId); syncTouch(); };
  b.addEventListener('pointerup', up);
  b.addEventListener('pointercancel', up);
  b.addEventListener('lostpointercapture', up);
  b.addEventListener('contextmenu', e => e.preventDefault());
}
function syncTouch() {
  state.touch = new Set(pointers.values());
  markTouch();
  if (state.game && state.paused && state.pausedReason === 'idle' && state.touch.size) state.mask = -1;
  pushInput();
}
function markTouch() {
  for (const b of document.querySelectorAll('.tbtn')) b.classList.toggle('on', state.touch.has(b.dataset.k));
}
function updateTouch() {
  $('touch').classList.toggle('show', state.view === 'play');
}
if (window.matchMedia('(pointer: coarse)').matches || 'ontouchstart' in window) document.body.classList.add('touch-ui');
window.addEventListener('touchstart', () => document.body.classList.add('touch-ui'), { once: true, passive: true });

function best() {
  const v = parseInt(localStorage.getItem(BEST_KEY) || '0', 10);
  return Number.isFinite(v) && v > 0 ? v : 0;
}
function updateBest() {
  const b = best();
  $('p-best').textContent = b ? String(b) : '–';
}

// ------------------------------------------------------------------ watch

function policyInfo(id) {
  return state.info?.policies.find(p => p.id === id);
}

function seedValue() {
  const raw = $('w-seed').value.trim();
  $('w-seed-error').textContent = '';
  if (raw === '') return { ok: true, seed: null };
  if (!/^\d{1,10}$/.test(raw) || Number(raw) > 2147483647) {
    $('w-seed-error').textContent = 'Enter a whole number from 0 to 2147483647, or leave it blank for a random seed.';
    return { ok: false };
  }
  return { ok: true, seed: Number(raw) };
}

function runAgent() {
  hideCard();
  const s = seedValue();
  if (!s.ok) { $('w-seed').focus(); return; }
  const policy = $('w-policy').value;
  const p = policyInfo(policy);
  if (!p || !p.available) { setStatus('w', 'That policy is not available on this server.', true); return; }
  busy($('w-run'));
  setStatus('w', 'Starting…');
  if (!send({ t: 'start', mode: 'agent', policy, seed: s.seed, speed: Number($('w-speed').value) })) clearPending();
}
function runAgain() {
  if (state.game?.mode === 'replay') { hideCard(); return; }
  $('w-seed').value = '';
  runAgent();
}
$('w-run').addEventListener('click', runAgent);
$('w-seed').addEventListener('keydown', e => { if (e.key === 'Enter') runAgent(); });
$('w-pause').addEventListener('click', togglePause);
$('w-restart').addEventListener('click', restartGame);
$('w-stop').addEventListener('click', () => { stopGame(); setStatus('w', 'Stopped.'); });
$('w-speed').addEventListener('change', () => {
  if (state.game && state.game.mode !== 'play' && !state.ended) send({ t: 'speed', v: Number($('w-speed').value) });
});
$('w-policy').addEventListener('change', policyNote);
$('w-insight').addEventListener('change', () => { $('insight').hidden = !$('w-insight').checked || !state.game || state.game.mode === 'play'; });

function policyNote() {
  const p = policyInfo($('w-policy').value);
  $('w-policy-note').innerHTML = p
    ? `${p.trained ? '<span class="badge trained">Trained RL</span>' : '<span class="badge baseline">Not trained</span>'} ${esc(p.note || '')}`
    : '';
}

function startReplay(id, btn) {
  hideCard();
  busy(btn);
  setStatus('w', 'Loading replay…');
  if (!send({ t: 'start', mode: 'replay', id, speed: Number($('w-speed').value) })) clearPending();
}

function fillWatch() {
  const sel = $('w-policy');
  sel.innerHTML = '';
  for (const p of state.info.policies) {
    const o = document.createElement('option');
    o.value = p.id;
    o.textContent = p.label + (p.trained ? '  [trained RL]' : '  [baseline]') + (p.available ? '' : ' (unavailable)');
    o.disabled = !p.available;
    sel.appendChild(o);
  }
  const firstOk = state.info.policies.find(p => p.available);
  if (firstOk) sel.value = firstOk.id;
  policyNote();
  const ul = $('w-replays');
  ul.innerHTML = '';
  if (!state.info.replays.length) {
    ul.innerHTML = '<li class="hint">No saved replays are bundled with this server.</li>';
  }
  for (const r of state.info.replays) {
    const li = document.createElement('li');
    const p = policyInfo(r.policy);
    li.innerHTML = `<div class="meta">${p?.trained ? '<span class="badge trained">Trained RL</span> ' : '<span class="badge baseline">Baseline</span> '}${esc(r.label)}
      <small>seed ${r.seed} · score ${r.score} · ${fmtTime(r.frames)} · recorded ${esc(r.recorded)}</small></div>`;
    const b = document.createElement('button');
    b.className = 'btn small';
    b.textContent = 'Play replay';
    b.setAttribute('aria-label', `Play saved replay: ${r.label}, seed ${r.seed}`);
    b.addEventListener('click', () => startReplay(r.id, b));
    li.appendChild(b);
    ul.appendChild(li);
  }
}

function renderBars() {
  const box = $('insight');
  const show = $('w-insight').checked && state.game && state.game.mode !== 'play' && state.probs;
  box.hidden = !show;
  if (!show) return;
  const src = { ppo: 'softmax of the trained network', random: 'uniform: random choice', scripted: 'rule-based: one action', noop: 'always NOOP' };
  $('insight-src').textContent = '(' + (src[state.game.policy] || '') + ')';
  const bars = $('bars');
  if (!bars.children.length) {
    for (const a of ACTIONS) {
      bars.insertAdjacentHTML('beforeend', `<span class="name">${a}</span><span class="bar"><span></span></span><span class="pct"></span>`);
    }
  }
  const kids = bars.children;
  for (let i = 0; i < 6; i++) {
    const name = kids[i * 3], bar = kids[i * 3 + 1].firstChild, pct = kids[i * 3 + 2];
    const p = state.probs[i] || 0;
    name.className = 'name' + (i === state.action ? ' chosen' : '');
    bar.style.width = (p * 100).toFixed(1) + '%';
    pct.textContent = Math.round(p * 100) + '%';
  }
}

// ------------------------------------------------------------------ HUD / banner / overlay

function updateHud() {
  const s = state.snap;
  const g = state.game;
  if (!g || g.mode === 'play') {
    $('p-score').textContent = s ? s.s : 0;
    $('p-lives').textContent = s ? s.l : '–';
    $('p-level').textContent = s ? s.lv : '–';
  }
  if (!g || g.mode !== 'play') {
    $('w-score').textContent = s ? s.s : 0;
    $('w-lives').textContent = s ? s.l : '–';
    $('w-time').textContent = s ? fmtTime(s.f) : '–';
    $('w-state').textContent = !g ? 'idle' : state.ended ? 'finished' : state.paused ? 'paused' : 'running';
    if (!g) { $('w-cur-policy').textContent = '–'; $('w-cur-seed').textContent = '–'; }
  }
}

function updateBanner() {
  const b = $('mode-banner');
  const g = state.game;
  if (!g) { b.hidden = true; b.textContent = ''; return; }
  b.hidden = false;
  const p = policyInfo(g.policy);
  const label = p ? p.label : g.policy;
  if (g.mode === 'play') { b.className = 'mode-banner play'; b.textContent = `You are playing · seed ${g.seed}`; }
  else if (g.mode === 'agent') { b.className = 'mode-banner live'; b.textContent = `NEW EPISODE, running now · ${label}${g.trained ? ' (trained RL)' : ' (not trained)'} · seed ${g.seed}`; }
  else { b.className = 'mode-banner replay'; b.textContent = `SAVED REPLAY · ${label}${g.trained ? ' (trained RL)' : ' (not trained)'} · seed ${g.seed} · recorded ${g.recorded}`; }
}

let cardButtons = [];
function showCard(html, buttons) {
  const card = $('overlay-card');
  card.innerHTML = html;
  cardButtons = buttons;
  if (buttons.length) {
    const row = document.createElement('div');
    row.className = 'row';
    for (const [text, fn, cls] of buttons) {
      const b = document.createElement('button');
      b.className = 'btn' + (cls ? ' ' + cls : '');
      b.textContent = text;
      b.addEventListener('click', fn);
      row.appendChild(b);
    }
    card.appendChild(row);
  }
  $('overlay').hidden = false;
  const first = card.querySelector('button');
  if (first && (state.view === 'play' || state.view === 'watch')) first.focus({ preventScroll: true });
}
function hideCard() {
  $('overlay').hidden = true;
  cardButtons = [];
  updateOverlay();
}
function updateOverlay() {
  if (!$('overlay').hidden && cardButtons.length) return;
  if (!state.game && (state.view === 'play' || state.view === 'watch')) {
    if (state.view === 'play') {
      showCard(`<img class="title" src="assets/images/GalaxianArcTitle0.png" alt="Galaxian">
        <p>Destroy the convoy. Enemies hit while diving score double. Flagships hit while diving score a bonus.</p>
        <p class="hint">Keyboard: ←/→ or A/D to move, Space to fire, P to pause. On touch screens, use the buttons below.</p>`,
        [['Start game', startPlay, 'primary']]);
    } else {
      showCard(`<h2>Watch an agent</h2><p>Pick a policy and run a new episode, or open a saved replay. The panel shows which you are watching.</p>`, []);
      $('overlay').hidden = false;
    }
    return;
  }
  if (state.game && !state.ended) $('overlay').hidden = true;
}

// ------------------------------------------------------------------ buttons

function busy(btn) {
  clearPending();
  state.pending = btn;
  btn.classList.add('busy');
  btn.disabled = true;
  btn.setAttribute('aria-busy', 'true');
  setTimeout(() => { if (state.pending === btn) { clearPending(); refreshButtons(); } }, 8000);
}
function clearPending() {
  if (state.pending) {
    state.pending.classList.remove('busy');
    state.pending.removeAttribute('aria-busy');
    state.pending = null;
  }
}
function refreshButtons() {
  const g = state.game;
  const on = state.connected;
  const playing = g && g.mode === 'play';
  const watching = g && g.mode !== 'play';
  $('p-start').disabled = !on || state.pending === $('p-start');
  $('p-start').textContent = playing ? 'New game' : 'Start game';
  $('p-pause').disabled = !on || !playing || state.ended;
  $('p-pause').textContent = playing && state.paused ? 'Resume' : 'Pause';
  $('p-restart').disabled = !on || !playing;
  $('w-run').disabled = !on || !state.info || state.pending === $('w-run');
  $('w-pause').disabled = !on || !watching || state.ended;
  $('w-pause').textContent = watching && state.paused ? 'Resume' : 'Pause';
  $('w-restart').disabled = !on || !watching;
  $('w-stop').disabled = !on || !watching;
  for (const b of document.querySelectorAll('#w-replays button')) if (b !== state.pending) b.disabled = !on;
  updateHud();
}

function setStatus(k, text, err) {
  const el = $(k + '-status');
  el.textContent = text;
  el.classList.toggle('err', !!err);
}

// ------------------------------------------------------------------ sound toggle

const soundBtn = document.createElement('button');
soundBtn.className = 'btn small';
soundBtn.id = 'sound';
soundBtn.setAttribute('aria-pressed', 'false');
soundBtn.textContent = '🔇 Sound off';
document.querySelector('.top').insertBefore(soundBtn, $('conn'));
soundBtn.addEventListener('click', toggleSound);
async function toggleSound() {
  if (sound.on) {
    sound.disable();
  } else {
    soundBtn.classList.add('busy');
    try {
      await sound.enable();
      if (state.game && !state.ended) sound.startBgm();
    } catch (e) {
      setStatus(state.view === 'watch' ? 'w' : 'p', 'Sound is unavailable: ' + e.message, true);
    }
    soundBtn.classList.remove('busy');
    if (sound.failed.length) soundBtn.title = 'Not supported by this browser: ' + sound.failed.join(', ');
  }
  soundBtn.setAttribute('aria-pressed', String(sound.on));
  soundBtn.textContent = sound.on ? '🔊 Sound on' : '🔇 Sound off';
}

// ------------------------------------------------------------------ results

let resultsLoading = null;
function loadResults() {
  if (state.results || resultsLoading) return;
  resultsLoading = fetch('api/results').then(r => {
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
  }).then(res => {
    state.results = res;
    renderCompare($('compare'), res);
  }).catch(e => {
    $('compare').innerHTML = `<p class="status err">Could not load results (${esc(e.message)}).</p>`;
    const b = document.createElement('button');
    b.className = 'btn';
    b.textContent = 'Try again';
    b.addEventListener('click', () => { resultsLoading = null; $('compare').innerHTML = '<p class="hint">Loading results…</p>'; loadResults(); });
    $('compare').appendChild(b);
  }).finally(() => { if (!state.results) resultsLoading = null; });
}

// ------------------------------------------------------------------ helpers

function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
function fmtTime(frames) {
  const s = Math.floor(frames / 60);
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

// ------------------------------------------------------------------ main loop

// Read-only view of the latest snapshot, used by the browser tests.
window.grsDebug = () => ({ snap: state.snap, mode: state.game?.mode ?? null, ended: state.ended, paused: state.paused });

function loop(now) {
  const g = state.game;
  const visible = state.view === 'play' || state.view === 'watch';
  if (visible) {
    const insightOn = g && g.mode !== 'play' && $('w-insight').checked && state.snap;
    renderer.draw(state.snap, now, {
      paused: state.paused && !state.ended,
      insight: insightOn ? { threats: threats(state.snap), action: state.action } : null,
    });
    renderBars();
  }
  requestAnimationFrame(loop);
}

async function init() {
  updateBest();
  const initial = (location.hash || '#play').slice(1);
  showView(VIEWS.includes(initial) ? initial : 'play');
  conn.connect();
  try {
    await renderer.load();
  } catch (e) {
    setStatus('p', 'Some game images failed to load: ' + e.message, true);
  }
  requestAnimationFrame(loop);
  try {
    const r = await fetch('api/info');
    if (!r.ok) throw new Error('HTTP ' + r.status);
    state.info = await r.json();
    fillWatch();
    $('about-version').textContent = `Version ${state.info.version}`;
  } catch (e) {
    setStatus('w', 'Could not load the list of policies (' + e.message + '). Reload the page to try again.', true);
    $('w-policy').innerHTML = '<option>unavailable</option>';
    $('w-replays').innerHTML = '<li class="hint">unavailable</li>';
  }
  refreshButtons();
}
init();
