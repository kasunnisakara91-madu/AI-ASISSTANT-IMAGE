import { getLimitsCollection } from '../models/ImageLimitModel.js';

export const MAX_IMAGES_PER_WINDOW = 7;
export const COOLDOWN_MS = 20 * 60 * 1000;

function formatStatus(doc, nowMs = Date.now()) {
  const used = Math.min(MAX_IMAGES_PER_WINDOW, Math.max(0, doc?.generationCount || 0));
  const cooldownUntilMs = doc?.cooldownUntil ? new Date(doc.cooldownUntil).getTime() : null;
  const cooldownActive = used >= MAX_IMAGES_PER_WINDOW && cooldownUntilMs !== null && cooldownUntilMs > nowMs;
  const cooldownSeconds = cooldownActive ? Math.ceil((cooldownUntilMs - nowMs) / 1000) : 0;

  return {
    limit: MAX_IMAGES_PER_WINDOW,
    used,
    remaining: Math.max(0, MAX_IMAGES_PER_WINDOW - used),
    isCooldownActive: cooldownActive,
    cooldownSeconds,
    cooldownUntil: cooldownActive ? new Date(cooldownUntilMs).toISOString() : null,
  };
}

export async function getQuotaStatus(userId) {
  const col = getLimitsCollection();
  const now = new Date();
  const nowMs = now.getTime();

  let doc = await col.findOne({ userId });

  if (doc && doc.generationCount >= MAX_IMAGES_PER_WINDOW && doc.cooldownUntil && new Date(doc.cooldownUntil).getTime() <= nowMs) {
    doc = await col.findOneAndUpdate(
      { userId, cooldownUntil: { $lte: now } },
      {
        $set: {
          generationCount: 0,
          windowStart: now,
          cooldownUntil: null,
          updatedAt: now,
        },
      },
      { returnDocument: 'after' }
    );
    if (!doc) {
      doc = await col.findOne({ userId });
    }
  }

  return formatStatus(doc, nowMs);
}

/**
 * Atomically reserves `requestedCount` quota slots before calling OpenAI.
 * Resets expired cooldowns atomically and prevents concurrent requests from exceeding 7 images.
 */
export async function reserveQuota(userId, requestedCount) {
  const col = getLimitsCollection();
  const now = new Date();
  const nowMs = now.getTime();

  // First ensure user record exists
  await col.updateOne(
    { userId },
    {
      $setOnInsert: {
        userId,
        generationCount: 0,
        windowStart: now,
        cooldownUntil: null,
        updatedAt: now,
      },
    },
    { upsert: true }
  );

  // Atomically reset if cooldown has expired
  await col.updateOne(
    {
      userId,
      generationCount: { $gte: MAX_IMAGES_PER_WINDOW },
      cooldownUntil: { $lte: now },
    },
    {
      $set: {
        generationCount: 0,
        windowStart: now,
        cooldownUntil: null,
        updatedAt: now,
      },
    }
  );

  // Atomically increment only if remaining quota >= requestedCount
  const maxBeforeIncrement = MAX_IMAGES_PER_WINDOW - requestedCount;
  const updated = await col.findOneAndUpdate(
    {
      userId,
      generationCount: { $lte: maxBeforeIncrement },
      $or: [{ cooldownUntil: null }, { cooldownUntil: { $lte: now } }],
    },
    [
      {
        $set: {
          generationCount: { $add: ['$generationCount', requestedCount] },
          windowStart: {
            $cond: [{ $eq: ['$generationCount', 0] }, now, '$windowStart'],
          },
          cooldownUntil: {
            $cond: [
              { $gte: [{ $add: ['$generationCount', requestedCount] }, MAX_IMAGES_PER_WINDOW] },
              new Date(nowMs + COOLDOWN_MS),
              null,
            ],
          },
          updatedAt: now,
        },
      },
    ],
    { returnDocument: 'after' }
  );

  if (!updated) {
    const current = await getQuotaStatus(userId);
    const err = new Error('You have reached your image generation limit. Please wait until the cooldown ends.');
    err.statusCode = 429;
    err.errorCode = 'IMAGE_LIMIT_REACHED';
    err.quota = current;
    throw err;
  }

  return formatStatus(updated, nowMs);
}

export async function refundQuota(userId, refundCount) {
  if (refundCount <= 0) return getQuotaStatus(userId);
  const col = getLimitsCollection();
  const now = new Date();

  const updated = await col.findOneAndUpdate(
    { userId },
    [
      {
        $set: {
          generationCount: {
            $max: [0, { $subtract: ['$generationCount', refundCount] }],
          },
          cooldownUntil: null,
          updatedAt: now,
        },
      },
    ],
    { returnDocument: 'after' }
  );

  return formatStatus(updated, now.getTime());
}
