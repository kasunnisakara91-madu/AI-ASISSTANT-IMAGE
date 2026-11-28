export const ASPECT_RATIO_TO_SIZE = {
  '1:1': '1024x1024',
  '3:4': '1024x1536',
  '4:3': '1536x1024',
  '9:16': '1024x1536',
  '16:9': '1536x1024',
};

export const DALLE3_RATIO_TO_SIZE = {
  '1:1': '1024x1024',
  '3:4': '1024x1792',
  '4:3': '1792x1024',
  '9:16': '1024x1792',
  '16:9': '1792x1024',
};

export const ALLOWED_QUALITIES = new Set(['low', 'medium', 'high']);

export function validateGenerationInput(body, maxRemaining) {
  const prompt = typeof body.prompt === 'string' ? body.prompt.trim() : '';
  if (!prompt || prompt.length > 4000) {
    const err = new Error('Prompt must be between 1 and 4000 characters.');
    err.statusCode = 400;
    err.errorCode = 'INVALID_PROMPT';
    throw err;
  }

  const aspectRatio = typeof body.aspectRatio === 'string' && ASPECT_RATIO_TO_SIZE[body.aspectRatio]
    ? body.aspectRatio
    : '1:1';

  const rawQuality = typeof body.quality === 'string' ? body.quality.toLowerCase() : 'high';
  const quality = ALLOWED_QUALITIES.has(rawQuality) ? rawQuality : 'high';

  const parsedCount = Number.parseInt(body.count ?? 1, 10);
  if (!Number.isFinite(parsedCount) || parsedCount < 1 || parsedCount > 4) {
    const err = new Error('Image count must be between 1 and 4.');
    err.statusCode = 400;
    err.errorCode = 'INVALID_COUNT';
    throw err;
  }

  if (parsedCount > maxRemaining) {
    const err = new Error(`Requested ${parsedCount} images, but only ${maxRemaining} remaining in your quota.`);
    err.statusCode = 400;
    err.errorCode = 'COUNT_EXCEEDS_QUOTA';
    throw err;
  }

  const model = typeof body.model === 'string' && body.model.trim()
    ? body.model.trim()
    : (process.env.OPENAI_IMAGE_MODEL || 'gpt-image-2.6-flare');

  return { prompt, aspectRatio, quality, count: parsedCount, model };
}
