'use strict';
const http = require('http');
const crypto = require('crypto');
const WebSocket = require('ws');

const PORT = Number(process.env.PORT || 8080);
const ROOM_TTL_MS = 10 * 60 * 1000;
const rooms = new Map();
const attempts = new Map();

const server = http.createServer((req, res) => {
  if (req.url === '/health') {
    res.writeHead(200, { 'content-type': 'application/json' });
    return res.end(JSON.stringify({ ok: true, service: 'tideus-remote-signaling' }));
  }
  res.writeHead(404, { 'content-type': 'text/plain' });
  res.end('Tideus Remote signaling server');
});
const wss = new WebSocket.Server({ server, maxPayload: 64 * 1024 });

function send(ws, data) {
  if (ws && ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify(data));
}
function rateLimit(ip) {
  const now = Date.now();
  const row = attempts.get(ip) || [];
  const fresh = row.filter(t => now - t < 60_000);
  fresh.push(now);
  attempts.set(ip, fresh);
  return fresh.length <= 12;
}
function newCode() {
  for (let i = 0; i < 30; i++) {
    const code = String(crypto.randomInt(100000, 1000000));
    if (!rooms.has(code)) return code;
  }
  throw new Error('No room codes available');
}
function cleanRoom(code) {
  const room = rooms.get(code);
  if (!room) return;
  for (const peer of [room.host, room.viewer]) {
    if (peer && peer.readyState === WebSocket.OPEN) send(peer, { type: 'room-closed' });
  }
  rooms.delete(code);
}

wss.on('connection', (ws, req) => {
  const ip = req.socket.remoteAddress || 'unknown';
  ws._tideusIp = ip;
  ws._tideusRole = null;
  ws._tideusRoom = null;
  if (!rateLimit(ip)) {
    send(ws, { type: 'error', message: 'Quá nhiều lần thử. Hãy thử lại sau.' });
    ws.close(1008, 'rate limit');
    return;
  }

  ws.on('message', raw => {
    let msg;
    try { msg = JSON.parse(raw.toString()); } catch { send(ws, { type: 'error', message: 'JSON không hợp lệ' }); return; }
    if (!msg || typeof msg.type !== 'string') return;

    if (msg.type === 'create' || msg.type === 'join') {
      if (!rateLimit(ws._tideusIp)) {
        send(ws, { type: 'error', message: 'Quá nhiều lần thử mã phòng. Hãy thử lại sau.' });
        ws.close(1008, 'rate limit');
        return;
      }
    }

    if (msg.type === 'create' && msg.role === 'host') {
      if (ws._tideusRole) return;
      try {
        const code = newCode();
        const room = { host: ws, viewer: null, expiresAt: Date.now() + ROOM_TTL_MS };
        rooms.set(code, room);
        ws._tideusRole = 'host';
        ws._tideusRoom = code;
        send(ws, { type: 'created', room: code, expiresInSeconds: ROOM_TTL_MS / 1000 });
      } catch {
        send(ws, { type: 'error', message: 'Không tạo được phòng' });
      }
      return;
    }

    if (msg.type === 'join' && msg.role === 'viewer') {
      if (ws._tideusRole || typeof msg.room !== 'string' || !/^\d{6}$/.test(msg.room)) {
        send(ws, { type: 'error', message: 'Mã phòng không hợp lệ' }); return;
      }
      const room = rooms.get(msg.room);
      if (!room || room.expiresAt < Date.now()) {
        if (room) cleanRoom(msg.room);
        send(ws, { type: 'error', message: 'Phòng không tồn tại hoặc đã hết hạn' }); return;
      }
      if (room.viewer) { send(ws, { type: 'error', message: 'Phòng đã có Viewer' }); return; }
      room.viewer = ws;
      ws._tideusRole = 'viewer';
      ws._tideusRoom = msg.room;
      send(ws, { type: 'joined', room: msg.room });
      send(room.host, { type: 'viewer-joined' });
      return;
    }

    if (msg.type === 'signal') {
      const code = ws._tideusRoom;
      const room = code && rooms.get(code);
      if (!room || (room.host !== ws && room.viewer !== ws)) {
        send(ws, { type: 'error', message: 'Không có phòng đang hoạt động' }); return;
      }
      const target = room.host === ws ? room.viewer : room.host;
      if (!target) { send(ws, { type: 'error', message: 'Thiết bị còn lại chưa kết nối' }); return; }
      send(target, { type: 'signal', payload: msg.payload || {} });
      return;
    }
    send(ws, { type: 'error', message: 'Lệnh không được hỗ trợ' });
  });

  ws.on('close', () => {
    const code = ws._tideusRoom;
    if (!code) return;
    const room = rooms.get(code);
    if (!room) return;
    cleanRoom(code);
  });
  ws.on('error', () => {});
});

setInterval(() => {
  const now = Date.now();
  for (const [code, room] of rooms.entries()) {
    const viewerConnected = room.viewer && room.viewer.readyState === WebSocket.OPEN;
    if (room.expiresAt < now && !viewerConnected) cleanRoom(code);
  }
  for (const [ip, times] of attempts.entries()) if (times.every(t => now - t > 60_000)) attempts.delete(ip);
}, 30_000).unref();

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Tideus Remote signaling listening on :${PORT}`);
});
