import { createHash, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';

const rosterPath = process.argv[2] ?? new URL('./rooms.json', import.meta.url);
const host = process.env.HOST ?? '127.0.0.1';
const port = Number(process.env.PORT ?? 8787);
const instance = randomUUID();
const accounts = new Map();
const normalize = (name) => name.toLowerCase().replace(/[_-]/g, ' ').trim();

for (const [channel, roster] of Object.entries(JSON.parse(readFileSync(rosterPath, 'utf8')))) {
    if (!/^[a-zA-Z0-9][a-zA-Z0-9 _-]{0,31}$/.test(channel)) {
        throw new Error('Invalid channel name');
    }
    const room = { channel, entries: [], sequence: 0 };
    const names = new Set();
    for (const [name, digest] of Object.entries(roster)) {
        if (!/^[a-zA-Z0-9 _-]{1,12}$/.test(name) || !normalize(name)
            || names.has(normalize(name)) || !/^[a-f0-9]{64}$/.test(digest) || accounts.has(digest)) {
            throw new Error(`Invalid or duplicate member in channel "${channel}"`);
        }
        names.add(normalize(name));
        accounts.set(digest, { name, room, lastSend: -Infinity });
    }
}

if (accounts.size === 0) {
    throw new Error('Add at least one member to the relay roster');
}

function respond(response, status, body) {
    response.writeHead(status, {
        'Content-Type': 'application/json; charset=utf-8',
        'Cache-Control': 'no-store',
    });
    response.end(JSON.stringify(body));
}

async function readMessage(request) {
    const chunks = [];
    let size = 0;
    for await (const chunk of request) {
        size += chunk.length;
        if (size <= 2048) chunks.push(chunk);
    }
    if (size > 2048) return null;
    try {
        const { text, world } = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        if (typeof text !== 'string' || !Number.isInteger(world) || world < 1 || world > 65535) return null;
        const clean = text.replace(/[\p{C}\p{Zl}\p{Zp}]/gu, ' ').trim();
        return clean && [...clean].length <= 80 ? { text: clean, world } : null;
    } catch {
        return null;
    }
}

const server = createServer({ requestTimeout: 10_000, headersTimeout: 5_000,
    connectionsCheckingInterval: 1000 }, async (request, response) => {
    try {
        const url = new URL(request.url, 'http://localhost');
        if (url.pathname !== '/v1/messages') return respond(response, 404, {});

        const token = /^Bearer ([a-f0-9]{64})$/.exec(request.headers.authorization ?? '')?.[1];
        const account = token && accounts.get(createHash('sha256').update(token).digest('hex'));
        if (!account) return respond(response, 401, {});

        const { room, name } = account;
        if (request.method === 'GET') {
            const after = Number(url.searchParams.get('after'));
            const now = performance.now();
            const entries = url.searchParams.get('instance') === instance && Number.isSafeInteger(after)
                ? room.entries.filter((entry) => entry.id > after).map(({ received, ...entry }) => ({
                    ...entry, ageMs: Math.max(0, Math.round(now - received)),
                })) : [];
            return respond(response, 200, { instance, name, channel: room.channel, cursor: room.sequence, entries });
        }

        if (request.method !== 'POST') return respond(response, 405, {});
        const message = await readMessage(request);
        if (!message) return respond(response, 400, {});
        const now = performance.now();
        if (now - account.lastSend < 1000) return respond(response, 429, {});
        account.lastSend = now;
        room.entries.push({ ...message, name, id: ++room.sequence, received: now });
        if (room.entries.length > 128) room.entries.shift();
        return respond(response, 201, {});
    } catch {
        if (!response.headersSent && !response.destroyed) respond(response, 400, {});
    }
});

server.listen(port, host, () => {
    console.log(`Real Private Chat relay listening on ${host}:${server.address().port}`);
});
