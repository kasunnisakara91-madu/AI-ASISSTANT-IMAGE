import { StreamChat } from 'stream-chat';

let cachedClient = null;
let cachedKeySignature = '';

function cleanEnvValue(value) {
  const trimmed = typeof value === 'string' ? value.trim() : '';
  if (!trimmed) return '';
  if (trimmed.toUpperCase() === 'NONE') return '';
  if (trimmed.startsWith('your_stream_')) return '';
  return trimmed;
}

export function getStreamConfig() {
  const apiKey = cleanEnvValue(process.env.STREAM_API_KEY);
  const apiSecret = cleanEnvValue(process.env.STREAM_API_SECRET);
  return {
    apiKey,
    apiSecret,
    configured: Boolean(apiKey && apiSecret),
  };
}

export function isStreamConfigured() {
  return getStreamConfig().configured;
}

export function getStreamServerClient() {
  const { apiKey, apiSecret, configured } = getStreamConfig();
  if (!configured) return null;

  const sig = `${apiKey}:${apiSecret}`;
  if (!cachedClient || cachedKeySignature !== sig) {
    cachedClient = StreamChat.getInstance(apiKey, apiSecret);
    cachedKeySignature = sig;
  }
  return cachedClient;
}

export function toStreamUserPayload(userDoc) {
  if (!userDoc) return null;
  const id = String(userDoc._id || userDoc.id || '').trim();
  if (!id) return null;

  const payload = {
    id,
    name: (userDoc.profileName || userDoc.username || 'CHAT LANKA User').trim(),
    role: 'user',
    username: String(userDoc.username || ''),
    phoneNumber: String(userDoc.phoneNumber || ''),
  };

  if (typeof userDoc.avatarUrl === 'string' && /^https?:\/\//i.test(userDoc.avatarUrl.trim())) {
    payload.image = userDoc.avatarUrl.trim();
  }

  return payload;
}

export async function upsertStreamUser(userDoc) {
  const client = getStreamServerClient();
  if (!client) return false;
  const payload = toStreamUserPayload(userDoc);
  if (!payload) return false;
  await client.upsertUser(payload);
  return true;
}

export async function upsertStreamUsers(userDocs) {
  const client = getStreamServerClient();
  if (!client || !Array.isArray(userDocs) || userDocs.length === 0) return false;
  const payloads = userDocs.map(toStreamUserPayload).filter(Boolean);
  if (payloads.length === 0) return false;
  await client.upsertUsers(payloads.slice(0, 100));
  return true;
}

export async function issueStreamTokenForUser(userDoc) {
  const { apiKey, configured } = getStreamConfig();
  const client = getStreamServerClient();
  if (!configured || !client) {
    return null;
  }

  const payload = toStreamUserPayload(userDoc);
  if (!payload) {
    throw new Error('Cannot create Stream token without valid user ID.');
  }

  await client.upsertUser(payload);
  const token = client.createToken(payload.id);
  return {
    token,
    apiKey,
    userId: payload.id,
  };
}
