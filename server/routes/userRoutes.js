import express from 'express';
import User from '../models/User.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary, normalizePhone } from '../utils/phone.js';
import { upsertStreamUser, upsertStreamUsers } from '../services/streamService.js';

const router = express.Router();
router.use(requireAuth);

router.get('/search', async (req, res, next) => {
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

    if (users.length > 0) {
      await upsertStreamUsers(users).catch(() => {});
    }

    const formatted = users.map((u) => {
      const blockedByTarget = (u.blockedUsers || []).some((id) => String(id) === req.userId);
      return formatUserSummary(u, req.userId, blockedByTarget);
    });

    res.json({ success: true, users: formatted });
  } catch (err) {
    next(err);
  }
});

router.get('/blocked', async (req, res, next) => {
  try {
    const populated = await User.findById(req.user._id).populate('blockedUsers').lean();
    const blocked = (populated?.blockedUsers || []).map((u) => formatUserSummary(u, req.userId, true));
    res.json({ success: true, blockedUsers: blocked });
  } catch (err) {
    next(err);
  }
});

router.get('/:id', async (req, res, next) => {
  try {
    const target = await User.findById(req.params.id).lean();
    if (!target) {
      return res.status(404).json({ success: false, message: 'User not found.' });
    }
    const blockedByTarget = (target.blockedUsers || []).some((id) => String(id) === req.userId);
    const isBlockedByMe = (req.user.blockedUsers || []).some((id) => String(id) === String(target._id));

    res.json({
      success: true,
      user: formatUserSummary(target, req.userId, blockedByTarget),
      isBlockedByMe,
    });
  } catch (err) {
    next(err);
  }
});

router.patch('/profile', async (req, res, next) => {
  try {
    const { profileName, bio, avatarUrl, phoneNumber } = req.body || {};

    if (typeof profileName === 'string') {
      const cleanName = profileName.trim();
      if (!cleanName || cleanName.length > 60) {
        return res.status(400).json({ success: false, message: 'Profile name must be 1–60 characters.' });
      }
      req.user.profileName = cleanName;
    }

    if (typeof bio === 'string') {
      req.user.bio = bio.trim().slice(0, 180);
    }

    if (typeof avatarUrl === 'string') {
      req.user.avatarUrl = avatarUrl.trim().slice(0, 500);
    }

    if (typeof phoneNumber === 'string' && phoneNumber.trim()) {
      const normalized = normalizePhone(phoneNumber);
      if (!normalized) {
        return res.status(400).json({ success: false, message: 'Invalid WhatsApp phone number.' });
      }
      if (normalized !== req.user.phoneNumber) {
        const conflict = await User.findOne({ phoneNumber: normalized, _id: { $ne: req.user._id } }).lean();
        if (conflict) {
          return res.status(409).json({ success: false, message: 'Phone number is already used by another account.' });
        }
        req.user.phoneNumber = normalized;
      }
    }

    await req.user.save();
    await upsertStreamUser(req.user).catch(() => {});
    res.json({
      success: true,
      user: {
        ...formatUserSummary(req.user, req.userId, false),
        settings: req.user.settings,
      },
    });
  } catch (err) {
    next(err);
  }
});

router.patch('/settings', async (req, res, next) => {
  try {
    const body = req.body || {};
    const current = req.user.settings || {};

    if (typeof body.darkMode === 'boolean') {
      req.user.settings.darkMode = body.darkMode;
    }

    if (body.notifications && typeof body.notifications === 'object') {
      const n = body.notifications;
      if (typeof n.messages === 'boolean') req.user.settings.notifications.messages = n.messages;
      if (typeof n.groups === 'boolean') req.user.settings.notifications.groups = n.groups;
      if (typeof n.calls === 'boolean') req.user.settings.notifications.calls = n.calls;
      if (typeof n.sound === 'boolean') req.user.settings.notifications.sound = n.sound;
    }

    if (body.privacy && typeof body.privacy === 'object') {
      const p = body.privacy;
      const validVis = new Set(['everyone', 'contacts', 'nobody']);
      if (validVis.has(p.lastSeen)) req.user.settings.privacy.lastSeen = p.lastSeen;
      if (validVis.has(p.profilePhoto)) req.user.settings.privacy.profilePhoto = p.profilePhoto;
      if (typeof p.readReceipts === 'boolean') req.user.settings.privacy.readReceipts = p.readReceipts;
    }

    req.user.markModified('settings');
    await req.user.save();
    res.json({ success: true, settings: req.user.settings || current });
  } catch (err) {
    next(err);
  }
});

router.post('/block', async (req, res, next) => {
  try {
    const targetId = String(req.body?.userId || '').trim();
    if (!targetId || targetId === req.userId) {
      return res.status(400).json({ success: false, message: 'Invalid user ID to block.' });
    }
    const targetExists = await User.exists({ _id: targetId });
    if (!targetExists) {
      return res.status(404).json({ success: false, message: 'User not found.' });
    }
    await User.updateOne({ _id: req.user._id }, { $addToSet: { blockedUsers: targetId } });
    res.json({ success: true, message: 'User blocked.' });
  } catch (err) {
    next(err);
  }
});

router.delete('/block/:userId', async (req, res, next) => {
  try {
    await User.updateOne({ _id: req.user._id }, { $pull: { blockedUsers: req.params.userId } });
    res.json({ success: true, message: 'User unblocked.' });
  } catch (err) {
    next(err);
  }
});

export default router;
