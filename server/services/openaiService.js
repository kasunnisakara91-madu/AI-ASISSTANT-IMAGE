import OpenAI, { toFile } from 'openai';
import { ASPECT_RATIO_TO_SIZE, DALLE3_RATIO_TO_SIZE } from '../utils/validation.js';

function getOpenAIClient() {
  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey || !apiKey.trim()) {
    const err = new Error('Backend OPENAI_API_KEY environment variable is missing.');
    err.statusCode = 500;
    err.errorCode = 'MISSING_API_KEY';
    throw err;
  }
  return new OpenAI({ apiKey: apiKey.trim(), timeout: 110_000 });
}

function wrapOpenAIError(err, model) {
  const status = err?.status || 502;
  const message = err?.error?.message || err?.message || 'OpenAI image request failed.';
  const isModelError =
    status === 404 ||
    (message.toLowerCase().includes('model') &&
      (message.toLowerCase().includes('not found') ||
        message.toLowerCase().includes('exist') ||
        message.toLowerCase().includes('unsupported')));

  const wrapped = new Error(
    isModelError
      ? `Configured OpenAI model '${model}' is unavailable (${message}). Update OPENAI_IMAGE_MODEL or OPENAI_EDIT_MODEL to a supported model.`
      : message
  );
  wrapped.statusCode = status >= 400 && status < 600 ? status : 502;
  wrapped.errorCode = isModelError ? 'MODEL_UNAVAILABLE' : 'OPENAI_ERROR';
  return wrapped;
}

export async function generateWithOpenAI({ prompt, aspectRatio, quality, count, model }) {
  const client = getOpenAIClient();
  const isDalle3 = model.toLowerCase().includes('dall-e-3');
  const isDalle2 = model.toLowerCase().includes('dall-e-2');

  const params = {
    model,
    prompt,
    n: isDalle3 ? 1 : count,
    size: isDalle3 || isDalle2 ? DALLE3_RATIO_TO_SIZE[aspectRatio] : ASPECT_RATIO_TO_SIZE[aspectRatio],
  };

  if (isDalle3) {
    params.quality = quality === 'high' ? 'hd' : 'standard';
    params.response_format = 'b64_json';
  } else if (!isDalle2) {
    params.quality = quality;
  } else {
    params.response_format = 'b64_json';
  }

  try {
    const response = await client.images.generate(params);
    return (response.data || []).map((item) => ({
      b64_json: item.b64_json || null,
      url: item.url || null,
      revisedPrompt: item.revised_prompt || null,
    }));
  } catch (err) {
    throw wrapOpenAIError(err, model);
  }
}

export async function editWithOpenAI({ prompt, aspectRatio, quality, count, model, files }) {
  const client = getOpenAIClient();
  const isDalle2 = model.toLowerCase().includes('dall-e-2');

  const openAiFiles = await Promise.all(
    (isDalle2 ? files.slice(0, 1) : files).map((file, idx) =>
      toFile(file.buffer, file.originalname || `reference_${idx}.png`, { type: file.mimetype })
    )
  );

  const params = {
    model,
    image: openAiFiles.length === 1 ? openAiFiles[0] : openAiFiles,
    prompt,
    n: count,
    size: isDalle2 ? '1024x1024' : ASPECT_RATIO_TO_SIZE[aspectRatio],
  };

  if (!isDalle2) {
    params.quality = quality;
  } else {
    params.response_format = 'b64_json';
  }

  try {
    const response = await client.images.edit(params);
    return (response.data || []).map((item) => ({
      b64_json: item.b64_json || null,
      url: item.url || null,
      revisedPrompt: item.revised_prompt || null,
    }));
  } catch (err) {
    throw wrapOpenAIError(err, model);
  }
}
