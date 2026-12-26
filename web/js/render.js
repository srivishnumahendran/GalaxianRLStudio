// Canvas renderer for simulation snapshots, using the original Team 38 sprites.
// Layout and sprite choices follow src/galaxian/util/renderer/*.java (world 800 x 1100).

const W = 800, H = 1100;
const IMG = 'assets/images/';
const ENEMY_SPRITES = ['BlueEnemy', 'PurpleEnemy', 'RedEnemy', 'FlagShip'];
const BONUS_SPRITE = { 150: 'GalaxianArcTitle11', 200: 'GalaxianArcTitle10', 300: 'GalaxianArcTitle14', 800: 'GalaxianArcTitle12' };

function names() {
  const n = ['player0', 'player1', 'playerBullet', 'EnemyBullet', 'Level', 'LevelFlag', 'Lives', 'LiveFlag', 'paused'];
  for (const e of ENEMY_SPRITES) for (let i = 0; i < 3; i++) n.push(e + i);
  for (let i = 0; i < 4; i++) n.push('EnemyExplosion' + i, 'PlayerExplosion' + i);
  for (let i = 0; i < 10; i++) n.push(String(i));
  n.push(...Object.values(BONUS_SPRITE));
  return n;
}
// File names exactly as on disk (the original code used other capitalisations).
const FILE = { Points: 'Points.png', highScore: 'highScore.PNG' };

export class Renderer {
  constructor(canvas) {
    this.c = canvas;
    this.g = canvas.getContext('2d');
    this.g.imageSmoothingEnabled = false;
    this.img = {};
    this.stars = [];
    // Background(70): 70 stars, random positions and stages, falling 2 px per frame.
    for (let i = 0; i < 70; i++) {
      this.stars.push({ x: Math.random() * W | 0, y: Math.random() * H | 0, st: Math.random() * 7 | 0, t: 0 });
    }
    this.lastT = 0;
    this.highScore = 0;
  }

  load() {
    const all = names().map(n => [n, n + '.png']).concat(Object.entries(FILE));
    return Promise.all(all.map(([key, file]) => new Promise((resolve, reject) => {
      const im = new Image();
      im.onload = () => { this.img[key] = im; resolve(); };
      im.onerror = () => reject(new Error('could not load ' + file));
      im.src = IMG + file;
    })));
  }

  centered(key, x, y, rotDeg) {
    const im = this.img[key];
    if (!im) return;
    const g = this.g;
    if (rotDeg) {
      g.save();
      g.translate(x, y);
      g.rotate(rotDeg * Math.PI / 180);
      g.drawImage(im, -im.width / 2, -im.height / 2);
      g.restore();
    } else {
      g.drawImage(im, Math.round(x - im.width / 2), Math.round(y - im.height / 2));
    }
  }

  stars_(now) {
    const g = this.g;
    const dt = this.lastT ? Math.min(100, now - this.lastT) : 16.7;
    this.lastT = now;
    g.strokeStyle = '#fff';
    g.lineWidth = 1;
    for (const s of this.stars) {
      s.y += 2 * dt / 16.7;
      if (s.y > H) s.y = 0;
      s.t += dt;
      if (s.t > 100) { s.t = 0; s.st = (s.st + 1) % 7; }
      if (s.st < 6) {
        const size = [0.5, 1, 1.5, 2, 2.5, 3][s.st];
        g.strokeRect(s.x, s.y, size, size);
      }
    }
  }

  digits(n, x, y) {
    const str = String(Math.max(0, n | 0));
    for (let i = 0; i < str.length; i++) {
      const im = this.img[str[i]];
      if (im) this.g.drawImage(im, x + 20 * i, y);
    }
  }

  hud(s) {
    const g = this.g;
    const d = (k, x, y) => { const im = this.img[k]; if (im) g.drawImage(im, x, y); };
    d('Level', 500, 1050);
    for (let i = 0; i < Math.min(s.lv, 8); i++) d('LevelFlag', 630 + 20 * i, 1043);
    d('Lives', 50, 1050);
    for (let i = 0; i < s.l - 1; i++) d('LiveFlag', 180 + 30 * i, 1043);
    d('Points', 50, 50);
    this.digits(s.s, 160, 50);
    d('highScore', 400, 50);
    this.highScore = Math.max(this.highScore, s.s);
    this.digits(this.highScore, 650, 50);
  }

  /** Draws one frame. opts: {paused, insight} where insight = {threats:[...], probs, action} */
  draw(s, now, opts = {}) {
    const g = this.g;
    g.fillStyle = '#000';
    g.fillRect(0, 0, W, H);
    this.stars_(now);
    if (!s) return;
    this.hud(s);
    for (const fx of s.fx) {
      const [kind, x, y, age, value] = fx;
      if (kind === 0) this.centered('EnemyExplosion' + Math.min(3, age >> 2), x, y);
      else if (kind === 1) this.centered('PlayerExplosion' + Math.min(3, age >> 2), x, y);
      else if (kind === 2 && BONUS_SPRITE[value]) this.centered(BONUS_SPRITE[value], x, y);
    }
    for (const e of s.e) {
      const [, type, x, y, rot, img] = e;
      this.centered(ENEMY_SPRITES[type] + img, x, y, rot);
    }
    for (const b of s.eb) this.centered('EnemyBullet', b[0], b[1]);
    if (s.p) {
      this.centered(s.p[2] ? 'player1' : 'player0', s.p[0], s.p[1]);
      if (s.b) this.centered('playerBullet', s.b[0], s.b[1]);
    }
    if (opts.insight && s.p) this.insight(s, opts.insight);
    if (opts.paused) this.centered('paused', 400, 750);
  }

  insight(s, ins) {
    const g = this.g;
    g.save();
    g.lineWidth = 2;
    for (const t of ins.threats) {
      g.strokeStyle = t.kind === 'bullet' ? 'rgba(255,107,107,.9)' : 'rgba(255,170,60,.9)';
      g.beginPath();
      g.arc(t.x, t.y, t.kind === 'bullet' ? 14 : 30, 0, Math.PI * 2);
      g.stroke();
      g.setLineDash([6, 6]);
      g.beginPath();
      g.moveTo(t.x, t.y);
      g.lineTo(s.p[0], s.p[1] - 30);
      g.stroke();
      g.setLineDash([]);
    }
    // Chosen action as an arrow above the ship.
    if (ins.action >= 0) {
      const dir = [0, -1, 1, 0, -1, 1][ins.action];
      const fire = ins.action >= 3;
      const x = s.p[0], y = s.p[1] - 62;
      g.fillStyle = 'rgba(255,210,63,.95)';
      if (dir) {
        g.beginPath();
        g.moveTo(x + dir * 26, y);
        g.lineTo(x + dir * 10, y - 9);
        g.lineTo(x + dir * 10, y + 9);
        g.fill();
      }
      if (fire) g.fillRect(x - 2, y - 14, 4, 12);
      if (!dir && !fire) { g.beginPath(); g.arc(x, y, 4, 0, Math.PI * 2); g.fill(); }
    }
    g.restore();
  }
}

/**
 * Threats near the ship, computed in the browser from the visible state (for the overlay only;
 * the policy itself receives the observation vector, not this list).
 */
export function threats(s, n = 3) {
  if (!s || !s.p) return [];
  const px = s.p[0], py = s.p[1];
  const list = [];
  for (const b of s.eb) {
    if (b[1] < py + 20 && b[1] > py - 600) list.push({ kind: 'bullet', x: b[0], y: b[1], d: Math.hypot(b[0] - px, (b[1] - py) * 0.6) });
  }
  for (const e of s.e) {
    if (e[6] && e[3] < py + 30 && e[3] > py - 700) list.push({ kind: 'diver', x: e[2], y: e[3], d: Math.hypot(e[2] - px, (e[3] - py) * 0.6) });
  }
  list.sort((a, b) => a.d - b.d);
  return list.slice(0, n);
}
