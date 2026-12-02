'use strict';
const http = require('http');
const WebSocket = require('ws');

const PORT = Number(process.env.PORT || 8080);
const hostsById = new Map();
const hostsByCredential = new Map();
const attempts = new Map();

const server = http.createServer((req, res) => {
  if (req.url === '/health') {
    res.writeHead(200, { 'content-type': 'application/json' });
    return res.end(JSON.stringify({ ok: true, service: 'tideus-remote-device-signal', onlineDevices: hostsById.size }));
  }
  res.writeHead(404, { 'content-type': 'text/plain' });
  res.end('Tideus Remote signaling service');
});
const wss = new WebSocket.Server({ server, maxPayload: 64 * 1024 });

function send(ws, data) {
  if (ws && ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify(data));
}
function rateLimit(ip) {
  const now = Date.now();
  const row = (attempts.get(ip) || []).filter(t => now - t < 60_000);
  row.push(now);
  attempts.set(ip, row);
  return row.length <= 40;
}
function validId(value) { return typeof value === 'string' && /^[A-Za-z0-9_-]{16,64}$/.test(value); }
function validToken(value) { return typeof value === 'string' && /^[A-Za-z0-9_-]{30,100}$/.test(value); }
function detachController(host, notifyHost = true) {
  if (!host || !host.controller) return;
  const controller = host.controller;
  host.controller = null;
  controller._host = null;
  send(controller, { type: 'host-offline' });
  if (notifyHost) send(host.ws, { type: 'viewer-left' });
}
function unregisterHost(host) {
  if (!host) return;
  detachController(host);
  if (hostsById.get(host.deviceId) === host) hostsById.delete(host.deviceId);
  if (hostsByCredential.get(host.deviceId) === host) hostsByCredential.delete(host.deviceId);
  if (hostsByCredential.get(host.token) === host) hostsByCredential.delete(host.token);
}
function closeController(ws) {
  const host = ws._host;
  if (!host) return;
  if (host.controller === ws) {
    host.controller = null;
    send(host.ws, { type: 'viewer-left' });
  }
  ws._host = null;
}

wss.on('connection', (ws, req) => {
  const ip = req.socket.remoteAddress || 'unknown';
  ws._role = null;
  ws._host = null;
  ws._alive = true;
  if (!rateLimit(ip)) {
    send(ws, { type: 'error', message: 'Quá nhiều kết nối từ mạng này. Hãy thử lại sau.' });
    ws.close(1008, 'rate limit');
    return;
  }
  ws.on('pong', () => { ws._alive = true; });

  ws.on('message', raw => {
    let msg;
    try { msg = JSON.parse(raw.toString()); } catch { send(ws, { type: 'error', message: 'Dữ liệu không hợp lệ' }); return; }
    if (!msg || typeof msg.type !== 'string') return;
    if (msg.type === 'ping') { send(ws, { type: 'pong' }); return; }
    if (!rateLimit(ip)) { send(ws, { type: 'error', message: 'Quá nhiều yêu cầu' }); ws.close(1008, 'rate limit'); return; }

    if (msg.type === 'host-register') {
      if (ws._role || !validId(msg.deviceId) || !validToken(msg.token)) {
        send(ws, { type: 'error', message: 'ID hoặc Token Host không hợp lệ' }); return;
      }
      const previous = hostsById.get(msg.deviceId);
      if (previous && previous.ws !== ws) {
        send(previous.ws, { type: 'host-replaced' });
        detachController(previous, false);
        previous.ws.close(4001, 'Host reconnected');
        unregisterHost(previous);
      }
      const host = {
        deviceId: msg.deviceId,
        token: msg.token,
        name: typeof msg.name === 'string' ? msg.name.slice(0, 48) : 'Android Host',
        ws,
        controller: null,
        registeredAt: Date.now()
      };
      ws._role = 'host';
      ws._host = host;
      hostsById.set(host.deviceId, host);
      hostsByCredential.set(host.deviceId, host);
      hostsByCredential.set(host.token, host);
      send(ws, { type: 'registered', deviceId: host.deviceId });
      return;
    }

    if (msg.type === 'controller-connect') {
      if (ws._role || typeof msg.credential !== 'string' || msg.credential.length > 128) {
        send(ws, { type: 'error', message: 'ID hoặc Token không hợp lệ' }); return;
      }
      const host = hostsByCredential.get(msg.credential);
      if (!host || host.ws.readyState !== WebSocket.OPEN) {
        send(ws, { type: 'error', message: 'Host đang ngoại tuyến hoặc ID/Token không còn hợp lệ' }); return;
      }
      if (host.controller && host.controller.readyState === WebSocket.OPEN) {
        send(host.controller, { type: 'host-replaced' });
        host.controller.close(4002, 'Controller replaced');
      }
      ws._role = 'controller';
      ws._host = host;
      host.controller = ws;
      send(ws, { type: 'connected', deviceId: host.deviceId, name: host.name });
      send(host.ws, { type: 'viewer-joined' });
      return;
    }

    if (msg.type === 'signal') {
      let target = null;
      if (ws._role === 'host') target = ws._host && ws._host.controller;
      else if (ws._role === 'controller') target = ws._host && ws._host.ws;
      if (!target || target.readyState !== WebSocket.OPEN) {
        send(ws, { type: 'error', message: 'Thiết bị còn lại chưa kết nối' }); return;
      }
      const payload = msg.payload;
      if (!payload || typeof payload !== 'object' || !['offer', 'answer', 'candidate'].includes(payload.kind)) {
        send(ws, { type: 'error', message: 'Gói tín hiệu không hợp lệ' }); return;
      }
      send(target, { type: 'signal', payload });
      return;
    }

    send(ws, { type: 'error', message: 'Yêu cầu không được hỗ trợ' });
  });

  ws.on('close', () => {
    if (ws._role === 'host') unregisterHost(ws._host);
    else if (ws._role === 'controller') closeController(ws);
  });
  ws.on('error', () => {});
});

const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (ws._alive === false) { ws.terminate(); continue; }
    ws._alive = false;
    ws.ping();
  }
  const now = Date.now();
  for (const [ip, times] of attempts.entries()) {
    const fresh = times.filter(t => now - t < 60_000);
    if (fresh.length) attempts.set(ip, fresh); else attempts.delete(ip);
  }
}, 30_000);
heartbeat.unref();

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Tideus Remote device signaling listening on :${PORT}`);
});