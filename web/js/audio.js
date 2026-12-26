// Original sound effects via Web Audio. Off by default: nothing loads or plays until the user turns
// sound on (a user gesture), so there is never autoplaying audio.
const A = 'assets/audio/';
const FILES = {
  start: 'Galaxian_Start.wav', bgm: 'Galaxian_Background.ogg', fire: 'playerFire.wav', kill: 'enemyDeath.ogg',
  killFlag: 'highscoredeath.ogg', dive: 'enemyFalling.ogg', death: 'deathSound.ogg',
};
// Volumes follow MusicPlayer.java: start/bgm at 0.1, effects at full volume.
const VOL = { start: 0.1, bgm: 0.1, fire: 0.5, kill: 0.6, killFlag: 0.6, dive: 0.35, death: 0.7 };

export class Sound {
  constructor() {
    this.on = false;
    this.ctx = null;
    this.buf = {};
    this.failed = [];
    this.bgmNode = null;
    this.diveNode = null;
    this.loading = null;
    this.wantBgm = false;
  }

  async enable() {
    if (!this.ctx) {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) throw new Error('Web Audio is not supported in this browser');
      this.ctx = new AC();
      this.loading = Promise.all(Object.entries(FILES).map(async ([k, f]) => {
        try {
          const r = await fetch(A + f);
          if (!r.ok) throw new Error(r.status);
          this.buf[k] = await this.ctx.decodeAudioData(await r.arrayBuffer());
        } catch (e) {
          this.failed.push(f); // e.g. Ogg Vorbis on older Safari: that cue stays silent
        }
      }));
    }
    if (this.ctx.state === 'suspended') await this.ctx.resume();
    await this.loading;
    this.on = true;
    if (this.wantBgm) this.startBgm();
  }

  disable() {
    this.on = false;
    this.stopBgm();
    if (this.ctx && this.ctx.state === 'running') this.ctx.suspend();
  }

  play(k) {
    if (!this.on || !this.buf[k]) return null;
    const src = this.ctx.createBufferSource();
    src.buffer = this.buf[k];
    const gain = this.ctx.createGain();
    gain.gain.value = VOL[k] ?? 0.5;
    src.connect(gain).connect(this.ctx.destination);
    src.start();
    return src;
  }

  /** Cues from the server: FIRE, KILL, KILL_FLAG, DIVE, DEATH, LEVEL, GAMEOVER. */
  cue(c) {
    switch (c) {
      case 'FIRE': this.play('fire'); break;
      case 'KILL': this.play('kill'); break;
      case 'KILL_FLAG': this.play('killFlag'); break;
      case 'DIVE':
        // MusicPlayer.playEnemyFallingMusic stops the previous dive sound first.
        if (this.diveNode) try { this.diveNode.stop(); } catch (e) { /* already ended */ }
        this.diveNode = this.play('dive');
        break;
      case 'DEATH': this.play('death'); break;
      case 'GAMEOVER': this.stopBgm(); break;
    }
  }

  gameStarted() {
    this.wantBgm = true;
    this.play('start');
    this.startBgm();
  }

  gameStopped() {
    this.wantBgm = false;
    this.stopBgm();
  }

  startBgm() {
    if (!this.on || this.bgmNode || !this.buf.bgm) return;
    this.bgmNode = this.play('bgm');
    if (this.bgmNode) this.bgmNode.loop = true;
  }

  stopBgm() {
    if (this.bgmNode) try { this.bgmNode.stop(); } catch (e) { /* ignore */ }
    this.bgmNode = null;
  }
}
