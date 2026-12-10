import express from 'express';
import Contact from '../models/Contact.js';
import User from '../models/User.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary, normalizePhone, normalizeUsername } from '../utils/phone.js';

const router = express.Router();
router.use(requireAuth);

router.get('/', async (req, res, next) => {
  try {
    const contacts = await Contact.find({ owner: req.user._id })
      .populate('contactUser')
      .sort({ createdAt: -1 })
      .lean();

    const items = contacts
      .filter((c) => c.contactUser)
      .map((c) => {
        const blockedByTarget = (c.contactUser.blockedUsers || []).some((id) => String(id) === req.userId);
        return {
          id: String(c._id),
          nickname: c.nickname || '',
          user: formatUserSummary(c.contactUser, req.userId, blockedByTarget),
          createdAt: c.createdAt,
        };
      });

    res.json({ success: true, contacts: items });
  } catch (err) {
    next(err);
  }
});

router.post('/', async (req, res, next) => {
  try {
    const { userId, phoneNumber, username, nickname } = req.body || {};
    let targetUser = null;

    if (userId) {
      targetUser = await User.findById(userId);
    } else if (phoneNumber) {
      const normalized = normalizePhone(phoneNumber);
      if (normalized) targetUser = await User.findOne({ phoneNumber: normalized });
    } else if (username) {
      const cleanUser = normalizeUsername(username);
      if (cleanUser) targetUser = await User.findOne({ username: cleanUser });
    }

    if (!targetUser) {
      return res.status(404).json({ success: false, message: 'No CHAT LANKA user found with that identifier.' });
    }

    if (String(targetUser._id) === req.userId) {
      return res.status(400).json({ success: false, message: 'You cannot add yourself as a contact.' });
    }

    const contact = await Contact.findOneAndUpdate(
      { owner: req.user._id, contactUser: targetUser._id },
      {
        $set: {
          nickname: typeof nickname === 'string' ? nickname.trim().slice(0, 60) : '',
        },
      },
      { upsert: true, new: true }
    );

    const blockedByTarget = (targetUser.blockedUsers || []).some((id) => String(id) === req.userId);
    res.status(201).json({
      success: true,
      contact: {
        id: String(contact._id),
        nickname: contact.nickname,
        user: formatUserSummary(targetUser, req.userId, blockedByTarget),
        createdAt: contact.createdAt,
      },
    });
  } catch (err) {
    next(err);
  }
});

router.delete('/:contactId', async (req, res, next) => {
  try {
    await Contact.deleteOne({
      owner: req.user._id,
      $or: [{ _id: req.params.contactId }, { contactUser: req.params.contactId }],
    });
    res.json({ success: true, message: 'Contact removed.' });
  } catch (err) {
    next(err);
  }
});

export default router;
