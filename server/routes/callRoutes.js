import express from 'express';
import CallLog from '../models/CallLog.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary } from '../utils/phone.js';

const router = express.Router();
router.use(requireAuth);

router.get('/', async (req, res, next) => {
  try {
    const logs = await CallLog.find({
      $or: [{ callerId: req.user._id }, { receiverId: req.user._id }],
    })
      .populate('callerId', 'username profileName avatarUrl phoneNumber settings blockedUsers isOnline lastSeen')
      .populate('receiverId', 'username profileName avatarUrl phoneNumber settings blockedUsers isOnline lastSeen')
      .sort({ createdAt: -1 })
      .limit(100)
      .lean();

    const formatted = logs
      .filter((l) => l.callerId && l.receiverId)
      .map((l) => ({
        id: String(l._id),
        caller: formatUserSummary(l.callerId, req.userId, false),
        receiver: formatUserSummary(l.receiverId, req.userId, false),
        direction: String(l.callerId._id) === req.userId ? 'outgoing' : 'incoming',
        callType: l.callType,
        status: l.status,
        startedAt: l.startedAt,
        endedAt: l.endedAt,
        durationSec: l.durationSec || 0,
      }));

    res.json({ success: true, calls: formatted });
  } catch (err) {
    next(err);
  }
});

router.post('/', async (req, res, next) => {
  try {
    const receiverId = String(req.body?.receiverId || '').trim();
    const callType = req.body?.callType === 'video' ? 'video' : 'voice';
    if (!receiverId) {
      return res.status(400).json({ success: false, message: 'Receiver user ID is required.' });
    }
    const created = await CallLog.create({
      callerId: req.user._id,
      receiverId,
      callType,
      status: 'ringing',
      startedAt: new Date(),
    });
    res.status(201).json({ success: true, callId: String(created._id) });
  } catch (err) {
    next(err);
  }
});

router.patch('/:callId', async (req, res, next) => {
  try {
    const log = await CallLog.findById(req.params.callId);
    if (!log) return res.status(404).json({ success: false, message: 'Call log not found.' });
    if (String(log.callerId) !== req.userId && String(log.receiverId) !== req.userId) {
      return res.status(403).json({ success: false, message: 'Forbidden.' });
    }

    const validStatuses = new Set(['ringing', 'answered', 'missed', 'rejected', 'ended']);
    if (validStatuses.has(req.body?.status)) {
      log.status = req.body.status;
    }
    if (typeof req.body?.durationSec === 'number') {
      log.durationSec = Math.max(0, Math.round(req.body.durationSec));
    }
    if (log.status === 'ended' || log.status === 'missed' || log.status === 'rejected') {
      log.endedAt = new Date();
    }
    await log.save();
    res.json({ success: true });
  } catch (err) {
    next(err);
  }
});

export default router;
