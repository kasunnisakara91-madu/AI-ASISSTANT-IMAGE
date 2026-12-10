import express from 'express';
import mongoose from 'mongoose';
import User from '../models/User.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary } from '../utils/phone.js';
import {
  getStreamConfig,
  isStreamConfigured,
  issueStreamTokenForUser,
  upsertStreamUsers,
} from '../services/streamService.js';

const router = express.Router();
router.use(requireAuth);

router.get('/config', (_req, res) => {
  const { apiKey, configured } = getStreamConfig();
  res.json({
    success: true,
    configured,
    apiKey: configured ? apiKey : '',
  });
});

async function handleTokenRequest(req, res, next) {
  try {
    if (!isStreamConfigured()) {
      return res.status(503).json({
        success: false,
        message: 'Stream Chat is not configured on the server. Set STREAM_API_KEY and STREAM_API_SECRET.',
      });
    }

    const issued = await issueStreamTokenForUser(req.user);
    return res.json({
      success: true,
      token: issued.token,
      apiKey: issued.apiKey,
      userId: issued.userId,
    });
  } catch (err) {
    next(err);
  }
}

router.post('/token', handleTokenRequest);
router.get('/token', handleTokenRequest);

router.post('/ensure-users', async (req, res, next) => {
  try {
    if (!isStreamConfigured()) {
      return res.status(503).json({
        success: false,
        message: 'Stream Chat is not configured on the server.',
      });
    }

    const rawIds = Array.isArray(req.body?.userIds) ? req.body.userIds : [];
    const validIds = [...new Set(
      rawIds
        .map((id) => String(id || '').trim())
        .filter((id) => mongoose.Types.ObjectId.isValid(id))
    )].slice(0, 50);

    const targets = validIds.length > 0
      ? await User.find({ _id: { $in: validIds } }).lean()
      : [];

    const toSync = [req.user, ...targets];
    await upsertStreamUsers(toSync);

    return res.json({
      success: true,
      ensuredUserIds: toSync.map((u) => String(u._id || u.id)),
    });
  } catch (err) {
    next(err);
  }
});

router.get('/users/search', async (req, res, next) => {
  try {
    const q = typeof req.query.q === 'string' ? req.query.q.trim() : '';
    if (!q) {
      return res.json({ success: true, users: [] });
    }

    const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const digitsOnly = q.replace(/\D/g, '');
    const orFilters = [
      { username: { $regex: escaped, $options: 'i' } },
      { profileName: { $regex: escaped, $options: 'i' } },
      { phoneNumber: { $regex: escaped, $options: 'i' } },
    ];
    if (digitsOnly.length >= 4) {
      orFilters.push({ phoneNumber: { $regex: digitsOnly, $options: 'i' } });
    }

    const users = await User.find({
      _id: { $ne: req.user._id },
      $or: orFilters,
    })
      .limit(30)
      .lean();

    if (isStreamConfigured() && users.length > 0) {
      await upsertStreamUsers(users).catch(() => {});
    }

    const formatted = users.map((u) => {
      const blockedByTarget = (u.blockedUsers || []).some((id) => String(id) === req.userId);
      return formatUserSummary(u, req.userId, blockedByTarget);
    });

    return res.json({ success: true, users: formatted });
  } catch (err) {
    next(err);
  }
});

export default router;
