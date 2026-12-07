import { createHash, randomBytes } from 'node:crypto';

const token = randomBytes(32).toString('hex');
console.log('Invite key (send privately):', token);
console.log('Roster value (SHA-256):     ', createHash('sha256').update(token).digest('hex'));
