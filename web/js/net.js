// WebSocket connection to the server's game session (one per page). Reconnects with backoff; a game
// in progress does not survive a reconnect (sessions are temporary and held in server memory).

export class Connection {
  constructor(onMessage, onState) {
    this.onMessage = onMessage;
    this.onState = onState;
    this.ws = null;
    this.retry = 0;
    this.timer = null;
    this.pinger = null;
    this.closedByServer = null;
    this.manual = false;
  }

  url() {
    const u = new URL('ws', window.location.href);
    u.protocol = u.protocol === 'https:' ? 'wss:' : 'ws:';
    return u.href;
  }

  connect() {
    clearTimeout(this.timer);
    this.manual = false;
    this.onState('connecting');
    let ws;
    try {
      ws = new WebSocket(this.url());
    } catch (e) {
      this.onState('failed', e.message);
      return;
    }
    this.ws = ws;
    ws.onopen = () => {
      this.retry = 0;
      this.onState('open');
      clearInterval(this.pinger);
      // Keeps proxies and the server's idle timeout from closing a quiet connection.
      this.pinger = setInterval(() => this.send({ t: 'ping' }), 15000);
    };
    ws.onmessage = ev => {
      let m;
      try { m = JSON.parse(ev.data); } catch (e) { return; }
      this.onMessage(m);
    };
    ws.onclose = ev => {
      clearInterval(this.pinger);
      if (this.ws !== ws) return;
      this.ws = null;
      const reason = ev.reason || (ev.code === 1006 ? 'connection lost' : 'closed');
      // Policy closes (limits) are not retried automatically: the user decides.
      const fatal = ev.code === 1008 || ev.code === 1013 || reason === 'inactive' || reason === 'session time limit';
      if (this.manual || fatal || this.retry >= 6) {
        this.onState('closed', reason, ev.code);
        return;
      }
      const delay = Math.min(15000, 800 * 2 ** this.retry++);
      this.onState('retrying', reason, delay);
      this.timer = setTimeout(() => this.connect(), delay);
    };
  }

  get open() {
    return this.ws && this.ws.readyState === WebSocket.OPEN;
  }

  send(m) {
    if (!this.open) return false;
    this.ws.send(JSON.stringify(m));
    return true;
  }

  close() {
    this.manual = true;
    clearTimeout(this.timer);
    if (this.ws) this.ws.close(1000, 'bye');
  }
}
