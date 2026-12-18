'use strict';

const http = require('node:http');
const crypto = require('node:crypto');

const PORT = Number(process.env.PORT || 10000);
const MAX_FRAME = 2 * 1024 * 1024;
const MAGIC = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';
const devices = new Map();

function idTag(id) {
  return crypto.createHash('sha256').update(id).digest('hex').slice(0, 10);
}
function log(event, peer, extra = '') {
  process.stdout.write(JSON.stringify({
    at: new Date().toISOString(), event,
    role: peer?.role || 'system', device: peer?.id ? idTag(peer.id) : undefined,
    ...(extra ? { detail: extra.slice(0, 160) } : {})
  }) + '\n');
}
function encodeFrame(opcode, data) {
  const body = Buffer.isBuffer(data) ? data : Buffer.from(data || '');
  let header;
  if (body.length < 126) header = Buffer.from([0x80 | opcode, body.length]);
  else if (body.length <= 0xffff) {
    header = Buffer.alloc(4); header[0] = 0x80 | opcode; header[1] = 126; header.writeUInt16BE(body.length, 2);
  } else {
    header = Buffer.alloc(10); header[0] = 0x80 | opcode; header[1] = 127; header.writeBigUInt64BE(BigInt(body.length), 2);
  }
  return Buffer.concat([header, body]);
}
function sendText(peer, text) {
  if (peer && !peer.closed && !peer.socket.destroyed) peer.socket.write(encodeFrame(1, text));
}
function sendBinary(peer, bytes) {
  if (!peer || peer.closed || peer.socket.destroyed || !bytes || bytes.length > MAX_FRAME) return;
  if (peer.socket.writableLength > 4 * 1024 * 1024) return;
  peer.socket.write(encodeFrame(2, bytes));
}
function drop(peer, code = 1000, reason = 'closed') {
  if (!peer || peer.closed) return;
  peer.closed = true;
  try { peer.socket.write(encodeFrame(8, Buffer.from([code >> 8, code & 255, ...Buffer.from(reason).subarray(0, 80)]))); } catch (_) {}
  peer.socket.end();
}
function counts() {
  let hosts = 0, controllers = 0;
  for (const state of devices.values()) {
    if (state.host && !state.host.closed && !state.host.socket.destroyed) hosts++;
    if (state.controller && !state.controller.closed && !state.controller.socket.destroyed) controllers++;
  }
  return { devices: devices.size, hosts, controllers };
}
function removePeer(peer) {
  if (!peer || peer.cleaned) return;
  peer.cleaned = true;
  const state = devices.get(peer.id);
  if (!state) return;
  const isCurrent = state[peer.role] === peer;
  if (isCurrent) state[peer.role] = null;
  log('peer_disconnected', peer, 'current=' + isCurrent);
  if (isCurrent && peer.role === 'controller' && state.host) sendText(state.host, 'REMOTE_DISCONNECTED');
  if (isCurrent && peer.role === 'host' && state.controller) sendText(state.controller, 'HOST_OFFLINE');
  if (!state.host && !state.controller) devices.delete(peer.id);
}
function validCommand(text) {
  if (text === 'BACK' || text === 'HOME' || text === 'RECENTS' || text === 'STATUS') return true;
  const tap = /^TAP\|([01](?:\.\d+)?|0?\.\d+)\|([01](?:\.\d+)?|0?\.\d+)$/;
  const swipe = /^SWIPE\|[0-1](?:\.\d+)?\|[0-1](?:\.\d+)?\|[0-1](?:\.\d+)?\|[0-1](?:\.\d+)?\|\d{2,4}$/;
  const txt = /^TEXT\|[A-Za-z0-9+/=]{1,1400}$/;
  return tap.test(text) || swipe.test(text) || txt.test(text);
}
function handleMessage(peer, opcode, payload) {
  const state = devices.get(peer.id);
  if (!state) return;
  if (opcode === 10) { peer.lastPongAt = Date.now(); return; }
  if (peer.role === 'host') {
    if (opcode === 2) {
      if (payload.length <= MAX_FRAME) {
        state.latestFrame = payload;
        state.latestFrameAt = Date.now();
        sendBinary(state.controller, payload);
      }
      return;
    }
    if (opcode !== 1) return;
    const text = payload.toString('utf8');
    if (text === 'HEARTBEAT') { sendText(peer, 'HEARTBEAT_ACK'); return; }
    if (text.startsWith('HOST_READY|')) {
      state.hostInfo = text.slice(11, 180);
      sendText(state.controller, text);
      if (state.controller) sendText(state.controller, 'HOST_ONLINE');
    }
    return;
  }
  if (peer.role === 'controller' && opcode === 1) {
    const text = payload.toString('utf8');
    if (text === 'REMOTE_READY' || text === 'STATUS') {
      sendText(peer, state.host ? 'HOST_ONLINE' : 'HOST_OFFLINE');
      if (state.host && state.hostInfo) sendText(peer, 'HOST_READY|' + state.hostInfo);
      if (state.host && state.latestFrame && Date.now() - state.latestFrameAt < 30_000) sendBinary(peer, state.latestFrame);
      return;
    }
    if (validCommand(text)) sendText(state.host, text);
  }
}
function parseFrames(peer, chunk) {
  peer.buffer = Buffer.concat([peer.buffer, chunk]);
  while (peer.buffer.length >= 2) {
    const b0 = peer.buffer[0], b1 = peer.buffer[1];
    const fin = (b0 & 0x80) !== 0;
    const opcode = b0 & 0x0f;
    const masked = (b1 & 0x80) !== 0;
    let length = b1 & 0x7f;
    let offset = 2;
    if (length === 126) {
      if (peer.buffer.length < 4) return;
      length = peer.buffer.readUInt16BE(2); offset = 4;
    } else if (length === 127) {
      if (peer.buffer.length < 10) return;
      const n = peer.buffer.readBigUInt64BE(2);
      if (n > BigInt(MAX_FRAME)) return drop(peer, 1009, 'frame too large');
      length = Number(n); offset = 10;
    }
    if (length > MAX_FRAME) return drop(peer, 1009, 'frame too large');
    if (!masked) return drop(peer, 1002, 'client frame must be masked');
    if (peer.buffer.length < offset + 4 + length) return;
    const mask = peer.buffer.subarray(offset, offset + 4); offset += 4;
    const payload = Buffer.from(peer.buffer.subarray(offset, offset + length));
    peer.buffer = peer.buffer.subarray(offset + length);
    for (let i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
    if (opcode === 8) { drop(peer); return; }
    if (opcode === 9) { peer.socket.write(encodeFrame(10, payload)); continue; }
    if (opcode !== 1 && opcode !== 2 && opcode !== 10) return drop(peer, 1003, 'unsupported frame');
    if (!fin) return drop(peer, 1003, 'fragmented frames are not supported');
    handleMessage(peer, opcode, payload);
  }
}

const server = http.createServer((req, res) => {
  if (req.url === '/healthz') {
    const active = counts();
    res.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' });
    res.end(JSON.stringify({ ok: true, service: 'tideus-link-relay', ...active, uptimeSeconds: Math.floor(process.uptime()) }));
    return;
  }
  res.writeHead(404, { 'content-type': 'text/plain' }); res.end('Not found');
});

server.on('upgrade', (req, socket) => {
  const url = new URL(req.url, 'http://localhost');
  const role = url.searchParams.get('role');
  const id = (url.searchParams.get('id') || '').toUpperCase();
  const key = req.headers['sec-websocket-key'];
  if (url.pathname !== '/ws' || !key || req.headers.upgrade?.toLowerCase() !== 'websocket' || !/^TL-[0-9A-F]{32}$/.test(id) || !['host', 'controller'].includes(role)) {
    socket.write('HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n'); socket.destroy(); return;
  }
  const accept = crypto.createHash('sha1').update(key + MAGIC).digest('base64');
  socket.write('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ' + accept + '\r\n\r\n');
  socket.setNoDelay(true);
  const peer = { id, role, socket, buffer: Buffer.alloc(0), closed: false, cleaned: false, lastPongAt: Date.now() };
  let state = devices.get(id);
  if (!state) { state = { host: null, controller: null, latestFrame: null, latestFrameAt: 0, hostInfo: '' }; devices.set(id, state); }
  if (state[role]) drop(state[role], 4001, 'replaced by new connection');
  state[role] = peer;
  log('peer_connected', peer);
  socket.on('data', chunk => parseFrames(peer, chunk));
  socket.on('close', () => removePeer(peer));
  socket.on('error', error => { log('socket_error', peer, error.message); removePeer(peer); });
  if (role === 'host') {
    if (state.controller) {
      sendText(state.controller, 'HOST_ONLINE');
      sendText(peer, 'REMOTE_CONNECTED');
      if (state.hostInfo) sendText(state.controller, 'HOST_READY|' + state.hostInfo);
    }
  } else if (state.host) {
    sendText(peer, 'HOST_ONLINE');
    sendText(state.host, 'REMOTE_CONNECTED');
    if (state.hostInfo) sendText(peer, 'HOST_READY|' + state.hostInfo);
    if (state.latestFrame && Date.now() - state.latestFrameAt < 30_000) sendBinary(peer, state.latestFrame);
  } else {
    sendText(peer, 'HOST_OFFLINE');
  }
});

const heartbeat = setInterval(() => {
  const now = Date.now();
  for (const state of devices.values()) {
    for (const peer of [state.host, state.controller]) {
      if (!peer || peer.closed || peer.socket.destroyed) continue;
      if (now - peer.lastPongAt > 60_000) { drop(peer, 4000, 'heartbeat timeout'); continue; }
      try { peer.socket.write(encodeFrame(9, Buffer.from('tideus-heartbeat'))); } catch (_) { drop(peer, 1011, 'heartbeat failed'); }
    }
  }
}, 25_000);
heartbeat.unref();

server.listen(PORT, '0.0.0.0', () => log('server_listening', null, 'port=' + PORT));
