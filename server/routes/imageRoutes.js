import express from 'express';
import { resolveAuthenticatedUser } from '../middleware/authToken.js';
import { uploadReferenceImages } from '../middleware/upload.js';
import { getQuotaStatus, refundQuota, reserveQuota } from '../services/quotaService.js';
import { editWithOpenAI, generateWithOpenAI } from '../services/openaiService.js';
import { validateGenerationInput } from '../utils/validation.js';

const router = express.Router();

router.use(resolveAuthenticatedUser);

router.get('/limit', async (req, res, next) => {
  try {
    const quota = await getQuotaStatus(req.userIdentity.userId);
    res.json({
      success: true,
      sessionToken: req.userIdentity.token,
      ...quota,
    });
  } catch (err) {
    next(err);
  }
});

router.post('/generate', async (req, res, next) => {
  const { userId, token } = req.userIdentity;
  let reservedCount = 0;

  try {
    const current = await getQuotaStatus(userId);
    if (current.isCooldownActive || current.remaining <= 0) {
      return res.status(429).json({
        success: false,
        error: 'IMAGE_LIMIT_REACHED',
        message: 'You have reached your image generation limit. Please wait until the cooldown ends.',
        limit: current.limit,
        remaining: 0,
        cooldownSeconds: current.cooldownSeconds,
        cooldownUntil: current.cooldownUntil,
      });
    }

    const input = validateGenerationInput(req.body, current.remaining);
    const reservedQuota = await reserveQuota(userId, input.count);
    reservedCount = input.count;

    const images = await generateWithOpenAI(input);
    const actualCount = Math.min(images.length, reservedCount);
    const unused = Math.max(0, reservedCount - actualCount);
    const finalQuota = unused > 0 ? await refundQuota(userId, unused) : reservedQuota;

    res.json({
      success: true,
      sessionToken: token,
      model: input.model,
      images,
      quota: finalQuota,
    });
  } catch (err) {
    if (reservedCount > 0) {
      await refundQuota(userId, reservedCount).catch(() => {});
    }
    if (err.errorCode === 'IMAGE_LIMIT_REACHED') {
      return res.status(429).json({
        success: false,
        error: 'IMAGE_LIMIT_REACHED',
        message: err.message,
        limit: err.quota?.limit ?? 7,
        remaining: 0,
        cooldownSeconds: err.quota?.cooldownSeconds ?? 1200,
        cooldownUntil: err.quota?.cooldownUntil ?? null,
      });
    }
    next(err);
  }
});

router.post('/edit', uploadReferenceImages.array('images', 4), async (req, res, next) => {
  const { userId, token } = req.userIdentity;
  let reservedCount = 0;

  try {
    const files = req.files || [];
    if (!files.length) {
      return res.status(400).json({
        success: false,
        error: 'MISSING_IMAGE',
        message: 'At least one reference image file is required.',
      });
    }

    const current = await getQuotaStatus(userId);
    if (current.isCooldownActive || current.remaining <= 0) {
      return res.status(429).json({
        success: false,
        error: 'IMAGE_LIMIT_REACHED',
        message: 'You have reached your image generation limit. Please wait until the cooldown ends.',
        limit: current.limit,
        remaining: 0,
        cooldownSeconds: current.cooldownSeconds,
        cooldownUntil: current.cooldownUntil,
      });
    }

    const bodyWithDefaultModel = {
      ...req.body,
      model: req.body?.model || process.env.OPENAI_EDIT_MODEL || 'gpt-image-2.6-sunburst',
    };
    const input = validateGenerationInput(bodyWithDefaultModel, current.remaining);
    const reservedQuota = await reserveQuota(userId, input.count);
    reservedCount = input.count;

    const images = await editWithOpenAI({ ...input, files });
    const actualCount = Math.min(images.length, reservedCount);
    const unused = Math.max(0, reservedCount - actualCount);
    const finalQuota = unused > 0 ? await refundQuota(userId, unused) : reservedQuota;

    res.json({
      success: true,
      sessionToken: token,
      model: input.model,
      images,
      quota: finalQuota,
    });
  } catch (err) {
    if (reservedCount > 0) {
      await refundQuota(userId, reservedCount).catch(() => {});
    }
    if (err.errorCode === 'IMAGE_LIMIT_REACHED') {
      return res.status(429).json({
        success: false,
        error: 'IMAGE_LIMIT_REACHED',
        message: err.message,
        limit: err.quota?.limit ?? 7,
        remaining: 0,
        cooldownSeconds: err.quota?.cooldownSeconds ?? 1200,
        cooldownUntil: err.quota?.cooldownUntil ?? null,
      });
    }
    next(err);
  }
});

export default router;
