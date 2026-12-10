import express from 'express';
import Contact from '../models/Contact.js';
import Status from '../models/Status.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary } from '../utils/phone.js';

const router = express.Router();
router.use(requireAuth);

router.get('/', async (req, res, next) => {
  try {
    const contacts = await Contact.find({ owner: req.user._id }).select('contactUser').lean();
    const visibleUserIds = [req.user._id, ...contacts.map((c) => c.contactUser)];

    const statuses = await Status.find({
      userId: { $in: visibleUserIds },
      expiresAt: { $gt: new Date() },
    })
      .populate('userId', 'username profileName avatarUrl phoneNumber settings blockedUsers isOnline lastSeen')
      .sort({ createdAt: -1 })
      .lean();

    const formatted = statuses
      .filter((s) => s.userId)
      .map((s) => ({
        id: String(s._id),
        user: formatUserSummary(s.userId, req.userId, false),
        type: s.type,
        text: s.text || '',
        backgroundColor: s.backgroundColor || '#1D4ED8',
        mediaUrl: s.mediaUrl || '',
        caption: s.caption || '',
        viewCount: (s.viewers || []).length,
        hasViewed: (s.viewers || []).some((v) => String(v.userId) === req.userId),
        createdAt: s.createdAt,
        expiresAt: s.expiresAt,
      }));

    res.json({ success: true, statuses: formatted });
  } catch (err) {
    next(err);
  }
});

router.post('/', async (req, res, next) => {
  try {
    const type = req.body?.type === 'image' ? 'image' : 'text';
    const text = typeof req.body?.text === 'string' ? req.body.text.trim().slice(0, 700) : '';
    const backgroundColor = typeof req.body?.backgroundColor === 'string' ? req.body.backgroundColor.trim().slice(0, 20) : '#1D4ED8';
    const mediaUrl = typeof req.body?.mediaUrl === 'string' ? req.body.mediaUrl.trim() : '';
    const caption = typeof req.body?.caption === 'string' ? req.body.caption.trim().slice(0, 300) : '';

    if (type === 'text' && !text) {
      return res.status(400).json({ success: false, message: 'Status text cannot be empty.' });
    }
    if (type === 'image' && !mediaUrl) {
      return res.status(400).json({ success: false, message: 'Image URL is required for image status.' });
    }

    const created = await Status.create({
      userId: req.user._id,
      type,
      text,
      backgroundColor,
      mediaUrl,
      caption,
    });

    res.status(201).json({
      success: true,
      status: {
        id: String(created._id),
        user: formatUserSummary(req.user, req.userId, false),
        type: created.type,
        text: created.text,
        backgroundColor: created.backgroundColor,
        mediaUrl: created.mediaUrl,
        caption: created.caption,
        viewCount: 0,
        hasViewed: true,
        createdAt: created.createdAt,
        expiresAt: created.expiresAt,
      },
    });
  } catch (err) {
    next(err);
  }
});

router.post('/:statusId/view', async (req, res, next) => {
  try {
    const status = await Status.findById(req.params.statusId);
    if (!status) return res.status(404).json({ success: false, message: 'Status not found.' });

    const alreadyViewed = status.viewers.some((v) => String(v.userId) === req.userId);
    if (!alreadyViewed && String(status.userId) !== req.userId) {
      status.viewers.push({ userId: req.user._id, viewedAt: new Date() });
      await status.save();
    }

    res.json({ success: true, viewCount: status.viewers.length });
  } catch (err) {
    next(err);
  }
});

router.delete('/:statusId', async (req, res, next) => {
  try {
    const result = await Status.deleteOne({ _id: req.params.statusId, userId: req.user._id });
    if (result.deletedCount === 0) {
      return res.status(404).json({ success: false, message: 'Status not found or not owned by you.' });
    }
    res.json({ success: true });
  } catch (err) {
    next(err);
  }
});

export default router;
