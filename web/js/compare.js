// Compare view: recorded held-out evaluation results (release/results.json via api/results).
const ORDER = ['ppo', 'scripted', 'random', 'noop'];
const COLOR = { ppo: '#ffd23f', scripted: '#4fc3f7', random: '#ce93d8', noop: '#8d93ab' };
const NS = 'http://www.w3.org/2000/svg';

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const n0 = x => x == null ? '–' : Math.round(x).toLocaleString('en');
const n1 = x => x == null ? '–' : x.toFixed(1);
const pct = x => x == null ? '–' : Math.round(x * 100) + '%';
const sw = p => `<span class="swatch ${p}"></span>`;

export function renderCompare(root, R) {
  if (!R || !R.available) {
    root.innerHTML = `<div class="callout warn">No evaluation results are bundled with this server.</div>`;
    return;
  }
  const P = R.policies;
  const pol = ORDER.filter(p => P[p]);
  const ppo = P.ppo, sc = P.scripted;
  const dS = R.paired_score_differences?.ppo_minus_scripted;
  const dR = R.paired_score_differences?.ppo_minus_random;
  const beatsScripted = dS && dS.ci95[0] > 0;
  const beatsRandom = dR && dR.ci95[0] > 0;
  const ck = R.checkpoint;

  let verdict;
  if (beatsScripted) verdict = `The trained PPO policy scored higher than the scripted baseline on the held-out seeds (paired mean difference ${n0(dS.mean_difference)}, 95% CI ${n0(dS.ci95[0])} to ${n0(dS.ci95[1])}).`;
  else if (beatsRandom) verdict = `The trained PPO policy clearly beats random play (paired mean difference ${n0(dR.mean_difference)}, 95% CI ${n0(dR.ci95[0])} to ${n0(dR.ci95[1])}) but <strong>does not beat the hand-written scripted baseline</strong> (difference ${n0(dS.mean_difference)}, 95% CI ${n0(dS.ci95[0])} to ${n0(dS.ci95[1])}).`;
  else verdict = `The trained PPO policy did <strong>not</strong> reliably beat the random baseline on the held-out seeds. Training was not successful by the protocol's measure.`;

  root.innerHTML = `
  <p class="lede">Every policy played the same ${R.policies.ppo?.episodes ?? ''} held-out seeds (${esc(R.held_out_seeds)}), which were never used for training or checkpoint selection. Each episode runs up to ${n0(R.episode_limit_seconds / 60)} minutes of game time. Each policy chose an action every ${R.frame_skip} frames.</p>
  <div class="callout ${beatsScripted ? '' : 'warn'}"><strong>Result.</strong> ${verdict}</div>

  <h2>Game score</h2>
  <div class="tablewrap"><table>
    <thead><tr><th>Policy</th><th>Mean [95% CI]</th><th>Median</th><th>p10–p90</th><th>Best</th></tr></thead>
    <tbody>${pol.map(p => { const s = P[p].score; return `<tr><td>${sw(p)}${esc(P[p].label)}${P[p].trained ? ' <span class="badge trained">trained</span>' : ''}</td>
      <td>${n0(s.mean)} <span class="hint">[${n0(s.ci95[0])}–${n0(s.ci95[1])}]</span></td><td>${n0(s.median)}</td><td>${n0(s.p10)}–${n0(s.p90)}</td><td>${n0(s.max)}</td></tr>`; }).join('')}</tbody>
  </table></div>
  <figure>
    <div id="cmp-strip"></div>
    <figcaption class="hint">Each dot is one held-out episode. The bar marks the median and the shaded band the 25th–75th percentiles.</figcaption>
  </figure>

  <h2>Paired differences (same seed)</h2>
  <div class="tablewrap"><table>
    <thead><tr><th>Comparison</th><th>Mean difference [95% CI]</th><th>Median</th><th>PPO higher / tie / lower</th></tr></thead>
    <tbody>${Object.entries(R.paired_score_differences || {}).map(([k, d]) => `<tr><td>${esc(k.replace('ppo_minus_', 'PPO − '))}</td>
      <td>${n0(d.mean_difference)} <span class="hint">[${n0(d.ci95[0])}–${n0(d.ci95[1])}]</span></td><td>${n0(d.median_difference)}</td><td>${d.wins} / ${d.ties} / ${d.losses}</td></tr>`).join('')}</tbody>
  </table></div>

  <h2>Survival and game events (means per episode)</h2>
  <div class="tablewrap"><table>
    <thead><tr><th>Policy</th><th>Survived</th><th>Full 5 min</th><th>Lives lost</th><th>Kills</th><th>Diving kills</th><th>Flagships</th><th>Accuracy</th><th>Levels cleared</th><th>Idle</th></tr></thead>
    <tbody>${pol.map(p => { const s = P[p].survival, e = P[p].events; return `<tr><td>${sw(p)}${esc(P[p].label)}</td>
      <td>${n0(s.mean_seconds)} s</td><td>${s.survived_full_episode}/${P[p].episodes}</td><td>${n1(s.mean_lives_lost)}</td><td>${n1(e.kills)}</td>
      <td>${n1(e.diving_kills)}</td><td>${n1(e.kills_flagship)}</td><td>${pct(e.accuracy_pooled)}</td><td>${n1(e.levels_cleared)}</td><td>${pct(e.idle_fraction)}</td></tr>`; }).join('')}</tbody>
  </table></div>
  <p class="hint">"Survived" is game time until the last life was lost, capped at 5 minutes. Survival alone is not success: in the original rules a ship that never leaves the spawn point is rarely hit, as the do-nothing reference shows. It scores nothing. "Idle" is the share of frames the ship did not move.</p>

  <h2>Training curve (validation seeds only)</h2>
  <figure>
    <div id="cmp-curve"></div>
    <figcaption class="hint">Mean game score on the 20 validation seeds (${R.training_curve?.length ?? 0} checkpoints, greedy actions). The marked checkpoint was chosen by the frozen rule: highest mean validation score. The held-out seeds played no part in this choice.</figcaption>
  </figure>

  <h2>What the agents see, do and are rewarded for</h2>
  <dl class="defs">
    <dt>Observation (${R.definitions.observation.dim} numbers, version ${R.definitions.observation.version})</dt>
    <dd>${esc(R.definitions.observation.layout)}. This is structured game state, not pixels; no computer vision is involved.</dd>
    <dt>Actions</dt><dd>${R.definitions.actions.map(esc).join(', ')}. Each is held for ${R.frame_skip} frames, so the agent makes 15 decisions per game second. Humans play every frame.</dd>
    <dt>Reward (training only)</dt><dd>${esc(R.definitions.reward.formula)}. There is no survival bonus. The game score above is reported separately and is the primary metric.</dd>
    <dt>Episode end</dt><dd>${esc(R.definitions.termination)}.</dd>
    <dt>Baselines</dt><dd><strong>Scripted:</strong> ${esc(R.definitions.scripted)} <strong>Random:</strong> ${esc(R.definitions.random)} <strong>Do-nothing:</strong> ${esc(R.definitions.noop)}</dd>
  </dl>

  <h2>Limitations</h2>
  <ul>
    <li>A single training configuration (PPO, a 2×128 MLP), trained for ${n0(ck.final_training_timesteps / 1e6 * 10) / 10}M of the ${n0(ck.budget_timesteps / 1e6)}M-step budget on a laptop CPU. The run was resumed once after the machine slept; see the protocol amendments. It was not tuned further.</li>
    <li>One training seed, so run-to-run variance is unknown. The confidence intervals cover episode-to-episode variation only.</li>
    <li>The scripted baseline was written by hand with the development seeds and sees the same observation. It is a strong reference, not a straw man.</li>
    <li>Episodes are capped at 5 minutes of game time, which limits the maximum score.</li>
    <li>The simulation is a port of the original game, checked frame by frame against its source. The browser shows that same simulation, not the original Slick2D renderer.</li>
  </ul>

  <h2>Provenance and downloads</h2>
  <ul class="downloads">
    <li>Checkpoint <code>${esc(ck.file)}</code> (published as <code>release/ppo_checkpoint.zip</code>), ${n0(ck.timesteps)} steps, SHA-256 <code>${esc(ck.sha256.slice(0, 16))}…</code></li>
    <li>Generated ${esc(R.generated)} from commit <code>${esc(R.code_commit)}</code>, protocol v${R.protocol_version}.${R.parity ? ` Exported policy vs PyTorch: ${R.parity.identical}/${R.parity.episodes} episodes identical.` : ''}</li>
    <li><a href="downloads/results.json" download>results.json</a> (this summary)</li>
    <li><a href="downloads/policy.json" download>policy.json</a> (exported network weights)</li>
    <li><a href="downloads/SHA256SUMS" download>SHA256SUMS</a></li>
  </ul>`;

  strip(document.getElementById('cmp-strip'), P, pol);
  curve(document.getElementById('cmp-curve'), R.training_curve || [], ck.timesteps);
}

function el(name, attrs, text) {
  const e = document.createElementNS(NS, name);
  for (const [k, v] of Object.entries(attrs)) e.setAttribute(k, v);
  if (text != null) e.textContent = text;
  return e;
}
function svg(w, h, label) {
  const s = el('svg', { viewBox: `0 0 ${w} ${h}`, class: 'chart', role: 'img', 'aria-label': label });
  return s;
}
function niceMax(v) {
  const p = 10 ** Math.floor(Math.log10(Math.max(1, v)));
  for (const m of [1, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]) if (m * p >= v) return m * p;
  return 10 * p;
}

function strip(host, P, pol) {
  const W = 720, rowH = 54, top = 10, left = 150, right = 20, H = top + rowH * pol.length + 30;
  const max = niceMax(Math.max(...pol.map(p => P[p].score.max)));
  const x = v => left + (W - left - right) * v / max;
  const s = svg(W, H, 'Per-episode held-out scores by policy');
  for (let i = 0; i <= 5; i++) {
    const v = max * i / 5;
    s.appendChild(el('line', { x1: x(v), x2: x(v), y1: top, y2: H - 24, class: 'axis' }));
    s.appendChild(el('text', { x: x(v), y: H - 8, 'text-anchor': 'middle' }, Math.round(v).toLocaleString('en')));
  }
  pol.forEach((p, r) => {
    const cy = top + rowH * r + rowH / 2;
    const sc = P[p].score;
    s.appendChild(el('text', { x: left - 10, y: cy + 4, 'text-anchor': 'end' }, P[p].label));
    s.appendChild(el('rect', { x: x(sc.p25), y: cy - 16, width: Math.max(1, x(sc.p75) - x(sc.p25)), height: 32, fill: COLOR[p], opacity: 0.15 }));
    const scores = P[p].per_episode.score;
    scores.forEach((v, i) => {
      const jitter = (((i * 2654435761) >>> 0) % 1000) / 1000 - 0.5; // deterministic
      const c = el('circle', { cx: x(v), cy: cy + jitter * 26, r: 2.4, fill: COLOR[p], opacity: 0.75 });
      c.appendChild(el('title', {}, `${P[p].label}: seed ${P[p].per_episode.seed[i]}, score ${v}`));
      s.appendChild(c);
    });
    s.appendChild(el('line', { x1: x(sc.median), x2: x(sc.median), y1: cy - 18, y2: cy + 18, stroke: '#fff', 'stroke-width': 2 }));
  });
  host.appendChild(s);
}

function curve(host, rows, selected) {
  if (!rows.length) return;
  const W = 720, H = 260, left = 60, right = 20, top = 14, bottom = 34;
  const xs = rows.map(r => r.timesteps), ys = rows.map(r => r.mean_score);
  const xmax = niceMax(Math.max(...xs)), ymax = niceMax(Math.max(...ys));
  const x = v => left + (W - left - right) * v / xmax;
  const y = v => H - bottom - (H - top - bottom) * v / ymax;
  const s = svg(W, H, 'Validation mean score over training steps');
  for (let i = 0; i <= 4; i++) {
    const v = ymax * i / 4;
    s.appendChild(el('line', { x1: left, x2: W - right, y1: y(v), y2: y(v), class: 'axis' }));
    s.appendChild(el('text', { x: left - 6, y: y(v) + 4, 'text-anchor': 'end' }, Math.round(v).toLocaleString('en')));
  }
  for (let i = 0; i <= 5; i++) {
    const v = xmax * i / 5;
    s.appendChild(el('text', { x: x(v), y: H - 12, 'text-anchor': 'middle' }, (v / 1e6).toFixed(v % 1e6 ? 1 : 0) + 'M'));
  }
  s.appendChild(el('polyline', { points: rows.map(r => `${x(r.timesteps)},${y(r.mean_score)}`).join(' '), fill: 'none', stroke: COLOR.ppo, 'stroke-width': 2 }));
  for (const r of rows) {
    const sel = r.timesteps === selected;
    const c = el('circle', { cx: x(r.timesteps), cy: y(r.mean_score), r: sel ? 6 : 3, fill: sel ? '#fff' : COLOR.ppo });
    c.appendChild(el('title', {}, `${r.timesteps.toLocaleString('en')} steps: mean ${Math.round(r.mean_score)}, lives lost ${r.mean_lives_lost.toFixed(2)}`));
    s.appendChild(c);
    if (sel) s.appendChild(el('text', { x: x(r.timesteps), y: y(r.mean_score) - 10, 'text-anchor': 'middle', fill: '#fff' }, 'selected'));
  }
  host.appendChild(s);
}
