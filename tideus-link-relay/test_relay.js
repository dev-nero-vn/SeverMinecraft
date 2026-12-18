'use strict';
const { spawn } = require('node:child_process');
const { setTimeout: sleep } = require('node:timers/promises');
const assert = require('node:assert/strict');

const port = 18455;
const base = `ws://127.0.0.1:${port}/ws`;
const id = 'TL-0123456789ABCDEF0123456789ABCDEF';

async function open(url) {
  const ws = new WebSocket(url);
  const messages = [];
  const waiters = [];
  ws.addEventListener('message', event => {
    const data = typeof event.data === 'string' ? event.data : event.data instanceof Blob ? null : Buffer.from(event.data);
    if (data === null) { event.data.arrayBuffer().then(ab => dispatch(Buffer.from(ab))); return; }
    dispatch(data);
  });
  function dispatch(data) {
    const index = waiters.findIndex(w => w.predicate(data));
    if (index >= 0) { const [waiter] = waiters.splice(index, 1); clearTimeout(waiter.timer); waiter.resolve(data); }
    else messages.push(data);
  }
  ws.binaryType = 'arraybuffer';
  ws.wait = (predicate, timeout = 4000) => {
    const index = messages.findIndex(predicate);
    if (index >= 0) return Promise.resolve(messages.splice(index, 1)[0]);
    return new Promise((resolve, reject) => {
      const waiter = { predicate, resolve, timer: null };
      waiter.timer = setTimeout(() => { const i = waiters.indexOf(waiter); if (i >= 0) waiters.splice(i, 1); reject(new Error('message timeout')); }, timeout);
      waiters.push(waiter);
    });
  };
  await new Promise((resolve, reject) => {
    ws.addEventListener('open', resolve, { once: true });
    ws.addEventListener('error', reject, { once: true });
  });
  return ws;
}

(async () => {
  const server = spawn(process.execPath, ['server.js'], { cwd: __dirname, env: { ...process.env, PORT: String(port) }, stdio: 'ignore' });
  try {
    let ready = false;
    for (let i = 0; i < 40; i++) {
      try { const r = await fetch(`http://127.0.0.1:${port}/healthz`); if (r.ok) { ready = true; break; } } catch (_) {}
      await sleep(100);
    }
    assert.equal(ready, true, 'relay health endpoint should become available');
    const host = await open(`${base}?role=host&id=${id}`);
    host.send('HOST_READY|TestDevice|720|1280');
    const controller = await open(`${base}?role=controller&id=${id}`);
    await controller.wait(x => x === 'HOST_ONLINE');
    await host.wait(x => x === 'REMOTE_CONNECTED');
    await controller.wait(x => typeof x === 'string' && x.startsWith('HOST_READY|'));
    const framePromise = controller.wait(x => Buffer.isBuffer(x));
    const sample = Buffer.from([0xff, 0xd8, 1, 2, 3, 0xff, 0xd9]);
    host.send(sample);
    assert.deepEqual(await framePromise, sample, 'binary frame must be forwarded');
    const commandPromise = host.wait(x => x === 'TAP|0.5|0.5');
    controller.send('TAP|0.5|0.5');
    await commandPromise;
    const disconnected = host.wait(x => x === 'REMOTE_DISCONNECTED');
    controller.close();
    await disconnected;
    assert.equal(host.readyState, WebSocket.OPEN, 'host must stay online after remote closes');
    const nextController = await open(`${base}?role=controller&id=${id}`);
    await nextController.wait(x => x === 'HOST_ONLINE');
    await host.wait(x => x === 'REMOTE_CONNECTED');
    const replacementController = await open(`${base}?role=controller&id=${id}`);
    await host.wait(x => x === 'REMOTE_CONNECTED');
    const replacementCommand = host.wait(x => x === 'BACK');
    replacementController.send('BACK');
    await replacementCommand;
    replacementController.close();
    nextController.close();
    host.close();
    process.stdout.write('PASS: health, pairing, status, binary frame relay, command relay, remote exit and reconnect.\n');
  } finally {
    server.kill('SIGTERM');
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
